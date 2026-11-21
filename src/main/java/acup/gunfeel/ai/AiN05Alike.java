package acup.gunfeel.ai;

import java.util.Locale;
import java.util.function.Consumer;

import org.jspecify.annotations.Nullable;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/**
 * The stands' check of N05a: core's AiBotsBase.friendInLine and past against the former code (AiBotsOld), after the
 * working call, on the same question: the answer, and how far the line goes by its raw bits. Each difference a log
 * line, fifty at most.
 */
final class AiN05Alike {
    enum Input { LINE, PAST }

    enum Branch {
        NO_LEVEL, SHORT, LEAD_NULL, SELF, GONE, NOT_OWN, PLAYERS_NO_TEAM, PLAYER_SPECTATOR, PLAYER_HIT, PAST_FULL, PAST_BLOCKED, NEAR_FADING,
        BESIDE_CLOSE, BESIDE_ANGLE, BESIDE_BEHIND, BEHIND, PAST_END, PLAYER_KNOWN, STEP_ZERO, STEP_CLAMP, CONTAINS, CLIP, MISS
    }

    static @Nullable AiN05Alike on;

    final long[] compared = new long[Input.values().length];
    final long[] branches = new long[Branch.values().length];
    long differ;
    private int logged;
    private final Consumer<String> log;

    AiN05Alike() {
        this(line -> acup.gunfeel.DebugLog.LOGGER.info(line));
    }

    AiN05Alike(Consumer<String> log) {
        this.log = log;
    }

    static boolean needsEveryInput(java.util.List<String> stages) {
        return stages.isEmpty();
    }

    static void hit(Branch b) {
        AiN05Alike a = on;
        if (a != null) a.branches[b.ordinal()]++;
    }

    private void compared(Input input, boolean same, String what) {
        compared[input.ordinal()]++;
        if (same) return;
        differ++;
        if (logged >= 50) return;
        logged++;
        log.accept("[lines alike] differ: " + input + " " + what);
    }

    void friendInLine(ServerLevel level, Mob shooter, Vec3 from, Vec3 to, double cone, boolean answer) {
        boolean old = AiBotsOld.friendInLine(level, shooter, from, to, cone);
        compared(Input.LINE, old == answer, String.format(Locale.ROOT, "mob %d from %s to %s cone %.2f: core %s, former %s", shooter.getId(), from, to, cone, answer, old));
        Vec3 d = to.subtract(from);
        double len = d.length();
        if (len < 1e-3) return;
        Vec3 u = d.scale(1 / len);
        double a = AiBotsBase.past(level, from.x, from.y, from.z, u.x, u.y, u.z), o = AiBotsOld.past(level, from, u);
        compared(Input.PAST, Double.doubleToRawLongBits(a) == Double.doubleToRawLongBits(o), "from " + from + " along " + u + ": core " + a + ", former " + o);
    }

    boolean agrees() {
        return differ == 0 && compared[Input.LINE.ordinal()] > 0;
    }

    /** every input and branch compared */
    boolean complete() {
        for (long c : compared) if (c == 0) return false;
        for (long c : branches) if (c == 0) return false;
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
