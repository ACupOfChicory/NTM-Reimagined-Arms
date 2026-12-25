package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import acup.gunfeel.ModelHitsSameTest.Entity;
import acup.gunfeel.ModelHitsSameTest.Fresh;
import acup.gunfeel.ModelHitsSameTest.Key;
import acup.gunfeel.ModelHitsSameTest.Level;
import acup.gunfeel.ModelHitsSameTest.LivingEntity;
import acup.gunfeel.ModelHitsSameTest.ServerPlayer;
import acup.gunfeel.guard.Body;
import acup.gunfeel.guard.GuardSettings;
import acup.gunfeel.guard.GuardSettings.Mode;
import acup.gunfeel.guard.PoseCheck;

/**
 * False poses of a changed client: of itself, blown up, shrunk, put aside, with a body for a head. Each is taken with
 * the checks off, as it was before them, none with them on. And the bodies of all the kinds kept, moving: none refused.
 */
class GuardPoseTest {
    static final int TRIES = 1000;
    static final double WIDTH = 0.6, HEIGHT = 1.95;

    final ModelHitsSameTest old = new ModelHitsSameTest();
    final Level level = new Level(1);
    final ServerPlayer observer = level.add(new ServerPlayer(), 900);
    final LivingEntity zombie = level.add(new LivingEntity(), 17);
    long now;
    boolean host;

    // the fakes' game, and what the guard asks of it
    final Fresh game = new Fresh() {
        @Override protected PoseCheck.Whose whose(Entity e) {
            var p = e.position();
            double w = WIDTH / 2;
            return new PoseCheck.Whose(key(e), WIDTH, HEIGHT, 1, new Body(p.x - w, p.y, p.z - w, p.x + w, p.y + HEIGHT, p.z + w,
                    Body.mob(key(e), false, 1, 1, WIDTH, HEIGHT, false)));
        }
        @Override protected long now() { return now; }
        @Override protected boolean host(ServerPlayer p) { return host; }
        @Override protected void logPoseRefused(ServerPlayer observer, Entity target, String why) { }
    };

    @BeforeEach
    void world() throws Exception {
        old.keepState();
        zombie.type = observer.type = new Key("minecraft", "zombie");
    }

    @AfterEach
    void done() {
        old.putStateBack();
        ClientHitsBase.SIGHT.clear();
        PoseCheck.WHY.clear();
    }

    static void mode(Mode m) {
        var d = GuardSettings.DEFAULTS;
        GuardSettings.fix(new GuardSettings(m, d.pathMargin(), d.targetMargin(), d.headMargin(), d.maxRewindMs()));
        PoseCheck.WHY.clear();
    }

    /** the kind's body as it is kept, each part turned about its top by up to {@code swing} radians, the whole of this size */
    static List<ModelBox> body(String type, double scale, Random r, double swing) {
        List<ModelBox> out = new ArrayList<>();
        for (var p : HeadProfiles.get(type).parts()) {
            double a = swing == 0 ? 0 : (r.nextDouble() * 2 - 1) * swing, c = Math.cos(a), s = Math.sin(a);
            double w = p.size()[0] * scale, h = p.size()[1] * scale, d = p.size()[2] * scale;
            double x = p.center().x() * scale, y = p.center().y() * scale + h / 2, z = p.center().z() * scale;
            // edges w along x, h down and d aside, turned in the plane y z; the corner so that the top's middle stays
            Vec3d v = new Vec3d(0, -h * c, h * s), t = new Vec3d(0, d * s, d * c);
            out.add(new ModelBox(p.name(), x - w / 2 - t.x() / 2, y - t.y() / 2, z - t.z() / 2, w, 0, 0, v.x(), v.y(), v.z(), t.x(), t.y(), t.z()));
        }
        return out;
    }

    static ModelBox moved(ModelBox b, double x, double y, double z, double k) {
        return new ModelBox(b.part(), b.x() + x, b.y() + y, b.z() + z, b.ux() * k, b.uy() * k, b.uz() * k, b.vx() * k, b.vy() * k, b.vz() * k,
                b.wx() * k, b.wy() * k, b.wz() * k, b.mesh());
    }

    interface False {
        void send(Random r);
    }

    void send(LivingEntity of, double dx, double dz, List<ModelBox> boxes) {
        var p = of.position();
        game.receive(observer, of.id, of.uuid, p.x + dx, p.y, p.z + dz, 0, boxes);
    }

    // poses kept, of the tries
    int taken(Mode m, LivingEntity of, False pose) {
        mode(m);
        int n = 0;
        for (int i = 0; i < TRIES; i++) {
            game.clear(level);
            level.tick += 10;
            pose.send(new Random(i));
            if (game.hasPose(of)) n++;
        }
        return n;
    }

