package acup.gunfeel.ai;

import java.util.Arrays;
import java.util.List;

import org.jspecify.annotations.Nullable;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * N09a's check, gone with its cleanup: core's reading of the slits a side knows (AiBunkerBase) against the former code
 * run dry beside it (AiBunkerReadOld, its own cache), at each call of AiBunker's facades: near in order (the slits by
 * their fields' raw bits, their plans, the foe's lostTick and state), avoid's cost on the cells round the soldier,
 * aside's cell, inWedge, slitFor's point by its raw bits.
 */
final class AiN09Alike {
    static @Nullable AiN09Alike on;

    long nears, avoids, cells, asides, wedges, slitFors, differ;
    String first = "";

    static void forget(ServerLevel level) {
        AiBunkerReadOld.LEVELS.remove(level);
    }

    private void differs(String what) {
        if (differ++ == 0) first = what;
    }

    private static boolean bits(double a, double b) {
        return Double.doubleToRawLongBits(a) == Double.doubleToRawLongBits(b);
    }

    private static boolean same(AiBunkerBase.Slit a, AiBunkerBase.Slit b) {
        return bits(a.fx(), b.fx()) && bits(a.fz(), b.fz()) && a.y() == b.y() && a.dir() == b.dir() && a.width() == b.width() && a.thick() == b.thick()
                && bits(a.tan(), b.tan()) && a.front() == b.front() && Arrays.equals(a.sides(), b.sides()) && bits(a.aim().x(), b.aim().x())
                && bits(a.aim().y(), b.aim().y()) && bits(a.aim().z(), b.aim().z()) && a.room() == b.room();
    }

    private static boolean same(AiRooms.Plan a, AiRooms.Plan b, AiBunkerBase.Slit s) {
        if (a.cut != b.cut || !Arrays.equals(a.size, b.size) || !Arrays.equals(a.mid, b.mid) || !Arrays.equals(a.kind, b.kind) || !Arrays.equals(a.stairs, b.stairs)
                || !Arrays.equals(a.ladders, b.ladders) || a.ways.length != b.ways.length || a.windows.length != b.windows.length) return false;
        if (a.room(s.front()) != b.room(s.front())) return false;
        for (long c : s.sides()) if (a.room(c) != b.room(c)) return false;
        return true;
    }

    void near(List<Object[]> old, List<Object[]> now) {
        nears++;
        if (old.size() != now.size()) {
            differs("near: " + old.size() + " slits, now " + now.size());
            return;
        }
        for (int i = 0; i < old.size(); i++) {
            Object[] o = old.get(i), n = now.get(i);
            AiBunkerBase.Slit os = (AiBunkerBase.Slit) o[0], ns = (AiBunkerBase.Slit) n[0];
            if (!same(os, ns)) differs("near " + i + ": " + os + " now " + ns);
            else if (!same((AiRooms.Plan) o[1], (AiRooms.Plan) n[1], ns)) differs("near " + i + ": the plan");
            else if ((long) o[2] != (long) n[2] || o[3] != n[3]) differs("near " + i + ": lostTick/state " + o[2] + " " + o[3] + " now " + n[2] + " " + n[3]);
        }
    }

    void avoid(PathSearch.Cost old, PathSearch.Cost now, AiBot bot) {
        avoids++;
        if ((old == PathSearch.Cost.NONE) != (now == PathSearch.Cost.NONE)) {
            differs("avoid: NONE " + (old == PathSearch.Cost.NONE) + " now " + (now == PathSearch.Cost.NONE));
            return;
        }
        if (now == PathSearch.Cost.NONE) return;
        int bx = Mth.floor(bot.mob.getX()), by = Mth.floor(bot.mob.getY()), bz = Mth.floor(bot.mob.getZ());
        for (int dx = -AiBunkerBase.ASIDE; dx <= AiBunkerBase.ASIDE; dx++)
            for (int dz = -AiBunkerBase.ASIDE; dz <= AiBunkerBase.ASIDE; dz++)
                for (int dy = -1; dy <= 1; dy++) {
                    cells++;
                    float a = old.extra(bx + dx, by + dy, bz + dz), b = now.extra(bx + dx, by + dy, bz + dz);
                    if (Float.floatToRawIntBits(a) != Float.floatToRawIntBits(b)) {
                        differs("avoid at " + (bx + dx) + " " + (by + dy) + " " + (bz + dz) + ": " + a + " now " + b);
                        return;
                    }
                }
    }

    void aside(long old, long now) {
        asides++;
        if (old != now) differs("aside: " + old + " now " + now);
    }

    void inWedge(boolean old, boolean now) {
        wedges++;
        if (old != now) differs("inWedge: " + old + " now " + now);
    }

    void slitFor(@Nullable Vec3 old, @Nullable Vec3 now) {
        slitFors++;
        if (old == null || now == null) {
            if (old != now) differs("slitFor: " + old + " now " + now);
            return;
        }
        if (!bits(old.x, now.x) || !bits(old.y, now.y) || !bits(old.z, now.z)) differs("slitFor: " + old + " now " + now);
    }

    boolean agrees() {
        return differ == 0 && nears > 0;
    }

    /** every branch of the former code taken */
    boolean complete() {
        for (long n : AiBunkerReadOld.b) if (n == 0) return false;
        return true;
    }

    String info() {
        StringBuilder sb = new StringBuilder();
        sb.append(nears).append(" near, ").append(avoids).append(" avoid (").append(cells).append(" cells), ").append(asides).append(" aside, ").append(wedges)
                .append(" inWedge, ").append(slitFors).append(" slitFor, ").append(differ).append(" differ").append(differ > 0 ? " (first: " + first + ")" : "").append("; branches");
        for (int i = 0; i < AiBunkerReadOld.NAMES.length; i++) sb.append(' ').append(AiBunkerReadOld.NAMES[i]).append(' ').append(AiBunkerReadOld.b[i]);
        return sb.toString();
    }
}
