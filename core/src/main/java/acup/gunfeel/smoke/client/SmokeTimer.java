package acup.gunfeel.smoke.client;

/**
 * Client: the card's own time on the smoke's passes, the bookkeeping (the version writes and reads the timestamps).
 * MARKS timestamps a frame in a ring of FRAMES frames; a frame's are read back the next time round (by then the card is
 * long done with them). 0 before the copies before glass and water, 1 after them, 2 before the copies after them, 3 after
 * those, 4 after the march in front, 5 after the march, 6 after the composite, 7 after the alpha put back. One per
 * client, the render thread's.
 */
public final class SmokeTimer {
    public static final int FRAMES = 8, MARKS = 8;
    private static final int ALL = (1 << MARKS) - 1;

    // per frame of the ring: the marks written
    private final int[] marked = new int[FRAMES];
    private int frame, slot = -1;
    private boolean off;
    /** a frame's timestamps read back, in the card's ticks (the version fills it before {@link #add}) */
    public final long[] at = new long[MARKS];

    /** a frame begins: whether it is timed (measuring, and the card has timestamps) */
    public boolean on(boolean measuring) {
        slot = -1;
        return !off && measuring;
    }

    /** the frame's place in the ring */
    public int next() {
        return frame++ % FRAMES;
    }

    /** whether the ring's frame {@code f} has all its marks written, to be read back */
    public boolean full(int f) {
        return marked[f] == ALL;
    }

    /** the frame read back ({@link #at}): the march's time and the passes' parts, {@code period} ns a tick, into SmokeStats */
    public void add(double period) {
        long[] a = at;
        SmokeStats.add(SmokeStats.GPU_MARCH, (long) ((a[6] - a[3]) * period));
        SmokeStats.cardPart[0] += (long) ((a[1] - a[0]) * period);
        SmokeStats.cardPart[1] += (long) ((a[3] - a[2]) * period);
        SmokeStats.cardPart[2] += (long) ((a[4] - a[3]) * period);
        SmokeStats.cardPart[3] += (long) ((a[5] - a[4]) * period);
        SmokeStats.cardPart[4] += (long) ((a[6] - a[5]) * period);
        SmokeStats.cardPart[5] += (long) ((a[7] - a[6]) * period);
        SmokeStats.cardPartFrames++;
    }

    /** the frame {@code f} is this frame's: its marks anew */
    public void start(int f) {
        marked[f] = 0;
        slot = f;
    }

    /** this frame's place in the ring, -1 when it is not timed */
    public int slot() {
        return slot;
    }

    /** mark {@code k} written */
    public void marked(int k) {
        marked[slot] |= 1 << k;
    }

    /** the card has no timestamps: never timed again */
    public void off() {
        off = true;
        slot = -1;
    }

    /** the frame's last mark written */
    public void end() {
        slot = -1;
    }

    /** what it timed let go (the pool closed) */
    public void reset() {
        java.util.Arrays.fill(marked, 0);
        frame = 0;
        slot = -1;
    }
}
