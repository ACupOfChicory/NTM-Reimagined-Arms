package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import acup.gunfeel.HitFakes.Bullet;
import acup.gunfeel.HitFakes.Ent;
import acup.gunfeel.HitFakes.Level;
import acup.gunfeel.HitFakes.Player;
import acup.gunfeel.guard.GuardSettings;
import acup.gunfeel.guard.GuardSettings.Mode;

/**
 * False reports of a changed client against the server's bullet, flown as NTM flies it: each taken with the checks off,
 * as it was before them, and none with them on. And an honest client's reports, its bullet flown as the tracer is
 * (TracerFlight: smooth, in pieces of a frame, bouncing at once): none refused.
 */
class GuardHitsTest {
    static final int TRIES = 1000;
    static final double WALL_X = 40;

    final ClientHitsBase.Game<Bullet, Ent, Player> game = new ClientHitsSameTest().game;
    final Level level = new Level();
    final Player shooter = new Player(1, level);
    final Ent mob = new Ent(2, level);

    // a bullet on the server: where it is, its motion, its fall; a floor at y 0 it bounces off, a wall at x 40 it stops
    // in. After a bounce the rest of its tick is flown on its new way (BulletRest)
    final class Flight implements BulletRest.Bullet {
        final BulletRest rest = new BulletRest();
        ClientHitsBase.Game<Bullet, Ent, Player> g;
        Vec3d out;
        final Bullet b = new Bullet(3, level);
        Vec3d at, v;
        final Vec3d eye;
        final double fall;
        final boolean floor, wall, pierces;
        boolean gone;
        // goes through every block: NTM looks for none on its way
        boolean spectral;
        final List<Integer> hit = new ArrayList<>();

        Flight(Vec3d eye, Vec3d at, Vec3d v, double fall, boolean pierces, boolean floor, boolean wall) {
            this.eye = eye;
            this.at = at;
            this.v = v;
            this.fall = fall;
            this.pierces = pierces;
            this.floor = floor;
            this.wall = wall;
            b.owner = shooter;
            b.expires = 60;
            b.near = true;
            b.state.client = true;
            b.state.shooter = shooter;
            b.state.start = at;
            b.state.fall = fall;
            b.state.reach = 1e6;
            level.entities.put(b.id, b);
        }

        void tick(ClientHitsBase.Game<Bullet, Ent, Player> g) {
            if (gone) return;
            this.g = g;
            if (!rest.pending() && ClientHitsBase.hold(g, b)) return;
            rest.tick(this);
            ClientHitsBase.tickEnd(g, b);
        }

        // NTM's tick: the blocks on the way, then the mobs, then the move and the fall
        @Override
        public void gunfeel$pass() {
            b.ticksInAir++;
            double share = rest.share();
            Vec3d from = b.ticksInAir == 1 && !rest.goesOn() ? eye : at, to = at.add(v.x() * share, v.y() * share, v.z() * share);
            double f = wall && from.x() < WALL_X && to.x() >= WALL_X ? (WALL_X - from.x()) / (to.x() - from.x()) : 2;
            boolean bounce = floor && from.y() > 1e-9 && to.y() <= 0 && from.y() / (from.y() - to.y()) < f;
            if (bounce) f = from.y() / (from.y() - to.y());
            Vec3d end = f > 1 ? to : from.add((to.x() - from.x()) * f, (to.y() - from.y()) * f, (to.z() - from.z()) * f);
            if (!spectral) ClientHitsBase.flew(g, b, from, end, f <= 1);
            boolean stopped = false;
            if (b.state.decides) for (Ent e : ClientHitsBase.candidates(g, b, List.of(), from, end)) {
                if (ClientHitsBase.claim(b.state, e.id, b.ticksInAir) == null) continue;
                ClientHitsBase.impact(g, b, e);
                hit.add(e.id);
                if (!pierces) {
                    stopped = true;
                    break;
                }
            }
            if (stopped || f <= 1 && !bounce || b.ticksInAir >= b.expires) gone = true;
            if (bounce) {
                at = new Vec3d(end.x(), 0, end.z());
                out = v = new Vec3d(v.x(), -v.y(), v.z());
                rest.met(from.distanceTo(end), from.distanceTo(to));
            } else at = end;
            v = new Vec3d(v.x(), v.y() - fall, v.z());
        }

