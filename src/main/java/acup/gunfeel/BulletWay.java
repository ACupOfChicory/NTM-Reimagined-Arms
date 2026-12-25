package acup.gunfeel;

import com.hbm.entity.projectile.BulletBaseMK4Entity;

import net.minecraft.world.phys.Vec3;

/**
 * The way and the speed of NTM's bullet entity, for all of the mod that reads or sets them: its motion is a heading on
 * one NTM and blocks a tick on the other ({@link BulletMotion}). Not for reading the motion as a direction only: that
 * is the same on both.
 */
public final class BulletWay {
    private BulletWay() {
    }

    /** the bullet's speed with all that changes it, mixed in by MixinBulletServer */
    public interface Speed {
        double gunfeel$perTick();

        /** where the stretch it flies started: the tick's start, or the block it went on from */
        Vec3 gunfeel$tickStart();
    }

    /** blocks a tick: NTM's velocity with the mod's bulletSpeed, the share of a tick, water; 1 for one that sinks */
    public static double speed(BulletBaseMK4Entity b) {
        return ((Speed) b).gunfeel$perTick();
    }

    /** where its next tick takes it, before NTM's gravity on an NTM that has the fall first */
    public static Vec3 perTick(BulletBaseMK4Entity b) {
        Vec3 motion = b.getDeltaMovement();
        return BulletMotion.ntm() == BulletMotion.SPEED ? motion : motion.scale(speed(b));
    }

    /** its heading, about one long (a homing one's, a lob's: as NTM has made it) */
    public static Vec3 heading(BulletBaseMK4Entity b) {
        //? if >=26 {
        // NTM's own: it also keeps the heading of a bullet that stands still. None without a config (a client's bullet
        // before its first tick)
        return b.config == null ? b.getDeltaMovement().normalize() : b.getFlightDirection();
        //?} else {
        /*return b.getDeltaMovement();
        *///?}
    }

    /** gives it this heading at the speed it has */
    public static void heading(BulletBaseMK4Entity b, Vec3 heading) {
        //? if >=26 {
        b.setFlightDirection(heading);
        //?} else {
        /*b.setDeltaMovement(heading);
        *///?}
    }

    /** {@code change} changes its speed (water, the share of a tick): its heading stays */
    public static void change(BulletBaseMK4Entity b, Runnable change) {
        //? if >=26 {
        Vec3 heading = b.config == null ? null : b.getFlightDirection();
        change.run();
        if (heading != null) b.setFlightDirection(heading);
        //?} else {
        /*change.run();
        *///?}
    }
}
