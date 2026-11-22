package acup.gunfeel.ai;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.ai.AiEntryBase.Op;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/**
 * N10's check, gone with its cleanup: each find of an entry is core's (AiEntryBase.find) and then, on the level's
 * entries put back as they were before it, the former code's (AiEntryFindOld.find); the two ends are compared, and
 * core's put back. Compared: the answer and the level's entries by key (the same old one, or both a new one alike),
 * the fields find writes (liveAt, funnelAt, fragSeen, noFrag) of each, a new one's every field make sets (by the raw
 * bits; its way's cost on every cell near the opening), the fates told and the stack's counts. primed and spared:
 * their answers, each call.
 */
final class AiN10Alike {
    static @Nullable AiN10Alike on;

    /** the fates told: core's (AiEntry.STAFF) and the former code's */
    final List<String> core = new ArrayList<>(), old = new ArrayList<>();
    long finds, made, kept, crowded, threw, primeds, spareds, differ;
    String first = "";

    private void differs(String what) {
        if (differ++ == 0) first = what;
    }

    /** what find writes on an entry there before it */
    private record Fields(long liveAt, long funnelAt, long fragSeen, boolean noFrag) {
        static Fields of(Op<?, ?> op) {
            return new Fields(op.liveAt, op.funnelAt, op.fragSeen, op.noFrag);
        }

        void put(Op<?, ?> op) {
            op.liveAt = liveAt;
            op.funnelAt = funnelAt;
            op.fragSeen = fragSeen;
            op.noFrag = noFrag;
        }
    }

    Op<AiBot, Vec3> find(AiBot bot, ServerLevel level, TargetMemory.Contact c, long tick) {
        finds++;
        Map<Long, Op<AiBot, Vec3>> ops = AiEntryBase.opsMade(level);
        if (ops.size() > 64) crowded++;
        // the level's entries as they were: all of them (past 64 find lets the old go), put back by the same keys into the
        // same map (its buckets as they were: the same order for find's walk over them)
        java.util.HashMap<Long, Op<AiBot, Vec3>> wasAll = new java.util.HashMap<>(ops);
        long key = AiEntryBase.key(bot, c);
        Op<AiBot, Vec3> before = ops.get(key);
        IdentityHashMap<Op<?, ?>, Fields> was = new IdentityHashMap<>();
        for (Op<AiBot, Vec3> o : ops.values()) was.putIfAbsent(o, Fields.of(o));
        int moved0 = AiEntryBase.stackMoved, seen0 = AiEntryBase.stackSeen, oMoved0 = AiEntryFindOld.stackMoved, oSeen0 = AiEntryFindOld.stackSeen;
        core.clear();
        old.clear();
        // core's
        Op<AiBot, Vec3> now = null;
        RuntimeException nowFault = null;
        try {
            now = AiEntryBase.find(AiEntry.STAFF, bot, level, c, tick);
        } catch (RuntimeException e) {
            nowFault = e;
        }
        Op<AiBot, Vec3> nowAt = ops.get(key);
        java.util.HashMap<Long, Op<AiBot, Vec3>> nowAll = new java.util.HashMap<>(ops);
        IdentityHashMap<Op<?, ?>, Fields> nowFields = new IdentityHashMap<>();
        for (Op<?, ?> o : was.keySet()) nowFields.put(o, Fields.of(o));
        // back as before, the former code's
        ops.clear();
        ops.putAll(wasAll);
        was.forEach((o, f) -> f.put(o));
        Op<AiBot, Vec3> then = null;
        RuntimeException oldFault = null;
        try {
            then = AiEntryFindOld.find(bot, level, c, tick);
        } catch (RuntimeException e) {
            oldFault = e;
        }
        Op<AiBot, Vec3> oldAt = ops.get(key);
        java.util.HashMap<Long, Op<AiBot, Vec3>> oldAll = new java.util.HashMap<>(ops);
        // compared
        String who = "find " + bot.mob.getId() + " " + c.id + " " + tick;
        if ((nowFault == null) != (oldFault == null)) differs(who + ": fault " + oldFault + " now " + nowFault);
        if (nowFault != null) threw++;
        else {
            same(who + " answer", then, now, was);
            same(who + " kept", oldAt, nowAt, was);
            // the others: the same ones there before, let go or kept alike
            if (!oldAll.keySet().equals(nowAll.keySet())) differs(who + ": the level's keys " + oldAll.size() + " now " + nowAll.size());
            else for (var en : oldAll.entrySet()) if (en.getKey() != key && en.getValue() != nowAll.get(en.getKey())) differs(who + ": another key's entry");
            if (now != before) made++;
            else kept++;
        }
        for (Op<?, ?> o : was.keySet())
            if (!Fields.of(o).equals(nowFields.get(o))) differs(who + ": fields of one there before " + Fields.of(o) + " now " + nowFields.get(o));
        if (!old.equals(core)) differs(who + ": fates " + old + " now " + core);
        if (AiEntryFindOld.stackMoved - oMoved0 != AiEntryBase.stackMoved - moved0 || AiEntryFindOld.stackSeen - oSeen0 != AiEntryBase.stackSeen - seen0)
            differs(who + ": stack counts " + (AiEntryFindOld.stackMoved - oMoved0) + " " + (AiEntryFindOld.stackSeen - oSeen0) + " now " + (AiEntryBase.stackMoved - moved0) + " "
                    + (AiEntryBase.stackSeen - seen0));
        // core's put back
        ops.clear();
        ops.putAll(nowAll);
        nowFields.forEach((o, f) -> f.put(o));
        if (nowFault != null) throw nowFault;
        return now;
    }

