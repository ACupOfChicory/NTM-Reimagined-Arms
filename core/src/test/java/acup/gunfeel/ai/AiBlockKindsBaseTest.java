package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import acup.gunfeel.BlockFacts;
import acup.gunfeel.host.BlockTable;

class AiBlockKindsBaseTest {
    // a state's facts by its number: air, its liquid, a block entity; its voxel; the lists that take it
    private final Map<Integer, Boolean> air = new HashMap<>(), entity = new HashMap<>();
    private final Map<Integer, Integer> fluid = new HashMap<>();
    private final Map<Integer, Byte> voxel = new HashMap<>();
    private final List<String> asked = new ArrayList<>();

    private final BlockTable blocks = new BlockTable() {
        @Override public BlockFacts facts(int state) { throw new AssertionError(); }
        @Override public String key(int state) { throw new AssertionError(); }
        @Override public boolean machineOrPartial(int state) { throw new AssertionError(); }

        @Override
        public boolean air(int state) {
            asked.add("air " + state);
            return air.getOrDefault(state, false);
        }

        @Override
        public int fluidKind(int state) {
            asked.add("fluid " + state);
            return fluid.getOrDefault(state, NO_FLUID);
        }

        @Override
        public boolean blockEntity(int state) {
            asked.add("entity " + state);
            return entity.getOrDefault(state, false);
        }
    };

    private final AiBlockKindsBase.Staff staff = state -> {
        asked.add("voxel " + state);
        return voxel.getOrDefault(state, (byte) Voxel.SOLID);
    };

    // a list takes the states named in it as "s<number>"
    private final AiBlockKindsBase.Rules rules = (sel, state) -> {
        asked.add((sel == AiBlockKindsBase.dwelling ? "dwelling " : sel == AiBlockKindsBase.wild ? "wild " : sel == AiBlockKindsBase.natural ? "natural " : "? ") + state);
        return sel.contains("s" + state);
    };

    private static int run;

    @BeforeEach
    void lists() {
        // each test its own texts: the kinds of the one before forgotten
        run++;
        assertTrue(AiBlockKindsBase.refresh("s5 s6 n" + run, "s3 s4", "s4 s9"));
    }

    @AfterEach
    void forget() {
        AiBlockKindsBase.refresh("", "", "");
    }

    private byte kind(int state) {
        return AiBlockKindsBase.classify(blocks, staff, rules, state);
    }

    @Test
    void airAndLiquidsAreNothingAskedNoFurther() {
        air.put(1, true);
        fluid.put(1, BlockTable.WATER_FLUID);
        assertEquals(AiBlockKindsBase.NEUTRAL, kind(1));
        assertEquals(List.of("air 1"), asked);
        asked.clear();
        fluid.put(2, BlockTable.OTHER_FLUID);
        entity.put(2, true);
        assertEquals(AiBlockKindsBase.NEUTRAL, kind(2));
        assertEquals(List.of("air 2", "fluid 2"), asked);
        fluid.put(7, BlockTable.WATER_FLUID);
        assertEquals(AiBlockKindsBase.NEUTRAL, kind(7));
    }

    @Test
    void aDwellingsSignBeforeItsBlockEntity() {
        entity.put(3, true);
        assertEquals(AiBlockKindsBase.MARKER, kind(3));
        assertEquals(List.of("air 3", "fluid 3", "dwelling 3"), asked);
        // a dwelling's sign and the wild's: a dwelling's
        entity.put(4, true);
        assertEquals(AiBlockKindsBase.MARKER, kind(4));
    }

    @Test
    void aBlockEntityIsADwellingsUnlessTheWilds() {
        entity.put(9, true);
        assertEquals(AiBlockKindsBase.NEUTRAL, kind(9));
        assertEquals(List.of("air 9", "fluid 9", "dwelling 9", "entity 9", "wild 9"), asked);
        // natural ground with a block entity: a dwelling's sign, natural is not asked
        entity.put(5, true);
        asked.clear();
        assertEquals(AiBlockKindsBase.MARKER, kind(5));
        assertEquals(List.of("air 5", "fluid 5", "dwelling 5", "entity 5", "wild 5"), asked);
    }

