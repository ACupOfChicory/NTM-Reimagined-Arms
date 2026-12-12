package acup.gunfeel.hitmarker;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// HEAD's receive, damage arithmetic and draw; only the game boundary is supplied by the test.
final class HitMarkerStateOld {
    record Vec3(double x, double z) {
    }
    record Payload(boolean head, boolean kill) {
    }
    private record Hurt(Vec3 from, double at) {
    }
    long tick;
    private HitMarkerLook.Look look;
    private double markAt;
    private long markTick = Long.MIN_VALUE;
    private boolean bodySounded, headSounded, killSounded;
    private final List<Hurt> HURTS = new ArrayList<>();
    Object lastSource;
    int marks, heads, kills, indicators;
    Vec3 lastFrom;
    float firstDir = Float.NaN, lastDir = Float.NaN;
    double pt;
    final List<String> log = new ArrayList<>();
    final Sound BODY = new Sound("BODY"), HEAD = new Sound("HEAD"), KILL = new Sound("KILL");
    final class Sound {
        final String id;
        Sound(String id) { this.id = id; }
        void play() { log.add(id); }
    }
    private double now() { log.add("clock"); return tick + pt; }
    void clear() {
        look = null;
        HURTS.clear();
        lastSource = null;
    }
    void receive(Payload p, boolean enabled) {
        marks++;
        if (p.head()) heads++;
        if (p.kill()) kills++;
        if (!enabled) return;
        if (markTick != tick) {
            markTick = tick;
            bodySounded = headSounded = killSounded = false;
            look = null;
        }
        // this tick's pellets: one mark, the head's over the body's
        if (look == null || p.head()) {
            look = p.head() ? HitMarkerLook.HEAD : HitMarkerLook.BODY;
            markAt = now();
        }
        if (p.head() ? !headSounded : !bodySounded) (p.head() ? HEAD : BODY).play();
        if (p.head()) headSounded = true; else bodySounded = true;
        if (p.kill() && !killSounded) {
            KILL.play();
            killSounded = true;
        }
    }

    void damage(Object source, boolean enabled, boolean hurt, Vec3 from, double x, double z, float yaw) {
        if (source == null || source == lastSource) return;
        lastSource = source;
        if (!enabled || !hurt || from == null) return;
        double dx = from.x - x, dz = from.z - z;
        if (dx * dx + dz * dz < 0.25) return;
        HURTS.add(new Hurt(from, now()));
        indicators++;
        lastFrom = from;
        firstDir = (float) HitMarkerLook.bearing(yaw, dx, dz);
    }

    void draw(double now, int cx, int cy, double yaw, double x, double z, HitMarkerState.Fill g) {
        if (!HURTS.isEmpty()) {
            // several arcs: each pixel once, at the strongest of them
            Map<Long, Integer> px = new HashMap<>();
            HURTS.removeIf(h -> {
                double dir = HitMarkerLook.bearing(yaw, h.from.x - x, h.from.z - z);
                lastDir = (float) dir;
                return !HitMarkerIndicatorOld.indicator(dir, now - h.at, (ix, iy, c) -> px.merge((long) ix << 32 | (iy & 0xFFFFFFFFL), c,
                        (a, b) -> Integer.compareUnsigned(a, b) >= 0 ? a : b));
            });
            px.forEach((k, c) -> {
                int ix = (int) (k >> 32), iy = (int) (long) k;
                g.fill(cx + ix, cy + iy, cx + ix + 1, cy + iy + 1, c);
            });
        }
        HitMarkerLook.Look l = look;
        if (l != null && !HitMarkerLook.marker(l, now - markAt, (ix, iy, c) -> g.fill(cx + ix, cy + iy, cx + ix + 1, cy + iy + 1, c))) look = null;
    }
}
