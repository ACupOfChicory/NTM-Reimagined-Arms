package acup.gunfeel.ai;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.GameRandom;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/**
 * The stands' check of N07a: core's hearing (AiBotsBase.sound, hear) against the former code (AiBotsSoundOld) run dry
 * first on the same sound: who would hear it, in order, with what (where, how far, when, loud, hurt, the ear's
 * error) by the raw bits, against what core's hear is given before it draws; then the draws core took a hearing (the
 * former took three) and whether it kept the echo. Each difference a log line, fifty at most.
 */
final class AiN07aAlike implements AiBotsBase.HearTrace {
    enum Input { SOUND, DRAWS }

    enum Branch {
        EMPTY, SOURCE_OFF, UNSEEN, OWN_MOB, OWN_PLAYER, SHOT_PLAYER_UNSEEN, SHOT_PLAYER, SHOT_MOB, SHOT_NONE, BYSTANDER, CREATURE_HEARD, NOT_ENEMY, OWN_TEAM,
        FAR, HEARD, KEEPS_OFF
    }

    static @Nullable AiN07aAlike on;

    final long[] compared = new long[Input.values().length];
    final long[] branches = new long[Branch.values().length];
    long differ, hearings, draws;
    private int logged;
    private final Consumer<String> log;
    private final List<long[]> former = new ArrayList<>(), core = new ArrayList<>();
    private boolean armed;
    private int drawnNow;

    AiN07aAlike() {
        this(line -> acup.gunfeel.DebugLog.LOGGER.info(line));
    }

    AiN07aAlike(Consumer<String> log) {
        this.log = log;
    }

    static boolean needsEveryInput(List<String> stages) {
        return stages.isEmpty();
    }

    static void hit(Branch b) {
        AiN07aAlike a = on;
        if (a != null) a.branches[b.ordinal()]++;
    }

    private static long[] entry(AiBotBase b, double x, double y, double z, double distance, long tick, boolean loud, boolean hurt, double error, double min) {
        return new long[] {b.body.id(), Double.doubleToRawLongBits(x), Double.doubleToRawLongBits(y), Double.doubleToRawLongBits(z),
                Double.doubleToRawLongBits(distance), tick, loud ? 1 : 0, hurt ? 1 : 0, Double.doubleToRawLongBits(error), Double.doubleToRawLongBits(min)};
    }

    /** the former code, dry: a hearing it would make */
    static void dry(AiBot b, double x, double y, double z, double distance, long tick, boolean loud, boolean hurt, double error, double min) {
        AiN07aAlike a = on;
        if (a != null) a.former.add(entry(b, x, y, z, distance, tick, loud, hurt, error, min));
    }

    void before(ServerLevel level, double x, double y, double z, Holder<SoundEvent> sound, SoundSource source, float volume) {
        former.clear();
        core.clear();
        AiBotsSoundOld.sound(level, x, y, z, sound, source, volume);
        armed = true;
    }

    void after() {
        armed = false;
        compared[Input.SOUND.ordinal()]++;
        boolean same = former.size() == core.size();
        for (int i = 0; same && i < core.size(); i++) same = java.util.Arrays.equals(former.get(i), core.get(i));
        if (same) return;
        differ++;
        if (logged >= 50) return;
        logged++;
        log.accept("[hearing alike] differ: core " + text(core) + ", former " + text(former));
    }

    private static String text(List<long[]> l) {
        StringBuilder b = new StringBuilder("[");
        for (long[] e : l)
            b.append(String.format(Locale.ROOT, " mob %d at %s %s %s, %s off, tick %d, loud %d hurt %d", e[0], Double.longBitsToDouble(e[1]),
                    Double.longBitsToDouble(e[2]), Double.longBitsToDouble(e[3]), Double.longBitsToDouble(e[4]), e[5], e[6], e[7]));
        return b.append(" ]").toString();
    }

    @Override
    public void hear(AiBotBase b, double x, double y, double z, double distance, long tick, boolean loud, boolean hurt, double error, double min) {
        if (armed) core.add(entry(b, x, y, z, distance, tick, loud, hurt, error, min));
        drawnNow = 0;
    }

    @Override
    public GameRandom drawn(GameRandom rng) {
        // the draws counted on their way to the mob's generator (the check alone: a wrapper a hearing)
        return new GameRandom() {
            @Override public long nextLong() { drawnNow++; return rng.nextLong(); }
            @Override public int nextInt(int bound) { drawnNow++; return rng.nextInt(bound); }
            @Override public double nextDouble() { drawnNow++; return rng.nextDouble(); }
            @Override public boolean nextBoolean() { drawnNow++; return rng.nextBoolean(); }
            @Override public float nextFloat() { drawnNow++; return rng.nextFloat(); }
            @Override public double nextGaussian() { drawnNow++; return rng.nextGaussian(); }
        };
    }

    @Override
    public void heard(AiBotBase b, boolean keeps) {
        hearings++;
        draws += drawnNow;
        if (!keeps) branches[Branch.KEEPS_OFF.ordinal()]++;
        // the former drew three a hearing, nextGaussian each
        compared[Input.DRAWS.ordinal()]++;
        if (drawnNow == 3) return;
        differ++;
        if (logged < 50) {
            logged++;
            log.accept("[hearing alike] differ: mob " + b.body.id() + " drew " + drawnNow + ", the former 3");
        }
    }

    boolean agrees() {
        return differ == 0 && compared[Input.SOUND.ordinal()] > 0 && hearings > 0;
    }

    /** every input and branch compared */
    boolean complete() {
        for (long c : compared) if (c == 0) return false;
        for (long b : branches) if (b == 0) return false;
        return true;
    }

    String info() {
        StringBuilder b = new StringBuilder();
        for (Input i : Input.values()) b.append(i.name().toLowerCase(Locale.ROOT)).append(' ').append(compared[i.ordinal()]).append(", ");
        b.append(hearings).append(" hearings, ").append(draws).append(" draws, ").append(differ).append(" differ; branches");
        for (Branch r : Branch.values()) b.append(' ').append(r.name().toLowerCase(Locale.ROOT)).append(' ').append(branches[r.ordinal()]);
        return b.toString();
    }
}
