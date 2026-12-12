package acup.gunfeel.fire;

import acup.gunfeel.BalanceFinal;
import acup.gunfeel.FlamerScheme;
import com.hbm.entity.effect.EntityFireLingering;
import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.extprop.HbmLivingProps;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.factory.XFactoryFlamer;
import java.util.Map;
import java.util.Optional;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The hand flamethrowers' stream on the server (the owner 2026-11-20, «урон должен соответствовать там, где струя»;
 * the plan the coordinator accepted 12-12): the plain flamer's and Topaz's bullets fly on the aim, no spread (their
 * stream is drawn so: FireStreamDrops), and hit a mob where the stream seen touches its box (FireTube: the edge's
 * ellipse, the drops' cube; not past a block between), not by NTM's box 0.3 wider. Where on the stream it was is the
 * hit's share (FlamerScheme.share: the centre burns more). Bots' flamers are the same bullets.
 *
 * <p>The burning a pair's stream, its puddle (NTM's lingering fire it lets out) or its lump puts on is the scheme's
 * (FlamerScheme's journal), dealt here in place of NTM's own hurts of it; lava and any other fire NTM's.
 */
public final class FlamerHits {
    private FlamerHits() {
    }

    /** A stream bullet's fuel (FireStreamWidth's numbers), -1 for any other bullet (Daybreaker's, Fritz's, the chemical thrower's). */
    public static int fuel(BulletConfig c) {
        if (c == null) return -1;
        if (c == XFactoryFlamer.flame_diesel || c == XFactoryFlamer.flame_topaz_diesel) return FireStreamWidth.DIESEL;
        if (c == XFactoryFlamer.flame_gas || c == XFactoryFlamer.flame_topaz_gas) return FireStreamWidth.GAS;
        if (c == XFactoryFlamer.flame_napalm || c == XFactoryFlamer.flame_topaz_napalm) return FireStreamWidth.NAPALM;
        if (c == XFactoryFlamer.flame_balefire || c == XFactoryFlamer.flame_topaz_balefire) return FireStreamWidth.BALEFIRE;
        return -1;
    }

    static boolean topaz(BulletConfig c) {
        return c == XFactoryFlamer.flame_topaz_diesel || c == XFactoryFlamer.flame_topaz_gas || c == XFactoryFlamer.flame_topaz_napalm
                || c == XFactoryFlamer.flame_topaz_balefire;
    }

    /** A stream's bullet: it flies on the aim and hits by the stream's touch. */
    public static boolean stream(Object e) {
        return e instanceof EntityBulletBaseMK4 b && fuel(b.config) >= 0;
    }

    /** The Daybreaker's bullet: its blast is the scheme's on what it struck, its burning and puddles the pair's. */
    public static boolean daybreaker(Object e) {
        return e instanceof EntityBulletBaseMK4 b && (b.config == XFactoryFlamer.flame_daybreaker_diesel || b.config == XFactoryFlamer.flame_daybreaker_gas
                || b.config == XFactoryFlamer.flame_daybreaker_napalm || b.config == XFactoryFlamer.flame_daybreaker_balefire);
    }

    /** A flamer pair's bullet: a hand flamer's stream or the Daybreaker's. */
    public static boolean pairs(Object e) {
        return stream(e) || daybreaker(e);
    }

    // a bullet's way: where its stream starts, this tick's way the touches were tested on
    private static final class Way {
        Vec3 start, from, to;
    }

    private static final Map<EntityBulletBaseMK4, Way> WAYS = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    private static Way way(EntityBulletBaseMK4 b, Vec3 from) {
        Way w = WAYS.computeIfAbsent(b, k -> new Way());
        if (w.start == null) w.start = from;
        return w;
    }

    // the stream's half axes about the middle of this tick's way
    private static double[] radius(EntityBulletBaseMK4 b, Way w, Vec3 from, Vec3 to) {
        double d = w.start.distanceTo(from.add(to).scale(0.5));
        return FireTube.radius(fuel(b.config), topaz(b.config), d);
    }

    /** How much wider than NTM's box (1 block about its way) the mobs are looked for this tick: the stream's widest. */
    public static double reach(EntityBulletBaseMK4 b, Vec3 from, Vec3 to) {
        Way w = way(b, from);
        double[] r = radius(b, w, from, to);
        return Math.max(0, Math.max(r[0], r[1]) - 1.0);
    }

    /**
     * NTM's test of a mob's box against this tick's way ({@code from}→{@code to}, cut by the blocks already): the
     * stream's touch of the mob's own box instead, not through a block; the point on the box it touches.
     */
    public static Optional<Vec3> clip(EntityBulletBaseMK4 b, AABB box, Vec3 from, Vec3 to) {
        Way w = way(b, from);
        w.from = from;
        w.to = to;
        var t = touch(b, w, box);
        if (t == null) return Optional.empty();
        Vec3 axis = acup.gunfeel.Vecs.mc(t.onAxis()), on = acup.gunfeel.Vecs.mc(t.onBox());
        // a block between the stream and the box: not through it (the coordinator 12-12)
        if (axis.distanceToSqr(on) > 1e-8) {
            var hit = b.level().clip(new ClipContext(axis, on, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, b));
            if (hit.getType() == HitResult.Type.BLOCK && hit.getLocation().distanceToSqr(axis) < axis.distanceToSqr(on) - 1e-6) return Optional.empty();
        }
        return Optional.of(on);
    }

    private static FireTube.Touch touch(EntityBulletBaseMK4 b, Way w, AABB box) {
        double[] r = radius(b, w, w.from, w.to);
        return FireTube.touch(acup.gunfeel.Vecs.of(w.from), acup.gunfeel.Vecs.of(w.to), r[0], r[1], box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
    }

    // a shooter's last flamer pair (by its id), for the lumps of its stream that light a body it did not hit
    private static final Map<Entity, String> LAST_PAIR = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** The server: a stream's bullet hit a living thing (before NTM's onImpact): where on the stream, its burning left. */
    public static void impact(EntityBulletBaseMK4 b, LivingEntity living) {
        if (!(living.level() instanceof ServerLevel level)) return;
        // where on the stream: its touch of this tick, tested again on the mob hit
        Way w = WAYS.get(b);
        var t = w == null || w.from == null ? null : touch(b, w, living.getBoundingBox());
        if (t != null) FlamerScheme.rho(b, t.rho());
        String pair = BalanceFinal.flamerPairOf(b);
        if (pair == null) return;
        int shooter = b.getOwner() == null ? -1 : b.getOwner().getId();
        if (b.getOwner() != null) LAST_PAIR.put(b.getOwner(), pair);
        double[] burn = BalanceFinal.flamerBurn(living, b);
        if (burn != null) FlamerScheme.hit(living, pair, shooter, burn[0], (int) burn[1], level.getGameTime());
    }

    // ---------------------------------------------------------------- puddles and lumps

    private record Owner(String pair, int shooter) {
    }

    private static final Map<Entity, Owner> PUDDLES = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** NTM's lingering fire a stream's bullet let out (XFactoryFlamer.spawnFire): its pair's. */
    public static void puddle(Entity fire, EntityBulletBaseMK4 b) {
        if (!(fire instanceof EntityFireLingering) || !pairs(b)) return;
        String pair = BalanceFinal.flamerPairOf(b);
        if (pair != null) PUDDLES.put(fire, new Owner(pair, b.getOwner() == null ? -1 : b.getOwner().getId()));
    }

    /** NTM's lingering fire lights {@code living}: a pair's puddle lights it by the scheme. */
    public static void puddleOn(Entity fire, LivingEntity living) {
        Owner o = PUDDLES.get(fire);
        if (o != null) lit(living, o.pair(), o.shooter());
    }

    /** A lump of a shooter's stream (its id) lights {@code living} (FireLumps, StickyFuel): its last flamer pair's. */
    public static void lump(LivingEntity living, int shooter) {
        Entity owner = shooter < 0 ? null : living.level().getEntity(shooter);
        String pair = owner == null ? null : LAST_PAIR.get(owner);
        if (pair != null) lit(living, pair, shooter);
    }

    private static void lit(LivingEntity living, String pair, int shooter) {
        if (!(living.level() instanceof ServerLevel level)) return;
        double[] burn = BalanceFinal.flamerBurnOf(living, pair);
        if (burn != null) FlamerScheme.lit(living, pair, shooter, burn[0], level.getGameTime());
    }

    // ---------------------------------------------------------------- the burning

    /** Whether NTM's own hurt of fire or balefire on {@code living} is left out (a pair's burning is on it). */
    public static boolean ours(LivingEntity living) {
        return FlamerScheme.journaled(living);
    }

    /** NTM's burning's tick of {@code living} is over: a pair's burning on it dealt by the scheme. */
    public static void burn(LivingEntity living, HbmLivingProps props) {
        if (!FlamerScheme.journaled(living) || !(living.level() instanceof ServerLevel level)) return;
        long now = level.getGameTime();
        // NTM's timer of the pair's fire (balefire's, or fire's: water puts that out) kept on while a hit's burning goes
        boolean bale = String.valueOf(FlamerScheme.pairOn(living)).endsWith(".flame_balefire");
        int left = (int) Math.min(Integer.MAX_VALUE, FlamerScheme.left(living, now));
        boolean out = !living.isAlive() || living.fireImmune() || !bale && living.isInWaterOrRain();
        if (!out && left > 0) {
            if (bale) props.balefire = Math.max(props.balefire, left);
            else props.fire = Math.max(props.fire, left);
        }
        double hp = FlamerScheme.tick(living, !out && (bale ? props.balefire : props.fire) > 0, living.isAlive(), living.getHealth(), now);
        if (!(hp > 0)) return;
        // NTM's flame's own damage type (the stream's hits are of it too), the shooter its cause
        var types = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE);
        var type = types.get(com.hbm.lib.ModDamageTypes.FIRE).map(h -> (net.minecraft.core.Holder<net.minecraft.world.damagesource.DamageType>) h)
                .orElseGet(() -> types.getOrThrow(net.minecraft.world.damagesource.DamageTypes.ON_FIRE));
        int id = FlamerScheme.shooterOn(living);
        Entity shooter = id < 0 ? null : level.getEntity(id);
        var source = new net.minecraft.world.damagesource.DamageSource(type, null, shooter);
        // past the cooldown of the hurt before, which stays as it was: its time and its damage
        var last = (acup.gunfeel.mixin.mc.LivingEntityAccess) living;
        int cooldown = living.invulnerableTime;
        float lastHurt = last.gunfeel$lastHurt();
        living.invulnerableTime = 0;
        try {
            FlamerScheme.burnNow(living, () -> {
                //? if >=26 {
                return living.hurtServer(level, source, (float) hp);
                //?} else {
                /*return living.hurt(source, (float) hp);
                *///?}
            });
        } finally {
            living.invulnerableTime = cooldown;
            last.gunfeel$lastHurt(lastHurt);
        }
    }
}
