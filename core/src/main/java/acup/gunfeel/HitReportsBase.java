package acup.gunfeel;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The client's side of its player's bullets hitting what it saw them hit (26.2's HitReports): the bullets it follows,
 * what they hit and how far their path is tested, gathered into a report once a tick (HitReport, ClientHitsBase). The
 * version finds what a path meets on its models and sends the report.
 */
public final class HitReportsBase {
    private HitReportsBase() {
    }

    private static final class Followed {
        float tested = -1;
        boolean dirty;
        final List<HitReport.Claim> claims = new ArrayList<>();
        /** whom it has hit: once each, as the server takes them */
        final Set<Integer> had = new HashSet<>(4);
    }

    private static final Map<Integer, Followed> FOLLOWED = new LinkedHashMap<>();
    /** the stand: each hit as it was reported, by the bullet */
    public static final List<int[]> STAND_LOG = new ArrayList<>();
    public static boolean standLog;

    /** this player's shot {@code id}, to follow and report (the version asked: theirs, followed here, clientHits on) */
    public static void follow(int id) {
        FOLLOWED.put(id, new Followed());
        if (FOLLOWED.size() > 1024) FOLLOWED.remove(FOLLOWED.keySet().iterator().next());
    }

    /** this player's shot {@code id} not followed here (no tracers, NTM draws the round): the server decides its hits */
    public static void untracked(int id) {
        Followed f = new Followed();
        f.tested = Float.NaN;
        f.dirty = true;
        FOLLOWED.put(id, f);
    }

    /** the bullet met mob {@code entity} at {@code point}, part {@code zone}, {@code age} ticks from its start */
    public static void hit(int bullet, int entity, double age, Vec3d point, byte zone) {
        Followed f = FOLLOWED.get(bullet);
        // a stretch of its way that began inside a mob enters another part of the same one
        if (f == null || !f.had.add(entity)) return;
        f.claims.add(new HitReport.Claim(entity, (float) age, point, zone));
        f.dirty = true;
        if (standLog) STAND_LOG.add(new int[] { bullet, entity, zone });
    }

    /** the bullet's path is tested up to {@code age} ticks from its start (+∞: it is done) */
    public static void tested(int bullet, double age) {
        Followed f = FOLLOWED.get(bullet);
        if (f == null || Float.isNaN(f.tested) || age <= f.tested) return;
        f.tested = (float) age;
        f.dirty = true;
    }

    /** once a tick: what changed since, for the server (null: nothing followed); the bullets done are let go */
    public static List<HitReport.Entry> tick() {
        if (FOLLOWED.isEmpty()) return null;
        List<HitReport.Entry> out = new ArrayList<>();
        var it = FOLLOWED.entrySet().iterator();
        while (it.hasNext()) {
            var e = it.next();
            Followed f = e.getValue();
            if (!f.dirty) continue;
            if (out.size() >= HitReport.MAX_ENTRIES) break;
            List<HitReport.Claim> claims = f.claims.size() <= HitReport.MAX_CLAIMS ? List.copyOf(f.claims)
                    : List.copyOf(f.claims.subList(0, HitReport.MAX_CLAIMS));
            out.add(new HitReport.Entry(e.getKey(), f.tested, claims));
            f.claims.clear();
            f.dirty = false;
            if (Float.isNaN(f.tested) || f.tested == Float.POSITIVE_INFINITY) it.remove();
        }
        return out;
    }

    public static void clear() {
        FOLLOWED.clear();
    }
}
