package acup.gunfeel;

import java.util.function.BooleanSupplier;

import com.hbm.items.weapon.sedna.DamageSourceSedna;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.network.PacketDistributor;

// A player hit by an NTM gun: a bullet, a pellet, a beam (NTM's damage source of its guns, DamageSourceSedna; not a
// blast, a melee hit, a mob, an arrow or a fall). By default such a hit neither throws the player back nor tilts
// their view: the damage, the hurt sound and the red of the hit stay. gunHitKnockback = true gives back the game's
// own knockback (and its resend of the player's motion, which stops them short); gunHitTilt = true the view's tilt.
// The server leaves out the knockback (MixinGunHitServer) and tells the player's client which hit was a gun's
// (GunHitPayload); the client then draws that hit without the tilt (GunHitClient, the game's own preventFlinch).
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
        return ReaimTimes.flag("gunHitTilt", false);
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
        if (target instanceof ServerPlayer p && gun(source) && !tilt()) PacketDistributor.sendToPlayer(p, GunHitPayload.INSTANCE);
    }
}
