package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import acup.gunfeel.PosLong;
import acup.gunfeel.host.BlockTable;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.BodyControl;
import acup.gunfeel.host.WorldEdit;
import acup.gunfeel.host.WorldView;

class AiDoorsBaseTest {
    // states: 0 air; 1 a floor; 2 a ladder; 10 a door, 11 open; 12 an iron door; 20 a hatch, 21 open; 22 an iron hatch; 30 a gate
    private static final Map<Integer, Integer> DOOR = Map.of(10, BlockTable.DOOR | BlockTable.BY_HAND, 11, BlockTable.DOOR | BlockTable.BY_HAND | BlockTable.OPEN,
            12, BlockTable.DOOR, 20, BlockTable.HATCH | BlockTable.BY_HAND, 21, BlockTable.HATCH | BlockTable.BY_HAND | BlockTable.OPEN, 22, BlockTable.HATCH,
            30, BlockTable.GATE | BlockTable.BY_HAND, 31, BlockTable.GATE | BlockTable.BY_HAND | BlockTable.OPEN);
    private static final Object LEVEL = new Object();

    private final Map<Long, Integer> blocks = new HashMap<>();
    private final List<String> writes = new ArrayList<>(), asked = new ArrayList<>();
    private final double[] at = {0.5, 64, 0.5};
    private boolean climbing;
    private long[] cells = {};
    private int from;
    private boolean done;
    private @org.jspecify.annotations.Nullable Object token = new Object();
    private int paths;

    private final WorldView view = (WorldView) Proxy.newProxyInstance(WorldView.class.getClassLoader(), new Class<?>[] {WorldView.class}, (p, m, a) -> switch (m.getName()) {
        case "state" -> {
            asked.add("state " + a[0] + " " + a[1] + " " + a[2]);
            yield blocks.getOrDefault(PosLong.block((int) a[0], (int) a[1], (int) a[2]), 0);
        }
        case "doorState" -> DOOR.getOrDefault((Integer) a[0], 0);
        case "climbable" -> (Integer) a[0] == 2;
        case "collisionEmpty" -> {
            int s = (Integer) a[0];
            // a ladder has its box against the wall (the game's: not empty)
            yield s == 0 || s == 11 || s == 21 || s == 31;
        }
        case "gameTime" -> 5L;
        default -> throw new AssertionError(m.getName());
    });

