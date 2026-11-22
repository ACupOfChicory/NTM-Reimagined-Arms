package acup.gunfeel.ai;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.host.Body;
import acup.gunfeel.host.BodyControl;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/**
 * N09b's check, gone with its cleanup: core's throws at the slits (AiBunkerBase) against the former code run dry right
 * after them (AiBunkerThrowOld), at each of AiBunker's facades: step's answer and its journal of the soldier's doings
 * (moveFiring, note, threwInto, the grenade's place and its place a tick ago) in order by the raw bits, the side's throw
 * after it (phase, its tick, tries, the grenade's id, the throw worked out and where the grenade was last seen, by the
 * raw bits; the side, the slit's place), its next, the stands' counts; holds, keeps and throwing by their answers.
 */
final class AiN09bAlike {
    static @Nullable AiN09bAlike on;

    /** the soldier's doings this step: core's (AiBunker's staff, the control below) and the former code's */
    final List<String> core = new ArrayList<>(), old = new ArrayList<>();
    /** the grenade core's step threw */
    @Nullable Body thrown;
    /** whether a throw might be worked out this tick before core's step (the former code takes this as mayPlan's answer) */
    private boolean free;

    long steps, trues, journaled, others, differ;
    String first = "";

    /** core's control, its place and its place a tick ago journaled */
    final BodyControl control = (BodyControl) java.lang.reflect.Proxy.newProxyInstance(BodyControl.class.getClassLoader(), new Class<?>[] {BodyControl.class},
            (p, m, a) -> {
                if (m.getName().equals("place")) core.add(place((Body) a[0], (double) a[1], (double) a[2], (double) a[3]));
                if (m.getName().equals("oldPosAndRot")) core.add(oldPos((Body) a[0]));
                try {
                    return m.invoke(AiBunkerBase.CONTROL, a);
                } catch (java.lang.reflect.InvocationTargetException e) {
                    throw e.getCause();
                }
            });

    private static String bits(double v) {
        return Long.toHexString(Double.doubleToRawLongBits(v));
    }

    private static String bits(float v) {
        return Integer.toHexString(Float.floatToRawIntBits(v));
    }

    private static String bits(@Nullable Vec3 v) {
        return v == null ? "null" : bits(v.x) + "," + bits(v.y) + "," + bits(v.z);
    }

    static String move(AiBot bot, long cell, double speed, @Nullable Vec3 look, long tick, String what, double near) {
        return "move " + bot.mob.getId() + " " + cell + " " + bits(speed) + " " + bits(look) + " " + tick + " " + what + " " + bits(near);
    }

    static String note(AiBot bot, long tick, String what) {
        return "note " + bot.mob.getId() + " " + tick + " " + what;
    }

    static String threw(AiBot bot, float yaw, float pitch, Vec3 burst, double share, long tick) {
        return "threw " + bot.mob.getId() + " " + bits(yaw) + " " + bits(pitch) + " " + bits(burst) + " " + bits(share) + " " + tick;
    }

    static String place(Body b, double x, double y, double z) {
        return "place " + b.id() + " " + bits(x) + " " + bits(y) + " " + bits(z);
    }

    static String oldPos(Body b) {
        return "oldPos " + b.id();
    }

    /** before core's step */
    void before(ServerLevel level, long tick) {
        core.clear();
        old.clear();
        thrown = null;
        free = AiGrenadesBase.planFree(level, tick);
    }

    /** the former code's mayPlan: what core's got, the tick's one taken */
    boolean mayPlan() {
        boolean r = free;
        free = false;
        return r;
    }

    boolean planFree() {
        return free;
    }

    private void differs(String what) {
        if (differ++ == 0) first = what;
    }

    void same(String what, boolean old, boolean now) {
        others++;
        if (old != now) differs(what + ": " + old + " now " + now);
    }

    private static String state(AiBunkerBase.@Nullable Op op) {
        if (op == null) return "none";
        @SuppressWarnings("unchecked") AiGrenadesBase.Throw<Vec3> r = (AiGrenadesBase.Throw<Vec3>) op.ready;
        return op.team + " " + op.thrower.body.id() + " " + op.side + " " + op.slit.front() + " " + op.phase + " " + op.phaseAt + " " + op.tries + " " + op.fragId + " "
                + (r == null ? "-" : bits(r.yaw()) + " " + bits(r.pitch()) + " " + bits(r.burst()) + " " + bits(r.share())) + " " + bits((Vec3) op.at);
    }