    void refused(String why, LivingEntity of, False pose) {
        assertEquals(TRIES, taken(Mode.OFF, of, pose), "as it was");
        assertEquals(0, taken(Mode.ON, of, pose), why);
        assertEquals(Map.of(why, TRIES), PoseCheck.WHY);
        assertEquals(TRIES, taken(Mode.WATCH, of, pose), "only counted");
        assertEquals(Map.of(why, TRIES), PoseCheck.WHY);
    }

    @Test
    void anHonestPoseIsTaken() {
        assertEquals(TRIES, taken(Mode.ON, zombie, r -> send(zombie, r.nextDouble() * 0.2, 0, body("minecraft:zombie", 1, r, 0.8))));
        assertEquals(Map.of(), PoseCheck.WHY);
    }

    @Test
    void itsOwnIsNot() {
        refused("own", observer, r -> send(observer, 0, 0, body("minecraft:zombie", 1, r, 0.3)));
    }

    @Test
    void aBodyBlownUp() {
        refused("bounds", zombie, r -> send(zombie, 0, 0, body("minecraft:zombie", 2 + r.nextDouble() * 5, r, 0)));
        // one part, as far as the server took them
        refused("bounds", zombie, r -> {
            var boxes = body("minecraft:zombie", 1, r, 0);
            boxes.set(0, moved(boxes.getFirst(), 1.5 + r.nextDouble() * 10, 0, 0, 1));
            send(zombie, 0, 0, boxes);
        });
        refused("scale", zombie, r -> send(zombie, 0, 0, body("minecraft:zombie", 1.25, r, 0)));
    }

    @Test
    void aBodyShrunk() {
        refused("scale", zombie, r -> send(zombie, 0, 0, body("minecraft:zombie", 0.05 + r.nextDouble() * 0.7, r, 0)));
        // a finger of each part but two; or a head alone; or under names of nobody
        refused("small", zombie, r -> {
            var boxes = body("minecraft:zombie", 1, r, 0);
            boxes.removeIf(b -> !b.part().endsWith("head"));
            send(zombie, 0, 0, boxes);
        });
        refused("small", zombie, r -> send(zombie, 0, 0, List.of(new ModelBox("mine", -0.1, 0, -0.1, 0.2, 0, 0, 0, 0.2, 0, 0, 0, 0.2))));
    }

    @Test
    void aBodyForAHead() {
        refused("head", zombie, r -> {
            var boxes = body("minecraft:zombie", 1, r, 0);
            for (int i = 0; i < boxes.size(); i++) if (boxes.get(i).part().endsWith("head"))
                boxes.set(i, new ModelBox(boxes.get(i).part(), -0.4, 0, -0.4, 0.8, 0, 0, 0, 1.9, 0, 0, 0, 0.8));
            send(zombie, 0, 0, boxes);
        });
    }

    @Test
    void aBodyAsideStandsWhereItsMobIs() {
        // the server took it up to four blocks from where the mob is
        for (Mode m : new Mode[] { Mode.OFF, Mode.WATCH, Mode.ON }) {
            mode(m);
            double least = 9, most = 0;
            for (int i = 0; i < TRIES; i++) {
                Random r = new Random(i);
                game.clear(level);
                level.tick += 10;
                double a = r.nextDouble() * 7, far = 0.26 + r.nextDouble() * 3.6;
                send(zombie, Math.cos(a) * far, Math.sin(a) * far, body("minecraft:zombie", 1, r, 0));
                assertTrue(game.hasPose(zombie));
                var shot = game.beginShot(observer);
                double off = Math.sqrt(game.standOrigin(zombie).lengthSqr());
                game.endShot(shot);
                least = Math.min(least, off);
                most = Math.max(most, off);
            }
            assertEquals(m == Mode.OFF ? Map.of() : Map.of("place", TRIES), PoseCheck.WHY);
            if (m == Mode.ON) assertEquals(0.25, most, 1e-9);
            else assertTrue(least > 0.25 && most > 3.5, "as it was: " + least + " to " + most);
        }
    }

    @Test
    void twoPlacesDoNotMakeAWayOff() {
        // it was here, then stepped away with a teleport: seen there, then here, a client's poses would send it flying
        for (Mode m : new Mode[] { Mode.OFF, Mode.ON }) {
            mode(m);
            game.clear(level);
            ClientHitsBase.SIGHT.clear();
            var places = ClientHitsBase.SIGHT.places;
            places.begin(level, 0);
            places.put(zombie.id, new Body(3.2, 0, -0.3, 3.8, HEIGHT, 0.3, 0.7));
            places.end();
            for (int i = 1; i < 5; i++) {
                places.begin(level, i * 50);
                places.put(zombie.id, new Body(3.2 - i * 0.9, 0, -0.3, 3.8 - i * 0.9, HEIGHT, 0.3, 0.7));
                places.end();
            }
            now = 200;
            level.tick = 100;
            send(zombie, 3.5, 0, body("minecraft:zombie", 1, new Random(0), 0));
            level.tick = 101;
            send(zombie, 0, 0, body("minecraft:zombie", 1, new Random(0), 0));
            level.tick = 105;
            var shot = game.beginShot(observer);
            double x = game.standOrigin(zombie).x();
            game.endShot(shot);
            if (m == Mode.OFF) assertEquals(-14, x, 1e-9, "as it was: 14 blocks off");
            else assertEquals(0, x, 1e-9);
        }
    }

