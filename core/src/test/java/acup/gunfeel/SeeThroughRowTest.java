package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Duration;

import org.junit.jupiter.api.Test;

import acup.gunfeel.BulletPathContract.ClipAccess;
import acup.gunfeel.BulletPathContract.Face;
import acup.gunfeel.BulletPathContract.FrozenBullet;
import acup.gunfeel.BulletPathContract.Hit;
import acup.gunfeel.BulletPathContract.Point;
import acup.gunfeel.BulletPathContract.Pos;
import acup.gunfeel.BulletPathContract.Scene;
import acup.gunfeel.BulletPathContract.State;
import acup.gunfeel.BulletPathContract.Type;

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
        assertEquals(Type.MISS, was(w).type);
    }
}
