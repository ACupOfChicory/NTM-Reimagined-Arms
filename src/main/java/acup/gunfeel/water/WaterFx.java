package acup.gunfeel.water;

import java.util.concurrent.ThreadLocalRandom;

import org.jspecify.annotations.Nullable;

import com.hbm.entity.projectile.BulletBaseMK4Entity;
import com.hbm.items.weapon.sedna.BulletConfig;

import acup.gunfeel.Config;
import acup.gunfeel.gl54.GrenadeKind;
import acup.gunfeel.gl54.GrenadeType;
import acup.gunfeel.host.Hook;
import acup.gunfeel.host.HookPoint;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

// The client's effects where a bullet meets water (waterSplash), from the water events (WaterEvents), as the owner's
// sandbox has them (notes/water/water-splash.tpl.html, numbers and layers from there): the crown, the jet, the plume
// of a skip, rings, foam, bubbles, water dust, crumbs off a shallow bottom, the spray of a waterfall; the bubbles of a
// bullet's path under water; a shot fired under water (notes/water/bubble-demo.tpl.html): no flash at the muzzle, a
// gas bubble that swells and breaks into bubbles. Only bullets make them.
//
// For the explosives (part 3): blast() under water and blastPlume() at the surface, both on the client.
//
// The recipes are core's (WaterSplash); here the version's side: the events and hooks, NTM's rounds (BulletConfig: a
// pellet, the ammo id, a fuze) and entities (tracers, a round come into sight), the player's settings, the stand's counts
// and audit. Core's view and sink is WaterLevelView, pointed at the level of each call.
public final class WaterFx {
    private WaterFx() {
    }

    private static boolean started;

    public static void init() {
        if (started) return;
        started = true;
        WaterEvents.listen(WaterFx::on);
        WaterEvents.listenTicks(WaterFx::tick);
        WaterEvents.ntmBubbles = !Config.waterSplash;
    }

    @Hook(HookPoint.WATER_MUZZLE)
    public static boolean on() {
        return Config.waterSplash;
    }

    static double rnd(double a, double b) {
        return a + ThreadLocalRandom.current().nextDouble() * (b - a);
    }

    // the effects' generator for core (WaterBit): ThreadLocalRandom's, the same calls as rnd here, nothing made a call
    static final acup.gunfeel.GameRandom FX_RANDOM = new acup.gunfeel.GameRandom() {
        @Override public long nextLong() {
            return ThreadLocalRandom.current().nextLong();
        }

        @Override public int nextInt(int bound) {
            return ThreadLocalRandom.current().nextInt(bound);
        }

        @Override public double nextDouble() {
            return ThreadLocalRandom.current().nextDouble();
        }

        @Override public boolean nextBoolean() {
            return ThreadLocalRandom.current().nextBoolean();
        }

        @Override public float nextFloat() {
            return ThreadLocalRandom.current().nextFloat();
        }

        @Override public double nextGaussian() {
            return ThreadLocalRandom.current().nextGaussian();
        }
    };

    // the recipes, over the one view and sink of the water (pointed at a level for each call)
    public static final WaterSplash SPLASH = new WaterSplash(WaterLevelView.view(), WaterLevelView.view(), FX_RANDOM);

    // ---- limits: the player's particle setting (Minimal: a quarter); the budget a tick and the cap are core's ----
    // spawned since the stand last reset them, by kind; the surface audit's failures (WaterStand)
    public static final int[] SPAWNED = new int[WaterBit.Kind.values().length];
    public static int below, overAir;
    // events handled, by type (the stand)
    public static final int[] SPAWNED_EVENTS = new int[WaterEvents.Type.values().length];
    public static double worstBelow;
    // NTM flashes not drawn because they were under water (MixinMuzzleFlash)
    public static int flashHidden;
    // for the stand: blasts under water and columns on the surface drawn (SPLASH.blasts, plumes)
    public static volatile boolean audit;

    static double scale() {
        ParticleStatus s = Minecraft.getInstance().options.particles().get();
        return switch (s) {
            case ALL -> 1.0;
            case DECREASED -> 0.5;
            case MINIMAL -> 0.25;
        };
    }

    static int scaled(int n) {
        return n <= 0 ? 0 : (int) Math.round(n * scale());
    }

    private static boolean room(Level level) {
        return SPLASH.room(level.getGameTime(), scale());
    }