    /** the same entry there before both, or a new one each made alike */
    private void same(String who, @Nullable Op<AiBot, Vec3> old, @Nullable Op<AiBot, Vec3> now, IdentityHashMap<Op<?, ?>, Fields> was) {
        if (old == null || now == null) {
            if (old != now) differs(who + ": " + old + " now " + now);
            return;
        }
        boolean oldWas = was.containsKey(old), nowWas = was.containsKey(now);
        if (oldWas || nowWas) {
            if (old != now) differs(who + ": another of those there before");
            return;
        }
        String o = state(old), n = state(now);
        if (!o.equals(n)) differs(who + ": " + o + " now " + n);
        if ((old.aim == Vec3.ZERO) != (now.aim == Vec3.ZERO) || (old.door == Vec3.ZERO) != (now.door == Vec3.ZERO)) differs(who + ": the zero's object");
        if (!costs(old).equals(costs(now))) differs(who + ": its way's cost " + costs(old) + " now " + costs(now));
    }

    private static String bits(double v) {
        return Long.toHexString(Double.doubleToRawLongBits(v));
    }

    private static String bits(Vec3 v) {
        return bits(v.x) + "," + bits(v.y) + "," + bits(v.z);
    }

    /** every field make sets */
    private static String state(Op<AiBot, Vec3> op) {
        StringBuilder sb = new StringBuilder();
        sb.append(plan(op.plan)).append(' ').append(way(op.plan, op.way)).append(' ').append(op.room).append(' ').append(op.phase).append(' ')
                .append(op.made).append(' ').append(op.phaseAt).append(' ').append(op.nextPlan).append(' ').append(op.lost).append(' ').append(op.front).append(' ')
                .append(op.team).append(' ').append(Arrays.toString(op.slots)).append(' ').append(Arrays.toString(op.inner)).append(' ').append(bits(op.offX)).append(' ')
                .append(bits(op.offZ)).append(' ').append(bits(op.aim)).append(' ').append(bits(op.door)).append(' ').append(op.liveAt).append(' ').append(op.funnelAt)
                .append(' ').append(op.fragSeen).append(' ').append(op.noFrag).append(' ').append(op.members.size()).append(" places");
        for (long[] p : op.places) sb.append(' ').append(Arrays.toString(p));
        return sb.toString();
    }

