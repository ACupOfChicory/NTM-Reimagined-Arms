package acup.gunfeel.fire;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import com.hbm.entity.effect.EntityFireLingering;
import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.extprop.HbmLivingProps;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.factory.XFactoryFlamer;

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
 * own (its fire or balefire kept going, NTM's damage a second); the lumps only keep it going: napalm's 10 s, balefire's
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
 * draw them (VoxelFire). Nothing is saved with the world: lumps live seconds.
 */
public final class StickyFuel {
    public static final int NAPALM = 0, BALEFIRE = 1;
    /** Ticks a lump burns after the last hit on it: napalm 10 s, balefire 15 s (the owner 11-19). */
    static final int[] LIFE = {200, 300};
    /** NTM's burning kept at least this many ticks while a lump is on (NTM's own then goes on a second after the last). */
    static final int KEEP = 20;
    /** A hit this close to a lump of its kind makes that one new again. */
    static final double SAME = 0.25;

    /**
     * A lump on a body: where (from the body's centre at its feet, in the body's turn: x and z in half widths, y in
     * heights); on the part of its model it hit when the body's pose is known (the model hitboxes' capture: the owner
     * 11-19, the fire goes with the arm or the leg it is on): the part's name, which of the parts so named, the place
     * along its edges (0..1).
     */
    static final class Lump {
        float x, y, z;
        byte kind;
        int left;
        String part;
        int nth;
        float a, b, c;
    }

    private static final Map<LivingEntity, List<Lump>> STUCK = new WeakHashMap<>();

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

    /** The server: a living thing died; its lumps fall where it lay, a lingering fire of each fuel on it. */
    static void died(LivingEntity e) {
        if (!(e.level() instanceof ServerLevel level)) return;
        List<Lump> lumps = STUCK.remove(e);
        if (lumps == null || lumps.isEmpty() || !Feature.STICKY_FUEL.on()) return;
        Vec3 at = ground(level, e.position(), e);
        for (int kind = NAPALM; kind <= BALEFIRE; kind++) {
            int n = 0, left = 0;
            for (Lump l : lumps) if (l.kind == kind) {
                n++;
                left = Math.max(left, l.left);
            }
            if (n == 0 || left <= 0) continue;
            // a lump half a block wide, a body's worth (a zombie's five) some two and a half
            float width = Math.max(1F, Math.min(3.5F, 1F + 0.3F * n));
            linger(level, at, width, 1F, left, kind == BALEFIRE ? EntityFireLingering.TYPE_BALEFIRE : EntityFireLingering.TYPE_DIESEL);
        }
        send(e, List.of());
    }

    /**
     * The server: NTM's lingering fire of a bullet (XFactoryFlamer.spawnFire, MixinDaybreakerFire) for a hit on a living
     * thing, which NTM's leaves out (only blocks): the Daybreaker's at the thing's feet. True when it was put there.
     */
    public static boolean entityFire(EntityBulletBaseMK4 bullet, net.minecraft.world.phys.HitResult hit, float width, float height, int duration, int type) {
        // the Daybreaker's only: NTM's lingering fuels' fires (their ricochets) are for blocks and stay so
        if (!Feature.STICKY_FUEL.on() || !(hit instanceof EntityHitResult eh) || !(bullet.level() instanceof ServerLevel level)
                || !daybreaker(bullet.config)) return false;
        Entity t = eh.getEntity();
        linger(level, ground(level, t.position(), t), width, height, duration, type);
        return true;
    }

    // the ground under a place (8 blocks down at most; on a liquid's top), else the place
    private static Vec3 ground(ServerLevel level, Vec3 p, Entity e) {
        var hit = level.clip(new net.minecraft.world.level.ClipContext(p.add(0, 0.2, 0), p.add(0, -8, 0), net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.ANY, e));
        return hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK && !hit.isInside() ? hit.getLocation() : p;
    }

    // a lingering fire as NTM's spawnFire puts one (a shell's: laid over burning ones as FireOver has it)
    private static void linger(ServerLevel level, Vec3 at, float width, float height, int duration, int type) {
        AABB near = new AABB(at, at).inflate(width / 2 + 0.5, height / 2 + 0.5, width / 2 + 0.5);
        if (!FireOver.blocking(level.getEntitiesOfClass(EntityFireLingering.class, near), true, at, duration, type, width).isEmpty()) return;
        EntityFireLingering fire = new EntityFireLingering(level).setArea(width, height).setDuration(duration).setType(type);
        fire.setPos(at.x, at.y, at.z);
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
        float w = e.getBbWidth(), h = e.getBbHeight();
        return Math.max(3, Math.min(16, Math.round(4F * w * h + w * w)));
    }

    /**
     * The stand's: each bullet's first hit on the server (x, y, z, 0 a block 1 a thing), by its id (FireStream.hitsReport
     * holds the stream's ends against them).
     */
    public static final java.util.Map<Integer, double[]> STAND_IMPACTS = new java.util.concurrent.ConcurrentHashMap<>();

    /** The stand's: a bullet's hit on the server (MixinStickyFuelHit, only with the particle stand on). */
    public static void standImpact(EntityBulletBaseMK4 bullet, net.minecraft.world.phys.HitResult hit) {
        if (hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS || STAND_IMPACTS.size() >= 4000) return;
        Vec3 at = hit.getLocation();
        STAND_IMPACTS.putIfAbsent(bullet.getId(), new double[] {at.x, at.y, at.z, hit instanceof EntityHitResult ? 1 : 0});
    }

    /** The server: a bullet hit a thing (MixinStickyFuelHit, before NTM's own onImpact). */
    public static void hit(EntityBulletBaseMK4 bullet, EntityHitResult hit) {
        if (!Feature.STICKY_FUEL.on() || !(hit.getEntity() instanceof LivingEntity living) || !(living.level() instanceof ServerLevel)) return;
        int kind = kind(bullet.config);
        if (kind < 0 || !takes(living, kind)) return;
        stick(living, where(bullet, living), kind);
    }

    // a living thing a lump of this kind sticks to: alive, napalm not on the fire-proof nor in water or rain
    static boolean takes(LivingEntity living, int kind) {
        return living.isAlive() && !(living.fireImmune() && kind == NAPALM) && !(kind == NAPALM && living.isInWaterOrRain());
    }

    /**
     * The server: a piece of thick fuel hit a living thing at {@code at} (a bullet of the stream, a lump falling off it:
     * FireLumps): a lump of it sticks there, or one of its kind a quarter block off it is new again.
     */
    static void stick(LivingEntity living, Vec3 at, int kind) {
        Lump n = local(living, at);
        attach(living, at, n);
        n.kind = (byte) kind;
        n.left = LIFE[kind];
        List<Lump> lumps = STUCK.computeIfAbsent(living, k -> new ArrayList<>());
        float hw = living.getBbWidth() * 0.5F, h = living.getBbHeight();
        for (Lump l : lumps) {
            if (l.kind != kind) continue;
            double dx = (l.x - n.x) * hw, dy = (l.y - n.y) * h, dz = (l.z - n.z) * hw;
            if (dx * dx + dy * dy + dz * dz < SAME * SAME) {
                l.left = LIFE[kind];
                keep(living, lumps);
                return;
            }
        }
        if (lumps.size() >= most(living)) {
            Lump oldest = lumps.getFirst();
            for (Lump l : lumps) if (l.left < oldest.left) oldest = l;
            lumps.remove(oldest);
        }
        lumps.add(n);
        keep(living, lumps);
        send(living, lumps);
    }

    // where on the body the bullet hit: its path through the model (the box without a pose), else the box's nearest
    // point to it
    private static Vec3 where(EntityBulletBaseMK4 bullet, LivingEntity living) {
        AABB box = living.getBoundingBox();
        Vec3 v = bullet.getDeltaMovement(), p = bullet.position();
        Vec3 hit = acup.gunfeel.ModelHits.clip(living, p.subtract(v.scale(2)), p.add(v.scale(2)), box).orElse(null);
        if (hit != null) return hit;
        return new Vec3(Math.clamp(p.x, box.minX, box.maxX), Math.clamp(p.y, box.minY, box.maxY), Math.clamp(p.z, box.minZ, box.maxZ));
    }

    // a point on the body to a lump: turned into the body's frame; one on its sides put on the round of it (the box does
    // not turn with the body, the lump does)
    private static Lump local(LivingEntity e, Vec3 at) {
        float hw = Math.max(0.05F, e.getBbWidth() * 0.5F), h = Math.max(0.05F, e.getBbHeight());
        double dx = at.x - e.getX(), dz = at.z - e.getZ();
        double yaw = Math.toRadians(e.yBodyRot), c = Math.cos(yaw), s = Math.sin(yaw);
        double lx = dx * c + dz * s, lz = -dx * s + dz * c;
        Lump l = new Lump();
        l.y = (float) Math.max(0.0, Math.min(1.0, (at.y - e.getY()) / h));
        double r = Math.sqrt(lx * lx + lz * lz);
        boolean top = l.y > 0.97F && r < hw * 0.95;
        if (!top && r > 1e-4) {
            lx *= hw / r;
            lz *= hw / r;
        }
        l.x = (float) (lx / hw);
        l.z = (float) (lz / hw);
        if (top) l.y = 1F;
        return l;
    }

    // the lump on the model's part nearest the point, when the body's pose is known
    private static void attach(LivingEntity e, Vec3 at, Lump l) {
        FireBody body = FireBody.of(e);
        double[] r = body == null ? null : body.nearest(at);
        if (r == null) return;
        l.part = body.part[(int) r[0]];
        l.nth = (int) r[1];
        l.a = (float) r[2];
        l.b = (float) r[3];
        l.c = (float) r[4];
    }

    /** A lump's place in the world: from a body at {@code px, py, pz} turned {@code bodyYaw} degrees, its box w x h. */
    static Vec3 world(float lx, float ly, float lz, double px, double py, double pz, float bodyYaw, float w, float h) {
        double yaw = Math.toRadians(bodyYaw), c = Math.cos(yaw), s = Math.sin(yaw);
        double x = lx * w * 0.5, z = lz * w * 0.5;
        return new Vec3(px + x * c - z * s, py + ly * h, pz + x * s + z * c);
    }

    // NTM's burning kept going while lumps of its kind are on
    private static void keep(LivingEntity e, List<Lump> lumps) {
        boolean napalm = false, bale = false;
        for (Lump l : lumps) {
            napalm |= l.kind == NAPALM;
            bale |= l.kind == BALEFIRE;
        }
        HbmLivingProps props = HbmLivingProps.getData(e);
        if (napalm && props.fire < KEEP) props.fire = KEEP;
        if (bale && props.balefire < KEEP) props.balefire = KEEP;
    }

    /** The server's tick: lumps burn down, go out in water, keep their bodies burning. */
    public static void tick() {
        if (STUCK.isEmpty()) return;
        for (Iterator<Map.Entry<LivingEntity, List<Lump>>> it = STUCK.entrySet().iterator(); it.hasNext();) {
            var en = it.next();
            LivingEntity e = en.getKey();
            List<Lump> lumps = en.getValue();
            if (e == null || !e.isAlive() || e.isRemoved()) {
                it.remove();
                continue;
            }
            boolean wet = e.isInWaterOrRain(), changed = false;
            for (Iterator<Lump> li = lumps.iterator(); li.hasNext();) {
                Lump l = li.next();
                if (--l.left <= 0 || wet && l.kind == NAPALM) {
                    li.remove();
                    changed = true;
                }
            }
            if (!lumps.isEmpty()) keep(e, lumps);
            if (changed) send(e, lumps);
            if (lumps.isEmpty()) it.remove();
        }
    }

    /** The server: a living thing hurt another in melee: one of its lumps (the newest) passes on. */
    public static void melee(LivingEntity attacker, LivingEntity target) {
        if (!Feature.STICKY_FUEL.on() || attacker == target || !target.isAlive()) return;
        List<Lump> from = STUCK.get(attacker);
        if (from == null || from.isEmpty()) return;
        Lump best = from.getFirst();
        for (Lump l : from) if (l.left > best.left) best = l;
        if (best.kind == NAPALM && (target.fireImmune() || target.isInWaterOrRain())) return;
        List<Lump> to = STUCK.computeIfAbsent(target, k -> new ArrayList<>());
        if (to.size() >= most(target)) return;
        // on the side of it facing the attacker, at its middle
        Vec3 at = new Vec3(attacker.getX(), target.getY() + target.getBbHeight() * 0.5, attacker.getZ());
        Lump n = local(target, at);
        attach(target, at, n);
        n.kind = best.kind;
        n.left = best.left;
        from.remove(best);
        to.add(n);
        keep(target, to);
        send(attacker, from);
        send(target, to);
    }

    /** A player started seeing a thing: its lumps, if any. */
    public static void tracking(Entity e, Player player) {
        if (!(e instanceof LivingEntity living) || !(player instanceof net.minecraft.server.level.ServerPlayer sp)) return;
        List<Lump> lumps = STUCK.get(living);
        if (lumps != null && !lumps.isEmpty()) PacketDistributor.sendToPlayer(sp, payload(living, lumps));
    }

    private static void send(LivingEntity e, List<Lump> lumps) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(e, payload(e, lumps));
    }

    private static StickyFuelPayload payload(LivingEntity e, List<Lump> lumps) {
        int w = StickyFuelPayload.BYTES;
        byte[] b = new byte[lumps.size() * w];
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < lumps.size(); i++) {
            Lump l = lumps.get(i);
            int o = i * w;
            b[o] = (byte) Math.round(l.x * 127F);
            b[o + 1] = (byte) Math.round(l.y * 255F - 128F);
            b[o + 2] = (byte) Math.round(l.z * 127F);
            b[o + 3] = l.kind;
            int pi = -1;
            if (l.part != null && l.part.length() <= StickyFuelPayload.PART_NAME) {
                pi = parts.indexOf(l.part);
                if (pi < 0) {
                    pi = parts.size();
                    parts.add(l.part);
                }
            }
            b[o + 4] = (byte) pi;
            b[o + 5] = (byte) Math.min(127, l.nth);
            b[o + 6] = (byte) Math.round(l.a * 255F);
            b[o + 7] = (byte) Math.round(l.b * 255F);
            b[o + 8] = (byte) Math.round(l.c * 255F);
        }
        return new StickyFuelPayload(e.getId(), b, parts);
    }

    /** The stand: lumps on a thing now. */
    public static int count(LivingEntity e) {
        List<Lump> l = STUCK.get(e);
        return l == null ? 0 : l.size();
    }
}
