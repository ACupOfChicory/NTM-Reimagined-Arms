package acup.gunfeel;

// sprintFireDelay's clock for one player (26.2's SprintFire): the sprint time, grown while sprinting up to the gun's
// sprintFireTime and shrunk after at the same rate (TaCZ's tickSprint), and the tick it last counted. The player, the
// gun and the server's settings are 26.2's; the time and its steps are here.
public class SprintClock {
    public float time;
    public int tick = Integer.MIN_VALUE;

    // this tick, once: false when it was counted already; a tick missed (no gun in hand, another player object after
    // a respawn) starts the time over, as TaCZ counts no sprint time then
    public final boolean next(int now) {
        if (tick == now) return false;
        if (now != tick + 1) time = 0F;
        tick = now;
        return true;
    }

    // one tick's step; the time before it
    public final float advance(boolean sprinting, float max) {
        float before = time;
        time = step(time, sprinting, max, 0.05F);
        return before;
    }

    /** Sprint time after one tick: grows while sprinting, shrinks after, within 0..max (TaCZ's tickSprint). */
    public static float step(float time, boolean sprinting, float max, float dt) {
        float t = sprinting ? Math.min(max, time + dt) : time - dt;
        // whole ticks in float leave a crumb (7e-9) that would hold the shot one tick longer
        return t < 1e-4F ? 0F : t;
    }
}
