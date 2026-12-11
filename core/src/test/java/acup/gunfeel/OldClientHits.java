package acup.gunfeel;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import acup.gunfeel.HitFakes.Bullet;
import acup.gunfeel.HitFakes.Ent;
import acup.gunfeel.HitFakes.Player;
import acup.gunfeel.HitFakes.V3;

/**
 * 26.2's ClientHits as it was at fd26003, word for word but for the game's types (HitFakes): EntityBulletBaseMK4 a
 * Bullet, Entity an Ent, ServerPlayer a Player, Vec3 a V3, the report's records OClaim and OEntry; the logs and the
 * stand's blocks go to LOG.
 */
final class OldClientHits {
    private OldClientHits() {
    }

    record OClaim(int entity, float age, V3 point, byte zone) {
    }

    record OEntry(int bullet, float tested, List<OClaim> claims) {
    }

    static final class State {
        boolean client;
        float tested = -1;
        final List<OClaim> claims = new ArrayList<>();
        final Set<Integer> used = new HashSet<>();
        int waited;
        boolean decides;
        OClaim current;
        V3 start;
        double reach;
        Player shooter;
        final java.util.Map<Object, Double> standPierced = new java.util.HashMap<>();
        double standHit = Double.POSITIVE_INFINITY;
    }

    static long taken, refused, late, timedOut, held;
    static final List<int[]> STAND_LOG = java.util.Collections.synchronizedList(new ArrayList<>());
    static volatile boolean standLog;
    static final List<String> LOG = new ArrayList<>();

    static void standBlock(Bullet b, Object pos) {
        if (b.holder && state(b).client) LOG.add("block " + b.getId() + " " + pos);
    }

    static State state(Bullet b) {
        return b.oldState;
    }

    static void receive(Player player, List<OEntry> entries) {
        for (var e : entries) {
            Object found = player.level().getEntity(e.bullet());
            if (!(found instanceof Bullet b) || b.getOwner() != player || !(b.holder)) {
                late += e.claims().size();
                continue;
            }
            State s = state(b);
            if (!s.client) continue;
            if (Float.isNaN(e.tested())) {
                s.client = false;
                continue;
            }
            if (e.tested() > s.tested) s.tested = e.tested();
            for (var c : e.claims()) {
                if (check(b, s, c)) s.claims.add(c);
                else {
                    refused++;
                    s.client = false;
                    s.claims.clear();
                    break;
                }
            }
        }
    }

    static boolean check(Bullet b, State s, OClaim c) {
        if (ClientHitRules.badAge(c.age(), b.expires)) return why("age");
        V3 p = c.point();
        if (!Double.isFinite(p.x()) || !Double.isFinite(p.y()) || !Double.isFinite(p.z())) return why("point");
        if (s.used.contains(c.entity())) return why("used");
        Ent e = entity(b, c.entity());
        if (e == null || !e.isAlive() || e.level() != b.level()) {
            if (standLog) LOG.add("refused " + c.entity() + " on " + b.getId() + ": " + (e == null ? "none" : e.getId() + " alive " + e.isAlive()));
            return why("target");
        }
        if (e == s.shooter && c.age() < b.selfDamageDelay) return why("shooter");
        if (s.start.distanceTo(p) > s.reach) return why("reach");
        return e.within(p.x(), p.y(), p.z()) || why("far");
    }

    private static Ent entity(Bullet b, int id) {
        return b.level().getEntity(id) instanceof Ent e ? e : null;
    }

    static final java.util.Map<String, Integer> WHY = new java.util.concurrent.ConcurrentHashMap<>();

    private static boolean why(String reason) {
        WHY.merge(reason, 1, Integer::sum);
        return false;
    }

    static boolean hold(Bullet b) {
        State s = state(b);
        s.decides = false;
        if (!s.client) return false;
        if (s.shooter.isRemoved() || s.shooter.level() != b.level()) {
            s.client = false;
            return false;
        }
        if (ClientHitRules.testedThrough(s.tested, b.ticksInAir) || !b.near) {
            s.waited = 0;
            s.decides = true;
            return false;
        }
        if (s.waited < ClientHitRules.patience(s.shooter.latency)) {
            s.waited++;
            held++;
            return true;
        }
        if (standLog && timedOut % 50 == 0) LOG.add("timeout " + b.getId() + " " + b.ticksInAir + " " + s.tested);
        s.waited = 0;
        s.client = false;
        s.claims.clear();
        timedOut++;
        return false;
    }

    static boolean decides(Object bullet) {
        return bullet instanceof Bullet b && b.holder && state(b).decides;
    }

    static List<Ent> candidates(Bullet b, List<Ent> list) {
        State s = state(b);
        if (s.claims.isEmpty()) return list;
        List<Ent> out = null;
        for (var c : s.claims) {
            if (ClientHitRules.later(c.age(), b.ticksInAir) || s.used.contains(c.entity())) continue;
            Ent e = entity(b, c.entity());
            if (e == null || !e.isAlive() || list.contains(e) || (out != null && out.contains(e))) continue;
            if (out == null) out = new ArrayList<>(list);
            out.add(e);
        }
        return out == null ? list : out;
    }

    static java.util.Optional<V3> clip(Bullet b, Ent target) {
        var c = claim(state(b), target, b.ticksInAir);
        return c == null ? java.util.Optional.empty() : java.util.Optional.of(c.point());
    }

    private static OClaim claim(State s, Ent target, int ticks) {
        if (s.used.contains(target.getId())) return null;
        for (var c : s.claims) if (c.entity() == target.getId() && ClientHitRules.due(c.age(), ticks)) return c;
        return null;
    }

    static void impact(Bullet b, Ent target) {
        if (!(b.holder)) return;
        State s = state(b);
        s.current = null;
        if (s.decides) {
            var c = claim(s, target, b.ticksInAir);
            if (c != null) {
                s.current = c;
                s.claims.remove(c);
                taken++;
            }
        }
        if (standLog && s.client) s.standHit = Math.min(s.standHit, (s.current != null ? s.current.point() : target.position()).distanceTo(b.position()));
        if (standLog && s.client) STAND_LOG.add(new int[] { b.getId(), target.getId(), s.current == null ? -1 : s.current.zone() });
        s.used.add(target.getId());
    }

    static void tickEnd(Bullet b) {
        if (!(b.holder)) return;
        State s = state(b);
        s.decides = false;
        if (standLog) for (var e : s.standPierced.entrySet()) if (e.getValue() < s.standHit + 0.5) standBlock(b, e.getKey());
        s.standPierced.clear();
        s.standHit = Double.POSITIVE_INFINITY;
    }

    static void impactEnd(Bullet b) {
        if (b.holder) state(b).current = null;
    }

    static ModelHeads.Hit part(Bullet b, Ent target, boolean modelHits) {
        if (!(b.holder) || !modelHits) return null;
        var c = state(b).current;
        if (c == null || c.entity() != target.getId()) return null;
        return ClientHitRules.part(c.zone());
    }
}
