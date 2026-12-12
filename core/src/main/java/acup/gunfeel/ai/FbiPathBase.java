package acup.gunfeel.ai;

/**
 * NTM's FBI agent asks its navigation every tick for a new path to a point 16 blocks towards its target
 * (EntityFBI.customServerAiStep). In a fight that path is never walked: its RangedAttackGoal and NTM's EntityAIFireGun
 * tick every tick before the navigation does and put their own path in (moveTo the target) or stop it, so the
 * agent's path only keeps the navigation busy between ticks (EntityAIBreaking starts only on a navigation that is
 * done). Here: whether the agent searches anew or puts its last path back in, which keeps the navigation as busy
 * for no search (MixinFbiPath). Searched anew when there is no last path, when that path is done, when the agent's
 * point moved more than {@code radius} blocks from the last one, and at least every {@code maxAge} ticks.
 */
public final class FbiPathBase {
    /** how far the agent's point may move before it searches anew, in blocks */
    public static final double RADIUS = 2;
    /** the most ticks one search's path is put back in */
    public static final int MAX_AGE = 10;

    // the stand's counts (AiBench): searches, paths put back, ticks begun with the navigation done, ticks of the
    // agent's own step, and how often the navigation ticked on the agent's own path
    public static int searched, reused, doneAtStart, ticks, followed;

    private FbiPathBase() {
    }

    /**
     * whether the agent searches anew for its point {@code x, y, z}; {@code had}: it searched before, last at
     * {@code lastX, lastY, lastZ} {@code age} ticks ago, and that path is {@code lastDone}
     */
    public static boolean rebuild(boolean had, double lastX, double lastY, double lastZ, double x, double y, double z,
                                  int age, boolean lastDone, double radius, int maxAge) {
        if (!had || lastDone || age >= maxAge || age < 0) return true;
        double dx = x - lastX, dy = y - lastY, dz = z - lastZ;
        return dx * dx + dy * dy + dz * dz > radius * radius;
    }

    public static void clearCounts() {
        searched = reused = doneAtStart = ticks = followed = 0;
    }
}
