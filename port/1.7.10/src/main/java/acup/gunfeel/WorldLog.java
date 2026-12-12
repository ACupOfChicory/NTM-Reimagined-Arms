package acup.gunfeel;

import java.util.Locale;

import net.minecraft.world.World;

/** The test log (TestLog) by a level's side, and the block's bullet material as a line names it: 1.7.10's part of it. */
public final class WorldLog {
    private WorldLog() {
    }

    public static boolean on(World level) {
        return level.isRemote ? TestLog.client : TestLog.server;
    }

    /** by the level's side, for the bullet the thread works on */
    public static void at(World level, String event, Object... kv) {
        at(level, TestLog.shot(), event, kv);
    }

    /** by the level's side, for a given bullet (or -1) */
    public static void at(World level, int shot, String event, Object... kv) {
        if (on(level)) TestLog.write(level.isRemote ? "C" : "S", shot, event, kv);
    }

    /** the block's bullet material as piercing and effects have it; a machine's window (MachineGlass) is "window" */
    public static String material(World level, BlockHit hit) {
        return hit instanceof ModelSurface.GlassHit ? "window" : material(level, hit.pos);
    }

    public static String material(World level, BlockAt pos) {
        return BulletRules.material(state(level, pos)).material().name().toLowerCase(Locale.ROOT);
    }

    static int state(World level, BlockAt pos) {
        return BlockStates.number(level.getBlock(pos.x(), pos.y(), pos.z()), level.getBlockMetadata(pos.x(), pos.y(), pos.z()));
    }

    /** the block there, as a line names it */
    static BlockStates.State block(World level, BlockAt pos) {
        return BlockStates.state(state(level, pos));
    }
}
