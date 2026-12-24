package acup.gunfeel;

import java.util.HashSet;
import java.util.Set;

import acup.gunfeel.water.LiquidPath;

/**
 * A tracer's flight state with no game types, and what a later piece of the same bullet carries on from the piece
 * before: after a ricochet (from the block it bounced off) or after water slowed or turned it. The game's shot (26.2:
 * Tracers.Shot) adds its points, round and colours. {@code P}: a block's position (the blocks it went through).
 */
public abstract class TracerShotState<P> {
    /** the server's entity id of the bullet (TestLog) */
    public final int id;
    public final int owner;
    public final float g;
    public final double speed;
    /** flight time this piece starts at; the first piece's */
    public final double born, rootBorn;
    public final long lifeTicks;
    /** ticks of path already tested against the world */
    public double checked;
    /** ticks at which it hit something; at which the server's stop says it did */
    public double end = Double.NaN, confirmedEnd = Double.NaN;
    /** already whizzed past the player */
    public boolean whizzed;
    /** already counted as passing the player (Suppression) */
    public boolean suppressed;
    /** its stop already counted near the player (Suppression) */
    public boolean struck;
    /** this player's own: its hits on the drawn models go to the server (HitReports) */
    public boolean reports;
    /** no longer flown (its in-flight sound stops) */
    public volatile boolean gone;
    /** what is left of its damage (bullet rules "pierce") */
    public float damage;
    public final Materials.Penetration penetration = new Materials.Penetration();
    /** blocks it went through */
    public final Set<P> pierced = new HashSet<>();
    /** times it bounced off so far (NTM's standard ricochet) */
    public int ricochets;
    // water (acup.gunfeel.water): the speed fraction this piece flies at (its velocity has it), skips so far, how far
    // an expanding bullet has opened (LiquidPath.Result.opened), the tick of the path tested against liquid last, and
    // where water cuts this piece (NaN: nowhere): it stops there, or a new piece goes on from there
    public double waterF = 1;
    public int waterSkips;
    public double waterOpened;
    public int waterTick = -1;
    public double waterCut = Double.NaN;
    public LiquidPath.Result waterPath;
    /** an impact fuze went off on the water's surface: the shot ends at waterCut */
    public boolean waterFuzed;

    /** A shot as the server sent it. */
    protected TracerShotState(int id, int owner, float g, double speed, long lifeTicks, float damage, double born) {
        this.id = id;
        this.owner = owner;
        this.g = g;
        this.speed = speed;
        this.lifeTicks = lifeTicks;
        this.damage = damage;
        this.born = born;
        this.rootBorn = born;
    }

    /** The same bullet bounced off a block: {@code speed} of its mirrored velocity, {@code born} the moment it bounced. */
    protected TracerShotState(TracerShotState<P> from, double speed, double born, long lifeTicks) {
        this.id = from.id;
        this.owner = from.owner;
        this.g = from.g;
        this.speed = speed;
        this.lifeTicks = lifeTicks;
        this.damage = from.damage;
        this.penetration.restore(from.penetration.spent());
        this.born = born;
        this.rootBorn = from.rootBorn;
        this.pierced.addAll(from.pierced);
        this.ricochets = from.ricochets + 1;
        this.whizzed = from.whizzed;
        this.suppressed = from.suppressed;
        this.reports = from.reports;
        this.checked = TracerFlight.BOUNCED_CHECKED; // not at the very face it left
        this.waterF = from.waterF;
        this.waterSkips = from.waterSkips;
        this.waterOpened = from.waterOpened;
        stopFrom(from);
    }

    /** The same bullet after water slowed or turned it: {@code speed} of its new velocity, its fraction f, skips, damage. */
    protected TracerShotState(TracerShotState<P> from, double speed, double born, long lifeTicks, double f, int skips, float damage) {
        this.id = from.id;
        this.owner = from.owner;
        this.g = from.g;
        this.speed = speed;
        this.lifeTicks = lifeTicks;
        this.damage = damage;
        this.penetration.restore(from.penetration.spent());
        this.born = born;
        this.rootBorn = from.rootBorn;
        this.pierced.addAll(from.pierced);
        this.ricochets = from.ricochets;
        this.whizzed = from.whizzed;
        this.suppressed = from.suppressed;
        this.reports = from.reports;
        this.waterF = f;
        this.waterSkips = skips;
        this.waterOpened = from.waterPath != null ? from.waterPath.opened : from.waterOpened;
        stopFrom(from);
    }

    /**
     * The same bullet going on from a block this client's tracer stopped at (the server's word: it broke the block, or a
     * round no tracer bounces did): the piece before ends there, its stop is not this one's. The server decides what it
     * hits from there on. {@code through}: the block's place, whatever still stands there; null: it bounced off.
     */
    protected TracerShotState(TracerShotState<P> from, double speed, double born, long lifeTicks, float damage, int ricochets, P through) {
        this.id = from.id;
        this.owner = from.owner;
        this.g = from.g;
        this.speed = speed;
        this.lifeTicks = lifeTicks;
        this.damage = damage;
        this.penetration.restore(from.penetration.spent());
        this.born = born;
        this.rootBorn = from.rootBorn;
        this.pierced.addAll(from.pierced);
        if (through != null) this.pierced.add(through);
        this.ricochets = ricochets;
        this.whizzed = from.whizzed;
        this.suppressed = from.suppressed;
        this.checked = TracerFlight.BOUNCED_CHECKED;
        this.waterF = from.waterF;
        this.waterSkips = from.waterSkips;
        this.waterOpened = from.waterOpened;
    }

    /** Whether the server's stop had come for the piece before: this one then ends there too (its point: the game's). */
    protected static boolean stopped(TracerShotState<?> from) {
        return !Double.isNaN(from.confirmedEnd);
    }

    // the server's stop came before the client began this piece: it fell on the piece before, past that one's end, and
    // this one ends there in turn (TracerStops.left)
    private void stopFrom(TracerShotState<P> from) {
        if (!stopped(from)) return;
        confirmedEnd = TracerStops.left(from.confirmedEnd, born - from.born);
        end = TracerFlight.endFrom(checked, confirmedEnd, end);
    }
}
