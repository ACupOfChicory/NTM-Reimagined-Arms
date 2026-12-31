package acup.ntmarms.guard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import acup.ntmarms.Vec3d;

/**
 * Where the one hit was. An honest shooter of a slow connection, whose client draws a moving target as the game does,
 * hits it where the server remembers it; one hit where it never was, or was too long ago, is refused.
 */
class SightTest {
    static final Object WORLD = "world", OTHER = "other world";
    static final int TARGET = 7, SHOOTER = 1;

    static Body man(double x, double y, double z) {
        return new Body(x - 0.3, y, z - 0.3, x + 0.3, y + 1.8, z + 0.3, Body.HAND);
    }

    static Vec3d chest(double x) {
        return new Vec3d(x, 1.2, 0);
    }

    static boolean was(Places places, Body now, Vec3d p, long t, int ping, int most) {
        return places.was(TARGET, WORLD, now, p, t, ping, most, 0.25);
    }

    static void tick(Places places, long t, Object world, Body body) {
        places.begin(world, t);
        if (body != null) places.put(TARGET, body);
        places.end();
    }

    @Test
    void onlyAsFarBackAsTheShooterSees() {
        Places places = new Places();
        // half a block a tick along x, for three seconds
        for (int i = 0; i <= 60; i++) tick(places, i * 50, WORLD, man(i * 0.5, 0, 0));
        Body now = man(30, 0, 0);
        // 100 of ping, 250 to spare and 5 ticks: 12 ticks, 6 blocks; a body reaches 1.25 past its middle
        assertTrue(was(places, now, chest(30 - 6 - 1.2), 3000, 100, 1000));
        assertFalse(was(places, now, chest(30 - 6 - 1.3), 3000, 100, 1000));
        assertFalse(was(places, now, chest(30 + 1.3), 3000, 100, 1000), "not where it has not been yet");
        // however slow a connection: a second, 10 blocks
        assertTrue(was(places, now, chest(30 - 10 - 1.2), 3000, 5000, 1000));
        assertFalse(was(places, now, chest(30 - 10 - 1.3), 3000, 5000, 1000));
        assertFalse(was(places, now, chest(30 - 1.3), 3000, 5000, 0), "nothing back: where it is");
        // and beside its way at no time
        for (int x = 0; x < 40; x++) assertFalse(was(places, now, new Vec3d(x, 1.2, 1.3), 3000, 5000, 1000));
    }

    @Test
    void betweenTwoTicksButNotOverATeleport() {
        Places places = new Places();
        tick(places, 0, WORLD, man(0, 0, 0));
        tick(places, 50, WORLD, man(7, 0, 0));
        assertTrue(was(places, man(7, 0, 0), chest(3.5), 60, 50, 1000), "a fast car's way");
        tick(places, 100, WORLD, man(47, 0, 0));
        Body now = man(47, 0, 0);
        assertTrue(was(places, now, chest(7), 110, 50, 1000), "still seen where it left from");
        assertTrue(was(places, now, chest(47), 110, 50, 1000));
        for (int x = 9; x < 45; x++) assertFalse(was(places, now, chest(x), 110, 50, 1000), "at " + x);
        // to another world and back: none of the old places
        tick(places, 150, OTHER, man(300, 0, 0));
        tick(places, 200, WORLD, man(100, 0, 0));
        assertFalse(was(places, man(100, 0, 0), chest(47), 210, 50, 1000));
        assertFalse(was(places, man(100, 0, 0), chest(300), 210, 50, 1000));
    }

    @Test
    void aHangOfTheServerIsNotTimeToWalkAwayIn() {
        Places places = new Places();
        for (int i = 0; i <= 20; i++) tick(places, i * 50, WORLD, man(i * 0.5, 0, 0));
        // the server hung for five seconds, then ticked on
        tick(places, 6000, WORLD, man(10.5, 0, 0));
        assertTrue(was(places, man(10.5, 0, 0), chest(8.5), 6010, 50, 1000), "four ticks back");
        assertFalse(was(places, man(10.5, 0, 0), chest(1), 6010, 50, 1000));
    }

