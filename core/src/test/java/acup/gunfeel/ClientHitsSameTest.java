package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import acup.gunfeel.HitFakes.Bullet;
import acup.gunfeel.HitFakes.Ent;
import acup.gunfeel.HitFakes.Level;
import acup.gunfeel.HitFakes.Player;
import acup.gunfeel.HitFakes.V3;
import acup.gunfeel.OldClientHits.OClaim;
import acup.gunfeel.OldClientHits.OEntry;

/**
 * ClientHitsBase with 26.2's ClientHits around it (its Game and its facade's checks, as they read the fakes) against
 * the old ClientHits (OldClientHits) on random worlds and reports: each call's answer, each bullet's state, the counts,
 * the refusals, the stand's logs, bit for bit.
 */
class ClientHitsSameTest {
    final List<String> newLog = new ArrayList<>();
    /** what the runs went through: taken, refused, late, timed out, held, stand log; the refusals by why */
    final long[] seen = new long[6];
    final java.util.Map<String, Integer> whys = new java.util.TreeMap<>();

    /** 26.2's ClientHits.GAME on the fakes */
    final ClientHitsBase.Game<Bullet, Ent, Player> game = new ClientHitsBase.Game<>() {
        @Override public Bullet bullet(Player player, int id) {
            Object found = player.level().getEntity(id);
            return found instanceof Bullet b && b.getOwner() == player && b.holder ? b : null;
        }
        @Override public ClientHitsBase.State state(Bullet b) { return b.state; }
        @Override public Ent entity(Bullet b, int id) { return b.level().getEntity(id) instanceof Ent e ? e : null; }
        @Override public int id(Ent e) { return e.getId(); }
        @Override public int bulletId(Bullet b) { return b.getId(); }
        @Override public boolean alive(Ent e) { return e.isAlive(); }
        @Override public boolean sameLevel(Ent e, Bullet b) { return e.level() == b.level(); }
        @Override public int expires(Bullet b) { return b.expires; }
        @Override public int selfDamageDelay(Bullet b) { return b.selfDamageDelay; }
        @Override public int ticksInAir(Bullet b) { return b.ticksInAir; }
        @Override public boolean within(Ent e, Vec3d p) { return e.within(p.x(), p.y(), p.z()); }
        @Override public acup.gunfeel.guard.Body body(Ent e) { return new acup.gunfeel.guard.Body(e.minX, e.minY, e.minZ, e.maxX, e.maxY, e.maxZ, 0); }
        @Override public Object world(Ent e) { return e.level(); }
        @Override public int playerId(Player p) { return p.getId(); }
        @Override public int ping(Player p) { return p.latency; }
        @Override public long now() { return 0; }
        @Override public boolean shooterGone(Bullet b, Object shooter) {
            Player p = (Player) shooter;
            return p.isRemoved() || p.level() != b.level();
        }
        @Override public int patience(Object shooter) { return ClientHitRules.patience(((Player) shooter).latency); }
        @Override public boolean near(Bullet b) { return b.near; }
        @Override public boolean penetrates(Bullet b) { return true; }
        @Override public boolean gone(Bullet b) { return false; }
        @Override public Vec3d position(Bullet b) { return new Vec3d(b.x, b.y, b.z); }
        @Override public Vec3d entityPosition(Ent e) { return new Vec3d(e.x, e.y, e.z); }
        @Override public void standBlock(Bullet b, Object pos) { if (b.holder && b.state.client) newLog.add("block " + b.getId() + " " + pos); }
        @Override public void refusedTarget(Bullet b, HitReport.Claim c, Ent e) {
            newLog.add("refused " + c.entity() + " on " + b.getId() + ": " + (e == null ? "none" : e.getId() + " alive " + e.isAlive()));
        }
        @Override public void timedOutLog(Bullet b, ClientHitsBase.State s) { newLog.add("timeout " + b.getId() + " " + b.ticksInAir + " " + s.tested); }
    };

    static void reset() {
        OldClientHits.taken = OldClientHits.refused = OldClientHits.late = OldClientHits.timedOut = OldClientHits.held = 0;
        ClientHitsBase.taken = ClientHitsBase.refused = ClientHitsBase.late = ClientHitsBase.timedOut = ClientHitsBase.held = 0;
        OldClientHits.WHY.clear();
        ClientHitsBase.WHY.clear();
        OldClientHits.STAND_LOG.clear();
        ClientHitsBase.STAND_LOG.clear();
        OldClientHits.LOG.clear();
    }

