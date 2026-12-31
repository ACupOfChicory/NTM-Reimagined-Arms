package acup.ntmarms;

/**
 * The world ticks this client has run, by its own count: the time tracers fly in, holes and hit reports follow, and
 * mobs' poses are sent by. Not the level's game time: a server that falls behind sets that back once in 20 of its own
 * ticks (to 60 ticks back at 5 a second), and as a tracer never flies back (BulletClock), all of it stood until the
 * time caught up. Paused and under /tick freeze the world does not run and this stands, under /tick rate it runs at that
 * rate, all as the level's time does.
 */
public final class FlightTicks {
    /** the game's one client */
    public static final FlightTicks CLIENT = new FlightTicks();

    private long ticks;

    /** the client's tick; {@code runs}: the world's time goes on in it (TickRateManager.runsNormally) */
    public void tick(boolean paused, boolean runs) {
        if (!paused && runs) ticks++;
    }

    public long now() {
        return ticks;
    }
}
