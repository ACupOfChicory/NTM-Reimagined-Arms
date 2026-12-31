package acup.ntmarms.fire;

import acup.ntmarms.BalanceFinal;
import acup.ntmarms.FlamerScheme;
import com.hbm.entity.effect.FireLingeringEntity;
import com.hbm.entity.projectile.BulletBaseMK4Entity;
import com.hbm.extprop.LivingHazards;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.factory.XFactoryFlamer;
import java.util.Map;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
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
 * <p>The burning a pair's stream, its puddle (NTM's lingering fire it lets out, a dead body's, the Daybreaker's at the
 * feet of whom it hit) or its lump puts on is the scheme's (FlamerScheme's journal), dealt here in place of NTM's own
 * hurts of it; lava and any other fire NTM's.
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
        return e instanceof BulletBaseMK4Entity b && fuel(b.config) >= 0;
    }

    /** The Daybreaker's bullet: its blast is the scheme's on what it struck, its burning and puddles the pair's. */
    public static boolean daybreaker(Object e) {
        return e instanceof BulletBaseMK4Entity b && (b.config == XFactoryFlamer.flame_daybreaker_diesel || b.config == XFactoryFlamer.flame_daybreaker_gas
                || b.config == XFactoryFlamer.flame_daybreaker_napalm || b.config == XFactoryFlamer.flame_daybreaker_balefire);
    }

    /** The Fritz turret's flame: on a player its hit and burning are the scheme's (TurretRule), its puddle the hand flamer's. */
    public static boolean fritz(Object e) {
        return e instanceof BulletBaseMK4Entity b && (b.config == XFactoryFlamer.flame_nograv || b.config == XFactoryFlamer.flame_nograv_bf);
    }

    /** A flamer pair's bullet: a hand flamer's stream, the Daybreaker's or the Fritz's. */
    public static boolean pairs(Object e) {
        return stream(e) || daybreaker(e) || fritz(e);
    }

    // a bullet's way: where its stream starts, this tick's way the touches were tested on
    private static final class Way {
        Vec3 start, from, to;
    }

    private static final Map<BulletBaseMK4Entity, Way> WAYS = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    private static Way way(BulletBaseMK4Entity b, Vec3 from) {
        Way w = WAYS.computeIfAbsent(b, k -> new Way());
        if (w.start == null) w.start = from;
        return w;
    }

    // the stream's half axes about the middle of this tick's way
    private static double[] radius(BulletBaseMK4Entity b, Way w, Vec3 from, Vec3 to) {
        double d = w.start.distanceTo(from.add(to).scale(0.5));
        return FireTube.radius(fuel(b.config), topaz(b.config), d);
    }

    /** How much wider than NTM's box (1 block about its way) the mobs are looked for this tick: the stream's widest. */
    public static double reach(BulletBaseMK4Entity b, Vec3 from, Vec3 to) {
        Way w = way(b, from);
        double[] r = radius(b, w, from, to);
        return Math.max(0, Math.max(r[0], r[1]) - 1.0);
    }

    /**
     * NTM's test of a mob's box against this tick's way ({@code from}→{@code to}, cut by the blocks already): the
     * stream's touch of the mob's own box instead, not through a block; the point on the box it touches.
     */
    public static Optional<Vec3> clip(BulletBaseMK4Entity b, AABB box, Vec3 from, Vec3 to) {
        Way w = way(b, from);
        w.from = from;
        w.to = to;
        var t = touch(b, w, box);
        if (t == null) return Optional.empty();
        Vec3 axis = acup.ntmarms.Vecs.mc(t.onAxis()), on = acup.ntmarms.Vecs.mc(t.onBox());
        // a block between the stream and the box: not through it (the coordinator 12-12)
        if (axis.distanceToSqr(on) > 1e-8) {
            var hit = b.level().clip(new ClipContext(axis, on, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, b));
            if (hit.getType() == HitResult.Type.BLOCK && hit.getLocation().distanceToSqr(axis) < axis.distanceToSqr(on) - 1e-6) return Optional.empty();
        }
        return Optional.of(on);
    }

    private static FireTube.Touch touch(BulletBaseMK4Entity b, Way w, AABB box) {
        double[] r = radius(b, w, w.from, w.to);
        return FireTube.touch(acup.ntmarms.Vecs.of(w.from), acup.ntmarms.Vecs.of(w.to), r[0], r[1], box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
    }

    /** The server: a stream's bullet hit a living thing (before NTM's onImpact): where on the stream, its burning left. */
    public static void impact(BulletBaseMK4Entity b, LivingEntity living) {
        if (!(living.level() instanceof ServerLevel level)) return;
        // where on the stream: its touch of this tick, tested again on the mob hit
        Way w = WAYS.get(b);
        var t = w == null || w.from == null ? null : touch(b, w, living.getBoundingBox());
        if (t != null) FlamerScheme.rho(b, t.rho());
        // as long as NTM's own impact sets it alight (XFactoryFlamer)
        // the one door: everybody's burning is NTM's own, by the table's numbers on a player, against NTM's armour on a mob
        if (acup.ntmarms.HurtDoor.ntmBurns()) return;
        if (fritz(b)) turretLit(living, b.config == XFactoryFlamer.flame_nograv_bf ? 200 : 100, level);
        String pair = BalanceFinal.flamerPairOf(b);
        if (pair == null) return;
        int shooter = b.getOwner() == null ? -1 : b.getOwner().getId();
        double[] burn = BalanceFinal.flamerBurn(living, b);
        if (burn != null) FlamerScheme.hit(living, pair, shooter, burn[0], (int) burn[1], level.getGameTime());
    }

    // ---------------------------------------------------------------- puddles and lumps

    /** Whose a fire is: its pair and who lit it (an id, -1 for none: a turret). */
    record Owner(String pair, int shooter) {
    }

    /** Whose the fires of a bullet are, or null: NTM's (of no pair). */
    static Owner ownerOf(BulletBaseMK4Entity b) {
        String pair = b == null || !pairs(b) ? null : BalanceFinal.puddlePairOf(b);
        return pair == null ? null : new Owner(pair, b.getOwner() == null ? -1 : b.getOwner().getId());
    }

    private static final Map<Entity, Owner> PUDDLES = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** NTM's lingering fire a flamer's bullet let out (XFactoryFlamer.spawnFire): its pair's. */
    public static void puddle(Entity fire, BulletBaseMK4Entity b) {
        puddle(fire, ownerOf(b));
    }

    static void puddle(Entity fire, Owner o) {
        if (o == null || !(fire instanceof FireLingeringEntity)) return;
        PUDDLES.put(fire, o);
        acup.ntmarms.HurtDoor.puddle(fire, o.shooter());
    }

    /** NTM's lingering fire lights {@code living}: a pair's puddle burns it by the scheme, as long as NTM's sets it alight. */
    public static void puddleOn(FireLingeringEntity fire, LivingEntity living) {
        acup.ntmarms.HurtDoor.inPuddle(living, fire);
        Owner o = PUDDLES.get(fire);
        if (o != null) stand(living, o.pair(), o.shooter(), fire.getFireType() == FireLingeringEntity.TYPE_BALEFIRE ? 100 : 60);
    }

    /**
     * {@code living} is in a fire of the pair {@code pair} (null: of none, NTM's), {@code shooter}'s (its id), which keeps
     * NTM's burning on it {@code hold} ticks more (a puddle, a lump on the ground: FireLumps; on the body: StickyFuel).
     */
    public static void stand(LivingEntity living, String pair, int shooter, int hold) {
        if (pair == null || !(living.level() instanceof ServerLevel level)) return;
        if (acup.ntmarms.HurtDoor.ntmBurns()) {
            acup.ntmarms.HurtDoor.inFlame(living, shooter);
            return;
        }
        if (shooter < 0) turretLit(living, hold, level);
        FlamerScheme.stand(living, pair, shooter, BalanceFinal.flamerStanding(living, pair, shooter), hold, level.getGameTime());
    }

    // ---------------------------------------------------------------- the burning

    /** Whether NTM's own hurt of fire or balefire on {@code living} is left out (a pair's burning is on it). */
    public static boolean ours(LivingEntity living) {
        return !acup.ntmarms.HurtDoor.ntmBurns() && FlamerScheme.ours(living, BalanceFinal::on);
    }

    private static void turretLit(LivingEntity living, int hold, ServerLevel level) {
        if (!(living instanceof Player)) FlamerScheme.turretLit(living, hold, level.getGameTime());
    }

    /**
     * NTM's own hurt of fire or balefire on {@code living}, {@code ntm}: left out for a pair's burning, and a turret's hit
     * where a turret lit it.
     */
    public static boolean ntmBurn(LivingEntity living, BooleanSupplier ntm) {
        if (ours(living)) return false;
        if (living instanceof Player || !FlamerScheme.turretBurns(living, living.level().getGameTime())) return ntm.getAsBoolean();
        boolean[] hurt = {false};
        BalanceFinal.shell(() -> hurt[0] = ntm.getAsBoolean());
        return hurt[0];
    }

    private static boolean bale(String pair) {
        return pair.endsWith(".flame_balefire");
    }

    /** NTM's burning's tick of {@code living} is over: a pair's burning on it dealt by the scheme. */
    public static void burn(LivingEntity living, LivingHazards props) {
        if (acup.ntmarms.HurtDoor.burns(living)) {
            // nobody burns longer than the table's fights have it
            int most = acup.ntmarms.HurtDoor.burnTicks();
            if (props.fire > most) props.fire = most;
            if (props.phosphorus > most) props.phosphorus = most;
            if (props.balefire > most) props.balefire = most;
            if (props.blackFire > most) props.blackFire = most;
            acup.ntmarms.HurtDoor.afterBurns(living, props);
            return;
        }
        if (!ours(living) || !(living.level() instanceof ServerLevel level)) return;
        long now = level.getGameTime();
        // what puts NTM's fires out: water and rain all but balefire
        boolean burns = living.isAlive() && !living.fireImmune(), dry = !living.isInWaterOrRain();
        String stream = FlamerScheme.streamOn(living), standing = FlamerScheme.standingOn(living);
        boolean streams = stream != null && burns && (dry || bale(stream)), stands = standing != null && burns && (dry || bale(standing));
        // NTM's timer of the stream's fire kept on while its hits' burning goes; the others' fires keep theirs themselves
        int left = streams ? (int) Math.min(Integer.MAX_VALUE, FlamerScheme.left(living, now)) : 0;
        if (left > 0) {
            if (bale(stream)) props.balefire = Math.max(props.balefire, left);
            else props.fire = Math.max(props.fire, left);
        }
        stands = stands && (bale(standing) ? props.balefire : props.fire) > 0;
        var hurt = FlamerScheme.tick(living, streams, stands, living.isAlive(), living.getHealth(), now);
        if (hurt == null) return;
        // NTM's flame's own damage type (the stream's hits are of it too), the shooter its cause
        var types = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE);
        var type = types.get(com.hbm.lib.ModDamageTypes.FIRE).map(h -> (net.minecraft.core.Holder<net.minecraft.world.damagesource.DamageType>) h)
                .orElseGet(() -> types.getOrThrow(net.minecraft.world.damagesource.DamageTypes.ON_FIRE));
        Entity shooter = hurt.shooter() < 0 ? null : level.getEntity(hurt.shooter());
        var source = new net.minecraft.world.damagesource.DamageSource(type, null, shooter);
        // past the cooldown of the hurt before, which stays as it was: its time and its damage
        var last = (acup.ntmarms.mixin.mc.LivingEntityAccess) living;
        int cooldown = living.invulnerableTime;
        float lastHurt = last.ntmarms$lastHurt();
        living.invulnerableTime = 0;
        try {
            FlamerScheme.burnNow(living, () -> {
                //? if >=26 {
                return living.hurtServer(level, source, (float) hurt.hp());
                //?} else {
                /*return living.hurt(source, (float) hurt.hp());
                *///?}
            });
        } finally {
            living.invulnerableTime = cooldown;
            last.ntmarms$lastHurt(lastHurt);
        }
    }
}
