package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * K7: the client's tracer list, the server's stop and the hole queue (TracerShots, HoleQueue) against the frozen 26.2
 * bodies of Tracers (stop, handle's tail, clear, submit's loop, waterFx, makePending, makeFragments, fragmentHit) on
 * the same fakes: random sequences of shots, stops, frames, holes waiting and made, the journals of what the game is
 * asked and every shot's state compared after each step.
 */
class TracerShotsSameTest {
    static final Object A = "A", B = "B";

    @BeforeEach
    @AfterEach
    void clean() {
        HoleDecals.HOLES.clear();
    }

    static final class P {
        final double x, y, z;

        P(double x, double y, double z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        double lengthSqr() {
            return x * x + y * y + z * z;
        }

        @Override
        public String toString() {
            return x + "," + y + "," + z;
        }
    }

    static final class Shot {
        int serial, id, bounces;
        double born, rootBorn, checked, end = Double.NaN, confirmedEnd = Double.NaN;
        long lifeTicks;
        double speed;
        boolean drawn, struck, gone, reports;
        P v, stopPoint;
        ArrayList<Object[]> waterFx;

        String state() {
            return serial + ":" + id + " " + born + " " + rootBorn + " " + checked + " " + end + " " + confirmedEnd + " " + struck
                    + " " + gone + " " + stopPoint + " " + (waterFx == null ? "-" : waterFx.size());
        }
    }

    record Pending(Object level, int shot, P at, int n) {
    }

    record Frag(Object level, boolean fx, int n) {
    }

    record Hole(int shot, P hit, P pos) {
    }

    static HoleDecal decal(Hole host) {
        return new HoleDecal(0.5, 0.5, 0, 2, -1, 0, 0, 0, 0, 0.2F, new double[] {0, 1, 0, 1}, 0, 0, 0, 0, null, Double.NaN, false, false,
                null, false, false, false, false, host);
    }

    // what the game does, the same for both sides: the journal of calls, the clock, the shots made
    abstract static class World {
        final StringBuilder log = new StringBuilder();
        final Random clock;
        final List<Shot> all = new ArrayList<>();
        boolean holes = true, tracers = true, testLog;
        long nanos;
        int firstLive;

        World(long seed) {
            clock = new Random(seed);
        }

        void j(Object... parts) {
            for (Object p : parts) log.append(p).append(' ');
            log.append('\n');
        }

        long nanos() {
            nanos += clock.nextInt(1_500_000);
            j("nanos", nanos);
            return nanos;
        }

        Shot shot(int id, double born, double rootBorn, long life, double speed, boolean drawn, boolean reports, P v, double[] water) {
            Shot s = new Shot();
            s.serial = all.size();
            s.id = id;
            s.born = born;
            s.rootBorn = rootBorn;
            s.lifeTicks = life;
            s.speed = speed;
            s.drawn = drawn;
            s.reports = reports;
            s.v = v;
            if (water != null) {
                s.waterFx = new ArrayList<>();
                for (int i = 0; i < water.length; i++) s.waterFx.add(new Object[] {water[i], "w" + i});
            }
            all.add(s);
            return s;
        }

        // TracerFlight.fly over TracerSteps: tests the path up to t; may end it, may begin a piece (a bounce)
        void fly(Shot s, Object level, double t) {
            j("fly", s.serial, level, t);
            s.checked = Math.max(s.checked, t);
            int h = (s.serial * 31 + (int) Math.floor(t * 4)) * 0x9E3779B1;
            h ^= h >>> 15;
            if (Double.isNaN(s.end) && Math.floorMod(h, 9) == 0) s.end = t * 0.75;
            if (s.bounces < 2 && Math.floorMod(h, 13) == 1) {
                s.bounces++;
                Shot b = shot(s.id, s.born + t * 0.5, s.rootBorn, s.lifeTicks, s.speed, s.drawn, s.reports, s.v, null);
                j("bounce", b.serial);
                bounce(b);
            }
        }