    /** a plan by what it holds (each make reads the building anew: the former code's and core's are two of the same) */
    private static String plan(AiRooms.@Nullable Plan p) {
        if (p == null) return "no plan";
        StringBuilder sb = new StringBuilder("plan ").append(Arrays.toString(p.size)).append(Arrays.toString(p.mid)).append(p.cut).append(" ways ").append(p.ways.length);
        for (long[] cells : p.cells()) sb.append(' ').append(Arrays.hashCode(cells));
        return sb.toString();
    }

    /** a way by its number in its plan and what it is */
    private static String way(AiRooms.@Nullable Plan p, AiRooms.@Nullable Way w) {
        if (w == null) return "no way";
        int i = -1;
        if (p != null) for (int k = 0; k < p.ways.length; k++) if (p.ways[k] == w) i = k;
        return "way " + i + " " + Arrays.toString(w.cells) + " " + w.dir + " " + w.a + " " + w.b + " " + w.width + " " + w.turn;
    }

    /** its way's cost on the cells round the opening, two up and down (none: "NONE") */
    private static String costs(Op<AiBot, Vec3> op) {
        if (op.exposed == PathSearch.Cost.NONE) return "NONE";
        if (op.way == null) return "no way";
        long end = op.room == op.way.b ? op.way.cells[0] : op.way.cells[op.way.cells.length - 1];
        int ex = BlockPos.getX(end), ey = BlockPos.getY(end), ez = BlockPos.getZ(end);
        StringBuilder sb = new StringBuilder();
        for (int dy = -2; dy <= 2; dy++)
            for (int dx = -8; dx <= 8; dx++)
                for (int dz = -8; dz <= 8; dz++) {
                    float f = op.exposed.extra(ex + dx, ey + dy, ez + dz);
                    if (f != 0F) sb.append(dx).append(',').append(dy).append(',').append(dz).append('=').append(Float.floatToRawIntBits(f)).append(';');
                }
        return sb.toString();
    }

    void primed(AiBot bot, long tick, AiEntryBase.@Nullable Primed now) {
        primeds++;
        AiEntryBase.Primed old = AiEntryFindOld.primed(bot, tick);
        if (!Objects.equals(old == null ? null : System.identityHashCode(old.plan()) + " " + old.room(),
                now == null ? null : System.identityHashCode(now.plan()) + " " + now.room()))
            differs("primed " + bot.mob.getId() + " " + tick + ": " + old + " now " + now);
    }

    void spared(net.minecraft.world.entity.LivingEntity e, boolean now) {
        spareds++;
        boolean old = AiEntryFindOld.spared(e);
        if (old != now) differs("spared " + e + ": " + old + " now " + now);
    }

    boolean agrees() {
        return differ == 0 && finds > 0;
    }

    /**
     * the branches no stand takes, core's tests (AiEntryBaseTest) theirs: hide's kept places (each make reads its plan
     * anew: none is weighed twice), the aim past a turn's cells (a turn's front has its room straight on), a place
     * taken with no cell on, one stepping back to its own
     */
    static final java.util.Set<String> CORE_TESTS = java.util.Set.of("cached", "aim_past", "no_best", "behind_taken");

    boolean complete() {
        for (int i = 0; i < AiEntryFindOld.br.length; i++) if (AiEntryFindOld.br[i] == 0 && !CORE_TESTS.contains(AiEntryFindOld.NAMES[i])) return false;
        return true;
    }

    String info() {
        StringBuilder sb = new StringBuilder();
        sb.append(finds).append(" finds (").append(made).append(" made or shared anew, ").append(kept).append(" kept, ").append(threw).append(" a fault, ").append(crowded)
                .append(" past 64), ").append(primeds).append(" primed, ").append(spareds).append(" spared, ").append(differ).append(" differ")
                .append(differ > 0 ? " (first: " + first + ")" : "").append("; branches");
        for (int i = 0; i < AiEntryFindOld.NAMES.length; i++) sb.append(' ').append(AiEntryFindOld.NAMES[i]).append(' ').append(AiEntryFindOld.br[i]);
        return sb.toString();
    }
}
