package acup.ntmarms;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

/** NTM's own hurt of a living target, past the cooldown after a hit, with its knockback and armour piercing. */
public final class NtmHurt {
    private NtmHurt() {
    }

    /**
     * {@code knock} times the usual knockback; the hit negates {@code dt} of the armour's threshold and pierces the share
     * {@code dr} of its resistance. They are NTM's own numbers (the ammo's, the blast's): the balance adds a shot's
     * additions on the way (MixinBalanceGunHit), so a source NTM has already made with its piercing must not be asked for
     * them. {@code cancel}: 1.21.1's allowSpecialCancel; on 26.2 any mod may call a hurt off.
     */
    public static boolean attack(LivingEntity target, DamageSource source, float damage, boolean cancel, double knock, float dt, float dr) {
        //? if >=26 {
        return target.level() instanceof net.minecraft.server.level.ServerLevel level
                && target.hurtServer(level, com.hbm.lib.ModifiedDamageSource.of(source, true, knock, dt, dr), damage);
        //?} else {
        /*return com.hbm.util.EntityDamageUtil.attackEntityFromNT(target, source, damage, true, cancel, knock, dt, dr);
        *///?}
    }
}