        abstract void bounce(Shot s);

        void strike(Shot s) {
            j("strike", s.serial, s.end, s.confirmedEnd);
        }

        void lifeEnded(Shot s) {
            if (testLog) j("log end", s.serial);
            if (s.reports) j("tested", s.serial);
        }

        void make(Pending p) {
            j("make", p.n);
            nanos += clock.nextInt(2_000_000);
            if (p.n % 3 != 0) holeDecals().addLast(decal(new Hole(p.shot, p.n % 2 == 0 ? p.at : null, p.at)));
        }

        abstract ArrayDeque<HoleDecal> holeDecals();

        String state() {
            StringBuilder b = new StringBuilder();
            // the shots gone before this step no longer change
            for (int i = firstLive; i < all.size(); i++) b.append(all.get(i).state()).append('\n');
            while (firstLive < all.size() && all.get(firstLive).gone) firstLive++;
            for (HoleDecal d : holeDecals()) {
                Hole h = (Hole) d.host;
                b.append("hole ").append(h.shot).append(' ').append(h.pos).append('\n');
            }
            return b.toString();
        }

        // the ops: the same calls on both sides
        abstract void add(Shot s);
        abstract void stop(int shot, double age, P point);
        abstract void frame(Object level, double tickNow, double frameTicks, float length, boolean draw);
        abstract void clear();
        abstract void addPending(Pending p);
        abstract void fragmentHit(Frag f);
        abstract void makeHoles(Object now);
        abstract void clearPending();
        abstract void clearFragments();
        abstract String queues();
    }

    /** the frozen 26.2 bodies, transcribed onto the fakes */
    static final class Old extends World {
        final List<Shot> SHOTS = new ArrayList<>();
        final LinkedHashMap<Integer, Shot> RECENT_SHOTS = new LinkedHashMap<>();
        final List<Shot> BOUNCED = new ArrayList<>();
        final ArrayDeque<Pending> PENDING = new ArrayDeque<>();
        final ArrayDeque<Frag> FRAG = new ArrayDeque<>();
        final ArrayDeque<HoleDecal> HOLES = new ArrayDeque<>();
        static final long HOLE_BUDGET_NS = 3_000_000L;
        static final int FRAG_QUEUE_MAX = 240;

        Old(long seed) {
            super(seed);
        }

        @Override void bounce(Shot s) { BOUNCED.add(s); }
        @Override ArrayDeque<HoleDecal> holeDecals() { return HOLES; }

        @Override
        void add(Shot s) {
            SHOTS.add(s);
            RECENT_SHOTS.put(s.id, s);
            if (RECENT_SHOTS.size() > 512) RECENT_SHOTS.remove(RECENT_SHOTS.keySet().iterator().next());
            if (SHOTS.size() > 512) SHOTS.remove(0).gone = true;
        }

        @Override
        void stop(int packetShot, double packetAge, P packetPoint) {
            if (!Double.isFinite(packetAge) || packetAge < 0 || !Double.isFinite(packetPoint.lengthSqr())) return;
            List<Shot> pieces = new ArrayList<>();
            for (var s : SHOTS) if (s.id == packetShot) pieces.add(s);
            double[] starts = new double[pieces.size()];
            for (int i = 0; i < starts.length; i++) starts[i] = pieces.get(i).born - pieces.get(i).rootBorn;
            int found = TracerStops.piece(starts, packetAge);
            var recent = found >= 0 ? pieces.get(found) : RECENT_SHOTS.get(packetShot);
            if (recent != null) {
                P sp = packetPoint;
                PENDING.removeIf(p -> p.shot() == packetShot && past(p.at(), sp, recent.v));
                HOLES.removeIf(d -> {
                    Hole h = (Hole) d.host;
                    return h.shot() == packetShot && past(h.hit() == null ? h.pos() : h.hit(), sp, recent.v);
                });
            }
            if (recent != null) for (var shot : pieces) if (found < 0 || shot.born > recent.born) {
                shot.confirmedEnd = 0;
                shot.end = 0;
                shot.struck = true;
            }
            for (var shot : SHOTS) if (shot.id == packetShot && (recent == null || shot.born == recent.born)) {
                shot.confirmedEnd = TracerFlight.confirmedEnd(packetAge, shot.born, shot.rootBorn);
                shot.end = TracerFlight.endAtStop(shot.checked, shot.confirmedEnd);
                shot.stopPoint = packetPoint;
                strike(shot);
            }
        }