    @Test
    void theSameAsTheOldOnRandomWorlds() {
        long ops = 0;
        // the checks the old one did not have are GuardHitsTest's
        acup.gunfeel.guard.GuardSettings.fix(new acup.gunfeel.guard.GuardSettings(acup.gunfeel.guard.GuardSettings.Mode.OFF, 0, 0, 0, 0));
        try {
            for (int seed = 0; seed < 400; seed++) ops += run(seed);
        } finally {
            acup.gunfeel.guard.GuardSettings.fix(null);
            reset();
            OldClientHits.standLog = ClientHitsBase.standLog = false;
        }
        System.out.println("ClientHitsSameTest: " + ops + " calls; taken, refused, late, timed out, held, stand log " + Arrays.toString(seen) + " why " + whys);
        for (int i = 0; i < 5; i++) org.junit.jupiter.api.Assertions.assertTrue(seen[i] > 0, "the runs went through each count: " + Arrays.toString(seen));
        org.junit.jupiter.api.Assertions.assertEquals(java.util.Set.of("age", "point", "used", "target", "shooter", "reach", "far"), whys.keySet());
    }

    int run(long seed) {
        seen[0] += ClientHitsBase.taken;
        seen[1] += ClientHitsBase.refused;
        seen[2] += ClientHitsBase.late;
        seen[3] += ClientHitsBase.timedOut;
        seen[4] += ClientHitsBase.held;
        seen[5] += ClientHitsBase.STAND_LOG.size();
        ClientHitsBase.WHY.forEach((k, v) -> whys.merge(k, v, Integer::sum));
        reset();
        newLog.clear();
        Random r = new Random(seed);
        Level[] levels = { new Level(), new Level() };
        List<Ent> ents = new ArrayList<>();
        List<Player> players = new ArrayList<>();
        List<Bullet> bullets = new ArrayList<>();
        int id = 1;
        for (int i = 0; i < 2; i++) {
            Player p = new Player(id++, levels[0]);
            p.latency = r.nextInt(400);
            box(r, p);
            players.add(p);
            ents.add(p);
            levels[0].entities.put(p.id, p);
        }
        for (int i = 0; i < 6; i++) {
            Ent e = new Ent(id++, levels[r.nextInt(5) == 0 ? 1 : 0]);
            box(r, e);
            ents.add(e);
            e.level.entities.put(e.id, e);
        }
        for (int i = 0; i < 4; i++) {
            Bullet b = new Bullet(id++, levels[0]);
            b.owner = players.get(r.nextInt(2));
            b.holder = r.nextInt(8) != 0;
            b.expires = 20 + r.nextInt(80);
            b.selfDamageDelay = r.nextInt(6);
            b.near = r.nextBoolean();
            b.x = r.nextGaussian() * 10;
            b.y = 64 + r.nextGaussian();
            b.z = r.nextGaussian() * 10;
            bullets.add(b);
            levels[0].entities.put(b.id, b);
        }
        int n = 300 + r.nextInt(300);
        for (int i = 0; i < n; i++) {
            Bullet b = bullets.get(r.nextInt(bullets.size()));
            Ent t = ents.get(r.nextInt(ents.size()));
            String at = "seed " + seed + " op " + i;
            switch (r.nextInt(16)) {
                case 0, 1 -> { // the bullet announced: what 26.2's announced sets, on both
                    if (!b.holder) break;
                    double reach = r.nextInt(4) == 0 ? r.nextDouble() * 3 : 20 + r.nextDouble() * 200;
                    b.oldState.client = b.state.client = true;
                    b.oldState.shooter = b.owner;
                    b.state.shooter = b.owner;
                    b.oldState.start = b.position();
                    b.state.start = new Vec3d(b.x, b.y, b.z);
                    b.oldState.reach = b.state.reach = reach;
                }
                case 2, 3, 4 -> { // a report
                    Player p = players.get(r.nextInt(2));
                    List<OEntry> oe = new ArrayList<>();
                    List<HitReport.Entry> ne = new ArrayList<>();
                    int k = r.nextInt(4);
                    for (int j = 0; j < k; j++) {
                        int bid = r.nextInt(6) == 0 ? 999 : r.nextInt(5) == 0 ? t.id : bullets.get(r.nextInt(bullets.size())).id;
                        float tested = switch (r.nextInt(6)) {
                            case 0 -> Float.NaN;
                            case 1 -> Float.POSITIVE_INFINITY;
                            default -> b.ticksInAir - 1 + r.nextFloat() * 4;
                        };
                        List<OClaim> oc = new ArrayList<>();
                        List<HitReport.Claim> nc = new ArrayList<>();
                        int m = r.nextInt(4);
                        for (int q = 0; q < m; q++) {
                            Ent e = ents.get(r.nextInt(ents.size()));
                            int eid = r.nextInt(8) == 0 ? 777 : e.id;
                            float age = switch (r.nextInt(8)) {
                                case 0 -> Float.NaN;
                                case 1 -> -1;
                                case 2 -> 200;
                                default -> r.nextFloat() * (b.ticksInAir + 4);
                            };
                            double x, y, z;
                            if (r.nextInt(10) == 0) {
                                x = Double.NaN;
                                y = 0;
                                z = 0;
                            } else if (r.nextInt(6) == 0) {
                                x = e.x + 40 + r.nextDouble() * 100;
                                y = e.y;
                                z = e.z;
                            } else {
                                x = e.x + r.nextGaussian() * 3;
                                y = e.y + r.nextGaussian() * 3;
                                z = e.z + r.nextGaussian() * 3;
                            }
                            byte zone = (byte) r.nextInt(3);
                            oc.add(new OClaim(eid, age, new V3(x, y, z), zone));
                            nc.add(new HitReport.Claim(eid, age, new Vec3d(x, y, z), zone));
                        }
                        oe.add(new OEntry(bid, tested, oc));
                        ne.add(new HitReport.Entry(bid, tested, nc));
                    }
                    if (r.nextBoolean()) { // a clean report of this bullet: its owner's, a mob it may take
                        p = b.owner;
                        Ent e = ents.get(r.nextInt(ents.size()));
                        float age = b.ticksInAir + r.nextFloat() * 1.5F - 0.5F;
                        float tested = b.ticksInAir + 1 + r.nextFloat() * 2;
                        double x = e.x + r.nextGaussian() * 0.2, y = e.y + 1, z = e.z + r.nextGaussian() * 0.2;
                        byte zone = (byte) r.nextInt(3);
                        oe.add(new OEntry(b.id, tested, List.of(new OClaim(e.id, age, new V3(x, y, z), zone))));
                        ne.add(new HitReport.Entry(b.id, tested, List.of(new HitReport.Claim(e.id, age, new Vec3d(x, y, z), zone))));
                    }
                    OldClientHits.receive(p, oe);
                    ClientHitsBase.receive(game, p, ne);
                }
                case 5, 6, 15 -> {
                    if (b.holder) assertEquals(OldClientHits.hold(b), ClientHitsBase.hold(game, b), at);
                }
                case 7 -> { // NTM's list for the tick, by decides
                    if (!b.holder) break;
                    List<Ent> list = new ArrayList<>();
                    for (Ent e : ents) if (r.nextInt(3) == 0) list.add(e);
                    boolean od = OldClientHits.decides(b), nd = b.state.decides;
                    assertEquals(od, nd, at);
                    if (!od) break;
                    List<Ent> o = OldClientHits.candidates(b, list), nw = ClientHitsBase.candidates(game, b, list);
                    assertEquals(o == list, nw == list, at);
                    assertEquals(o, nw, at);
                }
                case 8 -> {
                    if (!b.holder) break;
                    var o = OldClientHits.clip(b, t);
                    var c = ClientHitsBase.claim(b.state, t.getId(), b.ticksInAir);
                    assertEquals(o.isPresent(), c != null, at);
                    if (c != null) assertEquals(bits(o.get()), bits(c.point()), at);
                }
                case 9, 10 -> {
                    // mostly a mob the client claimed
                    if (!b.oldState.claims.isEmpty() && r.nextInt(3) != 0 && levels[0].getEntity(b.oldState.claims.get(r.nextInt(b.oldState.claims.size())).entity()) instanceof Ent e) t = e;
                    OldClientHits.impact(b, t);
                    if (b.holder) ClientHitsBase.impact(game, b, t);
                    if (r.nextBoolean()) {
                        boolean mh = r.nextInt(4) != 0;
                        var o = OldClientHits.part(b, t, mh);
                        var nh = !b.holder || !mh ? null : ClientHitsBase.part(b.state, t.getId());
                        assertEquals(o, nh, at);
                    }
                    if (r.nextBoolean()) {
                        OldClientHits.impactEnd(b);
                        if (b.holder) b.state.current = null;
                    }
                }
                case 11 -> {
                    OldClientHits.tickEnd(b);
                    if (b.holder) ClientHitsBase.tickEnd(game, b);
                    b.ticksInAir++;
                    b.x += 3;
                }
                case 12 -> { // the stand: a block gone through
                    if (b.holder && b.oldState.client) {
                        Object pos = r.nextInt(50);
                        double d = r.nextDouble() * 10;
                        b.oldState.standPierced.put(pos, d);
                        b.state.standPierced.put(pos, d);
                    }
                }
                case 13 -> { // the world changes
                    switch (r.nextInt(6)) {
                        case 0 -> t.alive = !t.alive;
                        case 1 -> b.near = !b.near;
                        case 2 -> players.get(r.nextInt(2)).latency = r.nextInt(1200);
                        case 3 -> players.get(r.nextInt(2)).removed = r.nextInt(6) == 0;
                        case 4 -> b.ticksInAir++;
                        default -> {
                            t.x += r.nextGaussian();
                            t.minX = t.x - 0.3;
                            t.maxX = t.x + 0.3;
                        }
                    }
                }
                case 14 -> OldClientHits.standLog = ClientHitsBase.standLog = r.nextBoolean();
                default -> {
                    if (b.holder) assertEquals(OldClientHits.decides(b), b.state.decides, at);
                }
            }
            same(bullets, at);
        }
        return n;
    }

