package acup.gunfeel;

/**
 * The rest of a bullet's tick after a block it lives on after: one it bounced off, or broke and flies on from (a "pass"
 * rule, NTM's own glass). NTM works out the tick's motion before the hit and adds it to the bullet's place after it, so
 * from the block the bullet went on a whole tick (16 blocks) the way it came: into the floor it had bounced off, through
 * whatever stood behind the glass, none of it looked at. Here the bullet stays where the block put it, and what is left
 * of the tick is flown as a tick of its own, only shorter: NTM's own pass again, with its blocks, mobs and water, on the
 * bullet's new way. So the server's bullet goes where the client's tracer does (TracerSteps).
 */
public final class BulletRest {
    /** the most blocks a bullet lives on after in one tick; past them it waits at the last for the next tick */
    public static final int MOST = 16;
    /** less of a tick than this is none: too short a way for the blocks' shapes to tell which side of a face it is on */
    private static final double NONE = 1e-6;

    /** The version's bullet in its tick (mixed into NTM's, so the names are the mod's). */
    public interface Bullet {
        /** NTM's tick: the motion ({@link #share} of it), blocks, mobs, the hit */
        void gunfeel$pass();

        boolean gunfeel$gone();

        /** the stretch just flown ended at a block it lives on after: what is counted by the stretch is counted */
        void gunfeel$stretch();

        /** the age and the way the bullet left the block with, as NTM's tick takes them up (it adds one to the age) */
        void gunfeel$again();

        /**
         * the share of the tick it flies, and with it its speed, went from {@code was} to {@code now}: an NTM whose
         * motion is the speed ({@link BulletMotion#SPEED}) has it changed as well
         */
        default void gunfeel$shared(double was, double now) {
        }

        /** the rest waits for the client's report of it, as a tick does (ClientHitsBase.hold); the age put back */
        boolean gunfeel$waits();
    }

    // the share of the tick the pass under way flies, what was flown before it, what is left after it
    private double share = 1, done, left;
    private boolean met;

    /** the share of the tick the pass under way flies: 1, or what a block left of it (NTM's motionMult takes it) */
    public double share() {
        return share;
    }

    /** the pass under way goes on from a block, not from the tick's start */
    public boolean goesOn() {
        return done > 0;
    }

    /** a rest of the last tick waits to be flown before the next */
    public boolean pending() {
        return left > 0;
    }

    /** the bullet's age, ticks, {@code k} of the way through the pass under way; {@code ticks}: NTM's, this one counted */
    public double age(int ticks, double k) {
        return Math.max(0, ticks - 1) + done + k * share;
    }

    /** a block it lives on after, {@code flown} blocks along the pass's {@code length} */
    public void met(double flown, double length) {
        double k = length > 1e-9 ? Math.clamp(flown / length, 0.0, 1.0) : 1.0;
        left = share * (1 - k);
        if (left < NONE) left = 0;
        met = true;
    }

    /** the pass under way met such a block: the bullet stays there, NTM's motion is not added */
    public boolean stays() {
        return met;
    }

    /** the bullet's tick, or the rest of its last one if that still waits */
    public void tick(Bullet b) {
        if (!pending()) {
            done = 0;
            pass(b);
        }
        for (int i = 0; i < MOST && pending() && !b.gunfeel$gone(); i++) {
            done = 1 - left;
            share(b, left);
            b.gunfeel$again();
            if (b.gunfeel$waits()) {
                share(b, 1);
                return;
            }
            left = 0;
            pass(b);
        }
        left = 0;
        done = 0;
    }

    private void share(Bullet b, double now) {
        if (share == now) return;
        double was = share;
        share = now;
        b.gunfeel$shared(was, now);
    }

    private void pass(Bullet b) {
        met = false;
        try {
            b.gunfeel$pass();
        } finally {
            share(b, 1);
        }
        if (met && !b.gunfeel$gone()) b.gunfeel$stretch();
        met = false;
    }
}
