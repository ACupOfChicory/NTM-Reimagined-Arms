package acup.gunfeel.ai;

import org.apache.logging.log4j.LogManager;

/**
 * NTM's FBI agent's path put back in instead of a search every tick (MixinFbiPath; core's FbiPathBase), unless another
 * mod's mixin changes the agent too.
 */
public final class FbiPath {
    /**
     * the stand's -Dntmgunfeel.standFbiPath: {@code ntm} NTM's own search every tick, counted; {@code count} the mod's
     * way, counted; else not counted
     */
    public static final String STAND = System.getProperty("ntmgunfeel.standFbiPath", "");
    public static final boolean COUNT = !STAND.isEmpty();
    /** the most ticks a path is put back in: FbiPathBase.MAX_AGE, the stand's -Dntmgunfeel.standFbiPathAge to compare */
    public static final int MAX_AGE = Integer.getInteger("ntmgunfeel.standFbiPathAge", FbiPathBase.MAX_AGE);
    private static volatile Boolean on;

    private FbiPath() {
    }

    public static boolean on() {
        Boolean o = on;
        if (o == null) on = o = !STAND.equals("ntm") && alone();
        return o;
    }

    private static boolean alone() {
        try {
            var info = org.spongepowered.asm.mixin.transformer.ClassInfo.forName("com/hbm/entity/mob/EntityFBI");
            if (info != null) for (var m : info.getAppliedMixins()) {
                if (m.getClassName().startsWith("acup.gunfeel.")) continue;
                LogManager.getLogger("ntm-gunfeel").info("[ai] NTM's FBI agent is changed by {} as well: its path left to NTM", m.getClassName());
                return false;
            }
        } catch (Throwable t) {
            // the check itself not there (another Mixin): as with no other mod
        }
        return true;
    }
}