    static void box(Random r, Ent e) {
        e.x = r.nextGaussian() * 10;
        e.y = 64 + r.nextGaussian();
        e.z = r.nextGaussian() * 10;
        e.minX = e.x - 0.3;
        e.maxX = e.x + 0.3;
        e.minY = e.y;
        e.maxY = e.y + 1.8;
        e.minZ = e.z - 0.3;
        e.maxZ = e.z + 0.3;
        e.radius = r.nextDouble() * 2;
    }

    void same(List<Bullet> bullets, String at) {
        assertEquals(OldClientHits.taken, ClientHitsBase.taken, at);
        assertEquals(OldClientHits.refused, ClientHitsBase.refused, at);
        assertEquals(OldClientHits.late, ClientHitsBase.late, at);
        assertEquals(OldClientHits.timedOut, ClientHitsBase.timedOut, at);
        assertEquals(OldClientHits.held, ClientHitsBase.held, at);
        assertEquals(OldClientHits.WHY, ClientHitsBase.WHY, at);
        assertEquals(OldClientHits.LOG, newLog, at);
        assertEquals(OldClientHits.STAND_LOG.size(), ClientHitsBase.STAND_LOG.size(), at);
        for (int i = 0; i < OldClientHits.STAND_LOG.size(); i++)
            assertEquals(Arrays.toString(OldClientHits.STAND_LOG.get(i)), Arrays.toString(Arrays.copyOf(ClientHitsBase.STAND_LOG.get(i), 3)), at);
        for (Bullet b : bullets) {
            var o = b.oldState;
            var s = b.state;
            String w = at + " bullet " + b.id;
            assertEquals(o.client, s.client, w);
            assertEquals(Float.floatToRawIntBits(o.tested), Float.floatToRawIntBits(s.tested), w);
            assertEquals(o.claims.size(), s.claims.size(), w);
            for (int i = 0; i < o.claims.size(); i++) assertEquals(text(o.claims.get(i)), text(s.claims.get(i)), w);
            assertEquals(o.used, s.used, w);
            assertEquals(o.waited, s.waited, w);
            assertEquals(o.decides, s.decides, w);
            assertEquals(o.current == null ? "-" : text(o.current), s.current == null ? "-" : text(s.current), w);
            assertEquals(Double.doubleToRawLongBits(o.standHit), Double.doubleToRawLongBits(s.standHit), w);
            assertEquals(o.standPierced, s.standPierced, w);
        }
    }

    static String bits(V3 p) {
        return Long.toHexString(Double.doubleToRawLongBits(p.x())) + " " + Long.toHexString(Double.doubleToRawLongBits(p.y())) + " "
                + Long.toHexString(Double.doubleToRawLongBits(p.z()));
    }

    static String bits(Vec3d p) {
        return Long.toHexString(Double.doubleToRawLongBits(p.x())) + " " + Long.toHexString(Double.doubleToRawLongBits(p.y())) + " "
                + Long.toHexString(Double.doubleToRawLongBits(p.z()));
    }

    static String text(OClaim c) {
        return c.entity() + " " + Float.floatToRawIntBits(c.age()) + " " + bits(c.point()) + " " + c.zone();
    }

    static String text(HitReport.Claim c) {
        return c.entity() + " " + Float.floatToRawIntBits(c.age()) + " " + bits(c.point()) + " " + c.zone();
    }
}
