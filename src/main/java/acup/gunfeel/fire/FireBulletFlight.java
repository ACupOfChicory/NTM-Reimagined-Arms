package acup.gunfeel.fire;

import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.factory.XFactoryFlamer;

import net.minecraft.world.phys.Vec3;

/** MK4 moves heading * velocity, then subtracts gravity from heading; its air drag is 1. */
public record FireBulletFlight(double speed, double gravity, double spread, int expires, boolean risingGas) {
    public static FireBulletFlight of(BulletConfig c) {
        return new FireBulletFlight(c.velocity * 20.0, c.gravity, c.spread, c.expires, risingGas(c));
    }

    public static boolean risingGas(BulletConfig c) {
        return c != null && (c == XFactoryFlamer.flame_gas || c == XFactoryFlamer.flame_topaz_gas);
    }

    // MK4 discards AFTER moving when tickCount > expires, so the final sweep is expires + 1.
    public double life() { return (expires + 1) / 20.0; }

    // the demo's gas (and the first stream's) flew 20 b/s and curled up 9 b/s² past 0.12 s: the same curl along the
    // way at any speed (ours is faster: the same rise a block out, sooner)
    static final double SHAPE_SPEED = 20;

    /**
     * Whether NTM fires a gun in this state when its key is held: idle, or between two shots (its cooldown); not while
     * it is being drawn, reloaded or is jammed (Lego fires from IDLE, and a held automatic goes IDLE again on its own).
     */
    static boolean gunReady(com.hbm.items.weapon.sedna.ItemGunBaseNT.GunState state) {
        return state == com.hbm.items.weapon.sedna.ItemGunBaseNT.GunState.IDLE || state == com.hbm.items.weapon.sedna.ItemGunBaseNT.GunState.COOLDOWN;
    }

    public static double gasRise(double seconds, double speed) {
        double t = Math.max(0, seconds * speed / SHAPE_SPEED - 0.12);
        return 4.5 * t * t;
    }

    public static double gasStep(int tick, double speed) {
        return gasRise((tick + 1) / 20.0, speed) - gasRise(tick / 20.0, speed);
    }

    /** Change the swept segment BEFORE NTM tests collisions, not the position after an impact. */
    public static void gasTick(EntityBulletBaseMK4 bullet) {
        if (!risingGas(bullet.config)) return;
        double mult = bullet.config.velocity + bullet.accel;
        if (mult <= 0) return;
        // the level counts the tick before it ticks the bullet: its first move is at tickCount 1, its step 0
        int tick = bullet.tickCount - 1;
        if (tick < 0) return;
        double speed = mult * 20, previous = tick == 0 ? 0 : gasStep(tick - 1, speed);
        bullet.setDeltaMovement(bullet.getDeltaMovement().add(0, (gasStep(tick, speed) - previous) / mult, 0));
    }

    /** Linear interpolation of actual tick endpoints, also used between frames at variable FPS. */
    public Vec3 at(Vec3 origin, Vec3 initialVelocity, double seconds) {
        double ticks = Math.max(0, Math.min(seconds, life())) * 20;
        int n = (int) Math.floor(ticks);
        double f = ticks - n;
        double dy = risingGas ? gasRise(n / 20.0, speed) * (1 - f) + gasRise((n + 1) / 20.0, speed) * f
                : -speed / 20 * gravity * (n * (n - 1) / 2.0 + n * f);
        return origin.add(initialVelocity.scale(ticks / 20)).add(0, dy, 0);
    }

    public Vec3 velocity(Vec3 initialVelocity, double seconds) {
        int tick = (int) Math.floor(Math.max(0, seconds) * 20 + 1e-9);
        return initialVelocity.add(0, risingGas ? gasStep(tick, speed) * 20 : -speed * gravity * tick, 0);
    }
}
