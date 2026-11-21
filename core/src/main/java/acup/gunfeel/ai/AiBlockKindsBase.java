package acup.gunfeel.ai;

import java.util.List;

import acup.gunfeel.BulletRulesBase;
import acup.gunfeel.CoreServices;
import acup.gunfeel.ReaimTimes;
import acup.gunfeel.host.BlockTable;

/**
 * What a block says of the place it bounds (stage 4.5b): ground as the world made it, a block someone put there, or a
 * sign that someone lives there (a chest, a bed, a machine: any block that keeps something, but for those of the
 * wild). AiRooms reads a room's shell by these: a cave is not a building, a bunker is, a cellar dug out of stone with
 * a chest in it is. Which blocks are which is the server's to say (the settings below: block ids, #tags, ~patterns,
 * as in the bullet rules), none is named in the code. By the state's number (BlockTable's, the same all the game's
 * run); the kinds and the settings' lists are static, of the server's thread, and hold no level.
 */
public final class AiBlockKindsBase {
    private AiBlockKindsBase() {
    }

    /**
     * The voxel of a state by its number (26.2: BlockClasses.of). The AI's own hook for now; shared: it goes to the
     * voxels' port when BlockClasses moves into core.
     */
    public interface Staff {
        byte voxel(int state);

        Staff NONE = state -> {
            throw new UnsupportedOperationException("no voxels here");
        };
    }

    /** which blocks a rule's selectors take, by the state's number (BulletRulesBase.blockMatches; core's tests: their own) */
    interface Rules {
        boolean matches(List<String> sel, int state);
    }

    // where the version gives no block table (core's own tests): each question throws
    private static final BlockTable NO_BLOCKS = new BlockTable() {
        @Override
        public acup.gunfeel.BlockFacts facts(int state) {
            throw new UnsupportedOperationException("no BlockTable here");
        }

        @Override
        public String key(int state) {
            throw new UnsupportedOperationException("no BlockTable here");
        }

        @Override
        public boolean air(int state) {
            throw new UnsupportedOperationException("no BlockTable here");
        }

        @Override
        public boolean machineOrPartial(int state) {
            throw new UnsupportedOperationException("no BlockTable here");
        }
    };

    static final BlockTable BLOCKS = CoreServices.load(BlockTable.class, NO_BLOCKS);
    static final Staff STAFF = CoreServices.load(Staff.class, Staff.NONE);
    static final Rules RULES = BulletRulesBase::blockMatches;

    public static final byte NEUTRAL = CellKind.NEUTRAL, NATURAL = CellKind.NATURAL, BUILT = CellKind.BUILT, MARKER = CellKind.MARKER;

    /** the server setting: a place under a roof is a building by its shell (false: any roof makes one, as before) */
    public static final String KEY = "aiRoomsShell";
    /** the server settings: the ground as the world makes it; signs of a dwelling besides the blocks that keep something; blocks that keep something and are no such sign */
    public static final String NATURAL_KEY = "aiRoomsNatural", DWELLING_KEY = "aiRoomsDwelling", WILD_KEY = "aiRoomsWild";
    static final String NATURAL_DEFAULT = "#minecraft:base_stone_overworld #minecraft:base_stone_nether #minecraft:dirt #minecraft:sand #minecraft:leaves"
            + " #minecraft:logs #minecraft:snow #minecraft:ice #minecraft:terracotta #minecraft:nylium #minecraft:coral_blocks #c:ores #c:gravels #c:sandstone/blocks"
            + " #c:end_stones #c:netherracks #c:obsidians minecraft:clay minecraft:calcite minecraft:dripstone_block minecraft:pointed_dripstone minecraft:moss_block"
            + " minecraft:magma_block minecraft:soul_sand minecraft:soul_soil minecraft:basalt minecraft:blackstone minecraft:smooth_basalt minecraft:amethyst_block"
            + " minecraft:budding_amethyst ~minecraft:(.*_)?sculk(_.*)? ~hbm:(stone_resource|stone_biome|ore|cluster|glyphid_base|basalt|sellafield|waste_).*";
    // a hatch, a pane of glass, a lantern, a ladder: put there by someone (not a fence: an old mine's props have them; not
    // glowstone nor a shroomlight: the Nether grows them; not a torch: caves are lit with them). A door: by its way (AiRooms.wild)
    static final String DWELLING_DEFAULT = "#minecraft:beds #c:workbenches #minecraft:trapdoors ~minecraft:(.*_)?glass(_pane)? minecraft:lantern"
            + " minecraft:soul_lantern minecraft:sea_lantern minecraft:ladder";
    static final String WILD_DEFAULT = "minecraft:spawner minecraft:trial_spawner minecraft:vault #minecraft:beehives ~minecraft:(.*_)?sculk(_.*)? minecraft:suspicious_sand"
            + " minecraft:suspicious_gravel ~hbm:glyphid.*";

