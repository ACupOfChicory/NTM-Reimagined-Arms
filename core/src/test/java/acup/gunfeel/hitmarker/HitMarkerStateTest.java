package acup.gunfeel.hitmarker;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

class HitMarkerStateTest {
    /**
     * What a draw paints, pixel by pixel: each pixel's paints in the order they came (colour, then the direction drawn
     * then). Fills of one pixel or of a row's run paint the same picture: the old filled pixel by pixel in its map's
     * order, the new fills a row's run of one colour at once, row by row (an arc's pixels never overlap one another).
     */
    static final class Drawing implements HitMarkerState.Fill, HitMarkerState.View {
        final java.util.TreeMap<Long, List<Integer>> pixels = new java.util.TreeMap<>();
        int fills;
        final Supplier<Float> direction;
        double yaw, x, z;
        Drawing(Supplier<Float> direction) { this.direction = direction; }
        @Override public float partialTick() { return 0; }
        @Override public double yaw(float pt) { return yaw; }
        @Override public double x(float pt) { return x; }
        @Override public double z(float pt) { return z; }
        @Override public void fill(int x0, int y0, int x1, int y1, int color) {
            fills++;
            for (int y = y0; y < y1; y++) {
                for (int x = x0; x < x1; x++) {
                    List<Integer> p = pixels.computeIfAbsent((long) x << 32 | (y & 0xFFFFFFFFL), k -> new ArrayList<>());
                    p.add(color);
                    p.add(Float.floatToIntBits(direction.get()));
                }
            }
        }
    }

    @Test
    @Timeout(10)
    void receiveDamageDrawAndTickSequencesMatchHead() {
        Random random = new Random(781043);
        double[] positions = {0, -0.0, 0.499999999, 0.5, -0.5, 1, 3, -10, Double.NaN, Double.POSITIVE_INFINITY};
        double[] ages = {0, -1, 0.5, 1, 7, 9, 11, 32.999, 33, 100, Double.NaN};
        Object[] sources = {new Object(), new Object(), new Object(), null};
        for (int run = 0; run < 6; run++) {
            HitMarkerStateOld old = new HitMarkerStateOld();
            HitMarkerState state = new HitMarkerState();
            List<String> log = new ArrayList<>();
            Object lastSource = null;
            HitMarkerStateOld.Vec3 lastFrom = null;
            Drawing a = new Drawing(() -> old.lastDir), b = new Drawing(() -> state.lastDir);
            double[] partial = {0};
            HitMarkerState.Clock clock = () -> { log.add("clock"); return state.tick + partial[0]; };
            for (int i = 0; i < 550; i++) {
                old.pt = partial[0] = ages[random.nextInt(ages.length)];
                int action = random.nextInt(8);
                if (action < 3) {
                    boolean head = random.nextBoolean(), kill = random.nextBoolean(), enabled = random.nextInt(5) != 0;
                    old.receive(new HitMarkerStateOld.Payload(head, kill), enabled);
                    state.count(head, kill);
                    if (enabled) {
                        int sounds = state.receive(head, kill, clock);
                        if ((sounds & HitMarkerState.BODY) != 0) log.add("BODY");
                        if ((sounds & HitMarkerState.HEAD) != 0) log.add("HEAD");
                        if ((sounds & HitMarkerState.KILL) != 0) log.add("KILL");
                    }
                } else if (action < 5) {
                    Object source = sources[random.nextInt(sources.length)];
                    boolean enabled = random.nextInt(5) != 0, hurt = random.nextInt(5) != 0;
                    HitMarkerStateOld.Vec3 from = random.nextInt(8) == 0 ? null : new HitMarkerStateOld.Vec3(
                            positions[random.nextInt(positions.length)], positions[random.nextInt(positions.length)]);
                    double x = positions[random.nextInt(positions.length)], z = positions[random.nextInt(positions.length)];
                    float yaw = random.nextInt(1440) - 720;
                    old.damage(source, enabled, hurt, from, x, z, yaw);
                    if (source != null && source != lastSource) {
                        lastSource = source;
                        if (enabled && hurt && from != null) {
                            double dx = from.x() - x, dz = from.z() - z;
                            if (state.distant(dx, dz)) {
                                state.damage(from.x(), from.z(), clock.now());
                                lastFrom = from;
                                state.direction(yaw, dx, dz);
                            }
                        }
                    }
                } else if (action == 5) {
                    // Paused ticks leave both clocks alone.
                    if (random.nextBoolean()) { old.tick++; state.tick(); }
                } else if (action == 6 && random.nextInt(10) == 0) {
                    old.clear(); state.clear(); lastSource = null;
                } else {
                    double now = state.tick + ages[random.nextInt(ages.length)];
                    double yaw = random.nextInt(1440) - 720;
                    double x = positions[random.nextInt(positions.length)], z = positions[random.nextInt(positions.length)];
                    int cx = random.nextInt(1000), cy = random.nextInt(1000);
                    old.draw(now, cx, cy, yaw, x, z, a);
                    b.yaw = yaw; b.x = x; b.z = z;
                    if (state.hasHurts()) state.indicators(now, cx, cy, b, b);
                    state.marker(now, cx, cy, b);
                    assertEquals(a.pixels, b.pixels, "run " + run + " draw " + i);
                    a.pixels.clear(); b.pixels.clear();
                }
                assertEquals(old.log, log, "run " + run + " event " + i);
                old.log.clear(); log.clear();
                assertEquals(old.marks, state.marks); assertEquals(old.heads, state.heads); assertEquals(old.kills, state.kills);
                assertEquals(old.indicators, state.indicators);
                assertEquals(Float.floatToIntBits(old.firstDir), Float.floatToIntBits(state.firstDir));
                assertEquals(Float.floatToIntBits(old.lastDir), Float.floatToIntBits(state.lastDir));
                assertSame(old.lastFrom, lastFrom);
            }
        }
    }
}
