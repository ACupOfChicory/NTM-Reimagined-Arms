package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import acup.ntmarms.BulletPathContract.ClipAccess;
import acup.ntmarms.BulletPathContract.Face;
import acup.ntmarms.BulletPathContract.FrozenBullet;
import acup.ntmarms.BulletPathContract.Hit;
import acup.ntmarms.BulletPathContract.Point;
import acup.ntmarms.BulletPathContract.Pos;
import acup.ntmarms.BulletPathContract.Scene;
import acup.ntmarms.BulletPathContract.State;
import acup.ntmarms.BulletPathContract.Type;

/**
 * A bullet and a moving build: one block kept far off in the level (its plot), seen in the world turned and shifted, as
 * Sable's ships are, and a wall of the world's own across the way (along x).
 */
class MovingBuildClipTest {
    private static final Pos PLOT = new Pos(20_000_000, 100, 20_000_000);
    private static final double TURN = Math.toRadians(30);

    /** the build's block stands with its middle at (x, y, z) of the world, turned about y */
    private record Build(double x, double y, double z) {
        Point toPlot(Point p) {
            double dx = p.x() - x, dz = p.z() - z, c = Math.cos(-TURN), s = Math.sin(-TURN);
            return new Point(PLOT.x() + .5 + dx * c - dz * s, PLOT.y() + .5 + p.y() - y, PLOT.z() + .5 + dx * s + dz * c);
        }

        Point toWorld(Point p) {
            double dx = p.x() - PLOT.x() - .5, dz = p.z() - PLOT.z() - .5, c = Math.cos(TURN), s = Math.sin(TURN);
            return new Point(x + dx * c - dz * s, y + p.y() - PLOT.y() - .5, z + dx * s + dz * c);
        }

        /** the way through the block's cube, in the plot: where it goes in, null when it does not */
        Point meet(Point from, Point to) {
            Point a = toPlot(from), b = toPlot(to);
            double t0 = 0, t1 = 1;
            double[] p = {a.x() - PLOT.x(), a.y() - PLOT.y(), a.z() - PLOT.z()}, d = {b.x() - a.x(), b.y() - a.y(), b.z() - a.z()};
            for (int i = 0; i < 3; i++) {
                if (Math.abs(d[i]) < 1e-12) {
                    if (p[i] < 0 || p[i] > 1) return null;
                    continue;
                }
                double u = -p[i] / d[i], v = (1 - p[i]) / d[i];
                t0 = Math.max(t0, Math.min(u, v));
                t1 = Math.min(t1, Math.max(u, v));
            }
            return t0 > t1 ? null : new Point(a.x() + d[0] * t0, a.y() + d[1] * t0, a.z() + d[2] * t0);
        }
    }

    private static final Point FROM = new Point(0, .5, .5), TO = new Point(30, .5, .5);
    private static final int WALL = 20;

    private static Scene wall() {
        Scene w = new Scene();
        State s = new State();
        s.full = true;
        Pos at = new Pos(WALL, 0, 0);
        w.states.put(at, s);
        w.hits.add(new Hit(new Point(WALL, .5, .5), Face.WEST, at, false));
        return w;
    }

    private static BulletClip<Scene, State, Pos, Point, Hit, BulletPathContract.BoxShape> clip(Scene w, Build build) {
        return new BulletClip<>(new ClipAccess(w) {
            @Override public Hit moving(Scene l, Point from, Point to) {
                Point in = build.meet(from, to);
                return in == null ? null : new Hit(build.toWorld(in), Face.WEST, PLOT, false);
            }
        });
    }

    @Test void aBuildBeforeTheWallStopsIt() {
        Scene w = wall();
        var clip = clip(w, new Build(10, .5, .5));
        Hit hit = clip.clip0(w, FROM, TO);
        assertEquals(PLOT, hit.pos);
        // the turned cube's near side, not its plot's coordinates: on the bullet's own way
        assertEquals(10 - .5 / Math.cos(TURN), hit.at.x(), 1e-6);
        assertEquals(.5, hit.at.y(), 1e-6);
        assertEquals(.5, hit.at.z(), 1e-6);
        assertNull(clip.exit(w, hit, new Point(1, 0, 0)), "it stops there, whatever its damage");
        // the world's own blocks alone, as it was: through the build into the wall
        assertEquals(WALL, new FrozenBullet(new ClipAccess(w)).clip0(w, FROM, TO).at.x());
    }

    @Test void aBuildInTheOpenStopsIt() {
        Scene w = new Scene();
        assertEquals(PLOT, clip(w, new Build(25, .5, .5)).clip0(w, FROM, TO).pos);
    }

    @Test void theWallComesFirstBeforeABuildBehindIt() {
        Scene w = wall();
        assertEquals(new Pos(WALL, 0, 0), clip(w, new Build(23, .5, .5)).clip0(w, FROM, TO).pos);
    }

    @Test void pastABuildItFliesOn() {
        Scene w = wall();
        assertEquals(new Pos(WALL, 0, 0), clip(w, new Build(10, .5, 3)).clip0(w, FROM, TO).pos);
        Scene open = new Scene();
        assertEquals(Type.MISS, clip(open, new Build(10, 4, .5)).clip0(open, FROM, TO).type);
    }

    @Test void onlyABuildsBlockIsElsewhere() {
        assertTrue(BulletClip.elsewhere(10, .5, .5, PLOT.x(), PLOT.y(), PLOT.z()));
        // the world's border, a cell of a big machine that names its core
        assertFalse(BulletClip.elsewhere(29_999_999.5, 319.5, -29_999_999.5, 29_999_999, 319, -30_000_000));
        assertFalse(BulletClip.elsewhere(12, 70, 12, 0, 64, 0));
    }
}
