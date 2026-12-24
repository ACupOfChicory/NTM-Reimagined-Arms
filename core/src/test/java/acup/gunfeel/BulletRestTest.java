package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

/**
 * The rest of a bullet's tick after a block it lives on after (BulletRest), on NTM's tick written out here: the tick's
 * motion worked out before the hit and added after it (EntityThrowableNT.tick), the standard ricochet and the "pass"
 * rule putting the bullet where it hit. A flat world, x along and y up: a thick floor below 0, a ceiling, a wall, a
 * pane. {@code rest} false: NTM's tick alone, as it was; the cases are real ones only while that misses.
 */
class BulletRestTest {
    private static final double V = 16;
    private static final int MOB = 7;

    private static final class World {
        double ceiling = Double.POSITIVE_INFINITY, wall = Double.POSITIVE_INFINITY, pane = Double.POSITIVE_INFINITY;
        double mob = Double.NaN;
        int ping;
        Shot live;
    }

    private static final class Shot implements BulletRest.Bullet {
        final World w;
        final boolean rested;
        final BulletRest rest = new BulletRest();
        final ClientHitsBase.State hits = new ClientHitsBase.State();
        final List<double[]> bounces = new ArrayList<>();
        double x, y, vx, vy, outX, outY;
        int ticks, most = 100;
        boolean gone, hurt, inside;
        double hurtAge;

        Shot(World w, boolean rested, double y, double degrees) {
            this.w = w;
            this.rested = rested;
            this.y = y;
            vx = Math.cos(Math.toRadians(degrees));
            vy = -Math.sin(Math.toRadians(degrees));
            w.live = this;
        }

        void tick() {
            if (gone) return;
            // MixinBulletServer: a tick waits for its report, the rest of one inside BulletRest
            if (!rest.pending() && ClientHitsBase.hold(GAME, this)) return;
            rest.tick(this);
            ClientHitsBase.tickEnd(GAME, this);
        }

        @Override public void gunfeel$pass() {
            ticks++;
            double mult = V * rest.share(), mx = vx * mult, my = vy * mult, len = Math.hypot(mx, my);
            // the block met first: k of the way; 0 floor, 1 ceiling, 2 wall, 3 pane; one it starts inside of at once
            double k = 2;
            int block = -1;
            if (y < 0 || y > w.ceiling || x > w.wall) {
                k = 0;
                block = 4;
            } else {
                double[] at = {my < 0 ? -y / my : 2, my > 0 ? (w.ceiling - y) / my : 2, (w.wall - x) / mx, (w.pane - x) / mx};
                for (int i = 0; i < 4; i++) if (at[i] >= 0 && at[i] <= 1 && at[i] < k) {
                    // not the face it has just left
                    if (at[i] < 1e-12 && rest.goesOn()) continue;
                    k = at[i];
                    block = i;
                }
            }
            double nx = block < 0 ? x + mx : x + mx * k, ny = block < 0 ? y + my : y + my * k;
            // MixinThrowableHit: the way found by blocks, on which the client's hits must lie
            ClientHitsBase.flew(GAME, this, new Vec3d(x, y, 0), new Vec3d(nx, ny, 0), block >= 0);
            double mob = Double.isNaN(w.mob) ? -1 : hits.decides ? ClientHitsBase.claim(hits, MOB, ticks) != null ? 0 : -1 : met(x, y, nx, ny, w.mob);
            if (mob >= 0) {
                hurt = true;
                gone = true;
                hurtAge = rest.age(ticks, mob * Math.hypot(nx - x, ny - y) / len);
                return;
            }
            if (block == 4) inside = true;
            if (block == 2 || block == 4) {
                x = nx;
                y = ny;
                gone = true;
                return;
            }
            if (block >= 0) {
                x = nx;
                y = block == 0 ? 0 : block == 1 ? w.ceiling : ny;
                if (block == 3) w.pane = Double.POSITIVE_INFINITY; // broken, and on
                else {
                    vy = -vy;
                    bounces.add(new double[] {x, y});
                }
                if (rested) rest.met(k * len, len);
            }
            if (rest.stays()) {
                outX = vx;
                outY = vy;
            } else {
                x += mx;
                y += my;
            }
            if (ticks > most) gone = true;
        }

