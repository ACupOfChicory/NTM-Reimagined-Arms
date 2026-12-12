package acup.gunfeel.water;

import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ThreadLocalRandom;

import org.jspecify.annotations.Nullable;

import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.items.weapon.sedna.BulletConfig;

import acup.gunfeel.Config;
import acup.gunfeel.GunAtWall;
import acup.gunfeel.GunFeel;
import acup.gunfeel.Vec3d;
import acup.gunfeel.Vecs;
import acup.gunfeel.compat.Feature;
import acup.gunfeel.host.Hook;
import acup.gunfeel.host.HookPoint;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

// The client's effects where a bullet meets water (waterSplash), from the water events, as the owner's sandbox has them
// (notes/water/water-splash.tpl.html, numbers and layers from there): the crown, the jet, the plume of a skip, rings,
// foam, bubbles, water dust, crumbs off a shallow bottom, the spray of a waterfall; the bubbles of a bullet's path under
// water; a shot fired under water (notes/water/bubble-demo.tpl.html): no flash at the muzzle, a gas bubble that swells
// and breaks into bubbles. Only bullets make them.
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

    /** what is in the world now is drawn: the tracers' part on, the world the particles are of still there */
    static boolean drawn() {
        return Feature.TRACERS.on() && lastLevel != null && Minecraft.getMinecraft().theWorld == lastLevel;
    }

    // the effects' generator for core (WaterBit): ThreadLocalRandom's, nothing made a call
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
    public static final int[] SPAWNED_EVENTS = new int[LiquidEvents.Type.values().length];
    public static double worstBelow;
    // NTM flashes not drawn because they were under water (MixinMuzzleFlash)
    public static int flashHidden;
    public static volatile boolean audit;

    static double scale() {
        int s = Minecraft.getMinecraft().gameSettings.particleSetting;
        return s <= 0 ? 1.0 : s == 1 ? 0.5 : 0.25;
    }

    static int scaled(int n) {
        return n <= 0 ? 0 : (int) Math.round(n * scale());
    }

    private static boolean room(World level) {
        return SPLASH.room(level.getTotalWorldTime(), scale());
    }

    // a new bit among the particles (core's sink, WaterLevelView.bit): its sprites, the stand's counts
    static @Nullable WaterBit spawn(World level, WaterBit.Kind kind, double x, double y, double z, double vx, double vy, double vz, double life,
            double size, float alpha) {
        if (!level.isRemote || !room(level)) return null;
        int sprite = switch (kind) {
            case DROP -> WaterParticle.SPLASH + ThreadLocalRandom.current().nextInt(4);
            case MIST, DEBRIS -> WaterParticle.GENERIC;
            case BUBBLE, RISE, GAS, POP -> WaterParticle.BUBBLE;
            case FOAM -> WaterParticle.GENERIC + ThreadLocalRandom.current().nextInt(3);
            case FLASH -> WaterParticle.FLASH;
        };
        int frames = kind == WaterBit.Kind.MIST ? 8 : kind == WaterBit.Kind.POP ? 5 : 1;
        WaterParticle p = new WaterParticle(level, kind, x, y, z, vx, vy, vz, life, size, alpha, sprite, frames);
        if (kind == WaterBit.Kind.MIST) p.bit.frame(7);
        SPAWNED[kind.ordinal()]++;
        WaterParticle.add(p);
        return p.bit;
    }

    private static boolean pellet(LiquidEvents.Hit e) {
        if (e.cls().name().equals("SHOT") || e.cls().name().equals("MINI")) return true;
        BulletConfig c = config(e);
        return c != null && c.projectilesMax > 1;
    }

    static @Nullable BulletConfig config(@Nullable Object bullet) {
        return bullet instanceof EntityBulletBaseMK4 b ? b.getBulletConfig() : null;
    }

    // the round of an event: its bullet's, or the tracer's that handed it over
    static @Nullable BulletConfig config(LiquidEvents.Hit e) {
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

    private static boolean tracedBullet(@Nullable Object bullet) {
        return bullet instanceof Entity e && SPLASH.isTraced(e.getEntityId());
    }

    public static void tracerEvent(World level, LiquidEvents.Hit h, @Nullable BulletConfig config) {
        tracerConfig = config;
        try {
            handle(level, h);
        } finally {
            tracerConfig = null;
        }
    }

    public static void tracerTick(World level, LiquidPath.Result r) {
        if (!on() || !level.isRemote) return;
        WaterEvents.ntmBubbles = false;
        trail(level, r);
    }

    // ---- the events ----
    private static void on(World level, LiquidEvents.Hit e) {
        if (tracedBullet(e.bullet())) return;
        if (e.type() == LiquidEvents.Type.ENTER && WaterClasses.fuze(config(e.bullet())).any() && WaterSettings.fuze()) return;
        handle(level, e);
    }

    private static void handle(World level, LiquidEvents.Hit h) {
        if (!on() || !level.isRemote) return;
        WaterEvents.ntmBubbles = false;
        World prev = WaterLevelView.point(level);
        try {
            SPLASH.event(WaterLevelView.world(level), h, pellet(h));
        } finally {
            WaterLevelView.point(prev);
        }
        if (h.type() == LiquidEvents.Type.STOP && h.liquid() != LiquidEvents.Liquid.LAVA) SunkBullets.stopped(h);
        SPAWNED_EVENTS[h.type().ordinal()]++;
    }

    // every tick of a bullet in water: bubbles along its path (instead of NTM's 4 a tick wherever it is)
    private static void tick(World level, Entity bullet, LiquidPath.Result r) {
        if (!on() || !level.isRemote || tracedBullet(bullet)) return;
        WaterEvents.ntmBubbles = false;
        trail(level, r);
    }

    private static void trail(World level, LiquidPath.Result r) {
        World prev = WaterLevelView.point(level);
        try {
            SPLASH.trail(r.wet());
        } finally {
            WaterLevelView.point(prev);
        }
    }

    private static @Nullable World lastLevel;
    private static boolean wired;

    // the client tick: the particles, delayed effects, the bodies on the bottom
    @Hook(HookPoint.WATER_CLIENT_TICK)
    public static void clientTick() {
        WaterEvents.ntmBubbles = !Config.waterSplash;
        Minecraft mc = Minecraft.getMinecraft();
        // another world or dimension: what is left belongs to the old one
        if (mc.theWorld != lastLevel) {
            clear();
            lastLevel = mc.theWorld;
        }
        if (mc.theWorld == null) return;
        if (!wired) {
            // the first world: a drawer registered during a frame would miss it, a texture needs the game up
            wired = true;
            WaterRings.wire();
            WaterParticle.wire();
            SunkBullets.wire();
        }
        if (mc.isGamePaused()) return;
        WaterParticle.tickAll();
        World prev = WaterLevelView.point(mc.theWorld);
        try {
            SPLASH.tick();
        } finally {
            WaterLevelView.point(prev);
        }
        join(mc.theWorld);
    }

    @Hook(HookPoint.WATER_CLIENT_LEFT)
    public static void clear() {
        SPLASH.clear();
        WaterRings.clear();
        SunkBullets.clear();
        WaterParticle.clear();
        WaterBit.forget();
        JOINED.clear();
    }

    // ---- a shot under water (Tracers, when the shot starts): no NTM flash (MixinMuzzleFlash), a gas bubble at the
    // muzzle (SPLASH.fired) ----

    // a point in water for the effects (any liquid but lava)
    @Hook(HookPoint.WATER_MUZZLE)
    public static boolean wetAt(World level, Vec3 p) {
        return wetAt(level, p.xCoord, p.yCoord, p.zCoord);
    }

    static boolean wetAt(World level, double x, double y, double z) {
        World prev = WaterLevelView.point(level);
        try {
            return SPLASH.wetAt(x, y, z);
        } finally {
            WaterLevelView.point(prev);
        }
    }

    public static void fired(World level, Vec3 muzzle, Vec3 dir, @Nullable BulletConfig config) {
        fired(level, Vecs.of(muzzle), Vecs.of(dir), config);
    }

    private static void fired(World level, Vec3d muzzle, Vec3d dir, @Nullable BulletConfig config) {
        if (!on() || !level.isRemote) return;
        double r = gasRadius(config);
        World prev = WaterLevelView.point(level);
        try {
            SPLASH.fired(WaterLevelView.world(level), muzzle, dir, r);
        } finally {
            WaterLevelView.point(prev);
        }
    }

    // NTM's entity of a round with an impact fuze that starts no tracer here (grenades, rockets, mortar shells:
    // Tracers.traced) has come to this client: shot under water, it makes the gas bubble too. A shot leaves the gun with
    // a motion of length 1 (its speed is NTM's motionMult); one that comes into sight sinking or lying on the bottom
    // has next to none (WaterTick.sink) and is no shot. NTM 1.7.10 spawns the client's copy without its motion and on
    // the network's thread: the round waits in a queue for the ticks, JOIN_WAIT of them, till its config and the
    // server's motion (WaterTick.announce) are there; one that never gets it is taken for no shot.
    private static final class Joined {
        final EntityBulletBaseMK4 bullet;
        final Vec3d at;
        int waited;

        Joined(EntityBulletBaseMK4 bullet) {
            this.bullet = bullet;
            this.at = new Vec3d(bullet.posX, bullet.posY, bullet.posZ);
        }
    }

    private static final ConcurrentLinkedQueue<Joined> JOINED = new ConcurrentLinkedQueue<>();
    private static final int JOIN_WAIT = 4;

    @Hook(HookPoint.WATER_JOINED)
    public static void joined(World level, Entity e) {
        if (on() && level.isRemote && e instanceof EntityBulletBaseMK4 b) JOINED.add(new Joined(b));
    }

    private static void join(World level) {
        for (int n = JOINED.size(); n > 0; n--) {
            Joined j = JOINED.poll();
            if (j == null) return;
            if (!done(level, j) && ++j.waited < JOIN_WAIT) JOINED.add(j);
        }
    }

    // its bubble made, or none to make; false: its config or motion has not come yet
    private static boolean done(World level, Joined j) {
        EntityBulletBaseMK4 b = j.bullet;
        Vec3d at = j.at;
        if (b.isDead || b.worldObj != level || !wetAt(level, at.x(), at.y(), at.z())) return true;
        BulletConfig config = b.getBulletConfig();
        if (config == null) return false;
        // a round with a fuze never starts a tracer unless it is a fast shell, whose announcement tells (SPLASH.traced)
        if (SPLASH.isTraced(b.getEntityId()) || !WaterClasses.fuze(config).any()) return true;
        // a gun's round only: not the NPCs' bolts and rockets, a cluster's bomblets, a pile's debris, a flame
        if (config.ammo == null || WaterClasses.fuzeField(config) != null) return true;
        Vec3d dir = new Vec3d(b.motionX, b.motionY, b.motionZ);
        if (dir.x() * dir.x() + dir.y() * dir.y() + dir.z() * dir.z() < 0.25) return false;
        Minecraft mc = Minecraft.getMinecraft();
        EntityLivingBase by = b.getThrower();
        // the player's own shot: at the muzzle drawn in their hands, as a tracer's
        org.joml.Vector3d muzzle = mc.thePlayer != null && by == mc.thePlayer ? GunAtWall.drawnMuzzleWorld() : null;
        fired(level, muzzle != null && muzzle.distanceSquared(at.x(), at.y(), at.z()) < 9 ? new Vec3d(muzzle.x, muzzle.y, muzzle.z) : at, dir, config);
        return true;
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
        String p = WaterClasses.ammoName(config);
        if (p.isEmpty()) return null;
        if (p.startsWith("ammo_standard_")) return p.substring("ammo_standard_".length());
        if (p.startsWith("ammo_secret_")) return p.substring("ammo_secret_".length());
        return p;
    }

    // ---- explosions under water and at the surface (the recipes: SPLASH.blastAt, blast, blastPlume) ----
    public static void blastAt(World level, WaterEvents.Blast b) {
        if (!on() || !level.isRemote) return;
        World prev = WaterLevelView.point(level);
        try {
            SPLASH.blastAt(b.at(), b.size(), b.incendiary(), b.inWater(), b.surface(), b.liquid());
        } finally {
            WaterLevelView.point(prev);
        }
    }

    public static void blast(World level, Vec3d at, float size, boolean incendiary) {
        if (!on() || !level.isRemote) return;
        World prev = WaterLevelView.point(level);
        try {
            SPLASH.blast(at, size, incendiary);
        } finally {
            WaterLevelView.point(prev);
        }
    }

    public static void blastPlume(World level, Vec3d at, float size) {
        if (!on() || !level.isRemote) return;
        World prev = WaterLevelView.point(level);
        try {
            SPLASH.blastPlume(at, size);
        } finally {
            WaterLevelView.point(prev);
        }
    }

    // ---- the stand's surface audit: a drop, foam or a pop more than 0.15 under the surface, foam or a pop over air ----
    static void audit(WaterBit p, World level) {
        switch (p.kind) {
            case FOAM, POP -> {
                if (p.kind == WaterBit.Kind.FOAM && p.mode == 1) return;
                WaterSurfaceBase.Info s = WaterSurface.at(level, p.x, p.y + 0.4, p.z);
                if (s == null) {
                    overAir++;
                    fault(p, "over air", Double.NaN);
                } else under(p, s.y() - p.y);
            }
            case DROP -> {
                if (!WaterSurface.wet(level, (int) Math.floor(p.x), (int) Math.floor(p.y), (int) Math.floor(p.z))) return;
                WaterSurfaceBase.Info s = WaterSurface.at(level, p.x, p.y + 0.4, p.z);
                if (s != null) under(p, s.y() - p.y);
            }
            default -> {
            }
        }
    }

    private static void under(WaterBit p, double d) {
        if (d > worstBelow) worstBelow = d;
        if (d > 0.15) {
            below++;
            fault(p, "under", d);
        }
    }

    // the first faults of the audit in the log, to find what made them
    private static int faults;

    private static void fault(WaterBit p, String what, double d) {
        if (faults++ >= 40) return;
        GunFeel.LOGGER.info("[waterfx] audit {} {} mode {} age {} at {} {} {} by {}", what, p.kind, p.mode, p.age, String.format("%.3f", p.x),
                String.format("%.3f", p.y), String.format("%.3f", p.z), String.format("%.3f", d));
    }
}
