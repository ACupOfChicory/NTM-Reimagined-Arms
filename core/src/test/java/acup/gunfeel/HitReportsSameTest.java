package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.Test;

import acup.gunfeel.HitFakes.V3;
import acup.gunfeel.OldClientHits.OClaim;
import acup.gunfeel.OldClientHits.OEntry;

/**
 * HitReportsBase with 26.2's HitReports around it (its checks of the shot, the point turned to core's) against the old
 * HitReports (fd26003, word for word but for the game's types) on random shots, hits and ticks: each report sent, bit
 * for bit, and the stand's log.
 */
class HitReportsSameTest {
    /** 26.2's HitReports as it was: Minecraft's player, ClientHits.on() and the connection as arguments */
    static final class Old {
        private static final class Followed {
            float tested = -1;
            boolean dirty;
            final List<OClaim> claims = new ArrayList<>();
            // since then: a mob once a bullet (HitReportOnceTest)
            final java.util.Set<Integer> had = new java.util.HashSet<>();
        }

        private static final Map<Integer, Followed> FOLLOWED = new LinkedHashMap<>();
        static final List<int[]> STAND_LOG = new ArrayList<>();
        static boolean standLog;
        static final int MAX_ENTRIES = 64, MAX_CLAIMS = 16;

        static boolean follow(Integer player, int owner, int id, boolean on) {
            if (player == null || owner != player || id < 0 || !on) return false;
            FOLLOWED.put(id, new Followed());
            if (FOLLOWED.size() > 1024) FOLLOWED.remove(FOLLOWED.keySet().iterator().next());
            return true;
        }

        static void untracked(Integer player, int owner, int id, boolean on) {
            if (player == null || owner != player || id < 0 || !on) return;
            Followed f = new Followed();
            f.tested = Float.NaN;
            f.dirty = true;
            FOLLOWED.put(id, f);
        }

        static void hit(int bullet, int entity, V3 point, byte zone, double age) {
            Followed f = FOLLOWED.get(bullet);
            if (f == null || !f.had.add(entity)) return;
            f.claims.add(new OClaim(entity, (float) age, point, zone));
            f.dirty = true;
            if (standLog) STAND_LOG.add(new int[] { bullet, entity, zone });
        }

        static void tested(int bullet, double age) {
            Followed f = FOLLOWED.get(bullet);
            if (f == null || Float.isNaN(f.tested) || age <= f.tested) return;
            f.tested = (float) age;
            f.dirty = true;
        }

        static List<OEntry> tick(boolean connected) {
            if (FOLLOWED.isEmpty()) return null;
            List<OEntry> out = new ArrayList<>();
            var it = FOLLOWED.entrySet().iterator();
            while (it.hasNext()) {
                var e = it.next();
                Followed f = e.getValue();
                if (!f.dirty) continue;
                if (out.size() >= MAX_ENTRIES) break;
                List<OClaim> claims = f.claims.size() <= MAX_CLAIMS ? List.copyOf(f.claims) : List.copyOf(f.claims.subList(0, MAX_CLAIMS));
                out.add(new OEntry(e.getKey(), f.tested, claims));
                f.claims.clear();
                f.dirty = false;
                if (Float.isNaN(f.tested) || f.tested == Float.POSITIVE_INFINITY) it.remove();
            }
            return !out.isEmpty() && connected ? out : null;
        }

        static void clear() {
            FOLLOWED.clear();
        }
    }

    /** 26.2's HitReports now */
    static boolean follow(Integer player, int owner, int id, boolean on) {
        if (player == null || owner != player || id < 0 || !on) return false;
        HitReportsBase.follow(id);
        return true;
    }

    static void untracked(Integer player, int owner, int id, boolean on) {
        if (player == null || owner != player || id < 0 || !on) return;
        HitReportsBase.untracked(id);
    }

    static List<HitReport.Entry> tick(boolean connected) {
        List<HitReport.Entry> out = HitReportsBase.tick();
        return out != null && !out.isEmpty() && connected ? out : null;
    }

