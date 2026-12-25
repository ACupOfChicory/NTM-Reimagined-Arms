package acup.gunfeel;

import acup.gunfeel.host.NtmFeature;

/**
 * What the motion of NTM's bullet (its MK4 entity) is, and when it falls. NTM changed both at once:
 * <ul>
 * <li>{@link #HEADING}, up to NEXT 1.0.3, and on DE and 1.7.10: a heading about one long, which the tick multiplies by
 * the bullet's speed; the bullet moves first and falls after;
 * <li>{@link #SPEED}, from NEXT 1.0.5: blocks a tick; the bullet falls first and moves after, so in n ticks it has
 * fallen n(n + 1)/2 steps and not n(n - 1)/2.
 * </ul>
 * All of the mod's code that reads or sets a bullet's motion goes through here, so no place has to know which NTM it
 * runs on. {@code mult} is always the bullet's speed, blocks a tick, all that changes it in (the mod's bulletSpeed, the
 * share of a tick, water). MK4 bullets keep all their speed in the air (NTM's drag of 1): the falls here count on it.
 */
public enum BulletMotion {
    HEADING, SPEED;

    // found once, the first time it is asked for: not while an enum of its own is being made
    private static final class Here {
        static final BulletMotion NTM = CoreServices.ntm(NtmFeature.BULLET_SPEED) ? SPEED : HEADING;
    }

    /** the NTM's the mod runs on; {@link #HEADING} without a version */
    public static BulletMotion ntm() {
        return Here.NTM;
    }

    /** blocks a tick along an axis, of the entity's motion along it */
    public double perTick(double motion, double mult) {
        return this == SPEED ? motion : motion * mult;
    }

    /** blocks a tick, of the entity's motion */
    public Vec3d perTick(Vec3d motion, double mult) {
        return this == SPEED ? motion : motion.scale(mult);
    }

    /** the entity's motion for this heading */
    public Vec3d motion(Vec3d heading, double mult) {
        return this == SPEED ? heading.scale(mult) : heading;
    }

    /**
     * The heading, about one long, of the entity's motion; {@code last} for a bullet that stands still, whose motion
     * tells nothing (a rocket leaves the tube at no speed).
     */
    public Vec3d heading(Vec3d motion, double mult, Vec3d last) {
        if (this == HEADING) return motion;
        return mult == 0 ? last : motion.scale(1 / mult);
    }

    /**
     * The entity's motion once the bullet's speed has gone from {@code was} to {@code now}, its heading kept. Whatever
     * changes the speed has to set this: under {@link #SPEED} the motion left as it was would be read as another
     * heading, longer or shorter, and the bullet would keep its old speed.
     */
    public Vec3d changed(Vec3d motion, double was, double now, Vec3d last) {
        return was == now ? motion : motion(heading(motion, was, last), now);
    }

    /**
     * The upward speed of the bullet's next move, of the one it has between two ticks; {@code fall} is what a tick takes
     * off it, in the same unit. From there on a flight is the same under both: move, take the fall off, move.
     */
    public double nextMove(double up, double fall) {
        return up - fallsBefore() * fall;
    }

    /** the falls a bullet has behind it on its first move */
    public int fallsBefore() {
        return this == SPEED ? 1 : 0;
    }
}