        private static boolean past(P p, P stop, P v) {
            return TracerFlight.past(p.x, p.y, p.z, stop.x, stop.y, stop.z, v.x, v.y, v.z);
        }

        @Override
        void frame(Object level, double tickNow, double frameTicks, float tracerLength, boolean streaks) {
            BOUNCED.clear();
            Iterator<Shot> it = SHOTS.iterator();
            while (it.hasNext()) {
                Shot s = it.next();
                double t = Math.max(0, tickNow - s.born);
                fly(s, level, Math.min(t, s.lifeTicks));
                if (s.waterFx != null) waterFx(s, level, t);
                var segment = TracerGeometry.segment(t, s.end, s.lifeTicks, tracerLength, s.speed, frameTicks);
                double head = segment.head(), tail = segment.tail();
                boolean expired = segment.expired();
                j("segment", t, expired);
                if (expired) {
                    if (testLog && Double.isNaN(s.end)) j("log end", s.serial);
                    if (s.reports && Double.isNaN(s.end)) j("tested", s.serial);
                    s.gone = true;
                    it.remove();
                    continue;
                }
                if (Double.isNaN(s.end) || head < s.end - 1e-6) j("flying", level, s.serial, head);
                if (!streaks || !tracers || !s.drawn || !segment.visible()) continue;
                j("ribbon", s.serial, head, tail);
            }
            SHOTS.addAll(BOUNCED);
            for (var bounced : BOUNCED) RECENT_SHOTS.put(bounced.id, bounced);
            BOUNCED.clear();
        }

        private void waterFx(Shot s, Object level, double t) {
            double upTo = Double.isNaN(s.end) ? t : Math.min(t, s.end);
            var it = s.waterFx.iterator();
            while (it.hasNext()) {
                Object[] q = it.next();
                if ((double) q[0] > upTo + 1e-9) continue;
                it.remove();
                j("water", level, s.serial, q[1]);
            }
        }

        @Override
        void clear() {
            for (Shot s : SHOTS) s.gone = true;
            SHOTS.clear();
            RECENT_SHOTS.clear();
        }

        @Override void addPending(Pending p) { PENDING.addLast(p); }

        @Override
        void fragmentHit(Frag f) {
            if (FRAG.size() >= FRAG_QUEUE_MAX) return;
            if (holes || f.fx()) FRAG.addLast(f);
        }

        private void makeFragments(long from, Object now) {
            int made = 0;
            while (!FRAG.isEmpty() && (made == 0 || nanos() - from < HOLE_BUDGET_NS)) {
                Frag f = FRAG.pollFirst();
                if (f.level() != now) continue;
                if (holes) {
                    j("fragment hole", f.n());
                    nanos += clock.nextInt(500_000);
                }
                if (f.fx()) j("fragment fx", f.n());
                made++;
            }
        }

        @Override
        void makeHoles(Object now) {
            long from = nanos();
            int made = 0;
            makeFragments(from, now);
            while (!PENDING.isEmpty() && (made == 0 || nanos() - from < HOLE_BUDGET_NS)) {
                Pending p = PENDING.pollFirst();
                if (p.level() != now || !holes) continue;
                make(p);
                made++;
            }
        }

        @Override void clearPending() { PENDING.clear(); }
        @Override void clearFragments() { FRAG.clear(); }

