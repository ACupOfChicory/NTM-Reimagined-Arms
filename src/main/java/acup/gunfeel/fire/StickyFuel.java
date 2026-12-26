package acup.gunfeel.fire;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import com.hbm.entity.effect.FireLingeringEntity;
import com.hbm.entity.projectile.BulletBaseMK4Entity;
import com.hbm.extprop.LivingHazards;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.factory.XFactoryFlamer;

import acup.gunfeel.NtmApi;
import acup.gunfeel.compat.Feature;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Burning fuel that sticks (the owner 11-19): a flamethrower's napalm or balefire hitting a living thing leaves a lump
 * of it burning on the body where it hit, and the thing burns as long as a lump is left on it. The burning is NTM's
 * own (its fire or balefire kept going), its damage the balance's by whose fuel it is ({@link FlamerHits#stand}; NTM's
 * with NTM's balance); the lumps only keep it going: napalm's 10 s, balefire's
 * 15 s (the owner 11-19, as long as their lingering fires burn), from the last hit. Diesel and gas do not stick.
 * <ul>
 * <li>A lump sits on the body (turns with it); a hit within a quarter block of one of its kind makes that one new
 * again, else a new lump; on a full body ({@link #most}) the oldest goes for it.
 * <li>Napalm goes out in water or rain, as NTM's fire does (else it would burn on in the rain doing nothing); balefire
 * does not (NTM's does not either).
 * <li>Touching passes none on; a living thing with lumps on it hitting another in melee passes it one (as vanilla's
 * burning zombie sets what it hits on fire).
 * <li>A body with lumps on it dying lets them fall: a lingering fire of NTM's of their fuel where it lay, as wide as there
 * were lumps, burning what time they had left (the owner 11-19). So does the Daybreaker hitting a living thing: its
 * lingering fire at the thing's feet, as where it hits a block ({@link #entityFire}).
 * </ul>
 * Clients are told a thing's lumps when they change and when they start seeing it ({@link StickyFuelPayload}); they
 * draw them (VoxelFire). Nothing is saved with the world: lumps live seconds. The lumps' own reckoning is core's
 * (StickyLumps); here the bodies, NTM's burning, the lingering fires and the packets.
 */
public final class StickyFuel {
    public static final int NAPALM = StickyLumps.NAPALM, BALEFIRE = StickyLumps.BALEFIRE;
    /** Ticks a lump burns after the last hit on it (StickyLumps.LIFE). */
    static final int[] LIFE = StickyLumps.LIFE;
    /** NTM's burning kept at least this many ticks while a lump is on (StickyLumps.KEEP). */
    static final int KEEP = StickyLumps.KEEP;

    private static final Map<LivingEntity, List<StickyLumps.Lump>> STUCK = new WeakHashMap<>();

    private StickyFuel() {
    }

    /** The server's side: the lumps' tick, melee passing them on, players starting to see a thing with lumps. */
    public static void register() {
        var bus = net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
        bus.addListener(net.neoforged.neoforge.event.tick.ServerTickEvent.Post.class, e -> tick());
        bus.addListener(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post.class, e -> {
            var src = e.getSource();
            // melee: the one who hit is what dealt the blow (no arrow, no bullet between)
            if (src.getEntity() instanceof LivingEntity a && src.getDirectEntity() == a && !e.getEntity().level().isClientSide()) melee(a, e.getEntity());
        });
        bus.addListener(net.neoforged.neoforge.event.entity.player.PlayerEvent.StartTracking.class, e -> tracking(e.getTarget(), e.getEntity()));
        bus.addListener(net.neoforged.neoforge.event.entity.living.LivingDeathEvent.class, e -> died(e.getEntity()));
    }

    /** Whether thick fuel sticks and burns on: the system works with this NTM and the server's stickyNapalm is on. */
    static boolean on() {
        return Feature.STICKY_FUEL.on() && acup.gunfeel.ReaimTimes.flag(KEY, true);
    }

    /** The server's key (the setting of that name). */
    static final String KEY = "stickyNapalm";

    /** The server: a living thing died; its lumps fall where it lay, a lingering fire of each fuel on it. */
    static void died(LivingEntity e) {
        if (!(e.level() instanceof ServerLevel level)) return;
        List<StickyLumps.Lump> lumps = STUCK.remove(e);
        if (lumps == null || lumps.isEmpty() || !on()) return;
        Vec3 at = ground(level, e.position(), e);
        for (int kind = NAPALM; kind <= BALEFIRE; kind++) {
            int n = 0, left = 0;
            FlamerHits.Owner whose = null;
            for (StickyLumps.Lump l : lumps) if (l.kind == kind) {
                n++;
                // the newest one's
                if (l.left > left) whose = l.pair == null ? null : new FlamerHits.Owner(l.pair, l.shooter);
                left = Math.max(left, l.left);
            }
            if (n == 0 || left <= 0) continue;
            // a lump half a block wide, a body's worth (a zombie's five) some two and a half
            float width = Math.max(1F, Math.min(3.5F, 1F + 0.3F * n));
            linger(level, at, width, 1F, left, kind == BALEFIRE ? FireLingeringEntity.TYPE_BALEFIRE : FireLingeringEntity.TYPE_DIESEL, whose);
        }
        send(e, List.of());
    }

    /**
     * The server: NTM's lingering fire of a bullet (XFactoryFlamer.spawnFire, MixinDaybreakerFire) for a hit on a living
     * thing, which NTM's leaves out (only blocks): the Daybreaker's at the thing's feet. True when it was put there.
     */
    public static boolean entityFire(BulletBaseMK4Entity bullet, net.minecraft.world.phys.HitResult hit, float width, float height, int duration, int type) {
        // the Daybreaker's only: NTM's lingering fuels' fires (their ricochets) are for blocks and stay so
        if (!on() || !(hit instanceof EntityHitResult eh) || !(bullet.level() instanceof ServerLevel level)
                || !daybreaker(bullet.config)) return false;
        Entity t = eh.getEntity();
        linger(level, ground(level, t.position(), t), width, height, duration, type, FlamerHits.ownerOf(bullet));
        return true;
    }

    // the ground under a place (8 blocks down at most; on a liquid's top), else the place
    private static Vec3 ground(ServerLevel level, Vec3 p, Entity e) {
        var hit = level.clip(new net.minecraft.world.level.ClipContext(p.add(0, 0.2, 0), p.add(0, -8, 0), net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.ANY, e));
        return hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK && !hit.isInside() ? hit.getLocation() : p;
    }

    // a lingering fire as NTM's spawnFire puts one (a shell's: laid over burning ones as FireOver has it), {@code whose} fuel
    private static void linger(ServerLevel level, Vec3 at, float width, float height, int duration, int type, FlamerHits.Owner whose) {
        AABB near = new AABB(at, at).inflate(width / 2 + 0.5, height / 2 + 0.5, width / 2 + 0.5);
        if (!FireOver.blocking(level.getEntitiesOfClass(FireLingeringEntity.class, near, f -> FireOver.near(f.getType().getDimensions(), f.position(), near)), near, true, at, duration, type, width).isEmpty()) return;
        FireLingeringEntity fire = new FireLingeringEntity(level).setArea(width, height).setDuration(duration).setType(type);
        fire.setPos(at.x, at.y, at.z);
        FlamerHits.puddle(fire, whose);
        level.addFreshEntity(fire);
    }

    /**
     * A flamethrower's stream bullet (diesel, gas, napalm, balefire; the Topaz's too), not the Daybreaker's shell: a
     * flame, not a projectile. NTM's own breaks no block it hits; the bullet rules' wear and the explosive bullet's
     * shattered glass (MixinBulletServer) are not for it (the owner 11-20: the gas went through glass, breaking it).
     */
    public static boolean stream(BulletConfig c) {
        return c != null && !daybreaker(c) && (c.onImpact == XFactoryFlamer.LAMBDA_IGNITE_FIRE || c.onImpact == XFactoryFlamer.LAMBDA_IGNITE_BALEFIRE);
    }

    /** What sticks of a bullet: {@link #NAPALM}, {@link #BALEFIRE} or -1 (diesel, gas, the Daybreaker's blasts). */
    static int kind(BulletConfig c) {
        if (c == null) return -1;
        if (c.onImpact == XFactoryFlamer.LAMBDA_IGNITE_BALEFIRE) return BALEFIRE;
        if (c.onImpact == XFactoryFlamer.LAMBDA_IGNITE_FIRE && c.onRicochet == XFactoryFlamer.LAMBDA_LINGER_NAPALM) return NAPALM;
        return -1;
    }

    /**
     * Whether a bullet is the Daybreaker's shell. Here, not in FireStream: the server asks it (FireOver, this class),
     * and FireStream is the client's (a dedicated server has no ClientLevel to make it with).
     */
    public static boolean daybreaker(com.hbm.items.weapon.sedna.BulletConfig c) {
        return c == com.hbm.items.weapon.sedna.factory.XFactoryFlamer.flame_daybreaker_diesel || c == com.hbm.items.weapon.sedna.factory.XFactoryFlamer.flame_daybreaker_gas
                || c == com.hbm.items.weapon.sedna.factory.XFactoryFlamer.flame_daybreaker_napalm || c == com.hbm.items.weapon.sedna.factory.XFactoryFlamer.flame_daybreaker_balefire;
    }

    /** Lumps a body holds at most: its box's sides and top in square blocks, 3 to 16 (a zombie or a player 5). */
    static int most(Entity e) {
        return StickyLumps.most(e.getBbWidth(), e.getBbHeight());
    }

    /**
     * The stand's: each bullet's first hit on the server (x, y, z, 0 a block 1 a thing), by its id (FireStream.hitsReport
     * holds the stream's ends against them).
     */
    public static final java.util.Map<Integer, double[]> STAND_IMPACTS = new java.util.concurrent.ConcurrentHashMap<>();

    /** The stand's: a bullet's hit on the server (MixinStickyFuelHit, only with the particle stand on). */
    public static void standImpact(BulletBaseMK4Entity bullet, net.minecraft.world.phys.HitResult hit) {
        if (hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS || STAND_IMPACTS.size() >= 4000) return;
        Vec3 at = hit.getLocation();
        STAND_IMPACTS.putIfAbsent(bullet.getId(), new double[] {at.x, at.y, at.z, hit instanceof EntityHitResult ? 1 : 0});
    }

    /** The server: a bullet hit a thing (MixinStickyFuelHit, before NTM's own onImpact). */
    public static void hit(BulletBaseMK4Entity bullet, EntityHitResult hit) {
        if (!on() || !(hit.getEntity() instanceof LivingEntity living) || !(living.level() instanceof ServerLevel)) return;
        int kind = kind(bullet.config);
        if (kind < 0 || !takes(living, kind)) return;
        FlamerHits.Owner whose = FlamerHits.ownerOf(bullet);
        stick(living, where(bullet, living), kind, whose == null ? null : whose.pair(), whose == null ? -1 : whose.shooter());
    }

    // a living thing a lump of this kind sticks to: alive, napalm not on the fire-proof nor in water or rain
    static boolean takes(LivingEntity living, int kind) {
        return living.isAlive() && !(living.fireImmune() && kind == NAPALM) && !(kind == NAPALM && living.isInWaterOrRain());
    }

    /**
     * The server: a piece of thick fuel hit a living thing at {@code at} (a bullet of the stream, a lump falling off it:
     * FireLumps): a lump of it sticks there, or one of its kind a quarter block off it is new again. {@code pair}, {@code
     * shooter}: whose fuel (null, -1: nobody's).
     */
    static void stick(LivingEntity living, Vec3 at, int kind, String pair, int shooter) {
        StickyLumps.Lump n = local(living, at);
        n.pair = pair;
        n.shooter = shooter;
        attach(living, at, n);
        List<StickyLumps.Lump> lumps = STUCK.computeIfAbsent(living, k -> new ArrayList<>());
        boolean added = StickyLumps.stick(lumps, n, kind, living.getBbWidth(), living.getBbHeight(), most(living));
        keep(living, lumps);
        if (added) send(living, lumps);
    }

    // where on the body the bullet hit: its path through the model (the box without a pose), else the box's nearest
    // point to it
    private static Vec3 where(BulletBaseMK4Entity bullet, LivingEntity living) {
        AABB box = living.getBoundingBox();
        Vec3 v = acup.gunfeel.BulletWay.heading(bullet), p = bullet.position();
        Vec3 hit = acup.gunfeel.ModelHits.clip(living, p.subtract(v.scale(2)), p.add(v.scale(2)), box).orElse(null);
        if (hit != null) return hit;
        return new Vec3(Math.clamp(p.x, box.minX, box.maxX), Math.clamp(p.y, box.minY, box.maxY), Math.clamp(p.z, box.minZ, box.maxZ));
    }

    // a point on the body to a lump: turned into the body's frame; one on its sides put on the round of it (the box does
    // not turn with the body, the lump does)
    private static StickyLumps.Lump local(LivingEntity e, Vec3 at) {
        return StickyLumps.local(at.x, at.y, at.z, e.getX(), e.getY(), e.getZ(), e.yBodyRot, e.getBbWidth(), e.getBbHeight());
    }

    // the lump on the model's part nearest the point, when the body's pose is known
    private static void attach(LivingEntity e, Vec3 at, StickyLumps.Lump l) {
        FireBody body = FireBody.of(acup.gunfeel.ModelHits.worldBoxes(e));
        double[] r = body == null ? null : body.nearest(at.x, at.y, at.z);
        if (r == null) return;
        l.part = body.part[(int) r[0]];
        l.nth = (int) r[1];
        l.a = (float) r[2];
        l.b = (float) r[3];
        l.c = (float) r[4];
    }

    /** A lump's place in the world: from a body at {@code px, py, pz} turned {@code bodyYaw} degrees, its box w x h. */
    static Vec3 world(float lx, float ly, float lz, double px, double py, double pz, float bodyYaw, float w, float h) {
        return acup.gunfeel.Vecs.mc(StickyLumps.world(lx, ly, lz, px, py, pz, bodyYaw, w, h));
    }

    // NTM's burning kept going while lumps of its kind are on
    private static void keep(LivingEntity e, List<StickyLumps.Lump> lumps) {
        int b = StickyLumps.burning(lumps);
        boolean napalm = (b & 1) != 0, bale = (b & 2) != 0;
        LivingHazards props = NtmApi.hazards(e);
        if (napalm && props.fire < KEEP) props.fire = KEEP;
        if (bale && props.balefire < KEEP) props.balefire = KEEP;
        // like ones once: lumps of one stream mostly
        StickyLumps.Lump last = null;
        for (StickyLumps.Lump l : lumps) {
            if (l.pair == null || last != null && l.shooter == last.shooter && l.pair.equals(last.pair)) continue;
            FlamerHits.stand(e, l.pair, l.shooter, KEEP);
            last = l;
        }
    }

    /** The server's tick: lumps burn down, go out in water, keep their bodies burning. */
    public static void tick() {
        if (STUCK.isEmpty()) return;
        if (!on()) {
            // switched off meanwhile: what sticks is gone at once
            for (LivingEntity e : STUCK.keySet()) if (e != null && e.isAlive() && !e.isRemoved()) send(e, List.of());
            STUCK.clear();
            return;
        }
        for (Iterator<Map.Entry<LivingEntity, List<StickyLumps.Lump>>> it = STUCK.entrySet().iterator(); it.hasNext();) {
            var en = it.next();
            LivingEntity e = en.getKey();
            List<StickyLumps.Lump> lumps = en.getValue();
            if (e == null || !e.isAlive() || e.isRemoved()) {
                it.remove();
                continue;
            }
            boolean changed = StickyLumps.burn(lumps, e.isInWaterOrRain());
            if (!lumps.isEmpty()) keep(e, lumps);
            if (changed) send(e, lumps);
            if (lumps.isEmpty()) it.remove();
        }
    }

    /** The server: a living thing hurt another in melee: one of its lumps (the newest) passes on. */
    public static void melee(LivingEntity attacker, LivingEntity target) {
        if (!on() || attacker == target || !target.isAlive()) return;
        List<StickyLumps.Lump> from = STUCK.get(attacker);
        if (from == null || from.isEmpty()) return;
        StickyLumps.Lump best = StickyLumps.newest(from);
        if (best.kind == NAPALM && (target.fireImmune() || target.isInWaterOrRain())) return;
        List<StickyLumps.Lump> to = STUCK.computeIfAbsent(target, k -> new ArrayList<>());
        if (to.size() >= most(target)) return;
        // on the side of it facing the attacker, at its middle
        Vec3 at = new Vec3(attacker.getX(), target.getY() + target.getBbHeight() * 0.5, attacker.getZ());
        StickyLumps.Lump n = local(target, at);
        attach(target, at, n);
        n.kind = best.kind;
        n.left = best.left;
        n.pair = best.pair;
        n.shooter = best.shooter;
        from.remove(best);
        to.add(n);
        keep(target, to);
        send(attacker, from);
        send(target, to);
    }

    /** A player started seeing a thing: its lumps, if any. */
    public static void tracking(Entity e, Player player) {
        if (!(e instanceof LivingEntity living) || !(player instanceof net.minecraft.server.level.ServerPlayer sp)) return;
        List<StickyLumps.Lump> lumps = STUCK.get(living);
        if (lumps != null && !lumps.isEmpty()) PacketDistributor.sendToPlayer(sp, payload(living, lumps));
    }

    private static void send(LivingEntity e, List<StickyLumps.Lump> lumps) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(e, payload(e, lumps));
    }

    private static StickyFuelPayload payload(LivingEntity e, List<StickyLumps.Lump> lumps) {
        List<String> parts = new ArrayList<>();
        byte[] b = StickyLumps.encode(lumps, StickyFuelPayload.BYTES, StickyFuelPayload.PART_NAME, parts);
        return new StickyFuelPayload(e.getId(), b, parts);
    }

    /** The stand: lumps on a thing now. */
    public static int count(LivingEntity e) {
        List<StickyLumps.Lump> l = STUCK.get(e);
        return l == null ? 0 : l.size();
    }
}