        @Override
        public boolean gunfeel$gone() {
            return gone;
        }

        @Override
        public void gunfeel$stretch() {
        }

        @Override
        public void gunfeel$again() {
            b.ticksInAir--;
            v = out;
        }

        @Override
        public boolean gunfeel$waits() {
            if (!ClientHitsBase.hold(g, b)) return false;
            b.ticksInAir++;
            return true;
        }

        void fly() {
            var g = of(this);
            for (int i = 0; i < 200 && !gone; i++) tick(g);
        }
    }

    // the fakes' game for this bullet
    ClientHitsBase.Game<Bullet, Ent, Player> of(Flight f) {
        return (ClientHitsBase.Game<Bullet, Ent, Player>) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] { ClientHitsBase.Game.class }, (p, m, a) -> switch (m.getName()) {
                    case "penetrates" -> f.pierces;
                    case "throughBlocks" -> f.spectral;
                    case "gone" -> f.gone;
                    default -> m.invoke(game, a);
                });
    }

    @BeforeEach
    void world() {
        ClientHitsSameTest.reset();
        level.entities.put(shooter.id, shooter);
        level.entities.put(mob.id, mob);
    }

    @AfterEach
    void done() {
        GuardSettings.fix(null);
        ClientHitsSameTest.reset();
    }

    static void mode(Mode m) {
        GuardSettings.fix(new GuardSettings(m, GuardSettings.DEFAULTS.pathMargin(), GuardSettings.DEFAULTS.targetMargin(), GuardSettings.DEFAULTS.headMargin(), GuardSettings.DEFAULTS.maxRewindMs()));
        ClientHitsSameTest.reset();
    }

    void put(Ent e, Vec3d p) {
        e.x = p.x();
        e.y = p.y();
        e.z = p.z();
        e.minX = p.x() - 0.3;
        e.maxX = p.x() + 0.3;
        e.minY = p.y() - 0.9;
        e.maxY = p.y() + 0.9;
        e.minZ = p.z() - 0.3;
        e.maxZ = p.z() + 0.3;
    }

    static Vec3d dir(Random r, double speed) {
        double yaw = r.nextDouble() * Math.PI * 2, pitch = (r.nextDouble() - 0.5) * 2;
        return new Vec3d(Math.cos(yaw) * Math.cos(pitch) * speed, Math.sin(pitch) * speed, Math.sin(yaw) * Math.cos(pitch) * speed);
    }

    void report(Flight f, HitReport.Claim... claims) {
        ClientHitsBase.receive(of(f), shooter, List.of(new HitReport.Entry(f.b.id, Float.POSITIVE_INFINITY, List.of(claims))));
    }

    interface Shot {
        Flight fire(Random r);
    }

    // hits taken of the tries, with the checks so
    int taken(Mode m, Shot shot) {
        mode(m);
        int n = 0;
        for (int i = 0; i < TRIES; i++) {
            Flight f = shot.fire(new Random(i));
            f.fly();
            n += f.hit.size();
        }
        return n;
    }

    // a shot anywhere, the hit claimed beside its way: a hand off, or on somebody behind the shooter's back
    Flight beside(Random r) {
        Vec3d at = new Vec3d(0, 100, 0), v = dir(r, 4 + r.nextDouble() * 12);
        Flight f = new Flight(at, at, v, 0, r.nextBoolean(), false, false);
        float age = r.nextFloat() * 20;
        Vec3d on = at.add(v.x() * age, v.y() * age, v.z() * age), off = dir(r, 1);
        // the part of it across the way
        double k = (off.x() * v.x() + off.y() * v.y() + off.z() * v.z()) / (v.x() * v.x() + v.y() * v.y() + v.z() * v.z());
        off = off.add(-v.x() * k, -v.y() * k, -v.z() * k);
        double len = Math.sqrt(off.x() * off.x() + off.y() * off.y() + off.z() * off.z()), far = r.nextBoolean() ? 0.3 : 0.3 + r.nextDouble() * 60;
        Vec3d p = on.add(off.x() / len * far, off.y() / len * far, off.z() / len * far);
        put(mob, p);
        report(f, new HitReport.Claim(mob.id, age, p, ClientHitRules.HEAD));
        return f;
    }

    @Test
    void aHitBesideTheWay() {
        assertEquals(TRIES, taken(Mode.OFF, this::beside), "as it was: a shot at the sky hits whom the client says");
        assertEquals(0, taken(Mode.ON, this::beside));
        assertEquals(Map.of("path", TRIES), ClientHitsBase.WHY);
    }

    @Test
    void aBulletThroughBlocksIsCheckedToo() {
        Shot honest = r -> {
            Vec3d at = new Vec3d(0, 100, 0), v = dir(r, 6);
            Flight f = new Flight(at, at, v, 0, true, false, false);
            f.spectral = true;
            float age = 1 + r.nextFloat() * 10;
            Vec3d p = at.add(v.x() * age, v.y() * age, v.z() * age);
            put(mob, p);
            report(f, new HitReport.Claim(mob.id, age, p, ClientHitRules.BODY));
            return f;
        };
        for (Mode m : Mode.values()) assertEquals(TRIES, taken(m, honest), "an honest hit, the guard " + m);
        assertEquals(0, taken(Mode.ON, r -> {
            Flight f = beside(r);
            f.spectral = true;
            return f;
        }), "a hit beside its way");
    }

    @Test
    void aHitBeforeOrAfterItsTime() {
        // on the line of the shot, but where the bullet is ticks later
        Shot shot = r -> {
            Vec3d at = new Vec3d(0, 100, 0), v = dir(r, 6);
            Flight f = new Flight(at, at, v, 0, false, false, false);
            float age = 1 + r.nextFloat() * 3, there = age + 2 + r.nextFloat() * 10;
            Vec3d p = at.add(v.x() * there, v.y() * there, v.z() * there);
            put(mob, p);
            report(f, new HitReport.Claim(mob.id, age, p, ClientHitRules.BODY));
            return f;
        };
        assertEquals(TRIES, taken(Mode.OFF, shot));
        assertEquals(0, taken(Mode.ON, shot));
    }

    // a wall 40 blocks off and the hit claimed behind it
    Flight behind(Random r) {
        Vec3d at = new Vec3d(0, 100, 0), v = new Vec3d(5 + r.nextDouble() * 10, r.nextDouble() - 0.5, r.nextDouble() * 4 - 2);
        Flight f = new Flight(at, at, v, 0, r.nextBoolean(), false, true);
        double age = (WALL_X + 0.3 + r.nextDouble() * 6) / v.x();
        Vec3d p = at.add(v.x() * age, v.y() * age, v.z() * age);
        put(mob, p);
        report(f, new HitReport.Claim(mob.id, (float) age, p, ClientHitRules.HEAD));
        return f;
    }

    @Test
    void aHitBehindAWall() {
        int was = taken(Mode.OFF, this::behind);
        assertTrue(was > TRIES / 5, "as it was: through the wall in the tick it is met, " + was);
        assertEquals(0, taken(Mode.ON, this::behind));
        assertEquals(Map.of("path", TRIES), ClientHitsBase.WHY);
        // and with the hit's time put before the wall
        Shot early = r -> {
            Flight f = behind(r);
            var c = f.b.state.claims.getFirst();
            f.b.state.claims.set(0, new HitReport.Claim(c.entity(), Math.max(0, c.age() - 1 - r.nextFloat() * 2), c.point(), c.zone()));
            return f;
        };
        assertEquals(TRIES, taken(Mode.OFF, early));
        assertEquals(0, taken(Mode.ON, early));
    }

    // bounced off the floor in the middle of tick k, the hit claimed `more` ticks after the bounce: `on` the way it came,
    // under the floor, or on its new way but where the bullet is only ticks later
    Flight bounced(Random r, boolean under, int k) {
        Vec3d at = new Vec3d(0, 3 + r.nextDouble() * 4, 0);
        double bounce = k - 1 + 0.2 + r.nextDouble() * 0.6, vy = -at.y() / bounce;
        Vec3d v = new Vec3d(5 + r.nextDouble() * 10, vy, r.nextDouble() * 4 - 2);
        Flight f = new Flight(at, at, v, 0, r.nextBoolean(), true, false);
        double age = under ? bounce + 0.8 + r.nextDouble() : bounce + r.nextDouble() * 3, there = under ? age : age + 1.5 + r.nextDouble() * 4;
        Vec3d p = new Vec3d(v.x() * there, (under ? 1 : -1) * vy * (there - bounce), v.z() * there);
        put(mob, p);
        report(f, new HitReport.Claim(mob.id, (float) age, p, ClientHitRules.HEAD));
        return f;
    }

    @Test
    void aFalseHitAfterABounce() {
        for (boolean under : new boolean[] { true, false }) for (int k = 1; k <= 3; k++) {
            int tick = k;
            Shot shot = r -> bounced(r, under, tick);
            assertEquals(TRIES, taken(Mode.OFF, shot));
            assertEquals(0, taken(Mode.ON, shot), (under ? "under the floor" : "before its time") + ", bounced in tick " + k);
            assertEquals(Map.of("path", TRIES), ClientHitsBase.WHY);
        }
    }

    @Test
    void oneBulletAndManyMobs() {
        List<Ent> crowd = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            Ent e = new Ent(10 + i, level);
            level.entities.put(e.id, e);
            crowd.add(e);
        }
        for (boolean pierces : new boolean[] { false, true }) {
            // half of them stand on the way, half beside it
            Shot shot = r -> {
                Vec3d at = new Vec3d(0, 100, 0), v = dir(r, 8);
                Flight f = new Flight(at, at, v, 0, pierces, false, false);
                HitReport.Claim[] c = new HitReport.Claim[crowd.size()];
                for (int i = 0; i < c.length; i++) {
                    float age = 0.5F + i;
                    Vec3d p = at.add(v.x() * age, v.y() * age + (i % 2 == 0 ? 0 : 6), v.z() * age);
                    put(crowd.get(i), p);
                    c[i] = new HitReport.Claim(crowd.get(i).id, age, p, ClientHitRules.BODY);
                }
                report(f, c);
                return f;
            };
            assertEquals(pierces ? TRIES * 8 : TRIES, taken(Mode.OFF, shot));
            // through mobs: the first, then a false one ends the client's say
            int n = taken(Mode.ON, shot);
            assertTrue(n <= TRIES, "taken " + n);
        }
    }

    // a point on the way, and the one claimed hit there stands aside of it: past what its body may reach, up to 24 off
    @Test
    void aHitOnOneWhoStandsAside() {
        for (double far : new double[] { 0.5 + acup.gunfeel.guard.Body.HAND, 3, 10, 23.9 }) {
            Shot shot = r -> {
                Vec3d at = new Vec3d(0, 100, 0), v = dir(r, 8);
                Flight f = new Flight(at, at, v, 0, false, false, false);
                float age = r.nextFloat() * 20;
                Vec3d p = at.add(v.x() * age, v.y() * age, v.z() * age);
                double yaw = r.nextInt(4) * Math.PI / 2;
                put(mob, p.add(Math.cos(yaw) * (0.3 + far), 0, Math.sin(yaw) * (0.3 + far)));
                mob.radius = 16;
                report(f, new HitReport.Claim(mob.id, age, p, ClientHitRules.HEAD));
                return f;
            };
            assertEquals(TRIES, taken(Mode.OFF, shot), "as it was, " + far + " off");
            assertEquals(0, taken(Mode.ON, shot), far + " off");
            assertEquals(Map.of("place", TRIES), ClientHitsBase.WHY);
        }
    }

    @Test
    void aRefusedHitLeavesTheTickToTheServer() {
        mode(Mode.ON);
        Flight f = beside(new Random(1));
        var c = f.b.state.claims.getFirst();
        var g = of(f);
        while (f.b.ticksInAir < Math.ceil(c.age())) f.tick(g);
        assertFalse(f.b.state.client);
        assertFalse(f.b.state.decides, "the very tick of the false hit is tested by the server");
        assertTrue(f.b.state.claims.isEmpty());
        assertFalse(f.gone, "the bullet flies on");
    }

    @Test
    void watchingOnlyCounts() {
        assertEquals(TRIES, taken(Mode.WATCH, this::beside));
        assertEquals(Map.of("path", TRIES), ClientHitsBase.WHY);
        assertEquals(0, ClientHitsBase.refused);
    }

    // ---------------------------------------------------------------- a client that draws its bullet out

    // of its way a tick is reported each time the bullet has waited {@code late} ticks: the ticks it was held in all
    int drawnOut(Mode m, int late, int flight) {
        mode(m);
        Vec3d at = new Vec3d(0, 100, 0), v = new Vec3d(3, 0, 0);
        Flight f = new Flight(at, at, v, 0, false, false, false);
        f.b.expires = flight;
        var g = of(f);
        int ticks = 0;
        for (int age = 0; !f.gone && ticks < 1000; ticks++) {
            if (ticks % (late + 1) == late) ClientHitsBase.receive(g, shooter, List.of(new HitReport.Entry(f.b.id, ++age, List.of())));
            f.tick(g);
        }
        return ticks - flight;
    }

    @Test
    void aBulletIsNotHeldForLong() {
        // each time less than it is waited for at a stretch: so it hung in the air for as long as its shooter liked
        int late = ClientHitRules.patience(shooter.latency) - 1;
        assertTrue(drawnOut(Mode.OFF, late, 40) > 100, "as it was");
        assertTrue(drawnOut(Mode.WATCH, late, 40) > 100, "only counted");
        assertEquals(Map.of("slow", 1), ClientHitsBase.WHY);
        assertEquals(ClientHitRules.LIFE, drawnOut(Mode.ON, late, 40));
        assertEquals(Map.of("slow", 1), ClientHitsBase.WHY);
    }

    // ---------------------------------------------------------------- an honest client

    // one piece of the client's bullet: as Tracers' Shot, flown by TracerFlight
    private record Piece(Vec3d s, Vec3d v, double born, Vec3d eye) {
        Vec3d at(double t, float g, double[] o) {
            TracerFlight.tested(s.x(), s.y(), s.z(), v.x(), v.y(), v.z(), g, eye != null, eye == null ? 0 : eye.x(), eye == null ? 0 : eye.y(),
                    eye == null ? 0 : eye.z(), t, o);
            return new Vec3d(o[0], o[1], o[2]);
        }
    }

    /**
     * What an honest client reports of this shot: its bullet in steps of a frame that end at each tick, bouncing off the
     * floor where a step meets it, a mob met at a random point of a random step.
     */
    static List<HitReport.Claim> seen(Random r, Vec3d eye, Vec3d at, Vec3d v, float g, int life, boolean floor, boolean pierces) {
        List<HitReport.Claim> out = new ArrayList<>();
        double[] o = new double[3];
        Piece p = new Piece(at, v, 0, eye);
        double checked = 0, end = 1 + r.nextDouble() * (life - 2);
        int id = 100;
        while (p.born + checked < end) {
            double t = Math.min(checked + 0.02 + r.nextDouble() * 1.2, Math.floor(checked + 1e-9) + 1);
            Vec3d a = p.at(checked, g, o), b = p.at(t, g, o);
            double k = floor && a.y() > 1e-9 && b.y() <= 0 ? a.y() / (a.y() - b.y()) : 2;
            if (r.nextInt(4) == 0) {
                double m = r.nextDouble();
                if (m < k) {
                    double len = a.distanceTo(b);
                    out.add(new HitReport.Claim(id++, (float) TracerFlight.hitTime(p.born, 0, checked, t, len * m, len),
                            a.add((b.x() - a.x()) * m, (b.y() - a.y()) * m, (b.z() - a.z()) * m), ClientHitRules.BODY));
                    if (!pierces || out.size() == HitReport.MAX_CLAIMS) break;
                }
            }
            if (k <= 1) {
                double stop = checked + (t - checked) * k;
                TracerFlight.bounce(1, p.v.x(), TracerFlight.vy(p.v.y(), g, stop), p.v.z(), 1, o);
                Vec3d away = new Vec3d(o[0], o[1], o[2]);
                p = new Piece(new Vec3d(a.x() + (b.x() - a.x()) * k, 0, a.z() + (b.z() - a.z()) * k), away, p.born + stop, null);
                checked = TracerFlight.BOUNCED_CHECKED;
            } else checked = t;
        }
        return out;
    }

    @Test
    void anHonestClientIsNeverRefused() {
        mode(Mode.ON);
        int claimed = 0, taken = 0, bounced = 0;
        for (int i = 0; i < 6000; i++) {
            Random r = new Random(i);
            boolean floor = i % 2 == 0, pierces = r.nextBoolean();
            float fall = i % 3 == 0 ? r.nextFloat() * 0.08F : 0;
            Vec3d eye = new Vec3d(r.nextGaussian() * 1000, floor ? 1.62 + r.nextDouble() * 4 : 200, r.nextGaussian() * 1000), v = dir(r, 5 + r.nextDouble() * 11);
            Vec3d at = eye.add(v.x() * 0.05 - v.z() * 0.02, -0.1, v.z() * 0.05 + v.x() * 0.02);
            // the shot's packet carries the motion in floats
            Vec3d sent = new Vec3d((float) v.x(), (float) v.y(), (float) v.z());
            Flight f = new Flight(eye, at, v, fall, pierces, floor, false);
            var claims = seen(r, eye, at, sent, fall, f.b.expires, floor, pierces);
            for (var c : claims) {
                Ent e = new Ent(c.entity(), level);
                put(e, c.point());
                level.entities.put(e.id, e);
            }
            // a report comes while the bullet waits, or after it flew on with nobody near
            int late = r.nextInt(3) == 0 ? r.nextInt(12) : 0;
            var g = of(f);
            f.b.near = false;
            while (!claims.isEmpty() && f.b.ticksInAir < claims.getFirst().age() + late - 1 && !f.gone) f.tick(g);
            if (f.gone) continue;
            f.b.near = true;
            report(f, claims.toArray(HitReport.Claim[]::new));
            f.fly();
            claimed += claims.size();
            taken += f.hit.size();
            if (f.b.state.path.cuts() > 0) bounced++;
            assertEquals(Map.of(), ClientHitsBase.WHY, "shot " + i + ", fall " + fall + ", bounces " + f.b.state.path.cuts() + ", " + claims);
        }
        System.out.println("GuardHitsTest: honest hits " + claimed + ", taken " + taken + ", shots with a bounce " + bounced);
        assertEquals(claimed, taken);
        assertTrue(claimed > 3000 && bounced > 1000, claimed + " hits, " + bounced + " bounces");
    }

    /** the same hit told over and over: the bullet's list grows no longer */
    @Test
    void aFloodOfReports() {
        for (Mode m : new Mode[] { Mode.OFF, Mode.ON }) {
            mode(m);
            Vec3d at = new Vec3d(0, 100, 0);
            Flight f = new Flight(at, at, new Vec3d(5, 0, 0), 0, true, false, false);
            Vec3d p = new Vec3d(10, 100, 0);
            put(mob, p);
            for (int i = 0; i < 5000; i++) report(f, new HitReport.Claim(mob.id, 2, p, ClientHitRules.BODY));
            assertEquals(m == Mode.OFF ? 5000 : 1, f.b.state.claims.size());
            f.fly();
            assertEquals(List.of(mob.id), f.hit, "the hit itself stays");
        }
    }
}