        @Override
        String queues() {
            return SHOTS.size() + " " + PENDING + " " + FRAG.size();
        }
    }

    /** TracerShots and HoleQueue over the same fakes */
    static final class New extends World {
        final HoleQueue<Object, Pending, Frag> queue = new HoleQueue<>(new HoleQueue.Staff<>() {
            public long nanos() { return New.this.nanos(); }
            public boolean holes() { return holes; }
            public Object level(Pending p) { return p.level(); }
            public Object fragmentLevel(Frag f) { return f.level(); }
            public boolean fx(Frag f) { return f.fx(); }
            public void make(Pending p) { New.this.make(p); }
            public void makeFragment(Frag f) {
                j("fragment hole", f.n());
                nanos += clock.nextInt(500_000);
            }
            public void fragmentFx(Frag f) { j("fragment fx", f.n()); }
        });
        final TracerShots<Object, Shot, P, Pending> shots = new TracerShots<>(new TracerShots.Staff<>() {
            public int id(Shot s) { return s.id; }
            public double born(Shot s) { return s.born; }
            public double rootBorn(Shot s) { return s.rootBorn; }
            public double checked(Shot s) { return s.checked; }
            public double end(Shot s) { return s.end; }
            public long lifeTicks(Shot s) { return s.lifeTicks; }
            public double speed(Shot s) { return s.speed; }
            public boolean drawn(Shot s) { return s.drawn; }
            public P v(Shot s) { return s.v; }
            public ArrayList<Object[]> waterEvents(Shot s) { return s.waterFx; }
            public void end(Shot s, double value) { s.end = value; }
            public void confirmedEnd(Shot s, double value) { s.confirmedEnd = value; }
            public void stopPoint(Shot s, P point) { s.stopPoint = point; }
            public void struck(Shot s, boolean value) { s.struck = value; }
            public void gone(Shot s) { s.gone = true; }
            public double x(P p) { return p.x; }
            public double y(P p) { return p.y; }
            public double z(P p) { return p.z; }
            public int shot(Pending p) { return p.shot(); }
            public P at(Pending p) { return p.at(); }
            public int holeShot(Object host) { return ((Hole) host).shot(); }
            public P holeAt(Object host) { Hole h = (Hole) host; return h.hit() == null ? h.pos() : h.hit(); }
            public void fly(Shot s, Object level, double t) { New.this.fly(s, level, t); }
            public void waterEvent(Object level, Shot s, Object event) { j("water", level, s.serial, event); }
            public void segment(double t, boolean expired) { j("segment", t, expired); }
            public void lifeEnded(Shot s) { New.this.lifeEnded(s); }
            public void flying(Object level, Shot s, double head) { j("flying", level, s.serial, head); }
            public boolean tracers() { return tracers; }
            public void ribbon(Shot s, double head, double tail) { j("ribbon", s.serial, head, tail); }
            public void strike(Shot s) { New.this.strike(s); }
        }, queue);

        New(long seed) {
            super(seed);
        }

        @Override void bounce(Shot s) { shots.bounce(s); }
        @Override ArrayDeque<HoleDecal> holeDecals() { return HoleDecals.HOLES; }
        @Override void add(Shot s) { shots.add(s); }
        @Override void stop(int shot, double age, P point) { shots.stop(shot, age, point); }
        @Override void frame(Object level, double tickNow, double frameTicks, float length, boolean draw) { shots.frame(level, tickNow, frameTicks, length, draw); }
        @Override void clear() { shots.clear(); }
        @Override void addPending(Pending p) { queue.add(p); }
        @Override void fragmentHit(Frag f) { if (queue.takes(f.fx())) queue.addFragment(f); }
        @Override void makeHoles(Object now) { queue.make(now); }
        @Override void clearPending() { queue.clear(); }
        @Override void clearFragments() { queue.clearFragments(); }