        @Override public boolean gunfeel$gone() { return gone; }
        @Override public void gunfeel$stretch() { }
        @Override public void gunfeel$again() {
            ticks--;
            vx = outX;
            vy = outY;
        }
        @Override public boolean gunfeel$waits() {
            if (!ClientHitsBase.hold(GAME, this)) return false;
            ticks++;
            return true;
        }
    }

    /** the segment against the mob's box (0.6 x 1.8, on the floor), 0.3 wider as NTM has it: how far along, -1: past it */
    private static double met(double x, double y, double nx, double ny, double mob) {
        double lo = 0, hi = 1;
        double[][] axes = {{x, nx, mob - .6, mob + .6}, {y, ny, -.3, 2.1}};
        for (double[] a : axes) {
            double d = a[1] - a[0];
            if (Math.abs(d) < 1e-12) {
                if (a[0] < a[2] || a[0] > a[3]) return -1;
                continue;
            }
            double p = (a[2] - a[0]) / d, q = (a[3] - a[0]) / d;
            lo = Math.max(lo, Math.min(p, q));
            hi = Math.min(hi, Math.max(p, q));
        }
        return lo <= hi ? lo : -1;
    }

    private static final ClientHitsBase.Game<Shot, Object, Object> GAME = new ClientHitsBase.Game<>() {
        @Override public Shot bullet(Object player, int id) { return WORLD.live.gone ? null : WORLD.live; }
        @Override public ClientHitsBase.State state(Shot b) { return b.hits; }
        @Override public Object entity(Shot b, int id) { return "mob"; }
        @Override public int id(Object e) { return MOB; }
        @Override public int bulletId(Shot b) { return 1; }
        @Override public boolean alive(Object e) { return true; }
        @Override public boolean sameLevel(Object e, Shot b) { return true; }
        @Override public int expires(Shot b) { return 30; }
        @Override public int selfDamageDelay(Shot b) { return 2; }
        @Override public int ticksInAir(Shot b) { return b.ticks; }
        @Override public boolean within(Object e, Vec3d p) { return true; }
        @Override public acup.gunfeel.guard.Body body(Object e) { return new acup.gunfeel.guard.Body(WORLD.mob - .3, 0, -.3, WORLD.mob + .3, 1.8, .3, 0); }
        @Override public Object world(Object e) { return WORLD; }
        @Override public int playerId(Object p) { return 0; }
        @Override public int ping(Object p) { return WORLD.ping; }
        @Override public long now() { return 0; }
        @Override public boolean penetrates(Shot b) { return false; }
        @Override public boolean gone(Shot b) { return b.gone; }
        @Override public boolean shooterGone(Shot b, Object shooter) { return false; }
        @Override public int patience(Object shooter) { return ClientHitRules.patience(WORLD.ping); }
        @Override public boolean near(Shot b) {
            double mult = V * b.rest.share(), ex = b.x + b.vx * mult, ey = b.y + b.vy * mult, m = b.w.mob;
            return !Double.isNaN(m) && m + .3 > Math.min(b.x, ex) - 4 && m - .3 < Math.max(b.x, ex) + 4
                    && 1.8 > Math.min(b.y, ey) - 4 && 0 < Math.max(b.y, ey) + 4;
        }
        @Override public Vec3d position(Shot b) { return new Vec3d(b.x, b.y, 0); }
        @Override public Vec3d entityPosition(Object e) { return new Vec3d(WORLD.mob, 0, 0); }
        @Override public void standBlock(Shot b, Object pos) { }
        @Override public void refusedTarget(Shot b, HitReport.Claim c, Object e) { }
        @Override public void timedOutLog(Shot b, ClientHitsBase.State s) { }
    };
    private static World WORLD;

