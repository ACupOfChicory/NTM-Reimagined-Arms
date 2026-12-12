package acup.gunfeel.hitmarker;

import java.util.ArrayList;
import java.util.List;

// The client's ticks, marks and damage arcs. Sound decisions are BODY or HEAD followed by KILL, once per tick.
public final class HitMarkerState {
    public static final int BODY = 1, HEAD = 2, KILL = 4;
    private record Hurt(double x, double z, double at) {
    }

    // the client's game ticks (not counting while paused) and this frame's partial tick
    public long tick;
    private HitMarkerLook.Look look;
    private double markAt;
    private long markTick = Long.MIN_VALUE;
    // what this tick's hits have sounded already
    private boolean bodySounded, headSounded, killSounded;
    private final List<Hurt> HURTS = new ArrayList<>();
    // the stand: marks shown (packets), on the head, kills; indicators and their directions in degrees
    public int marks, heads, kills, indicators;
    public float firstDir = Float.NaN, lastDir = Float.NaN;

    public interface Clock {
        double now();
    }

    public interface Fill {
        void fill(int x0, int y0, int x1, int y1, int color);
        default void direction(float dir) {
        }
    }

    public interface View {
        float partialTick();
        double yaw(float pt);
        double x(float pt);
        double z(float pt);
    }

    public void clear() {
        look = null;
        HURTS.clear();
    }

    public void tick() {
        tick++;
    }

    public void count(boolean head, boolean kill) {
        marks++;
        if (head) heads++;
        if (kill) kills++;
    }

    public int receive(boolean head, boolean kill, Clock clock) {
        if (markTick != tick) {
            markTick = tick;
            bodySounded = headSounded = killSounded = false;
            look = null;
        }
        // this tick's pellets: one mark, the head's over the body's
        if (look == null || head) {
            look = head ? HitMarkerLook.HEAD : HitMarkerLook.BODY;
            markAt = clock.now();
        }
        int sounds = 0;
        if (head ? !headSounded : !bodySounded) sounds |= head ? HEAD : BODY;
        if (head) headSounded = true; else bodySounded = true;
        if (kill && !killSounded) {
            sounds |= KILL;
            killSounded = true;
        }
        return sounds;
    }

    public boolean distant(double dx, double dz) {
        return !(dx * dx + dz * dz < 0.25);
    }

    public void damage(double x, double z, double now) {
        HURTS.add(new Hurt(x, z, now));
        indicators++;
    }

    public void direction(double yaw, double dx, double dz) {
        firstDir = (float) HitMarkerLook.bearing(yaw, dx, dz);
    }

    public boolean hasHurts() {
        return !HURTS.isEmpty();
    }

    // the arcs' pixels, each at the strongest of them (0: none), in the indicator's square row by row; empty between frames
    private static final int R = HitMarkerLook.INDICATOR_R, SIDE = 2 * R;
    private final int[] arcs = new int[SIDE * SIDE];
    private final HitMarkerLook.Pixel toArcs = (ix, iy, c) -> {
        int k = (iy + R) * SIDE + ix + R;
        if (Integer.compareUnsigned(c, arcs[k]) > 0) arcs[k] = c;
    };

    public void indicators(double now, int cx, int cy, View view, Fill g) {
        // several arcs: each pixel once, at the strongest of them
        float pt = view.partialTick();
        double yaw = view.yaw(pt), x = view.x(pt), z = view.z(pt);
        HURTS.removeIf(h -> {
            double dir = HitMarkerLook.bearing(yaw, h.x - x, h.z - z);
            lastDir = (float) dir;
            g.direction(lastDir);
            return !HitMarkerLook.indicator(dir, now - h.at, toArcs);
        });
        // a row's run of pixels of one colour filled at once: the same pixels, fewer fills
        for (int iy = 0, k = 0; iy < SIDE; iy++, k += SIDE) {
            for (int ix = 0; ix < SIDE;) {
                int c = arcs[k + ix];
                if (c == 0) {
                    ix++;
                    continue;
                }
                int e = ix + 1;
                while (e < SIDE && arcs[k + e] == c) e++;
                g.fill(cx + ix - R, cy + iy - R, cx + e - R, cy + iy - R + 1, c);
                java.util.Arrays.fill(arcs, k + ix, k + e, 0);
                ix = e;
            }
        }
    }

    public void marker(double now, int cx, int cy, Fill g) {
        HitMarkerLook.Look l = look;
        if (l != null && !HitMarkerLook.marker(l, now - markAt, (ix, iy, c) -> g.fill(cx + ix, cy + iy, cx + ix + 1, cy + iy + 1, c))) look = null;
    }
}