    // a new bit into the particle engine (core's sink, WaterLevelView.bit): its sprites, the stand's counts
    static @Nullable WaterBit spawn(Level level, WaterBit.Kind kind, double x, double y, double z, double vx, double vy, double vz,
            double life, double size, float alpha) {
        if (!(level instanceof ClientLevel cl) || !room(level)) return null;
        String[] frames = switch (kind) {
            case DROP -> new String[] {"splash_" + ThreadLocalRandom.current().nextInt(4)};
            case MIST -> new String[] {"generic_0", "generic_1", "generic_2", "generic_3", "generic_4", "generic_5", "generic_6", "generic_7"};
            case BUBBLE, RISE, GAS -> new String[] {"bubble"};
            case POP -> new String[] {"bubble_pop_0", "bubble_pop_1", "bubble_pop_2", "bubble_pop_3", "bubble_pop_4"};
            case FOAM -> new String[] {"generic_" + ThreadLocalRandom.current().nextInt(3)};
            case FLASH -> new String[] {"flash"};
            case DEBRIS -> new String[] {"generic_0"};
        };
        WaterParticle p = new WaterParticle(cl, kind, x, y, z, vx, vy, vz, life, size, alpha, frames);
        if (kind == WaterBit.Kind.MIST) p.bit.frame(7);
        if (WaterParticle.watchKind == kind && WaterParticle.watched == null) WaterParticle.watched = p.bit;
        SPAWNED[kind.ordinal()]++;
        Minecraft.getInstance().particleEngine.add(p);
        return p.bit;
    }

    private static boolean pellet(WaterEvents.Event e) {
        if (e.cls().name().equals("SHOT") || e.cls().name().equals("MINI")) return true;
        BulletConfig c = config(e);
        return c != null && c.projectilesMax > 1;
    }

    static @Nullable BulletConfig config(@Nullable Entity bullet) {
        return bullet instanceof BulletBaseMK4Entity b ? b.config : null;
    }

    // the round of an event: its bullet's, or the tracer's that handed it over
    static @Nullable BulletConfig config(WaterEvents.Event e) {
        return e.bullet() != null ? config(e.bullet()) : tracerConfig;
    }

    // ---- from the tracers (Tracers): the server sends the client its bullet only after the bullet's first tick, at
    // its place then (a pistol round is 16 blocks on by then, and gone if water stopped it). The tracer starts at the
    // muzzle and works out the same path in water, so the effects come from it, each event as the tracer's head
    // passes it; the events of a bullet a tracer has are left alone (SPLASH.traced). ----
    private static @Nullable BulletConfig tracerConfig;

    public static void traced(int id) {
        SPLASH.traced(id);
    }

    private static boolean tracedBullet(@Nullable Entity bullet) {
        return bullet != null && SPLASH.isTraced(bullet.getId());
    }

    public static void tracerEvent(Level level, LiquidEvents.Hit h, @Nullable BulletConfig config) {
        tracerConfig = config;
        try {
            handle(level, WaterPath.event(h), h);
        } finally {
            tracerConfig = null;
        }
    }

    public static void tracerTick(Level level, LiquidPath.Result r) {
        if (!on() || !(level instanceof ClientLevel)) return;
        WaterEvents.ntmBubbles = false;
        trail(level, r);
    }

    // ---- the events ----
    private static void on(Level level, WaterEvents.Event e) {
        if (tracedBullet(e.bullet())) return;
        if (e.type() == WaterEvents.Type.ENTER && e.bullet() instanceof BulletBaseMK4Entity b && WaterClasses.fuze(b.config).any()
                && WaterSettings.fuze() && !quiet(b.config)) return;
        handle(level, e, hit(e));
    }

    // a fuzed round's blast on the surface throws its own column, so its entry makes no splash; a GL-54 grenade that lets
    // out fragments or a cloud has no such blast and keeps the splash
    private static boolean quiet(BulletConfig config) {
        if (!(config instanceof GrenadeType g)) return false;
        GrenadeKind kind = g.grenade();
        return kind != null && !kind.blast();
    }

    // the event back in core's terms
    private static LiquidEvents.Hit hit(WaterEvents.Event e) {
        return new LiquidEvents.Hit(e.type(), acup.gunfeel.Vecs.of(e.at()), e.face().get3DDataValue(), acup.gunfeel.Vecs.of(e.normal()), e.f(), e.cls(), e.kind(), e.liquid(),
                acup.gunfeel.Vecs.of(e.flow()), e.depth(), e.under(), acup.gunfeel.Vecs.of(e.dir()), e.pos().getX(), e.pos().getY(), e.pos().getZ(), e.bullet());
    }

    private static void handle(Level level, WaterEvents.Event e, LiquidEvents.Hit h) {
        if (!on() || !(level instanceof ClientLevel)) return;
        WaterEvents.ntmBubbles = false;
        Level prev = WaterLevelView.point(level);
        try {
            SPLASH.event(WaterLevelView.world(level), h, pellet(e));
        } finally {
            WaterLevelView.point(prev);
        }
        if (e.type() == WaterEvents.Type.STOP && e.liquid() != WaterEvents.Liquid.LAVA) SunkBullets.stopped(e);
        SPAWNED_EVENTS[e.type().ordinal()]++;
    }

