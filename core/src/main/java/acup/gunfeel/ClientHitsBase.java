package acup.gunfeel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import acup.gunfeel.guard.Body;
import acup.gunfeel.guard.BulletPath;
import acup.gunfeel.guard.Floods;
import acup.gunfeel.guard.GuardSettings;
import acup.gunfeel.guard.HeadShape;
import acup.gunfeel.guard.HeadWatch;
import acup.gunfeel.guard.Sight;

/**
 * The server's side of a player's bullet hitting what its client saw it hit (26.2's ClientHits, which see): the
 * bullet's state, the report taken in and checked, the tick held for the report, the client's hits given to the
 * bullet's tick. A hit counts only at a point of the way the server's own bullet flew (BulletPath), on one that was
 * there when the shooter may have seen it (Sight); GuardSettings. The game is reached through {@link Game}, which the
 * version passes in.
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
        /** the way it flew here; the hits found to lie on it */
        public final BulletPath path = new BulletPath();
        public final Set<HitReport.Claim> onPath = new HashSet<>();
        /** those said to be on the head and not on it here, and the part each is on */
        public final Map<HitReport.Claim, Byte> notHead = new HashMap<>();
        /** the mobs of the hits reported, taken or not: a client says each once */
        public final Set<Integer> claimed = new HashSet<>();
        /** where its way starts, as its client was told (null: at the bullet); its fall, blocks a tick a tick */
        public Vec3d eye;
        public double fall;
        /** when its client was told of it (Places' clock); below 0: its first report has come */
        public long told = -1;
        /** ticks it has waited at this tick; this tick goes by the client's hits */
        public int waited;
        /** ticks it has waited in all: a client that reports its way bit by bit would hold it for as long as it likes */
        public int life;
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

        /** its head as the server has it now; null: not known here, and the client's word stands */
        default HeadShape head(E e) {
            return null;
        }

        /** its kind, for the counts */
        default String kind(E e) {
            return "mob";
        }

        /** the mob as it is now */
        Body body(E e);

        /** its world, as Places was told it */
        Object world(E e);

        /** the player's id, the game's ping to them (ms), the computer's time (ms) */
        int playerId(P player);

        int ping(P player);

        long now();

        /** the shooter gone: removed, or in another world than the bullet */
        boolean shooterGone(B b, Object shooter);

        /** ticks a bullet waits for its report (ClientHitRules.patience by the shooter's ping) */
        int patience(Object shooter);

        /** it goes on through what it hits */
        boolean penetrates(B b);

        /** it goes through every block: none is looked for on its way */
        default boolean throughBlocks(B b) {
            return false;
        }

        /** it is no more in the world */
        boolean gone(B b);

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

    /** the stand: each hit a player's bullet took, {bullet, mob, the client's part or -1: by the server's poses, the part counted} */
    public static final List<int[]> STAND_LOG = Collections.synchronizedList(new ArrayList<>());
    public static volatile boolean standLog;
    /** the stand: the bullets whose way the server took from the client, and why: a check's name, or "silent" */
    public static final Map<Integer, String> STAND_LEFT = new ConcurrentHashMap<>();
    /** the stand's: ticks each bullet has waited over its whole life, by its id */
    public static final Map<Integer, Integer> STAND_WAITED = Collections.synchronizedMap(new HashMap<>());
    /** the stand: the hits such a bullet had after, found by the server alone, {bullet, mob} */
    /** the stand's: how far a hit said to be on the head was from it on the server, blocks */
    public record HeadOff(int bullet, int target, String kind, double off) {}

    public static final List<HeadOff> STAND_OFF = Collections.synchronizedList(new ArrayList<>());
    public static final List<int[]> STAND_SELF = Collections.synchronizedList(new ArrayList<>());
    private static String lastWhy = "";

    /** the stand: why hits were refused */
    public static final Map<String, Integer> WHY = new ConcurrentHashMap<>();

    /** how often a player's client may say what */
    public static final Floods FLOODS = new Floods();

    /** how far from the head the hits said to be on it were */
    public static final HeadWatch HEADS = new HeadWatch();

    /** where the others were, how late the reports come */
    public static final Sight SIGHT = new Sight();

    private static boolean why(String reason) {
        WHY.merge(reason, 1, Integer::sum);
        lastWhy = reason;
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
            if (s.told >= 0) {
                SIGHT.reported(g.playerId(player), s.told, g.now());
                s.told = -1;
            }
            if (Float.isNaN(e.tested())) {
                // the client does not follow it (no tracers, holes or effects): the server decides
                s.client = false;
                continue;
            }
            if (e.tested() > s.tested) s.tested = e.tested();
            for (var c : e.claims()) {
                // a second word on the same mob: the first is taken, and the list grows no longer than there are mobs
                if (!s.claimed.add(c.entity()) && GuardSettings.get().checks()) {
                    why("again");
                    if (GuardSettings.get().refuses()) continue;
                }
                // one that stops in what it hits has one hit in its life
                boolean more = !g.penetrates(b) && !(s.claims.isEmpty() && s.used.isEmpty());
                if (check(g, player, b, s, c) && (!more || !GuardSettings.get().checks() || why("one") || !GuardSettings.get().refuses())) {
                    s.claims.add(c);
                } else {
                    // a hit it cannot take: the rest of this bullet's way by the server's poses, not through the mob
                    refused++;
                    if (standLog) STAND_LEFT.putIfAbsent(e.bullet(), lastWhy);
                    s.client = false;
                    s.claims.clear();
                    break;
                }
            }
        }
    }

    // a hit said to be on the head: on the server's head too, at one of the places its shooter may have seen the mob at.
    // By the point the server's bullet went through: the one reported may lie off its way by the path's margin, enough
    // to be lifted from the chest to the head. If not on it, the hit stays and its part is the server's
    @SuppressWarnings("unchecked")
    private static <B, E, P> void head(Game<B, E, P> g, B b, State s, HitReport.Claim c, Vec3d at) {
        E e = g.entity(b, c.entity());
        if (e == null) return;
        P player = (P) s.shooter;
        HeadShape shape = g.head(e);
        GuardSettings guard = GuardSettings.get();
        int id = g.playerId(player), ping = g.ping(player);
        double off = shape == null ? Double.NaN : SIGHT.offHead(id, ping, g.id(e), g.world(e), g.body(e), shape, at, g.now(), guard);
        HEADS.add(g.kind(e), off);
        if (standLog) STAND_OFF.add(new HeadOff(g.bulletId(b), g.id(e), g.kind(e), off));
        if (!(off > guard.headMargin())) return;
        why("head");
        if (!guard.refuses()) return;
        boolean limb = SIGHT.onLimb(id, ping, g.id(e), g.world(e), g.body(e), shape, at, g.now(), guard);
        s.notHead.put(c, limb ? ClientHitRules.LIMB : ClientHitRules.BODY);
    }

    /** a hit's checks as it comes; where it lies is checked in the bullet's tick (flew) */
    static <B, E, P> boolean check(Game<B, E, P> g, P player, B b, State s, HitReport.Claim c) {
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
        // the right mob: it was there when the shooter may have seen it
        GuardSettings guard = GuardSettings.get();
        if (guard.checks()) {
            boolean there = SIGHT.saw(g.playerId(player), g.ping(player), g.id(e), g.world(e), g.body(e), p, g.now(), guard);
            if (!there) why("place");
            if (guard.refuses()) return there;
        }
        // unchecked: the point within its reach on the server (a running mob is a ping further on)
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
        if (s.waited < g.patience(s.shooter) && !outstayed(s)) {
            s.waited++;
            s.life++;
            held++;
            if (standLog) STAND_WAITED.merge(g.bulletId(b), 1, Integer::sum);
            return true;
        }
        // no report by then: this tick and the rest of its way by the server's poses
        if (standLog && timedOut % 50 == 0) g.timedOutLog(b, s);
        if (standLog) STAND_LEFT.putIfAbsent(g.bulletId(b), "silent");
        s.waited = 0;
        s.client = false;
        s.claims.clear();
        timedOut++;
        return false;
    }

    // it has waited as long as any bullet may: with the guard on its way is the server's from here; watching, counted once
    private static boolean outstayed(State s) {
        GuardSettings guard = GuardSettings.get();
        if (!guard.checks() || s.life < ClientHitRules.LIFE) return false;
        if (guard.refuses() || s.life == ClientHitRules.LIFE) why("slow");
        return guard.refuses();
    }

    /**
     * This tick's way is found, from {@code from} to {@code to}, {@code cut} there by a block: the hits due by now must
     * lie on it. One that does not: the report was false or the worlds differ, and this tick and the rest of the
     * bullet's way are the server's, so the shot itself is not lost.
     */
    public static <B, E, P> void flew(Game<B, E, P> g, B b, Vec3d from, Vec3d to, boolean cut) {
        State s = g.state(b);
        if (!s.client) return;
        int tick = g.ticksInAir(b);
        s.path.add(tick, from, to, cut);
        GuardSettings guard = GuardSettings.get();
        if (!guard.checks()) return;
        for (var c : s.claims) {
            if (ClientHitRules.later(c.age(), tick) || s.onPath.contains(c)) continue;
            var at = s.path.at(c.point(), c.age(), margin(s, guard, c));
            if (at == BulletPath.At.AHEAD) continue;
            if (at == BulletPath.At.OFF) {
                why("path");
                if (guard.refuses()) {
                    refused++;
                    if (standLog) STAND_LEFT.putIfAbsent(g.bulletId(b), lastWhy);
                    s.client = s.decides = false;
                    s.claims.clear();
                    return;
                }
            }
            s.onPath.add(c);
            if (c.zone() == ClientHitRules.HEAD) head(g, b, s, c, s.path.nearest(c.point(), c.age()));
        }
    }

    // the client flies its bullet on a smooth curve, the server a tick at a time and its fall before or after the move:
    // they part by half a tick's fall for each tick flown, and leave a bounce in the middle of a tick up to a whole tick's fall
    // apart in speed. Nothing for a bullet that does not fall, as NTM's fast ones do not
    private static double margin(State s, GuardSettings guard, HitReport.Claim c) {
        return guard.pathMargin() + (0.5 + s.path.cuts()) * s.fall * c.age();
    }

    // a hit the bullet's tick may take: found on its way, or nothing is checked
    private static boolean open(State s, HitReport.Claim c) {
        return s.onPath.contains(c) || !GuardSettings.get().checks();
    }

    /** as below, this tick's way being {@code from} to {@code to}: a bullet no block stops has not been told it (flew) */
    public static <B, E, P> List<E> candidates(Game<B, E, P> g, B b, List<E> list, Vec3d from, Vec3d to) {
        if (g.throughBlocks(b)) flew(g, b, from, to, false);
        return candidates(g, b, list);
    }

    /** the mobs the client hit by this tick and not taken yet, added to the game's list (a mob a ping on from where it was seen) */
    public static <B, E, P> List<E> candidates(Game<B, E, P> g, B b, List<E> list) {
        State s = g.state(b);
        if (s.claims.isEmpty()) return list;
        List<E> out = null;
        for (var c : s.claims) {
            if (ClientHitRules.later(c.age(), g.ticksInAir(b)) || s.used.contains(c.entity()) || !open(s, c)) continue;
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
        for (var c : s.claims) if (c.entity() == target && ClientHitRules.due(c.age(), ticks) && open(s, c)) return c;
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
        if (standLog && s.client) STAND_LOG.add(new int[] { g.bulletId(b), id, s.current == null ? -1 : s.current.zone(),
                s.current == null ? -1 : s.notHead.getOrDefault(s.current, s.current.zone()) });
        if (standLog && !s.client) STAND_SELF.add(new int[] { g.bulletId(b), id });
        s.used.add(id);
    }

    /** the tick is over: an impact from outside it is not the client's */
    public static <B, E, P> void tickEnd(Game<B, E, P> g, B b) {
        State s = g.state(b);
        s.decides = false;
        // stopped by a block before what the client says it hit: behind a wall
        if (s.client && !s.claims.isEmpty() && s.path.cuts() > 0 && GuardSettings.get().checks() && g.gone(b)) {
            for (var c : s.claims) if (!s.onPath.contains(c)) {
                why("path");
                refused++;
                if (standLog) STAND_LEFT.putIfAbsent(g.bulletId(b), lastWhy);
            }
            s.claims.clear();
        }
        if (standLog) for (var e : s.standPierced.entrySet()) if (e.getValue() < s.standHit + 0.5) g.standBlock(b, e.getKey());
        s.standPierced.clear();
        s.standHit = Double.POSITIVE_INFINITY;
    }

    /** the part the client saw the bullet under way hit on {@code target}, or null: the server's poses decide */
    public static ModelHeads.Hit part(State s, int target) {
        var c = s.current;
        if (c == null || c.entity() != target) return null;
        return ClientHitRules.part(s.notHead.getOrDefault(c, c.zone()));
    }
}
