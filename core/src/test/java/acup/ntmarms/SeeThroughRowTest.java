package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Duration;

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

/** A long shot (a beam's 250 blocks) through a row of grates, each met where it is open, with a wall behind them. */
class SeeThroughRowTest {
    private static final Point FROM = new Point(-1, .5, .5), TO = new Point(249, .5, .5);

    private static State open() {
        State s = new State();
        s.cells = new long[66]; // a model, not there where the bullet comes
        return s;
    }

    private static void put(Scene w, Pos at, State s, double x) {
        w.states.put(at, s);
        w.hits.add(new Hit(new Point(x, .5, .5), Face.WEST, at, false));
    }

    private static Scene row(int grates) {
        Scene w = new Scene();
        for (int i = 0; i < grates; i++) put(w, new Pos(i, 0, 0), open(), i);
        put(w, new Pos(grates, 0, 0), new State(), grates);
        return w;
    }

    private static Hit now(Scene w) {
        return assertTimeoutPreemptively(Duration.ofSeconds(20), () -> new BulletClip<>(new ClipAccess(w)).clip0(w, FROM, TO));
    }

    private static Hit was(Scene w) {
        var f = new FrozenBullet(new ClipAccess(w));
        f.limit = 16;
        return f.clip0(w, FROM, TO);
    }

    @Test void theWallBehindAnyNumberOfGratesStopsIt() {
        for (int grates : new int[] {0, 1, 15, 16, 17, 40, 200}) {
            Hit hit = now(row(grates));
            assertEquals(Type.BLOCK, hit.type, grates + " grates");
            assertEquals(new Pos(grates, 0, 0), hit.pos);
            assertEquals(grates < 16 ? Type.BLOCK : Type.MISS, was(row(grates)).type, "as it was, " + grates + " grates");
        }
    }

    // a hit on a block's far side is put down to the block behind that side (HitOwner): when that one was passed already,
    // the one met has to be left behind too, or it is met for ever
    @Test void aBlockPutDownToOnePassedIsLeftBehindToo() {
        Scene w = new Scene();
        put(w, new Pos(7, 0, 0), open(), 7);
        put(w, new Pos(6, 0, 0), open(), 7);
        put(w, new Pos(9, 0, 0), new State(), 9);
        assertEquals(new Pos(9, 0, 0), now(w).pos);
    }

    // one shape for all the blocks of a machine names the block its hit's point lies in, not the one the walk stands at
    // (NTM's cargo elevator, two blocks and more high): a block both of whose names were passed is met for ever
    private static Hit wide(State third) {
        Scene w = new Scene();
        Pos[] blocks = {new Pos(3, 0, 0), new Pos(4, 0, 0), new Pos(5, 0, 0)};
        w.states.put(blocks[0], open());
        w.states.put(blocks[1], open());
        w.states.put(blocks[2], third);
        w.states.put(new Pos(9, 0, 0), new State());
        // the point on the first two's common side: named the second, put down to the first (HitOwner)
        Hit whole = new Hit(new Point(4, .5, .5), Face.EAST, blocks[1], false);
        BulletClip<?, ?, ?, ?, ?, ?>[] clip = new BulletClip<?, ?, ?, ?, ?, ?>[1];
        var made = new BulletClip<>(new ClipAccess(w) {
            private int rounds;

            @Override public Hit walk(Scene l, Point from, Point to, java.util.Set<Pos> skip) {
                assertTrue(++rounds <= 20, "met for ever");
                for (Pos at : blocks) if (shape(at, l, skip) >= 0) return whole;
                Pos wall = new Pos(9, 0, 0);
                return shape(wall, l, skip) >= 0 ? new Hit(new Point(9, .5, .5), Face.WEST, wall, false) : miss(to, -1, 0, 0);
            }

            @SuppressWarnings("unchecked")
            private int shape(Pos at, Scene l, java.util.Set<Pos> skip) {
                return ((BulletClip<Scene, State, Pos, Point, Hit, ?>) clip[0]).blockShape(l.state(at), l, at, skip);
            }
        });
        clip[0] = made;
        return made.clip0(w, FROM, TO);
    }

    @Test void aBlockWhoseShapeNamesPassedOnesIsNotMetForEver() {
        assertEquals(new Pos(9, 0, 0), wide(open()).pos, "open all the way: the wall behind");
        assertEquals(new Pos(5, 0, 0), wide(new State()).pos, "its last block is there to meet");
    }
}
