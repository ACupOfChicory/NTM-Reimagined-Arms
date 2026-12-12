package acup.gunfeel;

import org.jspecify.annotations.Nullable;

import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.entity.projectile.EntityBulletBeamBase;
import com.hbm.entity.projectile.EntityThrowableNT;
import com.hbm.items.weapon.sedna.BulletConfig;

import acup.gunfeel.host.Body;
import acup.gunfeel.host.NtmBullets;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IProjectile;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.entity.projectile.EntityFireball;
import net.minecraft.entity.projectile.EntityThrowable;

/** NTM 1.7.10's bullet entities for core (NtmBullets; 26.2: DamageCap.Reads). */
final class NtmShots implements NtmBullets {
    private static EntityBulletBaseMK4 of(Object bullet) {
        return (EntityBulletBaseMK4) bullet;
    }

    @Override
    public @Nullable Body shooter(@Nullable Object e) {
        Entity by = e instanceof EntityLivingBase living ? living
                : e instanceof EntityBulletBeamBase beam ? beam.getThrower()
                : e instanceof EntityThrowableNT thrown ? thrown.getThrower()
                : e instanceof EntityArrow arrow ? arrow.shootingEntity
                : e instanceof EntityThrowable thrown ? thrown.getThrower()
                : e instanceof EntityFireball ball ? ball.shootingEntity : null;
        return by instanceof EntityLivingBase ? EntityBody.of(by) : null;
    }

    @Override
    public boolean capProjectile(Object e) {
        return e instanceof IProjectile || e instanceof EntityFireball || e instanceof EntityBulletBeamBase;
    }

    @Override
    public boolean pellet(Object e) {
        BulletConfig c = e instanceof EntityBulletBaseMK4 b ? b.config : e instanceof EntityBulletBeamBase beam ? beam.config : null;
        return c != null && c.projectilesMax > 1;
    }

    @Override public int id(Object bullet) { return of(bullet).getEntityId(); }
    @Override public @Nullable Object config(Object bullet) { return of(bullet).config; }
    @Override public Object level(Object bullet) { return of(bullet).worldObj; }
    @Override public boolean removed(Object bullet) { return of(bullet).isDead; }
    @Override public double gravity(Object bullet) { return of(bullet).config == null ? 0 : of(bullet).getGravityVelocity(); }
    @Override public double motionY(Object bullet) { return of(bullet).motionY; }

    @Override
    public void move(Object bullet, double x, double y, double z) {
        EntityBulletBaseMK4 b = of(bullet);
        b.motionX = x;
        b.motionY = y;
        b.motionZ = z;
    }

    @Override public void setPos(Object bullet, double x, double y, double z) { of(bullet).setPosition(x, y, z); }
    @Override public void stopMotion(Object bullet) { move(bullet, 0, 0, 0); }

    @Override
    public double speed(Object bullet) {
        EntityBulletBaseMK4 b = of(bullet);
        return Math.sqrt(b.motionX * b.motionX + b.motionY * b.motionY + b.motionZ * b.motionZ);
    }

    @Override public void scaleDamage(Object bullet, float m) { of(bullet).damage *= m; }
    @Override public void discard(Object bullet) { of(bullet).setDead(); }
}
