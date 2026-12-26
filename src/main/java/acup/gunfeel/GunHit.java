package acup.gunfeel;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;

import com.hbm.items.weapon.sedna.DamageSourceSedna;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.network.PacketDistributor;

// A player hit by an NTM gun: a bullet, a pellet, a beam (NTM's damage source of its guns, DamageSourceSedna; not a
// blast, a melee hit, a mob, an arrow or a fall). By default such a hit does not throw the player back, and tilts their
// view as any hurt of the game's does, away from where the shot came from. gunHitKnockback = true gives back the game's
// own knockback (and its resend of the player's motion, which stops them short); gunHitTilt = false takes the tilt away.
// The server leaves out the knockback (MixinGunHitServer) and tells the player's client which hit was a gun's
// (GunHitPayload); the client then tilts the view no more often than the game would (HurtTiltClock), or not at all
// (GunHitClient).
public final class GunHit {
    // a weapon's blast is hurting someone right now. NTM NEXT 1.1.0 gives its blasts the source of its bullets, so the
    // source alone no longer tells them apart: not by its type (a Tesla's blast is electric, a laser's a laser's) nor by
    // having no projectile (so do the turrets' rounds)
    private static final ThreadLocal<Boolean> BLAST = ThreadLocal.withInitial(() -> false);

    private GunHit() {
    }

    // what hurts in here is a weapon's blast (MixinExplosiveProcessor): it throws back and tilts as ever
    public static boolean blast(BooleanSupplier hurt) {
        boolean was = BLAST.get();
        BLAST.set(true);
        try {
            return hurt.getAsBoolean();
        } finally {
            BLAST.set(was);
        }
    }

    public static boolean knockback() {
        return ReaimTimes.flag("gunHitKnockback", false);
    }

    public static boolean tilt() {
        return ReaimTimes.flag("gunHitTilt", true);
    }

    public static boolean gun(DamageSource source) {
        return source instanceof DamageSourceSedna && !BLAST.get();
    }

    // the server: no knockback and no resent motion for this hit on this one. A flamer pair's burning on anything is
    // such a hit too (FlamerHits.burn): dealt twice a second as NTM's fire, whose type throws back, with no direction of
    // its own, it would toss the burning one about at random
    public static boolean still(LivingEntity target, DamageSource source) {
        if (FlamerScheme.burningNow(target)) return true;
        return target instanceof ServerPlayer && gun(source) && !knockback();
    }

    // the server: the hit went in (LivingEntity.hurtServer gave true), after the game told the client of it
    public static void hurt(LivingEntity target, DamageSource source) {
        if (!(target instanceof ServerPlayer p)) return;
        boolean burn = FlamerScheme.burningNow(target);
        if (burn || gun(source)) PacketDistributor.sendToPlayer(p, new GunHitPayload(burn));
    }

    // where a shot with no shooter (a turret's) came from, x and z off its target: its damage source names neither the
    // bullet nor a place, and the game would tilt the view towards one side of the world whoever shot
    private static final Map<DamageSource, double[]> FROM = Collections.synchronizedMap(new WeakHashMap<>());

    /** NTM made {@code source}, which names nobody, for a hit of {@code bullet} */
    public static void shotBy(Entity bullet, DamageSource source) {
        var motion = bullet.getDeltaMovement();
        FROM.put(source, new double[] {-motion.x, -motion.z});
    }

    /** {@code source}, which names nobody, is to hurt {@code target} from {@code x}, {@code z} */
    public static void shotFrom(double x, double z, Entity target, DamageSource source) {
        FROM.put(source, new double[] {x - target.getX(), z - target.getZ()});
    }

    /** NTM hurts by {@code to}, made of {@code from}: the same shot still */
    public static void sourceMade(DamageSource from, DamageSource to) {
        if (from == to || FROM.isEmpty()) return;
        double[] at = FROM.get(from);
        if (at != null) FROM.put(to, at);
    }

    // the server tells the player where the hit came from ({@code x}, {@code z}: the game's own finding). A burning comes
    // from nowhere: as with the game's fire the direction stays the last hit's
    public static void indicate(LivingEntity target, DamageSource source, double x, double z, Direction tell) {
        double[] from = FROM.isEmpty() ? null : FROM.get(source);
        if (from != null) tell.tell(from[0], from[1]);
        else if (!FlamerScheme.burningNow(target)) tell.tell(x, z);
    }

    public interface Direction {
        void tell(double x, double z);
    }
}
