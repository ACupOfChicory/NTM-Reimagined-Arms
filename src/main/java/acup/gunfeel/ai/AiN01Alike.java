package acup.gunfeel.ai;

import java.util.Locale;
import java.util.function.Consumer;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The stands' check of N01: core's AiSmokeBase and AiWaterBase against the former code (AiSmokeOld, AiWaterOld), answer
 * by answer after the working call, on the same inputs; numbers by their bits. The former code reads nothing that the
 * working code would not read again the same way (the server setting it is given, not read). Each answer is put in
 * the branch it took, worked out here from the game's own reads; the branches of AiSmoke's pure answers that the
 * stages do not reach are asked once at the start ({@link #cases}). Each difference is a log line, fifty at most.
 */
final class AiN01Alike {
    enum Input { STOCK, AIM, FORCE, UNDER_FIRE, ASHORE, SWIMS }

    enum Branch {
        STOCK_NONE, STOCK_SOME, STOCK_FULL, AIM_LOW, AIM_MID, AIM_HIGH, FORCE_LOW, FORCE_MID, FORCE_HIGH,
        FIRE_PINNED, FIRE_SUPPRESSED, FIRE_HURT, FIRE_NONE, SHORE_FOUND, SHORE_NONE,
        DRY, EYES, BED_NEAR, BED_FAR, AFLOAT
    }

    final long[] compared = new long[Input.values().length];
    final long[] branches = new long[Branch.values().length];
    long differ;
    private int logged;
    private final Consumer<String> log;

    AiN01Alike() {
        this(line -> acup.gunfeel.DebugLog.LOGGER.info(line));
    }

    AiN01Alike(Consumer<String> log) {
        this.log = log;
    }

    /** the stages' run is every stage: then every input and branch must have been compared */
    static boolean needsEveryInput(java.util.List<String> stages) {
        return stages.isEmpty();
    }

    static boolean bits(double a, double b) {
        return Double.doubleToRawLongBits(a) == Double.doubleToRawLongBits(b);
    }

    private void compared(Input input, Branch branch, boolean same, String what) {
        compared[input.ordinal()]++;
        branches[branch.ordinal()]++;
        if (same) return;
        differ++;
        if (logged >= 50) return;
        logged++;
        log.accept("[smoke/water alike] differ: " + input + " " + branch + " " + what);
    }

    /** AiSmoke's pure answers on inputs into each branch, once (the stands' setting is the default, their throws few) */
    void cases() {
        for (float s : new float[] {-3F, 0F, 0.4F, 0.5F, 1F, 2.5F, 4F, 4.6F, 9F, Float.NaN}) stock(s, AiSmokeBase.stock(s));
        for (double t : new double[] {0, 4, 9.99, 10, 14, 20, 20.01, 64, Double.NaN}) aim(t, AiSmokeBase.aim(t));
        for (double f : new double[] {0, 5, 9.99, 10, 12, 20, 33, 100, 1e6}) force(f, AiSmokeBase.force(AiSmoke.GUNS, f));
    }

    void stock(float setting, int answer) {
        int old = AiSmokeOld.stock(setting);
        Branch b = old <= 0 ? Branch.STOCK_NONE : old >= 4 ? Branch.STOCK_FULL : Branch.STOCK_SOME;
        compared(Input.STOCK, b, answer == old, String.format(Locale.ROOT, "setting %s: core %d, former %d", Float.toHexString(setting), answer, old));
    }

    void aim(double threat, double answer) {
        double old = AiSmokeOld.aim(threat);
        double r = threat * AiSmokeOld.SHARE;
        Branch b = r < AiSmokeOld.MIN ? Branch.AIM_LOW : r > AiSmokeOld.MAX ? Branch.AIM_HIGH : Branch.AIM_MID;
        compared(Input.AIM, b, bits(answer, old), String.format(Locale.ROOT, "threat %s: core %s, former %s", Double.toHexString(threat),
                Double.toHexString(answer), Double.toHexString(old)));
    }

    void force(double far, double answer) {
        double old = AiSmokeOld.force(far);
        double r = AiSmokeOld.FORCE * Math.sqrt(far / AiSmokeOld.MAX);
        Branch b = r < AiSmokeOld.FORCE ? Branch.FORCE_LOW : r > old ? Branch.FORCE_HIGH : Branch.FORCE_MID;
        compared(Input.FORCE, b, bits(answer, old), String.format(Locale.ROOT, "far %s: core %s, former %s", Double.toHexString(far),
                Double.toHexString(answer), Double.toHexString(old)));
    }

    void underFire(AiBot bot, long tick, boolean answer) {
        boolean old = AiWaterOld.underFire(bot, tick);
        Mob m = bot.mob;
        Branch b = bot.prone.pinned(tick) ? Branch.FIRE_PINNED : bot.prone.suppressed() >= AiWaterOld.FIRE ? Branch.FIRE_SUPPRESSED
                : m.getLastHurtByMob() != null && m.tickCount - m.getLastHurtByMobTimestamp() <= AiWaterOld.HURT ? Branch.FIRE_HURT : Branch.FIRE_NONE;
        compared(Input.UNDER_FIRE, b, answer == old, String.format(Locale.ROOT, "mob %d tick %d: core %b, former %b", m.getId(), tick, answer, old));
    }

    void ashore(TacticalMap map, Mob mob, long not, long answer) {
        long old = AiWaterOld.ashore(map, mob, not);
        compared(Input.ASHORE, old == Long.MIN_VALUE ? Branch.SHORE_NONE : Branch.SHORE_FOUND, answer == old,
                String.format(Locale.ROOT, "mob %d at %s not %d: core %d, former %d", mob.getId(), mob.position(), not, answer, old));
    }

    void swims(Mob mob, boolean answer) {
        boolean old = AiWaterOld.swims(mob);
        compared(Input.SWIMS, swimsBranch(mob), answer == old,
                String.format(Locale.ROOT, "mob %d at %s: core %b, former %b", mob.getId(), mob.position(), answer, old));
    }

    /** which way the former swims went, by the game's reads again (all of them pure) */
    private static Branch swimsBranch(Mob mob) {
        if (!mob.isInWater()) return Branch.DRY;
        if (mob.isEyeInFluid(FluidTags.WATER)) return Branch.EYES;
        Level level = mob.level();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        double[] depths = {0.2, AiWaterOld.BED};
        for (int i = 0; i < depths.length; i++) {
            p.set(mob.getBlockX(), (int) Math.floor(mob.getY() - depths[i]), mob.getBlockZ());
            BlockState s = level.getBlockState(p);
            if (!s.getFluidState().is(FluidTags.WATER) || !s.getCollisionShape(level, p).isEmpty()) return i == 0 ? Branch.BED_NEAR : Branch.BED_FAR;
        }
        return Branch.AFLOAT;
    }

    boolean agrees() {
        long n = 0;
        for (long c : compared) n += c;
        return differ == 0 && n > 0;
    }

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
