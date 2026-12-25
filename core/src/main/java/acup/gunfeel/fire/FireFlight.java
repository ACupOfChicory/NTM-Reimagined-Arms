package acup.gunfeel.fire;

import acup.gunfeel.BulletMotion;
import acup.gunfeel.Vec3d;

/**
 * A flamethrower's bullets' flight as NTM's MK4 moves them (FireBulletFlight.of on 26.2 reads it off NTM's bullet
 * config): MK4 moves heading * velocity and falls by gravity * velocity a tick, before or after the move by its NTM
 * (BulletMotion); its air drag is 1. The gas's rise is ours
 * (MixinFlamerGas). Speed in blocks a second, life in ticks.
 *
 * @param ntm whose flight it is, the NTM's the mod runs on unless given
 */
public record FireFlight(double speed, double gravity, double spread, int expires, boolean risingGas, BulletMotion ntm) {
    public FireFlight(double speed, double gravity, double spread, int expires, boolean risingGas) {
        this(speed, gravity, spread, expires, risingGas, BulletMotion.ntm());
    }

    // MK4 discards AFTER moving when tickCount > expires, so the final sweep is expires + 1.
    double life() { return (expires + 1) / 20.0; }

    // the demo's gas (and the first stream's) flew 20 b/s and curled up 9 b/s² past 0.12 s: the same curl along the
    // way at any speed (ours is faster: the same rise a block out, sooner)
    static final double SHAPE_SPEED = 20;

    static double gasRise(double seconds, double speed) {
        double t = Math.max(0, seconds * speed / SHAPE_SPEED - 0.12);
        return 4.5 * t * t;
    }

    static double gasStep(int tick, double speed) {
        return gasRise((tick + 1) / 20.0, speed) - gasRise(tick / 20.0, speed);
    }

    /** Linear interpolation of actual tick endpoints, also used between frames at variable FPS. */
    public Vec3d at(Vec3d origin, Vec3d initialVelocity, double seconds) {
        return at(ntm, origin, initialVelocity, seconds);
    }

    Vec3d at(BulletMotion ntm, Vec3d origin, Vec3d initialVelocity, double seconds) {
        double ticks = Math.max(0, Math.min(seconds, life())) * 20;
        int n = (int) Math.floor(ticks);
        double f = ticks - n;
        double dy = risingGas ? gasRise(n / 20.0, speed) * (1 - f) + gasRise((n + 1) / 20.0, speed) * f
                : -speed / 20 * gravity * (n * (n - 1) / 2.0 + n * f + ntm.fallsBefore() * ticks);
        return origin.add(initialVelocity.scale(ticks / 20)).add(0, dy, 0);
    }

    Vec3d velocity(Vec3d initialVelocity, double seconds) {
        return velocity(ntm, initialVelocity, seconds);
    }

    Vec3d velocity(BulletMotion ntm, Vec3d initialVelocity, double seconds) {
        int tick = (int) Math.floor(Math.max(0, seconds) * 20 + 1e-9);
        return initialVelocity.add(0, risingGas ? gasStep(tick, speed) * 20 : -speed * gravity * (tick + ntm.fallsBefore()), 0);
    }
}
