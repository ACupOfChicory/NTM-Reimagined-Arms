package acup.gunfeel;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;

/**
 * The client's tracers between frames: the shots in flight (a bullet's pieces: the first, its bounces, water's turns),
 * the server's stop of one, and each frame's pass over them. A piece's flight is TracerSteps'; what is drawn, heard and
 * logged is the game's (Staff). S the shot, V a point, L the level, Q a hole waiting to be made (HoleQueue).
 */
public final class TracerShots<L, S, V, Q> {
    /** shots kept in flight, and shots remembered by id for a stop that comes late */
    public static final int MAX = 512;

    public interface Staff<L, S, V, Q> {
        int id(S s);
        double born(S s);
        double rootBorn(S s);
        double checked(S s);
        double end(S s);
        long lifeTicks(S s);
        double speed(S s);
        /** false: NTM draws the round (a 240 mm shell), the path only leaves its holes */
        boolean drawn(S s);
        V v(S s);
        java.util.ArrayList<Object[]> waterEvents(S s);
        void end(S s, double value);
        void confirmedEnd(S s, double value);
        void stopPoint(S s, V point);
        void struck(S s, boolean value);
        /** no longer flown (its in-flight sound stops) */
        void gone(S s);
        double x(V p);
        double y(V p);
        double z(V p);
        /** the shot a waiting hole belongs to, and where the bullet met the block */
        int shot(Q pending);
        V at(Q pending);
        /** the same for a hole made (HoleDecal.host): where the bullet met it, else the hole's place */
        int holeShot(Object host);
        V holeAt(Object host);
        /** test the piece's path up to t ticks (TracerFlight.fly over TracerSteps), timed */
        void fly(S s, L level, double t);
        /** one of the piece's water events reached (WaterFx.tracerEvent) */
        void waterEvent(L level, S s, Object event);
        /** the frame's piece counted (ClientSmoke.segment) */
        void segment(double t, boolean expired);
        /** the piece's life ran out and it met nothing: the test log, its hit reports */
        void lifeEnded(S s);
        /** the round at the head of its tracer, seen in water (SunkBullets.flying) */
        void flying(L level, S s, double head);
        /** tracers are drawn (Config.tracers) */
        boolean tracers();
        void ribbon(S s, double head, double tail);
        /** the piece stopped: where it stopped counts near the player once (TracerSteps.strike) */
        void strike(S s);
        /** a new piece of the bullet after {@code piece}, from {@code point} by the server's word {@code on} (goOn) */
        default S goesOn(S piece, V point, double born, long lifeTicks, Object on) {
            throw new UnsupportedOperationException();
        }
    }

    private final Staff<L, S, V, Q> w;
    private final HoleQueue<L, Q, ?> queue;
    private final List<S> shots = new ArrayList<>();
    private final LinkedHashMap<Integer, S> recent = new LinkedHashMap<>();
    // pieces begun this frame (a bounce, water's turn), flown from the next
    private final List<S> bounced = new ArrayList<>();

    public TracerShots(Staff<L, S, V, Q> staff, HoleQueue<L, Q, ?> queue) {
        this.w = staff;
        this.queue = queue;
    }

    /** a new shot from the server; the oldest goes when there are more than MAX */
    public void add(S s) {
        shots.add(s);
        recent.put(w.id(s), s);
        if (recent.size() > MAX) recent.remove(recent.keySet().iterator().next());
        if (shots.size() > MAX) w.gone(shots.remove(0));
    }

    public int size() {
        return shots.size();
    }

    public Iterable<S> bounced() {
        return bounced;
    }

    public void bounce(S s) {
        bounced.add(s);
    }

    /** every shot gone and forgotten */
    public void clear() {
        for (S s : shots) w.gone(s);
        shots.clear();
        recent.clear();
    }

    /**
     * The server's bullet `shot` stopped `age` ticks after it was fired, at `point`. The piece the stop falls on is the
     * last one begun by then (TracerStops.piece); the later ones do not fly, and holes waiting or made past the point
     * along the bullet's way go.
     */
    public void stop(int shot, double age, V point) {
        stop(shot, age, point, false);
    }

    /**
     * The server's bullet `shot`, `age` ticks after it was fired, goes on from a block at `point` where this client had it
     * stop: only the server knows that a block broke under it. The tracer's piece ends there and a new one flies on.
     */
    public void goOn(int shot, double age, V point, Object on) {
        S piece = stop(shot, age, point, true);
        if (piece == null) return;
        double at = TracerFlight.confirmedEnd(age, w.born(piece), w.rootBorn(piece));
        long left = TracerFlight.left(w.lifeTicks(piece), at);
        if (left > 0) begun(w.goesOn(piece, point, w.rootBorn(piece) + age, left, on));
    }

