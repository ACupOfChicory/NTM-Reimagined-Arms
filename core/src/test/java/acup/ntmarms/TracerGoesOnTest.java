package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * The tracer of a bullet that broke the block its client had it stop at (TracerShots.goOn): its piece ends at the block,
 * and a new one flies on from there by the server's word, through that block's place; the server's later stop falls on
 * the new one. A flat world: a pane and a wall across the way, which is along x.
 */
class TracerGoesOnTest {
    private static final double V = 16, PANE = 20, WALL = 60;
    private static final Long PANE_POS = 7L;

    private static final class Shot extends TracerShotState<Long> implements TracerFlight.Flown<Object> {
        final double x;
        Double stopPoint;

        Shot(double born) {
            super(1, 5, 0F, V, 40, 10F, born);
            x = 0;
            reports = true;
        }

        Shot(Shot from, double x, double born, long life, float damage) {
            super(from, V, born, life, damage, from.ricochets, PANE_POS);
            this.x = x;
        }

        @Override public double checked() { return checked; }
        @Override public double end() { return end; }

        // the client's test of its path: the pane holds it, the wall too
        @Override public void step(Object level, double t) {
            t = TracerFlight.stepTo(t, confirmedEnd, false);
            double from = x + V * checked, to = x + V * t;
            if (!pierced.contains(PANE_POS) && from <= PANE && to >= PANE) end = (PANE - x) / V;
            else if (from <= WALL && to >= WALL) end = (WALL - x) / V;
            checked = t;
            if (!Double.isNaN(confirmedEnd) && t >= confirmedEnd) end = confirmedEnd;
        }
    }

    private final List<Shot> flown = new ArrayList<>(), struck = new ArrayList<>();
    private final HoleQueue<Object, Object, Object> queue = new HoleQueue<>(new HoleQueue.Staff<>() {
        @Override public long nanos() { return 0; }
        @Override public boolean holes() { return true; }
        @Override public Object level(Object p) { return null; }
        @Override public Object fragmentLevel(Object f) { return null; }
        @Override public boolean fx(Object f) { return false; }
        @Override public void make(Object p) { }
        @Override public void makeFragment(Object f) { }
        @Override public void fragmentFx(Object f) { }
    });
    private final TracerShots<Object, Shot, Double, Object> shots = new TracerShots<>(new TracerShots.Staff<>() {
        @Override public int id(Shot s) { return s.id; }
        @Override public double born(Shot s) { return s.born; }
        @Override public double rootBorn(Shot s) { return s.rootBorn; }
        @Override public double checked(Shot s) { return s.checked; }
        @Override public double end(Shot s) { return s.end; }
        @Override public long lifeTicks(Shot s) { return s.lifeTicks; }
        @Override public double speed(Shot s) { return s.speed; }
        @Override public boolean drawn(Shot s) { return true; }
        @Override public Double v(Shot s) { return V; }
        @Override public ArrayList<Object[]> waterEvents(Shot s) { return null; }
        @Override public void end(Shot s, double value) { s.end = value; }
        @Override public void confirmedEnd(Shot s, double value) { s.confirmedEnd = value; }
        @Override public void stopPoint(Shot s, Double point) { s.stopPoint = point; }
        @Override public void struck(Shot s, boolean value) { s.struck = value; }
        @Override public void gone(Shot s) { s.gone = true; }
        @Override public double x(Double p) { return p; }
        @Override public double y(Double p) { return 0; }
        @Override public double z(Double p) { return 0; }
        @Override public int shot(Object pending) { return 0; }
        @Override public Double at(Object pending) { return 0.0; }
        @Override public int holeShot(Object host) { return 0; }
        @Override public Double holeAt(Object host) { return 0.0; }
        @Override public void fly(Shot s, Object level, double t) {
            if (!flown.contains(s)) flown.add(s);
            TracerFlight.fly(s, level, t);
        }
        @Override public void waterEvent(Object level, Shot s, Object event) { }
        @Override public void segment(double t, boolean expired) { }
        @Override public void lifeEnded(Shot s) { }
        @Override public void flying(Object level, Shot s, double head) { }
        @Override public boolean tracers() { return false; }
        @Override public void ribbon(Shot s, double head, double tail) { }
        @Override public void strike(Shot s) {
            if (s.struck) return;
            s.struck = true;
            struck.add(s);
        }
        @Override public Shot goesOn(Shot piece, Double point, double born, long left, Object on) { return new Shot(piece, point, born, left, (Float) on); }
    }, queue);

    private void frames(double from, double to) {
        for (double t = from; t <= to; t += .25) shots.frame("level", t, .25, 1, false);
    }

    /** {@code late}: when the server's word comes, ticks after the shot; {@code until}: the frames go on to then */
    private Shot goesOn(double late, double until) {
        HoleDecals.HOLES.clear();
        shots.add(new Shot(100));
        frames(100, 100 + late);
        shots.goOn(1, PANE / V, PANE, 4F);
        frames(100 + late, 100 + until);
        assertEquals(2, flown.size());
        Shot was = flown.get(0), on = flown.get(1);
        assertEquals(PANE / V, was.end, 1e-9, "the first piece ends at the pane");
        assertEquals(100 + PANE / V, on.born, 1e-9);
        assertEquals(100, on.rootBorn);
        assertEquals(40 - PANE / V, on.lifeTicks, 1, "no longer a life than the bullet's");
        assertEquals(4F, on.damage);
        assertFalse(on.reports, "the server decides from there on");
        assertTrue(struck.isEmpty(), "going on is no hit near the player");
        return on;
    }

    @Test void itFliesOnFromThePaneToTheWall() {
        // the word before the tracer is there (a turret's shot in one's own world), and a ping after it
        for (double late : new double[] {0, 1, 2, 3.5}) {
            flown.clear();
            shots.clear();
            Shot on = goesOn(late, 4.5);
            assertEquals((WALL - PANE) / V, on.end, 1e-9);
        }
    }

    @Test void theServersStopFallsOnThePieceAfter() {
        Shot on = goesOn(1.5, 2.5);
        shots.stop(1, 2, 32.0);
        assertEquals(2 - PANE / V, on.confirmedEnd, 1e-9);
        assertEquals(on.confirmedEnd, on.end, 1e-9);
        assertEquals(32.0, on.stopPoint);
        assertEquals(PANE / V, flown.get(0).end, 1e-9);
    }

    @Test void aShotNotKnownHereIsNone() {
        shots.goOn(99, 1, 3.0, 1F);
        assertEquals(0, shots.size());
    }
}
