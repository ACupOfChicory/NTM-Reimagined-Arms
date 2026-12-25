package acup.gunfeel;

import com.hbm.extprop.PlayerState;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/** What the stands ask of NTM's armour, shield, damage sources and Tesla arc, where the two versions name it differently */
final class StandHurts {
    private StandHurts() {
    }

    /** NTM's threshold and resistance of {@code target} against a hit, before what the hit pierces of them */
    static float[] resistance(LivingEntity target, DamageSource source, float damage, float pierceDT, float pierceDR) {
        //? if >=26 {
        var p = com.hbm.handler.resistance.DamageResistanceHandler.protection(target, source, damage, pierceDT, pierceDR);
        return new float[] {p.threshold(), p.resistance()};
        //?} else {
        /*return com.hbm.util.DamageResistanceHandler.getDTDR(target, source, damage, pierceDT, pierceDR);
        *///?}
    }

    /** the most shield {@code player} has with what is worn */
    static float maxShield(PlayerState state, Player player) {
        //? if >=26 {
        return state.shieldCapacity(player);
        //?} else {
        /*return state.getEffectiveMaxShield(player);
        *///?}
    }

    /** one arc of a Tesla coil from the point, 10 blocks far */
    static void arc(ServerLevel level, double x, double y, double z) {
        //? if >=26 {
        com.hbm.blockentity.machine.TeslaDischarge.discharge(level, x, y, z, 10.0, null);
        //?} else {
        /*com.hbm.blockentity.machine.TeslaCoilBlockEntity.zap(level, x, y, z, 10.0, null);
        *///?}
    }

    /** NTM's nuclear blast's shockwave from the point over {@code radius} blocks, 250 damage where it goes off */
    static void shockwave(ServerLevel level, double x, double y, double z, double radius) {
        //? if >=26 {
        com.hbm.explosion.NuclearShockwave.sweep(level, x, y, z, radius);
        //?} else {
        /*com.hbm.explosion.ExplosionNukeGeneric.dealDamage(level, x, y, z, radius);
        *///?}
    }

    static void shooter(com.hbm.entity.projectile.BulletBeamBaseEntity beam, LivingEntity shooter) {
        //? if >=26 {
        beam.setOwner(shooter);
        //?} else {
        /*beam.thrower = shooter;
        *///?}
    }

    /** the source of a blast of NTM's EXPLOSIVE class that nobody set off, before what it pierces */
    static DamageSource explosive(ServerLevel level) {
        //? if >=26 {
        return level.damageSources().source(com.hbm.lib.ModDamageTypes.EXPLOSIVE);
        //?} else {
        /*return level.damageSources().source(com.hbm.lib.ModDamageTypes.forClass(com.hbm.util.DamageClass.EXPLOSIVE));
        *///?}
    }

    /** the source of a shaped charge's own hit after its blast */
    static DamageSource explosive(com.hbm.entity.projectile.BulletBaseMK4Entity bullet) {
        //? if >=26 {
        return com.hbm.items.weapon.sedna.BulletConfig.getDamage(bullet.level(), bullet, bullet.getThrower(), com.hbm.lib.ModDamageTypes.EXPLOSIVE);
        //?} else {
        /*return com.hbm.items.weapon.sedna.BulletConfig.getDamage(bullet, bullet.getThrower(), com.hbm.util.DamageClass.EXPLOSIVE);
        *///?}
    }

    static double radiation(LivingEntity of) {
        //? if >=26 {
        return com.hbm.extprop.LivingHazards.radiation(of);
        //?} else {
        /*return com.hbm.extprop.LivingHazards.getRadiation(of);
        *///?}
    }
}