        @Override
        String queues() {
            return shots.size() + " " + queue.pending + " " + queue.fragments();
        }
    }

    @Test
    void randomSequencesMatch() {
        int[] seen = new int[8];
        for (long seed = 1; seed <= 200; seed++) {
            Old o = new Old(seed);
            // the new side keeps its hole decals in HoleDecals.HOLES: one at a time
            HoleDecals.HOLES.clear();
            New n = new New(seed);
            run(seed, o, n, seen);
        }
        String names = "stopByRecent stopPiece pendingCut holesCut budgetCut fragCap shotCap lifeEnded";
        for (int i = 0; i < seen.length; i++) assertTrue(seen[i] > 0, names.split(" ")[i] + " never happened");
    }

    // the shot list and the stops' memory both keep 512, but by shot and by id: a bullet already out of the list is
    // still stopped by its id, its holes past the stop go
    @Test
    void stopRemembersPastTheShotList() {
        Old o = new Old(1);
        New n = new New(1);
        P v = new P(1, 0, 0);
        for (World w : new World[] {o, n}) {
            for (int id = 0; id < TracerShots.MAX; id++) w.add(w.shot(id, 0, 0, 40, 1, true, false, v, null));
            w.add(w.shot(1, 0, 0, 40, 1, true, false, v, null));
            w.addPending(new Pending(A, 0, new P(5, 0, 0), 0));
            w.addPending(new Pending(A, 0, new P(-5, 0, 0), 1));
            w.stop(0, 2, new P(0, 0, 0));
        }
        assertEquals("512 [Pending[level=A, shot=0, at=-5.0,0.0,0.0, n=1]] 0", o.queues());
        assertEquals(o.queues(), n.queues());
        assertEquals(o.log.toString(), n.log.toString());
        assertEquals(o.state(), n.state());
    }

