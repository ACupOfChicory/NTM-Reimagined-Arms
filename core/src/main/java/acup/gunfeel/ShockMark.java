package acup.gunfeel;

/**
 * An electric shock on one player: for {@code shockTicks} the set has no abilities (an apex set not its hit nor its own
 * cap either, and less armour), for {@code shockFree} more no other shock takes. One a player.
 */
public final class ShockMark {
    private boolean any;
    private long since;
    private int ticks;

    /** An electric hit on a worn set; false: it does not take, the last one is too near. */
    public boolean hit(HurtNumbers n, long now) {
        // a time before the last hit is another world's clock
        if (any && now >= since && now - since < n.shockTicks() + n.shockFree()) return false;
        any = true;
        since = now;
        ticks = n.shockTicks();
        return true;
    }

    /** the set is without its abilities now */
    public boolean on(long now) {
        return any && now >= since && now - since < ticks;
    }
}
