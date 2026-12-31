package acup.ntmarms.water;

import com.hbm.entity.projectile.BulletBaseMK4Entity;
import com.hbm.explosion.vanillant.ComposableExplosion;
import com.hbm.explosion.vanillant.standard.WeaponExplosionEntityProcessor;
import com.hbm.explosion.vanillant.standard.ExplosionEffectTiny;

import acup.ntmarms.NtmBlast;
import acup.ntmarms.TestLog;
import acup.ntmarms.host.Hook;
import acup.ntmarms.host.HookPoint;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

// The explosives' part on the server, in NTM's own impact (MixinWaterImpact, MixinExplosiveBullet):
// - b75_inc in water gives a small blast, about a quarter of the explosive bolt's, and no fire;
// - what sets alight (phosphorus, flares) does not under water: it hits as a plain bullet;
// - in water an explosive bullet goes off at the first touch of another bullet or explosive, a sinking one too;
//   pellets of one shot do not set each other off, and in the air bullets pass each other as in NTM;
// - one stopped by water sinks (WaterTick) and goes off where it touches, if NTM's life of the round lasts that long.
public final class WaterImpact extends WaterImpactBase {
    private WaterImpact() {
    }

    // the bullet NTM's onImpact can be called on from here
    public interface Hits {
        void ntmarms$impact(HitResult hit);
    }

    // b75_inc's blast under water: of b75_exp's (Lego.standardExplode, range 5, the bullet's damage) a quarter of the
    // damage and half the range, a weak push
    static final float WEAK_RANGE = 2.5F, WEAK_DAMAGE = 0.25F, WEAK_PUSH = 0.25F;
    // how far apart two bullets touch: NTM's bullets are 0.5 wide, a hit is counted to the boxes' edge
    static final double TOUCH = 0.1;

    // NTM's onImpact (MixinWaterImpact): `original` runs it as it is; what water changes is its onImpact lambda (lambda)
    @Hook(HookPoint.WATER_IMPACT)
    public static void impact(BulletBaseMK4Entity bullet, HitResult hit, Runnable original) {
        WaterImpactBase.impact(bullet, hit, original);
    }

    // NTM's onImpact calls the config's onImpact lambda (MixinExplosiveBullet): in water b75_inc's goes off as a small
    // blast, and what sets alight does not (the rest of NTM's impact, onRicochet and onEntityHit, goes on as for a
    // plain bullet). The lambda to call instead, or null for NTM's own. Inside NTM's onImpact, so the mod's own steps
    // around it (the damage × f² where the creature is, the piercing, the block rules) count these too.
    @Hook(HookPoint.WATER_IMPACT)
    public static java.util.function.@org.jspecify.annotations.Nullable BiConsumer<Object, Object> lambda(BulletBaseMK4Entity bullet, HitResult hit) {
        return WaterImpactBase.lambda(bullet, hit);
    }

    // the point hit is in water or on its surface (or the surface fuze's own hit)
    public static boolean wet(BulletBaseMK4Entity bullet, HitResult hit) {
        return WaterImpactBase.wetHit(bullet, hit);
    }

    public static boolean wet(Entity e, Vec3 at) {
        return WaterImpactBase.wetPlace(WaterBlast.place(e.level(), at));
    }

    static void weakBlast(BulletBaseMK4Entity bullet, HitResult hit) {
        Vec3 at = hit.getLocation();
        ComposableExplosion vnt = new ComposableExplosion(bullet.level(), at.x, at.y, at.z, WEAK_RANGE, bullet.getThrower());
        var hurt = new WeaponExplosionEntityProcessor(1.0, bullet.damage * WEAK_DAMAGE);
        //? if >=26 {
        hurt.piercing(bullet.config.armorThresholdNegation, bullet.config.armorPiercingPercent).knockback(WEAK_PUSH);
        vnt.effects(new ExplosionEffectTiny());
        //?} else {
        /*hurt.setupPiercing(bullet.config.armorThresholdNegation, bullet.config.armorPiercingPercent).setKnockback(WEAK_PUSH);
        vnt.setSFX(new ExplosionEffectTiny());
        *///?}
        NtmBlast.hurt(vnt, hurt);
        vnt.explode();
    }

    // does this bullet go off at a touch where it is now: an explosive one always, b75_inc in water
    static boolean goesOff(BulletBaseMK4Entity b) {
        return WaterImpactBase.goesOff(b);
    }

    // pellets of one shot: the same shooter, the same config, made the same tick (WaterBullet.ntmarms$shot). Not the
    // ticks they lived: one pellet's touch runs after its own tick and before the next one's, a tick apart
    public static boolean sameShot(BulletBaseMK4Entity a, BulletBaseMK4Entity b) {
        return WaterImpactBase.sameShot(a, b);
    }

    // after the bullet's tick (MixinThrowableHit), the server: did its path from `from` touch another bullet, and was
    // either an explosive. Only bullets that have met water touch: in the air NTM's bullets pass each other, and the
    // search is not made
    @Hook(HookPoint.WATER_IMPACT)
    public static void touch(BulletBaseMK4Entity b, Vec3 from) {
        WaterImpactBase.touch(b, from);
    }

    // a fire grenade's or rocket's fire (XFactory40mm / XFactoryRocket.spawnFire, MixinWaterFire / MixinWaterFireRocket):
    // in water only its blast, no lingering fire and no fire blocks; the Daybreaker's (XFactoryFlamer.spawnFire,
    // MixinWaterFireFlamer): no lingering fire
    public static boolean noFire(BulletBaseMK4Entity bullet, HitResult hit) {
        return !bullet.level().isClientSide() && WaterSettings.ballistics() && wet(bullet, hit);
    }

    // NTM's own guard in the first 3 ticks: the grenade's (XFactory40mm) spares only its shooter, the rocket's
    // (XFactoryRocket, anyMob) any mob it hits
    public static void fireBlast(BulletBaseMK4Entity bullet, HitResult hit, boolean anyMob) {
        if (hit instanceof EntityHitResult e && bullet.tickCount < 3 && (anyMob || e.getEntity() == bullet.getThrower())) return;
        if (TestLog.server) TestLog.s(bullet.getId(), "water", "nofire", "at", hit.getLocation());
        com.hbm.items.weapon.sedna.factory.Lego.standardExplode(bullet, hit, 3.0F);
        bullet.discard();
    }
}