    private void begun(S s) {
        shots.add(s);
        recent.put(w.id(s), s);
    }

    // the piece it fell on (null: a stop of no sense, or of a shot not known here); on: the bullet flies on from there
    private S stop(int shot, double age, V point, boolean on) {
        if (!Double.isFinite(age) || age < 0 || !Double.isFinite(w.x(point) * w.x(point) + w.y(point) * w.y(point) + w.z(point) * w.z(point))) return null;
        List<S> pieces = new ArrayList<>();
        for (S s : shots) if (w.id(s) == shot) pieces.add(s);
        double[] starts = new double[pieces.size()];
        for (int i = 0; i < starts.length; i++) starts[i] = w.born(pieces.get(i)) - w.rootBorn(pieces.get(i));
        int found = TracerStops.piece(starts, age);
        S piece = found >= 0 ? pieces.get(found) : recent.get(shot);
        if (piece != null) {
            V v = w.v(piece);
            queue.pending.removeIf(p -> w.shot(p) == shot && past(w.at(p), point, v));
            HoleDecals.HOLES.removeIf(d -> w.holeShot(d.host) == shot && past(w.holeAt(d.host), point, v));
        }
        // none begun by then (the first already gone from the shots): all of those left are past the stop
        if (piece != null) for (S s : pieces) if (found < 0 || w.born(s) > w.born(piece)) {
            w.confirmedEnd(s, 0);
            w.end(s, 0);
            w.struck(s, true); // never flown: no stop of its own
        }
        for (S s : shots) if (w.id(s) == shot && (piece == null || w.born(s) == w.born(piece))) {
            double confirmed = TracerFlight.confirmedEnd(age, w.born(s), w.rootBorn(s));
            w.confirmedEnd(s, confirmed);
            w.end(s, TracerFlight.endAtStop(w.checked(s), confirmed));
            w.stopPoint(s, point);
            // it flies on: this is no end of the bullet's
            if (on) w.struck(s, true);
            w.strike(s);
        }
        return piece;
    }

    // p past the stop point along v (TracerFlight.past)
    private boolean past(V p, V stop, V v) {
        return TracerFlight.past(w.x(p), w.y(p), w.z(p), w.x(stop), w.y(stop), w.z(stop), w.x(v), w.y(v), w.z(v));
    }

    /**
     * One frame: every piece flown to `tickNow` (its ticks since it was born, at most its life), its water events
     * reached, its tracer's segment (`length` its length, `frameTicks` a frame's worth of flight); a piece past its
     * end and its trail goes. The ribbons are asked for only when `draw`. The pieces begun meanwhile join the shots.
     */
    public void frame(L level, double tickNow, double frameTicks, float length, boolean draw) {
        bounced.clear();
        Iterator<S> it = shots.iterator();
        while (it.hasNext()) {
            S s = it.next();
            double t = Math.max(0, tickNow - w.born(s));
            w.fly(s, level, Math.min(t, w.lifeTicks(s)));
            if (w.waterEvents(s) != null) waterEvents(s, level, t);
            var segment = TracerGeometry.segment(t, w.end(s), w.lifeTicks(s), length, w.speed(s), frameTicks);
            double head = segment.head(), tail = segment.tail();
            boolean expired = segment.expired();
            w.segment(t, expired);
            if (expired) {
                if (Double.isNaN(w.end(s))) w.lifeEnded(s);
                w.gone(s);
                it.remove();
                continue;
            }
            // in water: the round itself, seen (water effects)
            if (Double.isNaN(w.end(s)) || head < w.end(s) - 1e-6) w.flying(level, s, head);
            if (!draw || !w.tracers() || !w.drawn(s) || !segment.visible()) continue;
            w.ribbon(s, head, tail);
        }
        shots.addAll(bounced);
        for (S b : bounced) recent.put(w.id(b), b);
        bounced.clear();
    }

    // the piece's water events up to t (and not past where it hit something), to the effects
    private void waterEvents(S s, L level, double t) {
        double upTo = Double.isNaN(w.end(s)) ? t : Math.min(t, w.end(s));
        var it = w.waterEvents(s).iterator();
        while (it.hasNext()) {
            Object[] q = it.next();
            if ((double) q[0] > upTo + 1e-9) continue;
            it.remove();
            w.waterEvent(level, s, q[1]);
        }
    }
}
