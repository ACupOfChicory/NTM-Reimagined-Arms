package acup.gunfeel;

import java.util.function.BiConsumer;
import java.util.function.Consumer;

import org.jspecify.annotations.Nullable;

import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.explosion.vanillant.ExplosionVNT;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.util.EntityDamageUtil;

import acup.gunfeel.host.ExplosiveShots;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MovingObjectPosition;

/** The game's typed entry points and live reads for the bullet context (26.2: ExplosiveDamage; the rest is core's). */
public final class ExplosiveDamage extends ExplosiveDamageBase {
    /** NTM's EntityProcessorCrossSmooth (MixinExplosiveProcessor) */
    public interface Processor {
        void gunfeel$bind(ExplosionVNT explosion);

        Blast gunfeel$blast();

        /** its damage class is the explosive one (not fire, plasma, electric) */
        boolean gunfeel$explosive();
    }

    private ExplosiveDamage() {
    }

    public static @Nullable Entity bulletNow() {
        return (Entity) ExplosiveDamageBase.bulletNow();
    }

    public static @Nullable Entity struckNow() {
        return (Entity) ExplosiveDamageBase.struckNow();
    }

    public static boolean impact(BiConsumer<Object, Object> callback, EntityBulletBaseMK4 bullet, MovingObjectPosition hit, boolean announce) {
        return ExplosiveDamageBase.impact(callback, bullet, hit, announce);
    }

    public static void update(Consumer<Object> callback, EntityBulletBaseMK4 bullet) {
        ExplosiveDamageBase.update(callback, bullet);
    }

    public static Blast bind(ExplosionVNT explosion, float base) {
        return ExplosiveDamageBase.bind(explosion, base);
    }

    public static @Nullable EntityBulletBaseMK4 bulletOf(@Nullable Blast blast) {
        return (EntityBulletBaseMK4) ExplosiveDamageBase.bulletOf(blast);
    }

    public static boolean struck(@Nullable Blast blast, Entity target) {
        return ExplosiveDamageBase.struck(blast, target);
    }

    public static boolean rocketDirect(@Nullable Blast blast, Entity target) {
        return ExplosiveDamageBase.rocketDirect(blast, target);
    }

    public static float damage(@Nullable Blast blast, Entity target, float original) {
        return ExplosiveDamageBase.damage(blast, target, original);
    }

    public static boolean attack(EntityLivingBase target, DamageSource source, float damage, boolean first, boolean second, double knockback,
            float threshold, float piercing) {
        return ExplosiveDamageBase.attack(target, source, damage, first, second, knockback, threshold, piercing);
    }

    /** The version's live access to bullets, impacts and explosions. */
    static final class Reads implements ExplosiveShots {
        private static EntityBulletBaseMK4 of(Object bullet) {
            return (EntityBulletBaseMK4) bullet;
        }

        @Override public boolean client(Object bullet) { return of(bullet).worldObj.isRemote; }
        @Override public Object thrower(Object bullet) { return of(bullet).getThrower(); }
        @Override public Object world(Object explosion) { return ((ExplosionVNT) explosion).world; }
        @Override public Object exploder(Object explosion) { return ((ExplosionVNT) explosion).exploder; }
        @Override public Object struck(Object impact) { return impact instanceof MovingObjectPosition hit ? hit.entityHit : null; }
        @Override public boolean heavy(Object config) { return ExplosiveAmmo.heavy((BulletConfig) config); }
        @Override public boolean rocket(Object config) { return ExplosiveAmmo.rocket((BulletConfig) config); }

        @Override
        public boolean hole(Object raw, Object hit) {
            EntityBulletBaseMK4 bullet = of(raw);
            // not on water: the surface fuze's hit (WaterTick.surfaceHit) goes here with the water (G4)
            BlockHit block = BlockHit.of((MovingObjectPosition) hit);
            if (block == null || block.miss() || bullet.worldObj.isRemote) return false;
            ImpactHolePayload.send(bullet.worldObj, bullet.config.id, block, bullet.motionX, bullet.motionY, bullet.motionZ, bullet.getEntityId());
            return true;
        }

        @Override public boolean living(Object target) { return target instanceof EntityLivingBase; }
        @Override public boolean alive(Object target) { return ((EntityLivingBase) target).isEntityAlive(); }

        @Override
        public boolean attack(Object target, Object source, float damage, boolean first, boolean second, double knockback, float threshold,
                float piercing) {
            return EntityDamageUtil.attackEntityFromNT((EntityLivingBase) target, (DamageSource) source, damage, first, second, knockback, threshold,
                    piercing);
        }

        @Override
        public void contact(Object raw, Object target, float damage) {
            EntityBulletBaseMK4 bullet = of(raw);
            ExplosiveDamage.attack((EntityLivingBase) target, BulletConfig.getDamage(bullet, bullet.getThrower(), bullet.config.dmgClass), damage, true,
                    true, 0, bullet.config.armorThresholdNegation, bullet.config.armorPiercingPercent);
        }
    }
}
