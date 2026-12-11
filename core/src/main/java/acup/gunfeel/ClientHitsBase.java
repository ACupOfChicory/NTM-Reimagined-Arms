package acup.gunfeel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The server's side of a player's bullet hitting what its client saw it hit (26.2's ClientHits, which see): the
 * bullet's state, the report taken in and checked against mistakes, the tick held for the report, the client's hits
 * given to the bullet's tick. The game is reached through {@link Game}, which the version passes in.
 */
public final class ClientHitsBase {
    private ClientHitsBase() {
    }

    /** what a player's bullet has from its client, kept on the bullet */
    public static final class State {
        /** the client's: it tests the path and reports; false: the server decides as before */
        public boolean client;
        /** the client tested the path up to this many ticks from the start */
        public float tested = -1;
        /** the hits reported and not taken yet; the mobs already hit */
        public final List<HitReport.Claim> claims = new ArrayList<>();
        public final Set<Integer> used = new HashSet<>();
        /** ticks it has waited at this tick; this tick goes by the client's hits */
        public int waited;
        public boolean decides;
        /** the hit the bullet's impact under way is (HeadDamage: its part) */
        public HitReport.Claim current;
        public Vec3d start;
        public double reach;
        /** the shooter (the version's player) */
        public Object shooter;
        /** the stand: this tick's blocks gone through (the version's), by their distance; where it hit a mob */
        public final Map<Object, Double> standPierced = new HashMap<>();
        public double standHit = Double.POSITIVE_INFINITY;
    }

    /**
     * The game for these checks: B a bullet, E a mob, a player or a part of one, P a player. Only reads of the world,
     * as the version's ClientHits had them inline.
     */
    public interface Game<B, E, P> {
        /** the player's own bullet {@code id} in its world, one that keeps a State; null: none (gone, not theirs) */
        B bullet(P player, int id);

        State state(B b);

        /** a mob, a player or a part of one by its id in the bullet's world; null: none */
        E entity(B b, int id);

        int id(E e);

        int bulletId(B b);

        boolean alive(E e);

        /** the mob is in the bullet's world */
        boolean sameLevel(E e, B b);

        int expires(B b);

        int selfDamageDelay(B b);

        int ticksInAir(B b);

        /** the point within the mob's box widened by its model's reach and 8 */
        boolean within(E e, Vec3d p);

        /** the shooter gone: removed, or in another world than the bullet */
        boolean shooterGone(B b, Object shooter);

        /** ticks a bullet waits for its report (ClientHitRules.patience by the shooter's ping) */
        int patience(Object shooter);

        /** a mob near this tick's path */
        boolean near(B b);

        Vec3d position(B b);

        Vec3d entityPosition(E e);

        /** the stand: a block the bullet went through before what it hit */
        void standBlock(B b, Object pos);

        /** the stand's log: a hit refused for its target, {@code e} null: none */
        void refusedTarget(B b, HitReport.Claim c, E e);

        /** the stand's log: a bullet's report not come in time */
        void timedOutLog(B b, State s);
    }

    // ---------------------------------------------------------------- counts (the stand, the test log)

    /** reports' hits taken, refused by the checks, come after the bullet was gone; ticks held, ticks taken by the server's poses */
    public static long taken, refused, late, timedOut, held;

    /** the stand: each hit a player's bullet took, {bullet, mob, the client's part or -1: by the server's poses} */
    public static final List<int[]> STAND_LOG = Collections.synchronizedList(new ArrayList<>());
    public static volatile boolean standLog;

    /** the stand: why hits were refused */
    public static final Map<String, Integer> WHY = new ConcurrentHashMap<>();

    private static boolean why(String reason) {
        WHY.merge(reason, 1, Integer::sum);
        return false;
    }

    // ---------------------------------------------------------------- the report comes in

    public static <B, E, P> void receive(Game<B, E, P> g, P player, List<HitReport.Entry> entries) {
        for (var e : entries) {
            B b = g.bullet(player, e.bullet());
            if (b == null) {
                late += e.claims().size();
                continue;
            }
            State s = g.state(b);
            if (!s.client) continue;
            if (Float.isNaN(e.tested())) {
                // the client does not follow it (no tracers, holes or effects): the server decides
                s.client = false;
                continue;
            }
            if (e.tested() > s.tested) s.tested = e.tested();
            for (var c : e.claims()) {
                if (check(g, b, s, c)) s.claims.add(c);
                else {
                    // a hit it cannot take: the rest of this bullet's way by the server's poses, not through the mob
                    refused++;
                    s.client = false;
                    s.claims.clear();
                    break;
                }
            }
        }
    }

    /** a hit's checks against mistakes */
    static <B, E, P> boolean check(Game<B, E, P> g, B b, State s, HitReport.Claim c) {
        if (ClientHitRules.badAge(c.age(), g.expires(b))) return why("age");
        Vec3d p = c.point();
        if (!Double.isFinite(p.x()) || !Double.isFinite(p.y()) || !Double.isFinite(p.z())) return why("point");
        if (s.used.contains(c.entity())) return why("used");
        E e = g.entity(b, c.entity());
        if (e == null || !g.alive(e) || !g.sameLevel(e, b)) {
            if (standLog) g.refusedTarget(b, c, e);
            return why("target");
        }
        // its shooter only once it is out of the gun's guard, as NTM has it
        if (e == s.shooter && c.age() < g.selfDamageDelay(b)) return why("shooter");
        if (s.start.distanceTo(p) > s.reach) return why("reach");
        // the right mob: the point within its reach on the server (a running mob is a ping further on)
        return g.within(e, p) || why("far");
    }

    // ---------------------------------------------------------------- the bullet's tick

    /** at the start of the bullet's tick: true holds it there this tick, its report to come */
    public static <B, E, P> boolean hold(Game<B, E, P> g, B b) {
        State s = g.state(b);
        s.decides = false;
        if (!s.client) return false;
        if (g.shooterGone(b, s.shooter)) {
            s.client = false;
            return false;
        }
        // this tick's path: from the bullet's age to one tick on
        if (ClientHitRules.testedThrough(s.tested, g.ticksInAir(b)) || !g.near(b)) {
            s.waited = 0;
            s.decides = true;
            return false;
        }
        if (s.waited < g.patience(s.shooter)) {
            s.waited++;
            held++;
            return true;
        }
        // no report by then: this tick and the rest of its way by the server's poses
        if (standLog && timedOut % 50 == 0) g.timedOutLog(b, s);
        s.waited = 0;
        s.client = false;
        s.claims.clear();
        timedOut++;
        return false;
    }

    /** the mobs the client hit by this tick and not taken yet, added to the game's list (a mob a ping on from where it was seen) */
    public static <B, E, P> List<E> candidates(Game<B, E, P> g, B b, List<E> list) {
        State s = g.state(b);
        if (s.claims.isEmpty()) return list;
        List<E> out = null;
        for (var c : s.claims) {
            if (ClientHitRules.later(c.age(), g.ticksInAir(b)) || s.used.contains(c.entity())) continue;
            E e = g.entity(b, c.entity());
            if (e == null || !g.alive(e) || list.contains(e) || (out != null && out.contains(e))) continue;
            if (out == null) out = new ArrayList<>(list);
            out.add(e);
        }
        return out == null ? list : out;
    }

    /** the client's hit on {@code target} this tick, not taken yet; null: none */
    public static HitReport.Claim claim(State s, int target, int ticks) {
        if (s.used.contains(target)) return null;
        for (var c : s.claims) if (c.entity() == target && ClientHitRules.due(c.age(), ticks)) return c;
        return null;
    }

    /** the impact on {@code target} begins: the hit it is (its part), and the mob is hit */
    public static <B, E, P> void impact(Game<B, E, P> g, B b, E target) {
        State s = g.state(b);
        s.current = null;
        int id = g.id(target);
        if (s.decides) {
            var c = claim(s, id, g.ticksInAir(b));
            if (c != null) {
                s.current = c;
                s.claims.remove(c);
                taken++;
            }
        }
        if (standLog && s.client) s.standHit = Math.min(s.standHit, (s.current != null ? s.current.point() : g.entityPosition(target)).distanceTo(g.position(b)));
        if (standLog && s.client) STAND_LOG.add(new int[] { g.bulletId(b), id, s.current == null ? -1 : s.current.zone() });
        s.used.add(id);
    }

    /** the tick is over: an impact from outside it is not the client's */
    public static <B, E, P> void tickEnd(Game<B, E, P> g, B b) {
        State s = g.state(b);
        s.decides = false;
        if (standLog) for (var e : s.standPierced.entrySet()) if (e.getValue() < s.standHit + 0.5) g.standBlock(b, e.getKey());
        s.standPierced.clear();
        s.standHit = Double.POSITIVE_INFINITY;
    }

    /** the part the client saw the bullet under way hit on {@code target}, or null: the server's poses decide */
    public static ModelHeads.Hit part(State s, int target) {
        var c = s.current;
        if (c == null || c.entity() != target) return null;
        return ClientHitRules.part(c.zone());
    }
}