    @Test
    void theSameReportsAsTheOld() {
        int sent = 0;
        try {
            for (int seed = 0; seed < 300; seed++) sent += run(seed);
        } finally {
            Old.clear();
            HitReportsBase.clear();
            Old.standLog = HitReportsBase.standLog = false;
            Old.STAND_LOG.clear();
            HitReportsBase.STAND_LOG.clear();
        }
        System.out.println("HitReportsSameTest: " + sent + " reports");
    }

    int run(long seed) {
        Old.clear();
        HitReportsBase.clear();
        Old.STAND_LOG.clear();
        HitReportsBase.STAND_LOG.clear();
        Random r = new Random(seed);
        int sent = 0;
        int ids = 1 + r.nextInt(r.nextInt(4) == 0 ? 1400 : 60);
        for (int i = 0; i < 2000; i++) {
            String at = "seed " + seed + " op " + i;
            int id = r.nextInt(ids) - (r.nextInt(30) == 0 ? ids : 0);
            switch (r.nextInt(10)) {
                case 0, 1 -> {
                    Integer player = r.nextInt(20) == 0 ? null : 5;
                    int owner = r.nextInt(10) == 0 ? 6 : 5;
                    boolean on = r.nextInt(15) != 0;
                    assertEquals(Old.follow(player, owner, id, on), follow(player, owner, id, on), at);
                }
                case 2 -> {
                    Integer player = r.nextInt(20) == 0 ? null : 5;
                    boolean on = r.nextInt(15) != 0;
                    Old.untracked(player, 5, id, on);
                    untracked(player, 5, id, on);
                }
                case 3, 4, 5 -> {
                    int e = r.nextInt(40);
                    double x = r.nextGaussian() * 30, y = 64 + r.nextGaussian(), z = r.nextGaussian() * 30;
                    byte zone = (byte) r.nextInt(3);
                    double age = r.nextDouble() * 80;
                    int k = r.nextInt(12) == 0 ? 20 : 1;
                    for (int j = 0; j < k; j++) {
                        Old.hit(id, e, new V3(x, y, z), zone, age);
                        HitReportsBase.hit(id, e, age, new Vec3d(x, y, z), zone);
                    }
                }
                case 6, 7 -> {
                    double age = r.nextInt(8) == 0 ? Double.POSITIVE_INFINITY : r.nextDouble() * 80;
                    Old.tested(id, age);
                    HitReportsBase.tested(id, age);
                }
                case 8 -> {
                    boolean connected = r.nextInt(10) != 0;
                    var o = Old.tick(connected);
                    var nw = tick(connected);
                    assertEquals(o == null, nw == null, at);
                    if (o != null) {
                        assertEquals(text(o), textNew(nw), at);
                        sent++;
                    }
                }
                default -> {
                    if (r.nextInt(40) == 0) {
                        Old.clear();
                        HitReportsBase.clear();
                    } else if (r.nextInt(5) == 0) Old.standLog = HitReportsBase.standLog = r.nextBoolean();
                }
            }
            assertEquals(Old.STAND_LOG.size(), HitReportsBase.STAND_LOG.size(), at);
            if (!Old.STAND_LOG.isEmpty())
                assertEquals(Arrays.toString(Old.STAND_LOG.getLast()), Arrays.toString(HitReportsBase.STAND_LOG.getLast()), at);
        }
        return sent;
    }

    static String text(List<OEntry> l) {
        StringBuilder b = new StringBuilder();
        for (var e : l) {
            b.append(e.bullet()).append(' ').append(Float.floatToRawIntBits(e.tested())).append(" [");
            for (var c : e.claims()) b.append(ClientHitsSameTest.text(c)).append(';');
            b.append("]\n");
        }
        return b.toString();
    }

    static String textNew(List<HitReport.Entry> l) {
        StringBuilder b = new StringBuilder();
        for (var e : l) {
            b.append(e.bullet()).append(' ').append(Float.floatToRawIntBits(e.tested())).append(" [");
            for (var c : e.claims()) b.append(ClientHitsSameTest.text(c)).append(';');
            b.append("]\n");
        }
        return b.toString();
    }
}
