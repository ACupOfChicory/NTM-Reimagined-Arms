package acup.gunfeel.ai;

import java.util.Locale;
import java.util.function.Consumer;

import org.jspecify.annotations.Nullable;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/**
 * The stands' check of N05b: core's AiGunnerBase line of fire and own cover against the former code (AiGunnerOld),
 * after the working call, on the same gunner: friendInLine's answer, the muzzle by the raw bits of its x, y and z,
 * ownCover's and clearCrouched's answers. Each difference a log line, fifty at most.
 */
final class AiN05bAlike {
    enum Input { LINE, MUZZLE, OWN, CROUCH }

    enum Branch {
        NARROW, WIDE, LEAD_OFF, NO_GUN, NO_OFFSET, OFFSET, FIRST, SECOND, THIRD, NONE, OWN_SHORT, OWN_NEAR, OWN_FAR, OWN_CLEAR, CROUCH_NO_AIM,
        CROUCH_CLEAR, CROUCH_BLOCKED
    }

    static @Nullable AiN05bAlike on;

    final long[] compared = new long[Input.values().length];
    final long[] branches = new long[Branch.values().length];
    long differ;
    private int logged;
    private final Consumer<String> log;

    AiN05bAlike() {
        this(line -> acup.gunfeel.DebugLog.LOGGER.info(line));
    }

    AiN05bAlike(Consumer<String> log) {
        this.log = log;
    }

    static boolean needsEveryInput(java.util.List<String> stages) {
        return stages.isEmpty();
    }

    static void hit(Branch b) {
        AiN05bAlike a = on;
        if (a != null) a.branches[b.ordinal()]++;
    }

    private void compared(Input input, boolean same, String what) {
        compared[input.ordinal()]++;
        if (same) return;
        differ++;
        if (logged >= 50) return;
        logged++;
        log.accept("[gunner alike] differ: " + input + " " + what);
    }

    void friendInLine(AiGunner g, boolean answer) {
        boolean old = AiGunnerOld.friendInLine(g);
        compared(Input.LINE, old == answer, "mob " + g.mob().getId() + ": core " + answer + ", former " + old);
        Vec3 eye = AiLean.eye(g.mob());
        Vec3 o = AiGunnerOld.muzzle(g, eye, g.mob().getMainHandItem());
        double[] out = new double[3];
        g.muzzle(new double[] {eye.x, eye.y, eye.z}, out);
        compared(Input.MUZZLE, Double.doubleToRawLongBits(o.x) == Double.doubleToRawLongBits(out[0]) && Double.doubleToRawLongBits(o.y) == Double.doubleToRawLongBits(out[1])
                && Double.doubleToRawLongBits(o.z) == Double.doubleToRawLongBits(out[2]),
                String.format(Locale.ROOT, "mob %d: core (%s %s %s), former %s", g.mob().getId(), out[0], out[1], out[2], o));
    }

    void ownCover(AiGunner g, boolean answer) {
        boolean old = AiGunnerOld.ownCover(g, (ServerLevel) g.tickLevel);
        compared(Input.OWN, old == answer, "mob " + g.mob().getId() + ": core " + answer + ", former " + old);
    }

    void clearCrouched(AiGunner g, ServerLevel level, boolean answer) {
        boolean old = AiGunnerOld.clearCrouched(g, level);
        compared(Input.CROUCH, old == answer, "mob " + g.mob().getId() + ": core " + answer + ", former " + old);
    }

    boolean agrees() {
        return differ == 0 && compared[Input.LINE.ordinal()] > 0;
    }

    /**
     * every input and branch compared but one no gun of the stands takes: a gun with no projectile offset (NTM's
     * receivers give one; null only from a read that fails, caught in AiGunnerBase.offset)
     */
    boolean complete() {
        for (long c : compared) if (c == 0) return false;
        for (Branch b : Branch.values()) if (branches[b.ordinal()] == 0 && b != Branch.NO_OFFSET) return false;
        return true;
    }

    String info() {
        StringBuilder b = new StringBuilder();
        for (Input i : Input.values()) b.append(i.name().toLowerCase(Locale.ROOT)).append(' ').append(compared[i.ordinal()]).append(", ");
        b.append(differ).append(" differ; branches");
        for (Branch r : Branch.values()) b.append(' ').append(r.name().toLowerCase(Locale.ROOT)).append(' ').append(branches[r.ordinal()]);
        return b.toString();
    }
}