    private final Body mob = (Body) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class}, (p, m, a) -> switch (m.getName()) {
        case "x" -> at[0];
        case "y" -> at[1];
        case "z" -> at[2];
        case "blockX" -> (int) Math.floor(at[0]);
        case "blockY" -> (int) Math.floor(at[1]);
        case "blockZ" -> (int) Math.floor(at[2]);
        case "climbing" -> climbing;
        case "level" -> LEVEL;
        case "id" -> 1;
        case "hashCode" -> 1;
        case "equals" -> p == a[0];
        default -> throw new AssertionError(m.getName());
    });

    private final BodyControl control = (BodyControl) Proxy.newProxyInstance(BodyControl.class.getClassLoader(), new Class<?>[] {BodyControl.class}, (p, m, a) -> {
        if (!m.getName().equals("path")) assertSame(token, a[0], "the token path() gave");
        return switch (m.getName()) {
            case "path" -> {
                paths++;
                yield token;
            }
            case "pathDone" -> done;
            case "pathIndex" -> from;
            case "pathSize" -> cells.length;
            case "pathCell" -> cells[(Integer) a[1]];
            default -> throw new AssertionError(m.getName());
        };
    });

    // the version's write: noted, and the block open after it
    private final WorldEdit edit = (WorldEdit) Proxy.newProxyInstance(WorldEdit.class.getClassLoader(), new Class<?>[] {WorldEdit.class}, (p, m, a) -> {
        assertEquals("openDoor", m.getName());
        assertSame(LEVEL, a[0]);
        assertSame(mob, a[1]);
        int x = (Integer) a[2], y = (Integer) a[3], z = (Integer) a[4], state = (Integer) a[5];
        assertEquals(blocks.get(PosLong.block(x, y, z)), state, "the state core read there");
        writes.add(x + " " + y + " " + z + " k" + a[6]);
        blocks.put(PosLong.block(x, y, z), state + 1);
        return null;
    });

    private final AiDoorsBase.Views views = level -> {
        assertSame(LEVEL, level);
        return view;
    };

    private void put(int x, int y, int z, int state) {
        blocks.put(PosLong.block(x, y, z), state);
    }

    private void path(int... xyz) {
        cells = new long[xyz.length / 3];
        for (int i = 0; i < cells.length; i++) cells[i] = PosLong.block(xyz[i * 3], xyz[i * 3 + 1], xyz[i * 3 + 2]);
    }

    private void ahead() {
        AiDoorsBase.ahead(views, control, edit, LEVEL, mob);
    }

    private boolean open(int x, int y, int z) {
        return AiDoorsBase.open(view, edit, LEVEL, mob, x, y, z);
    }

    @BeforeEach
    void on() {
        PathSearch.doors = true;
    }

    @AfterEach
    void back() {
        PathSearch.doors = true;
    }

    @Test
    void offAsksNothingOpensNothing() {
        PathSearch.doors = false;
        put(0, 64, 1, 10);
        path(0, 64, 1);
        ahead();
        assertFalse(open(0, 64, 1));
        assertEquals(0, paths);
        assertEquals(List.of(), asked);
        assertEquals(List.of(), writes);
    }

    @Test
    void noPathOrOneWalkedNothing() {
        put(0, 64, 1, 10);
        path(0, 64, 1);
        token = null;
        ahead();
        token = new Object();
        done = true;
        ahead();
        assertEquals(List.of(), writes);
        assertEquals(2, paths);
    }

    @Test
    void aDoorWithinReachOpensAsItsKind() {
        put(0, 64, 1, 10);
        put(0, 64, 2, 30);
        int was = AiDoorsBase.opened;
        path(0, 64, 1, 0, 64, 2);
        ahead();
        // the cell at 2 is exactly REACH from its centre (dz 2): opened too (farther than REACH only is far)
        assertEquals(List.of("0 64 1 k" + BlockTable.DOOR, "0 64 2 k" + BlockTable.GATE), writes);
        assertEquals(was + 2, AiDoorsBase.opened);
        // one token for the whole call
        assertEquals(1, paths);
    }

    @Test
    void fartherThanReachNotOpened() {
        put(0, 64, 3, 10);
        path(0, 64, 3);
        ahead();
        assertEquals(List.of(), writes);
        // a step up counts: the centre against its feet half a block up
        // (0 66 1) from feet at 64: dy 2, dz 1, 5 > 4; at 64.5: dy 1.5, 3.25
        put(0, 66, 1, 10);
        path(0, 66, 1);
        ahead();
        assertEquals(List.of(), writes);
        at[1] = 64.5;
        ahead();
        assertEquals(List.of("0 66 1 k" + BlockTable.DOOR), writes);
    }

    @Test
    void onlyTheNextTwoSteps() {
        put(0, 64, 0, 10);
        put(0, 64, 1, 10);
        put(1, 64, 1, 10);
        path(0, 64, 0, 0, 64, 1, 1, 64, 1);
        from = 1;
        ahead();
        assertEquals(List.of("0 64 1 k" + BlockTable.DOOR, "1 64 1 k" + BlockTable.DOOR), writes);
    }

    @Test
    void openIronOrOpenAreLeft() {
        put(0, 64, 0, 11);
        put(0, 64, 1, 12);
        put(0, 64, 2, 21);
        put(0, 64, 3, 22);
        put(0, 64, 4, 31);
        put(0, 64, 5, 1);
        for (int z = 0; z <= 5; z++) assertFalse(open(0, 64, z));
        assertEquals(List.of(), writes);
        // the shut ones: opened once, then open
        put(0, 64, 6, 20);
        assertTrue(open(0, 64, 6));
        assertFalse(open(0, 64, 6));
        assertEquals(List.of("0 64 6 k" + BlockTable.HATCH), writes);
    }

    @Test
    void downItsOwnColumnTheHatchUnderItsFeetOverAShaft() {
        // it stands on a hatch at 0 (its feet at 0.0: the block under them 0.1 down, -1), the way goes down its column
        at[1] = 0.0;
        put(0, -1, 0, 20);
        put(0, -2, 0, 2);
        path(0, -4, 0);
        ahead();
        assertEquals(List.of("0 -1 0 k" + BlockTable.HATCH), writes);
        // a lid on a floor for show: left
        writes.clear();
        put(0, -1, 0, 20);
        put(0, -2, 0, 1);
        ahead();
        assertEquals(List.of(), writes);
        // over open air: lifted
        put(0, -2, 0, 0);
        ahead();
        assertEquals(List.of("0 -1 0 k" + BlockTable.HATCH), writes);
        // not in its column: not that way
        writes.clear();
        put(0, -1, 0, 20);
        path(1, -4, 0);
        ahead();
        assertEquals(List.of(), writes);
    }

    @Test
    void upAShaftTheHatchesOverItsHead() {
        put(0, 65, 0, 2);
        put(0, 66, 0, 20);
        path(0, 68, 0);
        ahead();
        assertEquals(List.of(), writes);
        climbing = true;
        ahead();
        assertEquals(List.of("0 66 0 k" + BlockTable.HATCH), writes);
        // two up, any hatch (a floor between is not asked of)
        writes.clear();
        put(0, 66, 0, 1);
        put(0, 65, 0, 20);
        ahead();
        assertEquals(List.of("0 65 0 k" + BlockTable.HATCH), writes);
    }

    @Test
    void theHatchOverACellInReachOverItsShaft() {
        put(0, 64, 1, 2);
        put(0, 65, 1, 20);
        path(0, 64, 1);
        ahead();
        assertEquals(List.of("0 65 1 k" + BlockTable.HATCH), writes);
        // over a floor: left
        writes.clear();
        put(0, 64, 1, 1);
        put(0, 65, 1, 20);
        ahead();
        assertEquals(List.of(), writes);
    }

    @Test
    void theCentresDistanceAsTheGames() {
        assertEquals(0.25 + 0.25 + 0.25, AiDoorsBase.distToCenterSqr(0, 0, 0, 0, 0, 0));
        double dx = -2 + 0.5 - -1.3, dy = 2 + 0.5 - 2.25, dz = 7 + 0.5 - 7.5;
        assertEquals(dx * dx + dy * dy + dz * dz, AiDoorsBase.distToCenterSqr(-2, 2, 7, -1.3, 2.25, 7.5));
    }
}