    @Test
    void theGoneAreForgotten() {
        Places places = new Places();
        tick(places, 0, WORLD, man(0, 0, 0));
        tick(places, 0, OTHER, null);
        assertEquals(1, places.size(), "another world's tick is not its own");
        tick(places, 50, WORLD, null);
        assertEquals(0, places.size());
        assertTrue(was(places, man(5, 0, 0), chest(5), 60, 50, 1000), "one not remembered is where it is now");
        assertFalse(was(places, man(5, 0, 0), chest(0), 60, 50, 1000));
    }

    @Test
    void theReportsDelayIsTheMiddleOfTheLastEight() {
        ReportDelay d = new ReportDelay();
        assertEquals(80, d.get(80), "none yet: the game's ping");
        for (int i = 0; i < 100; i++) d.add(500);
        for (int ms : new int[] { 100, 110, 90, 3000, 105, 95, 100, 2000 }) d.add(ms);
        assertEquals(105, d.get(0));
    }

    @Test
    void theBodiesAreTheModels() {
        assertEquals(0.85, Body.mob("minecraft:zombie", false, 1, 1, 0.6, 1.95, false), 0.01);
        assertEquals(Body.LYING, Body.mob("minecraft:zombie", false, 1, 1, 0.6, 1.95, true), 1e-9);
        assertEquals(1.5, Body.mob("some:mob", false, 1, 1, 0.6, 1.8, false), 1e-9);
        assertEquals(6, Body.mob("some:giant", false, 1, 1, 8, 12, false), 1e-9);
        double whale = Body.mob("naturalist:whale", false, 1, 1, 4, 3, false);
        assertTrue(whale > 5 && whale < 7, "a whale is longer than its box: " + whale);
        assertTrue(Body.mob("naturalist:whale", true, 1, 0.5, 2, 1.5, false) < whale * 0.6, "a young one is smaller");
        assertEquals(Body.HAND, Body.player(false));
        assertEquals(Body.LYING, Body.player(true));
    }

    // ---------------------------------------------------------------- an honest client

    /** a target's step in a tick of 50 ms */
    interface Walk {
        Vec3d at(double ms);
    }

    static Walk walk(Random r, int kind) {
        double a = r.nextDouble() * 10, turn = 300 + r.nextDouble() * 1500;
        return switch (kind) {
            // a sprinter dodging from side to side, jumping
            case 0 -> t -> new Vec3d(t / 50 * 0.28, Math.abs(Math.sin(t / 190 + a)) * 1.25, Math.sin(t / turn + a) * turn / 50 * 0.2);
            // round in circles at a car's speed
            case 1 -> t -> new Vec3d(Math.cos(t / 1000 + a) * 20, 0, Math.sin(t / 1000 + a) * 20);
            // a train, a lift, elytra: 1.7 blocks a tick
            default -> t -> new Vec3d(t / 50 * 1.5, t / 50 * 0.8, 0);
        };
    }

    // what came to the client: the place, when
    private record Told(double at, Vec3d p) {
    }

    static int moved;
    static double farthest;

