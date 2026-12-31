package acup.ntmarms.guard;

import java.util.HashMap;
import java.util.Map;

import acup.ntmarms.Vec3d;

/** What a shooter may have seen when their client says its bullet hit: the places of the others, and how late the reports come. On the server's thread. */
public final class Sight {
    public final Places places = new Places();
    private final Map<Integer, ReportDelay> delays = new HashMap<>();

    /** the first report of a bullet {@code player} was told of at {@code told} (the clock's ms) */
    public void reported(int player, long told, long now) {
        delays.computeIfAbsent(player, k -> new ReportDelay()).add(places.clock(now) - told);
    }

    /** {@code ping}: the game's, until a report has come */
    public int delay(int player, int ping) {
        ReportDelay d = delays.get(player);
        return d == null ? ping : d.get(ping);
    }

    public boolean saw(int player, int ping, int target, Object world, Body body, Vec3d p, long now, GuardSettings guard) {
        return places.was(target, world, body, p, now, delay(player, ping), guard.maxRewindMs(), guard.targetMargin());
    }

    /** where {@code target} stood nearest to the place it was drawn at */
    public Vec3d stood(int player, int ping, int target, Object world, Body body, Vec3d feet, long now, GuardSettings guard) {
        return places.stood(target, world, body, feet, now, delay(player, ping), guard.maxRewindMs());
    }

    /** how far the point was from the head of {@code target}, at the nearest of the places its shooter may have seen it at */
    public double offHead(int player, int ping, int target, Object world, Body body, HeadShape shape, Vec3d p, long now, GuardSettings guard) {
        return places.least(target, world, body, now, delay(player, ping), guard.maxRewindMs(), way -> shape.off(p.add(way)));
    }

    /** the point was on an arm or a leg of {@code target} at one of them */
    public boolean onLimb(int player, int ping, int target, Object world, Body body, HeadShape shape, Vec3d p, long now, GuardSettings guard) {
        return places.least(target, world, body, now, delay(player, ping), guard.maxRewindMs(), way -> shape.limb(p.add(way)) ? 0 : 1) == 0;
    }

    public void left(int player) {
        delays.remove(player);
    }

    /** the server stopped */
    public void clear() {
        places.clear();
        delays.clear();
    }
}
