package acup.gunfeel;

import com.hbm.items.weapon.sedna.DamageSourceSednaNoAttacker;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.DamageSource;

/**
 * A player hit by an NTM gun (26.2's GunHit): not thrown back and their motion not resent (gunHitKnockback off), their
 * client told the hit was a gun's (GunHitPayload), which then draws it without the view's tilt (gunHitTilt off).
 */
public final class GunHit {
    private GunHit() {}

    /** the client's part, set by the client (GunHitClient): the hit told before was a gun's */
    public static volatile Runnable received = () -> {};

    public static boolean knockback() {
        return ReaimTimes.flag("gunHitKnockback", false);
    }

    public static boolean tilt() {
        return ReaimTimes.flag("gunHitTilt", false);
    }

    /** NTM's gun damage: DamageSourceSednaNoAttacker, and WithAttacker, which extends it */
    public static boolean gun(DamageSource source) {
        return source instanceof DamageSourceSednaNoAttacker;
    }

    // the server: no knockback and no resent motion for this hit on this one
    public static boolean still(EntityLivingBase target, DamageSource source) {
        return target instanceof EntityPlayerMP && gun(source) && !knockback();
    }

    // the server: the hit went in (attackEntityFrom gave true), after the game told the client of it
    public static void hurt(EntityLivingBase target, DamageSource source) {
        if (target instanceof EntityPlayerMP p && gun(source) && !tilt()) GunHitPayload.KIND.to(p, GunHitPayload.INSTANCE);
    }
}