    // every tick of a bullet in water: bubbles along its path (instead of NTM's 4 a tick wherever it is)
    private static void tick(Level level, Entity bullet, LiquidPath.Result r) {
        if (!on() || !(level instanceof ClientLevel) || tracedBullet(bullet)) return;
        WaterEvents.ntmBubbles = false;
        trail(level, r);
    }

    private static void trail(Level level, LiquidPath.Result r) {
        Level prev = WaterLevelView.point(level);
        try {
            SPLASH.trail(r.wet());
        } finally {
            WaterLevelView.point(prev);
        }
    }

    private static @Nullable Level lastLevel;

    private static void later(double seconds, Runnable r) {
        SPLASH.later(seconds, r);
    }

    // the client tick: delayed effects, the bodies on the bottom
    @Hook(HookPoint.WATER_CLIENT_TICK)
    public static void clientTick() {
        WaterEvents.ntmBubbles = !Config.waterSplash;
        Minecraft mc = Minecraft.getInstance();
        // another world or dimension: what is left belongs to the old one
        if (mc.level != lastLevel) {
            clear();
            lastLevel = mc.level;
        }
        if (mc.level == null || mc.isPaused()) return;
        Level prev = WaterLevelView.point(mc.level);
        try {
            SPLASH.tick();
        } finally {
            WaterLevelView.point(prev);
        }
    }

    @Hook(HookPoint.WATER_CLIENT_LEFT)
    public static void clear() {
        SPLASH.clear();
        WaterRings.clear();
        SunkBullets.clear();
        WaterBit.forget();
        WaterLevelView.forget();
    }

    // ---- a shot under water (Tracers, when the shot starts): no NTM flash (MixinMuzzleFlash), a gas bubble at the
    // muzzle (SPLASH.fired) ----

    // a point in water for the effects (any liquid but lava)
    @Hook(HookPoint.WATER_MUZZLE)
    public static boolean wetAt(Level level, Vec3 p) {
        Level prev = WaterLevelView.point(level);
        try {
            return SPLASH.wetAt(p.x, p.y, p.z);
        } finally {
            WaterLevelView.point(prev);
        }
    }

    public static void fired(Level level, Vec3 muzzle, Vec3 dir, @Nullable BulletConfig config) {
        if (!on() || !(level instanceof ClientLevel)) return;
        double r = gasRadius(config);
        Level prev = WaterLevelView.point(level);
        try {
            SPLASH.fired(WaterLevelView.world(level), acup.gunfeel.Vecs.of(muzzle), acup.gunfeel.Vecs.of(dir), r);
        } finally {
            WaterLevelView.point(prev);
        }
    }

    // NTM's entity of a round with an impact fuze that starts no tracer here (grenades, rockets, mortar shells:
    // Tracers.traced) has come to this client: shot under water, it makes the gas bubble too. A shot leaves the gun
    // with a motion of length 1 or of its speed (BulletMotion; a rocket with none yet: looked at again); one that comes into sight sinking or lying on the
    // bottom has next to none (WaterTick.sink; the server sends NTM's bullets' motion as it changes) and is no shot.
    // Its config follows the entity, so the bubble waits for the next tick.
    @Hook(HookPoint.WATER_JOINED)
    public static void joined(Level level, Entity e) {
        if (!on() || !(e instanceof BulletBaseMK4Entity b) || !(level instanceof ClientLevel)) return;
        Vec3 at = e.position(), came = e.getDeltaMovement();
        boolean fast = acup.gunfeel.BulletMotion.ntm() == acup.gunfeel.BulletMotion.SPEED;
        boolean still = came.lengthSqr() < (fast ? 0.01 : 0.25);
        if (still && !fast || !wetAt(level, at)) return;
        Minecraft mc = Minecraft.getInstance();
        boolean own = mc.player != null && b.getOwner() == mc.player;
        later(still ? 0.15 : 0.05, () -> {
            Vec3 dir = still ? b.getDeltaMovement() : came;
            if (fast) {
                if (dir.lengthSqr() < 0.01) return;
                dir = dir.normalize();
            }
            BulletConfig config = b.getBulletConfig();
            if (config == null || acup.gunfeel.Tracers.traced(config) || !WaterClasses.fuze(config).any()) return;
            // a gun's round only: not the NPCs' bolts and rockets, a cluster's bomblets, a pile's debris, a flame
            if (config.ammoItem == null || WaterClasses.fuzeField(config) != null) return;
            // the player's own shot: at the muzzle drawn in their hands, as a tracer's
            Vec3 muzzle = own ? acup.gunfeel.Tracers.drawnMuzzle() : null;
            fired(level, muzzle != null && muzzle.distanceToSqr(at) < 9 ? muzzle : at, dir, config);
        });
    }

