package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import acup.gunfeel.HitFakes.Bullet;
import acup.gunfeel.HitFakes.Ent;
import acup.gunfeel.HitFakes.Level;
import acup.gunfeel.HitFakes.Player;
import acup.gunfeel.guard.Body;
import acup.gunfeel.guard.GuardSettings;
import acup.gunfeel.guard.GuardSettings.Mode;
import acup.gunfeel.guard.HeadShape;

/** A changed client that says "the head" of every hit gets none it did not have, and loses none of the hits; an honest one's heads stay, on one who runs too. */
class GuardHeadTest {
    static final int TRIES = 1000;

    final ClientHitsBase.Game<Bullet, Ent, Player> fakes = new ClientHitsSameTest().game;
    final Level level = new Level();
    final Player shooter = new Player(1, level);
    final Ent mob = new Ent(2, level);
    boolean known = true;
    long now;

    // the fakes' game, with a head half a block wide on top of a body 1.8 high, and two legs below 0.75
    @SuppressWarnings("unchecked")
    final ClientHitsBase.Game<Bullet, Ent, Player> game = (ClientHitsBase.Game<Bullet, Ent, Player>) java.lang.reflect.Proxy.newProxyInstance(
            getClass().getClassLoader(), new Class<?>[] { ClientHitsBase.Game.class }, (p, m, a) -> switch (m.getName()) {
                case "head" -> known ? shape((Ent) a[0]) : null;
                case "kind" -> "player";
                case "now" -> now;
                case "penetrates" -> false;
                default -> m.invoke(fakes, a);
            });

    static HeadShape shape(Ent e) {
        HeadZone head = new HeadZone(box(e, 1.3, 1.8, 0.25), List.of()), legs = new HeadZone(box(e, 0, 0.75, 0.25), List.of());
        return new HeadShape() {
            @Override
            public double off(Vec3d p) {
                return head.off(p);
            }

            @Override
            public boolean limb(Vec3d p) {
                return legs.off(p) < 0.02;
            }
        };
    }

    static ModelBox box(Ent e, double from, double to, double half) {
        return new ModelBox("part", e.x - half, e.y + from, e.z - half, 2 * half, 0, 0, 0, to - from, 0, 0, 0, 2 * half);
    }

    void put(double x) {
        mob.x = x;
        mob.y = 100;
        mob.z = 0;
        mob.minX = x - 0.3;
        mob.maxX = x + 0.3;
        mob.minY = 100;
        mob.maxY = 101.8;
        mob.minZ = -0.3;
        mob.maxZ = 0.3;
    }

    @BeforeEach
    void world() {
        level.entities.put(shooter.id, shooter);
        level.entities.put(mob.id, mob);
        put(0);
    }

    @AfterEach
    void done() {
        GuardSettings.fix(null);
        ClientHitsSameTest.reset();
        ClientHitsBase.HEADS.clear();
    }

    void mode(Mode m) {
        var d = GuardSettings.DEFAULTS;
        GuardSettings.fix(new GuardSettings(m, d.pathMargin(), d.targetMargin(), d.headMargin(), d.maxRewindMs()));
        ClientHitsSameTest.reset();
        ClientHitsBase.HEADS.clear();
    }

    // the part counted of a hit at the point, said to be on this one; null: no hit
    ModelHeads.Hit hit(Vec3d p, byte said) {
        return hit(p, p, said);
    }

    // the same, the bullet's way going through another point than the one reported
    ModelHeads.Hit hit(Vec3d way, Vec3d p, byte said) {
        Bullet b = new Bullet(3, level);
        b.owner = shooter;
        b.expires = 60;
        b.near = true;
        b.state.client = true;
        b.state.shooter = shooter;
        b.state.start = way.add(0, 0, -20);
        b.state.reach = 1e6;
        level.entities.put(b.id, b);
        ClientHitsBase.receive(game, shooter, List.of(new HitReport.Entry(b.id, Float.POSITIVE_INFINITY, List.of(new HitReport.Claim(mob.id, 0, p, said)))));
        ClientHitsBase.hold(game, b);
        ClientHitsBase.flew(game, b, way.add(0, 0, -1), way.add(0, 0, 1), false);
        if (!ClientHitsBase.candidates(game, b, List.<Ent>of()).contains(mob)) return null;
        ClientHitsBase.impact(game, b, mob);
        return ClientHitsBase.part(b.state, mob.id);
    }