    private static byte[] values = new byte[0];
    private static boolean[] known = new boolean[0];
    private static String naturalOf = "", dwellingOf = "", wildOf = "";
    static List<String> natural = List.of(), dwelling = List.of(), wild = List.of();

    /** every server tick (AiBots.tick) */
    public static void tick() {
        AiRooms.shell = ReaimTimes.flag(KEY, true);
        refresh();
    }

    /** the settings looked at again (TacticalMap, before a section is read) */
    public static void refresh() {
        refresh(ReaimTimes.text(NATURAL_KEY, NATURAL_DEFAULT), ReaimTimes.text(DWELLING_KEY, DWELLING_DEFAULT), ReaimTimes.text(WILD_KEY, WILD_DEFAULT));
    }

    /** these settings' texts: the lists made anew and the kinds forgotten where one changed; whether one had */
    static boolean refresh(String n, String d, String w) {
        if (n.equals(naturalOf) && d.equals(dwellingOf) && w.equals(wildOf)) return false;
        naturalOf = n;
        dwellingOf = d;
        wildOf = w;
        natural = List.of(n.trim().split("\\s+"));
        dwelling = List.of(d.trim().split("\\s+"));
        wild = List.of(w.trim().split("\\s+"));
        values = new byte[0];
        known = new boolean[0];
        return true;
    }

    /** the state's kind by its number, worked out once per number */
    public static byte of(int id) {
        return of(BLOCKS, STAFF, RULES, id);
    }

    static byte of(BlockTable blocks, Staff staff, Rules rules, int id) {
        if (id >= values.length) {
            int size = Math.max(id + 1, Math.max(1024, values.length * 2));
            values = java.util.Arrays.copyOf(values, size);
            known = java.util.Arrays.copyOf(known, size);
        }
        if (!known[id]) {
            values[id] = classify(blocks, staff, rules, id);
            known[id] = true;
        }
        return values[id];
    }

    /** the state's kind, worked out anew */
    public static byte classify(int state) {
        return classify(BLOCKS, STAFF, RULES, state);
    }

    static byte classify(BlockTable blocks, Staff staff, Rules rules, int state) {
        if (blocks.air(state) || blocks.fluidKind(state) != BlockTable.NO_FLUID) return NEUTRAL;
        if (rules.matches(dwelling, state)) return MARKER;
        // a block that keeps something: someone lives there, unless it is the wild's (a spawner: nothing either way)
        if (blocks.blockEntity(state)) return rules.matches(wild, state) ? NEUTRAL : MARKER;
        if (rules.matches(natural, state)) return NATURAL;
        // a block a mob bumps into that the world did not put there; a door (a way, not a wall), a torch, grass: nothing
        byte v = staff.voxel(state);
        return Voxel.open(v) || (v & Voxel.DOOR) != 0 ? NEUTRAL : BUILT;
    }

    /** the size of the kinds kept (tests, the stands' check) */
    static int kept() {
        return values.length;
    }
}