    @Test
    void naturalGroundThenTheVoxel() {
        assertEquals(AiBlockKindsBase.NATURAL, kind(6));
        assertEquals(List.of("air 6", "fluid 6", "dwelling 6", "entity 6", "natural 6"), asked);
        asked.clear();
        assertEquals(AiBlockKindsBase.BUILT, kind(8));
        assertEquals(List.of("air 8", "fluid 8", "dwelling 8", "entity 8", "natural 8", "voxel 8"), asked);
        voxel.put(10, (byte) Voxel.OPEN);
        assertEquals(AiBlockKindsBase.NEUTRAL, kind(10));
        // a door: a way, not a wall, shut (solid) as it is
        voxel.put(11, (byte) (Voxel.SOLID | Voxel.DOOR));
        assertEquals(AiBlockKindsBase.NEUTRAL, kind(11));
        voxel.put(12, (byte) (Voxel.SOLID | Voxel.SIGHT));
        assertEquals(AiBlockKindsBase.BUILT, kind(12));
    }

    @Test
    void aKindIsWorkedOutOncePerNumber() {
        assertEquals(AiBlockKindsBase.BUILT, AiBlockKindsBase.of(blocks, staff, rules, 8));
        int n = asked.size();
        // the voxel changes: the kind kept stays
        voxel.put(8, (byte) Voxel.OPEN);
        assertEquals(AiBlockKindsBase.BUILT, AiBlockKindsBase.of(blocks, staff, rules, 8));
        assertEquals(n, asked.size());
        // a NEUTRAL kept is kept too (not worked out again for being 0)
        air.put(1, true);
        AiBlockKindsBase.of(blocks, staff, rules, 1);
        n = asked.size();
        AiBlockKindsBase.of(blocks, staff, rules, 1);
        assertEquals(n, asked.size());
    }

    @Test
    void theKeptGrowsByDoublingFromAThousand() {
        assertEquals(0, AiBlockKindsBase.kept());
        AiBlockKindsBase.of(blocks, staff, rules, 0);
        assertEquals(1024, AiBlockKindsBase.kept());
        AiBlockKindsBase.of(blocks, staff, rules, 1024);
        assertEquals(2048, AiBlockKindsBase.kept());
        AiBlockKindsBase.of(blocks, staff, rules, 5000);
        assertEquals(5001, AiBlockKindsBase.kept());
        // the kinds kept before the growth are still known
        int n = asked.size();
        AiBlockKindsBase.of(blocks, staff, rules, 0);
        AiBlockKindsBase.of(blocks, staff, rules, 1024);
        assertEquals(n, asked.size());
    }

    @Test
    void changedSettingsForgetTheKindsTheSameKeepThem() {
        AiBlockKindsBase.of(blocks, staff, rules, 8);
        String natural = "s5 s6 n" + run;
        assertFalse(AiBlockKindsBase.refresh(natural, "s3 s4", "s4 s9"));
        assertEquals(1024, AiBlockKindsBase.kept());
        // one of the three changed: forgotten, and the lists made anew from the texts (spaces around and between)
        assertTrue(AiBlockKindsBase.refresh(natural, "s3 s4", "  s4   s8 "));
        assertEquals(0, AiBlockKindsBase.kept());
        assertEquals(List.of("s4", "s8"), AiBlockKindsBase.wild);
        assertTrue(AiBlockKindsBase.refresh(natural, " s8", "s4 s8"));
        assertEquals(List.of("s8"), AiBlockKindsBase.dwelling);
        assertTrue(AiBlockKindsBase.refresh("s8", " s8", "s4 s8"));
        assertEquals(List.of("s8"), AiBlockKindsBase.natural);
        // the kind of 8 is worked out again by the new lists: a dwelling's sign now
        asked.clear();
        assertEquals(AiBlockKindsBase.MARKER, AiBlockKindsBase.of(blocks, staff, rules, 8));
    }
}
