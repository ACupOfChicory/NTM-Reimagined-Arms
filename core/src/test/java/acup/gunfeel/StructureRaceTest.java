package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;

import org.junit.jupiter.api.Test;

/**
 * A machine's shapes come from the jar's pack on a thread of its own (ShapePack), at any moment between a bullet's
 * questions about them. Whenever they come, the block has them from then on; "none" is kept only for a block that has none.
 */
class StructureRaceTest {
    private static final int NEVER = 99;

    /** the pack: read once somebody asks for a shape, its shapes there after so many answers from then */
    private static final class Pack {
        final boolean has;
        final int comesAfter;
        long[] shape = new long[65];
        boolean reading, there;
        int answers, looks;
        /** what happens right after so many looks, before the asker has the answer */
        int changeAfter = NEVER;
        Runnable change;

        Pack(boolean has, int comesAfter) {
            this.has = has;
            this.comesAfter = comesAfter;
        }

        Object answer(boolean pending) {
            boolean is = there;
            if (!pending) {
                looks++;
                reading = true;
            }
            Object out = pending ? (Object) (reading && !is) : has && is ? shape : null;
            if (!pending && looks == changeAfter) change.run();
            // the pack's thread, right after this answer
            if (reading && ++answers >= comesAfter) there = true;
            return out;
        }
    }

    @SuppressWarnings("unchecked")
    private static StructureCells<BulletPathContract.Scene, BulletPathContract.State, BulletPathContract.Pos, BulletPathContract.Point,
            BulletPathContract.Hit, BulletPathContract.Turn, String, BulletPathContract.State, BulletPathContract.BoxShape, String> cells(
            BulletPathContract.Scene scene, Pack pack) {
        var rest = new BulletPathContract.StructureAccess(scene);
        return new StructureCells<>((StructureCells.Access<BulletPathContract.Scene, BulletPathContract.State, BulletPathContract.Pos, BulletPathContract.Point,
                BulletPathContract.Hit, BulletPathContract.Turn, String, BulletPathContract.State, BulletPathContract.BoxShape, String>) Proxy.newProxyInstance(
                StructureCells.class.getClassLoader(), new Class<?>[] {StructureCells.Access.class}, (proxy, method, args) -> {
                    if (method.getName().equals("byKey")) return pack.answer(false);
                    if (method.getName().equals("pending")) return pack.answer(true);
                    try {
                        method.setAccessible(true);
                        return method.invoke(rest, args);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                }));
    }

    private static BulletPathContract.Scene scene(BulletPathContract.State core) {
        var scene = new BulletPathContract.Scene();
        scene.states.put(new BulletPathContract.Pos(0, 0, 0), core);
        return scene;
    }

    @Test
    void theShapeIsThereWheneverThePackIsDone() {
        for (int after = 1; after <= 12; after++) {
            var core = new BulletPathContract.State();
            var pack = new Pack(true, after);
            var cells = cells(scene(core), pack);
            var at = new BulletPathContract.Pos(1, 0, 0);
            for (int look = 0; !pack.there; look++) {
                assertEquals(true, look < 20, "the pack is never asked again, done after answer " + after);
                cells.cells(scene(core), at, core);
            }
            assertArrayEquals(pack.shape, cells.cells(scene(core), at, core), "the pack was done after answer " + after);
        }
    }

    @Test
    void nothingIsKeptWhileThePackIsRead() {
        var core = new BulletPathContract.State();
        var pack = new Pack(true, NEVER);
        var cells = cells(scene(core), pack);
        for (int look = 1; look <= 5; look++) {
            assertNull(cells.cells(scene(core), new BulletPathContract.Pos(1, 0, 0), core));
            assertEquals(look, pack.looks, "asked again at each look");
        }
    }

    @Test
    void anAnswerFromBeforeAResetIsNotKept() {
        // a block with a shape is asked about once, one without twice
        for (int look : new int[] {0, 1, 2}) {
            boolean had = look == 0;
            var core = new BulletPathContract.State();
            var pack = new Pack(true, NEVER);
            pack.there = true;
            pack.shape = had ? new long[65] : null;
            long[] renewed = new long[65];
            renewed[0] = 1;
            var cells = cells(scene(core), pack);
            pack.changeAfter = Math.max(look, 1);
            pack.change = () -> {
                pack.shape = renewed;
                cells.clear();
            };
            var at = new BulletPathContract.Pos(1, 0, 0);
            cells.cells(scene(core), at, core);
            assertSame(renewed, pack.shape, "the shapes did not change during the look");
            assertArrayEquals(renewed, cells.cells(scene(core), at, core), "a shape before: " + had + ", the reset after look " + pack.changeAfter);
        }
    }

    @Test
    void aBlockWithoutAShapeIsNotAskedAboutForGood() {
        var core = new BulletPathContract.State();
        var pack = new Pack(false, 1);
        var cells = cells(scene(core), pack);
        var at = new BulletPathContract.Pos(1, 0, 0);
        for (int look = 0; look < 3; look++) assertNull(cells.cells(scene(core), at, core));
        int looks = pack.looks;
        for (int look = 0; look < 3; look++) assertNull(cells.cells(scene(core), at, core));
        assertEquals(looks, pack.looks);
    }
}