    static double gasRadius(@Nullable BulletConfig config) {
        return WaterSplash.gasRadius(ammo(config));
    }

    // "m44" of hbm:ammo_standard_m44_jhp
    static @Nullable String calibre(@Nullable BulletConfig config) {
        return WaterSplash.calibre(ammo(config));
    }

    // "m44_jhp" of hbm:ammo_standard_m44_jhp (ammo_secret_ the same)
    public static @Nullable String ammo(@Nullable BulletConfig config) {
        // a round of the mod's: as the NTM round it is made after (WaterClass.ammoName)
        if (config != null) config = acup.gunfeel.ammo.NewAmmo.waterLike(config);
        if (config == null || config.ammoItem == null) return null;
        try {
            var key = BuiltInRegistries.ITEM.getKey(config.ammoItem.get());
            String p = key.getPath();
            if (p.startsWith("ammo_standard_")) return p.substring("ammo_standard_".length());
            if (p.startsWith("ammo_secret_")) return p.substring("ammo_secret_".length());
            return p;
        } catch (RuntimeException e) {
            return null;
        }
    }


    // ---- explosions under water and at the surface (part 3 calls these on the client; the recipes: SPLASH.blastAt,
    // blast, blastPlume) ----
    public static void blastAt(Level level, WaterEvents.Blast b) {
        if (!on() || !(level instanceof ClientLevel)) return;
        Level prev = WaterLevelView.point(level);
        try {
            SPLASH.blastAt(acup.gunfeel.Vecs.of(b.at()), b.size(), b.incendiary(), b.inWater(), b.surface() == null ? null : acup.gunfeel.Vecs.of(b.surface()), b.liquid());
        } finally {
            WaterLevelView.point(prev);
        }
    }

    public static void blast(Level level, Vec3 at, float size, boolean incendiary) {
        if (!on() || !(level instanceof ClientLevel)) return;
        Level prev = WaterLevelView.point(level);
        try {
            SPLASH.blast(acup.gunfeel.Vecs.of(at), size, incendiary);
        } finally {
            WaterLevelView.point(prev);
        }
    }

    public static void blastPlume(Level level, Vec3 at, float size) {
        if (!on() || !(level instanceof ClientLevel)) return;
        Level prev = WaterLevelView.point(level);
        try {
            SPLASH.blastPlume(acup.gunfeel.Vecs.of(at), size);
        } finally {
            WaterLevelView.point(prev);
        }
    }

    // ---- the stand's surface audit: a drop, foam or a pop more than 0.15 under the surface, foam or a pop over air ----
    static void audit(WaterBit p, Level level) {
        switch (p.kind) {
            case FOAM, POP -> {
                if (p.kind == WaterBit.Kind.FOAM && p.mode == 1) return;
                WaterSurfaceBase.Info s = WaterSurface.at(level, p.x, p.y + 0.4, p.z);
                if (s == null) {
                    overAir++;
                    fault(p, level, "over air", Double.NaN);
                } else under(p, level, s.y() - p.y);
            }
            case DROP -> {
                if (!WaterSurface.wet(level, (int) Math.floor(p.x), (int) Math.floor(p.y), (int) Math.floor(p.z))) return;
                WaterSurfaceBase.Info s = WaterSurface.at(level, p.x, p.y + 0.4, p.z);
                if (s != null) under(p, level, s.y() - p.y);
            }
            default -> {
            }
        }
    }

    private static void under(WaterBit p, Level level, double d) {
        if (d > worstBelow) worstBelow = d;
        if (d > 0.15) {
            below++;
            fault(p, level, "under", d);
        }
    }

    // the first faults of the audit in the log, to find what made them
    private static int faults;

    private static void fault(WaterBit p, Level level, String what, double d) {
        if (faults++ >= 40) return;
        acup.gunfeel.GunFeel.LOGGER.info("[waterfx] audit {} {} mode {} age {} at {} {} {} by {} fluid here {} below {}", what, p.kind, p.mode, p.age,
                String.format("%.3f", p.x), String.format("%.3f", p.y), String.format("%.3f", p.z), String.format("%.3f", d),
                level.getFluidState(BlockPos.containing(p.x, p.y, p.z)), level.getFluidState(BlockPos.containing(p.x, p.y - 1, p.z)));
    }
}