    // of the tries: {hits, heads, limbs}
    int[] shots(Mode m, double from, double to) {
        mode(m);
        Random r = new Random(1);
        int[] n = new int[3];
        for (int i = 0; i < TRIES; i++) {
            var hit = hit(new Vec3d(mob.x + (r.nextDouble() - 0.5) * 0.4, 100 + from + r.nextDouble() * (to - from), -0.25), ClientHitRules.HEAD);
            if (hit == null) continue;
            n[0]++;
            if (hit.head()) n[1]++;
            if (hit.source().equals("limbs")) n[2]++;
        }
        return n;
    }

    @Test
    void theLegsSaidToBeTheHead() {
        assertEquals(TRIES, shots(Mode.OFF, 0, 0.7)[1], "as it was");
        int[] watched = shots(Mode.WATCH, 0, 0.7);
        assertEquals(TRIES, watched[1], "watched only");
        assertEquals(TRIES, ClientHitsBase.WHY.get("head"), "and counted");
        int[] n = shots(Mode.ON, 0, 0.7);
        assertEquals(TRIES, n[0], "the hits stay");
        assertEquals(0, n[1]);
        assertEquals(TRIES, n[2], "and are on the legs");
    }

    @Test
    void theChestUnderTheNeck() {
        // farther from the head than the margin
        int[] n = shots(Mode.ON, 0.8, 1.3 - GuardSettings.DEFAULTS.headMargin() - 0.01);
        assertEquals(TRIES, n[0]);
        assertEquals(0, n[1]);
        assertEquals(0, n[2]);
    }

    /** the chest a hand below the neck, the point said to be a hand higher than the bullet went: no farther off its way than may be */
    @Test
    void thePointLiftedToTheHead() {
        mode(Mode.ON);
        for (double lift = 0; lift < GuardSettings.DEFAULTS.pathMargin(); lift += 0.01) {
            Vec3d way = new Vec3d(0, 101, -0.25);
            var hit = hit(way, way.add(0, lift, 0), ClientHitRules.HEAD);
            assertTrue(hit != null && !hit.head(), "lifted by " + lift);
        }
    }

    @Test
    void theHeadStays() {
        assertEquals(TRIES, shots(Mode.ON, 1.3, 1.8)[1]);
        assertEquals(null, ClientHitsBase.WHY.get("head"));
    }

    @Test
    void aHeadNotKnownIsTheClients() {
        known = false;
        assertEquals(TRIES, shots(Mode.ON, 0, 0.7)[1]);
    }

    /** one who sprints across, hit in the head where the shooter saw them, 200 ms ago; and in the legs there */
    @Test
    void whereTheShooterSawThem() {
        mode(Mode.ON);
        shooter.latency = 150;
        for (int t = 0; t <= 40; t++) {
            now = t * 50L;
            put(t * 0.28);
            ClientHitsBase.SIGHT.places.begin(level, now);
            ClientHitsBase.SIGHT.places.put(mob.id, new Body(mob.minX, mob.minY, mob.minZ, mob.maxX, mob.maxY, mob.maxZ, 0));
            ClientHitsBase.SIGHT.places.end();
        }
        for (double back = 0; back <= 4; back += 0.1) {
            double x = mob.x - 0.28 * back;
            assertTrue(hit(new Vec3d(x + 0.2, 101.5, -0.25), ClientHitRules.HEAD).head(), "the head " + back + " ticks ago");
            assertEquals("limbs", hit(new Vec3d(x + 0.2, 100.4, -0.25), ClientHitRules.HEAD).source(), "the leg " + back + " ticks ago");
        }
    }
}