    private static void run(long seed, Old o, New n, int[] seen) {
        Random r = new Random(seed * 7919);
        double now = 0;
        int pendingN = 0, fragN = 0;
        for (int op = 0; op < 300; op++) {
            int kind = r.nextInt(20);
            String what;
            if (kind < 5) {
                int count = r.nextInt(40) == 0 ? 150 + r.nextInt(400) : 1;
                for (int k = 0; k < count; k++) {
                    int id = r.nextInt(count > 1 ? 600 : 6);
                    double born = now - r.nextDouble() * 3;
                    double root = r.nextBoolean() ? born : born - r.nextDouble() * 4;
                    long life = 1 + r.nextInt(40);
                    double speed = 0.5 + r.nextDouble() * 5;
                    boolean drawn = r.nextInt(5) != 0, reports = r.nextBoolean();
                    P v = new P(r.nextGaussian(), r.nextGaussian(), r.nextGaussian());
                    double[] water = null;
                    if (r.nextInt(4) == 0) {
                        water = new double[r.nextInt(4)];
                        for (int i = 0; i < water.length; i++) water[i] = r.nextDouble() * 20;
                    }
                    o.add(o.shot(id, born, root, life, speed, drawn, reports, v, water));
                    n.add(n.shot(id, born, root, life, speed, drawn, reports, v, water));
                }
                if (o.SHOTS.size() == 512) seen[6]++;
                what = "add " + count;
            } else if (kind < 8) {
                int id = r.nextInt(7);
                double age = switch (r.nextInt(12)) {
                    case 0 -> Double.NaN;
                    case 1 -> -1;
                    case 2 -> Double.POSITIVE_INFINITY;
                    default -> r.nextDouble() * 8;
                };
                P point = r.nextInt(15) == 0 ? new P(Double.NaN, 0, 0) : new P(r.nextGaussian() * 3, r.nextGaussian() * 3, r.nextGaussian() * 3);
                int pendingBefore = o.PENDING.size(), holesBefore = o.HOLES.size();
                boolean listed = false;
                for (Shot s : o.SHOTS) listed |= s.id == id;
                if (!listed && o.RECENT_SHOTS.containsKey(id) && Double.isFinite(age) && age >= 0) seen[0]++;
                if (listed && Double.isFinite(age)) seen[1]++;
                o.stop(id, age, point);
                n.stop(id, age, point);
                if (o.PENDING.size() < pendingBefore) seen[2]++;
                if (o.HOLES.size() < holesBefore) seen[3]++;
                what = "stop " + id + " " + age + " " + point;
            } else if (kind < 13) {
                now += r.nextDouble() * 2;
                Object level = r.nextInt(6) == 0 ? B : A;
                double frameTicks = r.nextDouble() * 1.5;
                float length = 1 + r.nextFloat() * 15;
                boolean draw = r.nextInt(4) != 0;
                o.testLog = n.testLog = r.nextBoolean();
                o.frame(level, now, frameTicks, length, draw);
                n.frame(level, now, frameTicks, length, draw);
                what = "frame " + now;
            } else if (kind < 15) {
                int count = r.nextInt(6) == 0 ? 5 + r.nextInt(20) : 1;
                for (int k = 0; k < count; k++) {
                    Pending p = new Pending(r.nextInt(5) == 0 ? B : A, r.nextInt(7),
                            new P(r.nextGaussian() * 3, r.nextGaussian() * 3, r.nextGaussian() * 3), pendingN++);
                    o.addPending(p);
                    n.addPending(p);
                }
                what = "pending " + count;
            } else if (kind < 16) {
                int count = r.nextInt(5) == 0 ? 100 + r.nextInt(200) : 1 + r.nextInt(4);
                for (int k = 0; k < count; k++) {
                    Frag f = new Frag(r.nextInt(5) == 0 ? B : A, r.nextBoolean(), fragN++);
                    o.fragmentHit(f);
                    n.fragmentHit(f);
                }
                if (o.FRAG.size() == Old.FRAG_QUEUE_MAX) seen[5]++;
                what = "fragments " + count;
            } else if (kind < 18) {
                Object level = switch (r.nextInt(6)) {
                    case 0 -> B;
                    case 1 -> null;
                    default -> A;
                };
                o.makeHoles(level);
                n.makeHoles(level);
                for (Pending p : o.PENDING) if (p.level() == level && o.holes) {
                    seen[4]++;
                    break;
                }
                what = "make " + level;
            } else if (kind < 19) {
                switch (r.nextInt(6)) {
                    case 0 -> { o.holes = n.holes = !o.holes; }
                    case 1 -> { o.tracers = n.tracers = !o.tracers; }
                    case 2 -> { o.clear(); n.clear(); }
                    case 3 -> { o.clearPending(); n.clearPending(); }
                    case 4 -> { o.clearFragments(); n.clearFragments(); }
                    default -> { o.HOLES.clear(); HoleDecals.HOLES.clear(); }
                }
                what = "switch";
            } else {
                int id = r.nextInt(7);
                P pos = new P(r.nextGaussian() * 3, r.nextGaussian() * 3, r.nextGaussian() * 3);
                P hit = r.nextBoolean() ? null : new P(r.nextGaussian() * 3, r.nextGaussian() * 3, r.nextGaussian() * 3);
                Hole h = new Hole(id, hit, pos);
                o.HOLES.addLast(decal(h));
                HoleDecals.HOLES.addLast(decal(h));
                what = "hole " + id;
            }
            String at = "seed " + seed + " op " + op + " (" + what + ")";
            assertEquals(o.log.toString(), n.log.toString(), at + ": journal");
            assertEquals(o.state(), n.state(), at + ": shots");
            assertEquals(o.queues(), n.queues(), at + ": queues");
            if (o.log.indexOf("tested") >= 0 || o.log.indexOf("log end") >= 0) seen[7]++;
            o.log.setLength(0);
            n.log.setLength(0);
        }
    }
}