    // the client's hits are checked against this way as on a server
    @org.junit.jupiter.api.BeforeEach void guard() {
        acup.gunfeel.guard.GuardSettings.fix(acup.gunfeel.guard.GuardSettings.DEFAULTS);
        ClientHitsSameTest.reset();
    }

    @org.junit.jupiter.api.AfterEach void done() {
        acup.gunfeel.guard.GuardSettings.fix(null);
        ClientHitsSameTest.reset();
    }

    private static Shot shot(World w, boolean rested, double degrees, double toBounce) {
        WORLD = w;
        return new Shot(w, rested, toBounce * Math.sin(Math.toRadians(degrees)), degrees);
    }

    @Test void theTickEndsOnTheNewWayWhereTheTracerIs() {
        for (double degrees : new double[] {2, 5, 15}) for (double to : new double[] {1, 6, 15.5, 16, 20, 33}) {
            Shot b = shot(new World(), true, degrees, to);
            for (int i = 1; i <= 4; i++) {
                b.tick();
                // the tracer: the same speed, up from where it bounced
                double s = Math.sin(Math.toRadians(degrees)), flown = V * i;
                assertEquals(flown * Math.cos(Math.toRadians(degrees)), b.x, 1e-9, degrees + " deg, bounce at " + to);
                assertEquals(Math.abs(to - flown) * s, b.y, 1e-9, degrees + " deg, bounce at " + to + ", tick " + i);
                assertEquals(i, b.ticks);
            }
            assertEquals(1, b.bounces.size());
        }
        // NTM's tick alone puts it under the floor, and it is gone there
        Shot was = shot(new World(), false, 5, 6);
        was.tick();
        assertTrue(was.y < -1);
        was.tick();
        assertTrue(was.gone && was.inside);
    }

    @Test void severalBouncesInOneTick() {
        World w = new World();
        w.ceiling = 0.5;
        Shot b = shot(w, true, 15, 1);
        b.tick();
        double up = V * Math.sin(Math.toRadians(15)) - 1 * Math.sin(Math.toRadians(15)), fold = up % 1.0;
        assertEquals(V * Math.cos(Math.toRadians(15)), b.x, 1e-9);
        assertEquals(fold <= .5 ? fold : 1 - fold, b.y, 1e-9);
        assertEquals(1 + (int) (up / .5), b.bounces.size());
        // two faces next to each other: it does not go on for ever
        World narrow = new World();
        narrow.ceiling = 1e-3;
        Shot stuck = shot(narrow, true, 15, 1e-3);
        stuck.tick();
        assertFalse(stuck.rest.pending());
        assertEquals(1, stuck.ticks);
    }

    /** the share of the shots that hurt the mob {@code past} blocks after the bounce, which the tracer always meets */
    private static double hurt(boolean rested, boolean own, int ping, double degrees, double past) {
        int n = 0, hurt = 0;
        for (double to = 8; to < 56; to += 1.5) for (double late : new double[] {0, .0125, .025, .0375}) {
            World w = new World();
            w.ping = ping;
            w.mob = to * Math.cos(Math.toRadians(degrees)) + past;
            Shot b = shot(w, rested, degrees, to);
            n++;
            if (own) flyWithClient(w, b, degrees, to, past, late);
            else for (int i = 0; i < 40; i++) b.tick();
            if (b.hurt) {
                hurt++;
                double sees = (to + (past - .6) / Math.cos(Math.toRadians(degrees))) / V;
                if (!own) assertEquals(sees, b.hurtAge, 1e-6, "the server's stop is where the tracer meets the mob");
            }
        }
        return hurt / (double) n;
    }