    // ---------------------------------------------------------------- every kind

    @Test
    void everyKindsOwnBodyIsItsOwn() {
        Map<String, String> bad = new TreeMap<>();
        int n = 0;
        for (var e : HeadProfiles.all().entrySet()) {
            if (e.getValue().parts().isEmpty()) continue;
            for (double scale : new double[] { 0.5, 1, 1.1, 4 }) for (int i = 0; i < 4; i++) {
                String why = HeadProfiles.misfit(e.getKey(), body(e.getKey(), scale, new Random(i), i * 0.4), 0, scale);
                if (why != null) bad.put(e.getKey() + " " + scale + " " + i, why);
                n++;
            }
            // and as it stands within the reach given it, in a box as narrow as may be
            double[] x = HeadProfiles.extent(e.getKey());
            double w = x[0], h = x[1];
            Body b = new Body(-w / 2, 0, -w / 2, w / 2, h, w / 2, Body.mob(e.getKey(), false, 1, 1, w, h, false));
            String why = PoseCheck.problem(new PoseCheck.Whose(e.getKey(), w, h, 1, b), body(e.getKey(), 1, new Random(0), 0), 0, 0.25);
            if (why != null) bad.put(e.getKey() + " stands", why);
        }
        assertEquals(Map.of(), bad);
        assertTrue(n > 4000, n + " bodies");
    }

    @Test
    void anUnknownKindHasOnlyItsBounds() {
        assertNull(HeadProfiles.misfit("some:mob", body("minecraft:zombie", 3, null, 0), 0, 1));
        Body b = new Body(-0.3, 0, -0.3, 0.3, 1.8, 0.3, Body.UNKNOWN);
        var w = new PoseCheck.Whose("some:mob", 0.6, 1.8, 1, b);
        assertNull(PoseCheck.problem(w, body("minecraft:zombie", 1.2, null, 0), 0, 0.25));
        assertEquals("bounds", PoseCheck.problem(w, body("minecraft:zombie", 3, null, 0), 0, 0.25));
    }

    @Test
    void aSlimArmedPlayerIsOne() {
        var boxes = body("minecraft:mannequin", 1, null, 0);
        boxes.replaceAll(b -> b.part().contains("arm") || b.part().contains("sleeve")
                ? new ModelBox(b.part(), b.x(), b.y(), b.z(), b.ux() * 4 / 3, 0, 0, b.vx(), b.vy(), b.vz(), b.wx(), b.wy(), b.wz()) : b);
        assertNull(HeadProfiles.misfit("minecraft:player", boxes, 0, 1));
        assertFalse(boxes.isEmpty());
    }

    // the server's own body of a player (build): for whom only their own client speaks
    @Test
    void theServersBodyGivesWayToAFreshPoseOfAnother() {
        mode(Mode.ON);
        List<ModelBox> built = body("minecraft:zombie", 1, new Random(1), 0), drawn = body("minecraft:zombie", 1, new Random(2), 0.3);
        game.build(level, zombie, 0, () -> built);
        long put = game.caught(level, zombie);
        assertEquals(level.tick, put);
        // drawn by another's client within the very tick: theirs stays, for as long as a pose lasts
        send(zombie, 0, 0, drawn);
        long caught = level.tick;
        for (int i = 0; i <= ModelHitsBase.MAX_SYNC_AGE; i++) {
            game.build(level, zombie, 0, () -> built);
            assertEquals(caught, game.caught(level, zombie), "tick " + i);
            level.tick++;
        }
        game.build(level, zombie, 0, () -> built);
        assertEquals(level.tick, game.caught(level, zombie));
        game.unbuild(level);
        assertFalse(game.hasPose(zombie));
        // the guard off again, a client's pose is not the server's to take back
        send(zombie, 0, 0, drawn);
        game.unbuild(level);
        assertTrue(game.hasPose(zombie));
    }

    @Test
    void theHostOfItsOwnWorldIsBelievedOfItself() {
        mode(Mode.ON);
        send(observer, 0, 0, body("minecraft:zombie", 1, new Random(1), 0.3));
        assertFalse(game.hasPose(observer));
        host = true;
        send(observer, 0, 0, body("minecraft:zombie", 1, new Random(1), 0.3));
        assertTrue(game.hasPose(observer));
        // of the others it may say no more than any client
        send(zombie, 0, 0, body("minecraft:zombie", 0.05, new Random(1), 0.3));
        assertFalse(game.hasPose(zombie));
    }
}