    private static String oldState(AiBunkerThrowOld.@Nullable Op op) {
        if (op == null) return "none";
        AiGrenades.Throw r = op.ready;
        return op.team + " " + op.thrower.mob.getId() + " " + op.side + " " + op.slit.front() + " " + op.phase + " " + op.phaseAt + " " + op.tries + " " + op.fragId + " "
                + (r == null ? "-" : bits(r.yaw()) + " " + bits(r.pitch()) + " " + bits(r.burst()) + " " + bits(r.share())) + " " + bits(op.at);
    }

    void step(boolean old, boolean now, ServerLevel level, AiBot bot) {
        steps++;
        if (now) trues++;
        journaled += core.size();
        if (old != now) differs("step " + bot.mob.getId() + ": " + old + " now " + now);
        if (!this.old.equals(core)) differs("journal " + bot.mob.getId() + ": " + this.old + " now " + core);
        String team = AiSquads.team(bot);
        AiBunkerBase.PerLevelBase l = AiBunkerBase.LEVELS.get(level);
        AiBunkerThrowOld.PerLevel o = AiBunkerThrowOld.known(level);
        String sn = state(l == null ? null : (AiBunkerBase.Op) l.ops.get(team)), so = oldState(o == null ? null : o.ops.get(team));
        if (!sn.equals(so)) differs("op " + team + ": " + so + " now " + sn);
        Long nn = l == null ? null : l.next.get(team), no = o == null ? null : o.next.get(team);
        if (!Objects.equals(nn, no)) differs("next " + team + ": " + no + " now " + nn);
        if (AiBunkerBase.begun != AiBunkerThrowOld.begun || AiBunkerBase.frags != AiBunkerThrowOld.frags || AiBunkerBase.noThrow != AiBunkerThrowOld.noThrow
                || !Arrays.equals(AiBunkerBase.lost, AiBunkerThrowOld.lost) || !AiBunkerBase.lastSide.equals(AiBunkerThrowOld.lastSide)
                || !AiBunkerBase.lastBurst.equals(AiBunkerThrowOld.lastBurst))
            differs("counts: " + AiBunkerThrowOld.begun + " " + AiBunkerThrowOld.frags + " " + AiBunkerThrowOld.noThrow + " " + Arrays.toString(AiBunkerThrowOld.lost) + " "
                    + AiBunkerThrowOld.lastSide + " / " + AiBunkerThrowOld.lastBurst + " now " + AiBunkerBase.begun + " " + AiBunkerBase.frags + " " + AiBunkerBase.noThrow
                    + " " + Arrays.toString(AiBunkerBase.lost) + " " + AiBunkerBase.lastSide + " / " + AiBunkerBase.lastBurst);
    }

    /** the former code's counts from core's at the start (the stands' before ran with core's alone) */
    void start() {
        AiBunkerThrowOld.begun = AiBunkerBase.begun;
        AiBunkerThrowOld.frags = AiBunkerBase.frags;
        AiBunkerThrowOld.noThrow = AiBunkerBase.noThrow;
        System.arraycopy(AiBunkerBase.lost, 0, AiBunkerThrowOld.lost, 0, 4);
        AiBunkerThrowOld.lastSide = AiBunkerBase.lastSide;
        AiBunkerThrowOld.lastBurst = AiBunkerBase.lastBurst;
    }

    boolean agrees() {
        return differ == 0 && steps > 0;
    }

    boolean complete() {
        for (long n : AiBunkerThrowOld.br) if (n == 0) return false;
        return true;
    }

    String info() {
        StringBuilder sb = new StringBuilder();
        sb.append(steps).append(" steps (").append(trues).append(" throwing), ").append(journaled).append(" doings, ").append(others).append(" holds/keeps/throwing, ")
                .append(differ).append(" differ").append(differ > 0 ? " (first: " + first + ")" : "").append("; branches");
        for (int i = 0; i < AiBunkerThrowOld.NAMES.length; i++) sb.append(' ').append(AiBunkerThrowOld.NAMES[i]).append(' ').append(AiBunkerThrowOld.br[i]);
        return sb.toString();
    }
}