    /** the shooter's client, half a ping away: its tracer's report once a tick (HitReportsBase), the bullet waiting for it */
    private static void flyWithClient(World w, Shot b, double degrees, double to, double past, double late) {
        b.hits.client = true;
        b.hits.shooter = "player";
        b.hits.start = new Vec3d(0, b.y, 0);
        b.hits.reach = 1e9;
        HitReportsBase.clear();
        HitReportsBase.follow(1);
        double one = w.ping / 2000.0, server = 0, client = one + late, frame = one, hitAge = (to + past / Math.cos(Math.toRadians(degrees))) / V;
        boolean told = false;
        TreeMap<Double, List<List<HitReport.Entry>>> net = new TreeMap<>();
        while (!b.gone && server < 3) {
            double now = Math.min(Math.min(server, client), frame);
            if (!net.isEmpty() && net.firstKey() <= now) {
                for (var report : net.pollFirstEntry().getValue()) ClientHitsBase.receive(GAME, "player", report);
            } else if (now == server) {
                server += .05;
                b.tick();
            } else if (now == client) {
                client += .05;
                var out = HitReportsBase.tick();
                if (out != null && !out.isEmpty()) net.computeIfAbsent(now + one, k -> new ArrayList<>()).add(out);
            } else {
                frame += 1 / 60.0;
                double age = (now - one) * 20;
                if (told) continue;
                if (age >= hitAge) {
                    HitReportsBase.hit(1, MOB, hitAge, new Vec3d(w.mob, .5, 0), (byte) 0);
                    HitReportsBase.tested(1, Double.POSITIVE_INFINITY);
                    told = true;
                } else HitReportsBase.tested(1, age);
            }
        }
    }

    @Test void aMobTheTracerMeetsAfterTheBounceIsHurt() {
        double was = 1;
        for (double degrees : new double[] {3, 5, 15}) for (double past : new double[] {2, 5, 10, 15, 20, 30}) {
            if (past * Math.tan(Math.toRadians(degrees)) > 1.8) continue;
            assertEquals(1.0, hurt(true, false, 0, degrees, past), degrees + " deg, a turret's bullet, mob " + past + " past the bounce");
            assertEquals(0.0, hurt(false, false, 0, degrees, past), "NTM's tick alone");
            for (int ping : new int[] {20, 100, 200})
                assertEquals(1.0, hurt(true, true, ping, degrees, past), degrees + " deg, the player's own, ping " + ping + ", mob " + past + " past the bounce");
            was = Math.min(was, hurt(false, true, 100, degrees, past));
        }
        assertTrue(was < .5, "NTM's tick alone loses the player's own hits too: " + was);
    }

    @Test void behindABrokenPaneTheWallAndTheMobAreMet() {
        for (double pane = 1; pane < 16; pane += .5) {
            World w = new World();
            w.pane = pane;
            w.wall = pane + 3;
            Shot b = shot(w, true, 0, 0);
            b.y = 1;
            b.tick();
            if (!b.gone) b.tick();
            assertTrue(b.gone && !b.inside, "stopped by the wall, not in it");
            assertEquals(w.wall, b.x, 1e-9);

            w = new World();
            w.pane = pane;
            w.mob = pane + 3;
            b = shot(w, true, 0, 0);
            b.y = 1;
            b.tick();
            if (!b.gone) b.tick();
            assertTrue(b.hurt, "the mob 3 blocks behind the pane at " + pane);
            assertEquals((pane + 3 - .6) / V, b.hurtAge, 1e-9);
        }
        World w = new World();
        w.pane = 4;
        w.wall = 7;
        Shot was = shot(w, false, 0, 0);
        was.y = 1;
        was.tick();
        assertTrue(was.x > w.wall, "NTM's tick alone jumps over the wall");
    }

    @Test void aTickWithNoBlockIsNtmsOwn() {
        BulletRest r = new BulletRest();
        assertEquals(1.0, r.share());
        // the age as it was: the ticks before this one and the way through it
        for (int ticks = 0; ticks < 5; ticks++) for (double k : new double[] {0, .3, 1}) assertEquals(Math.max(0, ticks - 1) + k, r.age(ticks, k));
        assertFalse(r.goesOn() || r.pending() || r.stays());
    }
}