    /** hits refused of {@code hits}; ping there and back, its swing (ms), the server's tick (ms) */
    static int refused(int hits, int ping, int swing, int tick, int kind, long seed) {
        Random r = new Random(seed);
        Sight sight = new Sight();
        GuardSettings guard = GuardSettings.DEFAULTS;
        Walk walk = walk(r, kind);
        int every = kind == 0 ? 2 : 3, no = 0, done = 0;
        ArrayDeque<Told> sent = new ArrayDeque<>();
        // reports on their way: when they come, the shot's time, the point
        record Report(double at, long told, Vec3d p, Vec3d feet) {
        }
        List<Report> reports = new ArrayList<>();
        double lastDown = 0, lastUp = 0, client = r.nextDouble() * 50;
        Vec3d drawn = walk.at(0), before = drawn, goal = drawn;
        int steps = 0;
        for (int n = 0; done < hits; n++) {
            double t = n * (double) tick;
            // the client's ticks up to now: the place it was told, gone to over three
            while (client <= t) {
                while (!sent.isEmpty() && sent.peek().at <= client) {
                    goal = sent.poll().p;
                    steps = 3;
                }
                before = drawn;
                if (steps > 0) {
                    drawn = drawn.add((goal.x() - drawn.x()) / steps, (goal.y() - drawn.y()) / steps, (goal.z() - drawn.z()) / steps);
                    steps--;
                }
                if (client > 3000 && r.nextInt(3) == 0) {
                    // a bullet met it in a frame since the last tick
                    double k = r.nextDouble();
                    Vec3d feet = before.add((drawn.x() - before.x()) * k, (drawn.y() - before.y()) * k, (drawn.z() - before.z()) * k);
                    Vec3d p = feet.add((r.nextDouble() - 0.5) * 1.2, r.nextDouble() * 1.8, (r.nextDouble() - 0.5) * 1.2);
                    lastUp = Math.max(lastUp, client + ping / 2.0 + (r.nextDouble() - 0.5) * swing);
                    // the bullet's first report comes with its first tick, so the delay is the ping and a tick, whatever the hit's age
                    reports.add(new Report(lastUp, (long) (lastUp - ping - r.nextDouble() * 50), p, feet));
                }
                client += 50;
            }
            // the packets come in before the tick
            Vec3d p = walk.at(t);
            Body last = man(walk.at(t - tick).x(), walk.at(t - tick).y(), walk.at(t - tick).z());
            for (var it = reports.iterator(); it.hasNext();) {
                Report q = it.next();
                if (q.at > t) continue;
                it.remove();
                sight.reported(SHOOTER, q.told, (long) t);
                done++;
                if (!sight.saw(SHOOTER, 0, TARGET, WORLD, last, q.p, (long) t, guard)) no++;
                // the pose sent with it, drawn there, is put back by what is over the margin
                double off = Math.sqrt(sight.stood(SHOOTER, 0, TARGET, WORLD, last, q.feet, (long) t, guard).subtract(q.feet).lengthSqr());
                if (off > guard.targetMargin()) moved++;
                farthest = Math.max(farthest, off - guard.targetMargin());
            }
            sight.places.begin(WORLD, (long) t);
            sight.places.put(TARGET, man(p.x(), p.y(), p.z()));
            sight.places.end();
            if (n % every == 0) {
                lastDown = Math.max(lastDown, t + ping / 2.0 + (r.nextDouble() - 0.5) * swing);
                sent.add(new Told(lastDown, p));
            }
        }
        return no;
    }

    @Test
    void anHonestShooterOfASlowConnectionIsBelieved() {
        int hits = 6000;
        StringBuilder all = new StringBuilder("SightTest: false refusals of " + hits + " (on foot, a car, a train)\n");
        List<String> bad = new ArrayList<>();
        for (int[] c : new int[][] { { 0, 0, 50, 6 }, { 50, 0, 50, 6 }, { 150, 0, 50, 6 }, { 150, 100, 50, 6 }, { 300, 0, 50, 30 }, { 300, 200, 50, 30 },
                { 50, 0, 100, 60 }, { 150, 0, 100, 60 }, { 300, 0, 100, 60 } }) {
            all.append("  ping " + c[0] + " swing " + c[1] + " tick " + c[2] + ":");
            for (int kind = 0; kind < 3; kind++) {
                moved = 0;
                farthest = 0;
                int no = refused(hits, c[0], c[1], c[2], kind, 1000 + kind);
                all.append(String.format(java.util.Locale.ROOT, " %d (poses put back %d, by %.2f)", no, moved, Math.max(0, farthest)));
                // a dodging one's by a finger while the delay is even
                if (c[1] == 0 && c[2] == 50 && farthest > 0.05) bad.add("ping " + c[0] + " kind " + kind + ": a pose put " + farthest + " aside");
                if (no > c[3]) bad.add("ping " + c[0] + " swing " + c[1] + " tick " + c[2] + " kind " + kind + ": " + no + " > " + c[3]);
            }
            all.append("\n");
        }
        System.out.print(all);
        assertEquals(List.of(), bad);
    }
}
