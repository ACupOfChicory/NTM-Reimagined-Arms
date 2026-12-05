// Эталон c6ab042: имя класса и импорты фактов игры; вычисления дословные.
package acup.gunfeel.ai;

import acup.gunfeel.ai.TerrainMapContract.BlockPos;
import acup.gunfeel.ai.TerrainMapContract.BlockState;
import acup.gunfeel.ai.TerrainMapContract.AiDoors;
import acup.gunfeel.ai.TerrainMapContract.BlockStates;
import acup.gunfeel.ai.TerrainMapContract.BulletRules;
import acup.gunfeel.ai.TerrainMapContract.Block;
import acup.gunfeel.ai.TerrainMapContract.BlockTags;
import acup.gunfeel.ai.TerrainMapContract.FluidTags;
import acup.gunfeel.ai.TerrainMapContract.FluidState;
import acup.gunfeel.ai.TerrainMapContract.Direction;
import acup.gunfeel.ai.TerrainMapContract.EmptyBlockGetter;
import acup.gunfeel.ai.TerrainMapContract.BlockStateProperties;
import acup.gunfeel.ai.TerrainMapContract.VoxelShape;
import acup.gunfeel.ai.TerrainMapContract.AABB;
import acup.gunfeel.ai.TerrainMapContract.TallGrassBlock;
import acup.gunfeel.ai.TerrainMapContract.DoublePlantBlock;
import acup.gunfeel.ai.TerrainMapContract.BushBlock;
import acup.gunfeel.ai.TerrainMapContract.DryVegetationBlock;



/**
 * A block state's {@link Voxel} byte, worked out once per state on the server thread: movement from its collision
 * box, sight from whether it hides what is behind it, protection from the material the bullets meet in it
 * ({@link BulletRules#material}). Starts over when the bullet rules are read again.
 */
public final class OldBlockClasses {
    private OldBlockClasses() {
    }

    /** each state's byte and the marks a live look reads ({@link Voxel#LEAVES}, {@link Voxel#GRASS}); 0: not worked out yet */
    static int[] values = new int[0];
    private static final int KNOWN = 1 << 16;
    static int rulesGeneration = Integer.MIN_VALUE;

    /** server thread only */
    public static byte of(BlockState state) {
        return (byte) live(state);
    }

    /** the byte (as unsigned) with the marks a live look reads: {@link LiveVoxels}; server thread only */
    public static int live(BlockState state) {
        int generation = BulletRules.generation();
        if (generation != rulesGeneration) {
            rulesGeneration = generation;
            values = new int[0];
        }
        // by our number for the state (BlockStates), not the game's: NeoForge renumbers the game's states when a client
        // joins a server, ours stay the same all the game's run
        int id = BlockStates.number(state);
        if (id >= values.length) values = java.util.Arrays.copyOf(values, Math.max(id + 1, Math.max(1024, values.length * 2)));
        int v = values[id];
        if (v == 0) values[id] = v = classify(state) & 0xFF | veil(state) | KNOWN;
        return v & ~KNOWN;
    }

    /**
     * Leaves, and grass, ferns and bushes (short and tall, dry ones too, a dead bush) and the tall flowers: a look goes
     * some way through them (Senses)
     */
    static int veil(BlockState state) {
        if (state.is(BlockTags.LEAVES)) return Voxel.LEAVES;
        Block b = state.getBlock();
        return b instanceof TallGrassBlock || b instanceof DoublePlantBlock || b instanceof BushBlock || b instanceof DryVegetationBlock ? Voxel.GRASS : 0;
    }

    /** a block covering this much of a side, seen along x or z, hides what is behind it and stops bullets in full */
    static final double COVERS = 0.6;
    /** a part this thin or thinner along the look is seen through (a fence's outline is a quarter thick, a stone wall's three eighths) */
    static final double THICK = 0.3;
    /** a climbable block taking less than this of its space is stood in (a ladder, vines), more is a block (scaffolding) */
    static final double CLIMB_PLATE = 0.5;

    static byte classify(BlockState state) {
        FluidState fluid = state.getFluidState();
        boolean water = !fluid.isEmpty() && fluid.is(FluidTags.WATER);
        // lava and every other liquid (NTM's acids, mud, toxic and radioactive ones, corium): a wall, never walked into
        boolean liquid = !fluid.isEmpty() && !water || finiteFluid(state.getBlock().getClass());
        boolean door = state.is(BlockTags.DOORS) || state.is(BlockTags.FENCE_GATES) || state.is(BlockTags.TRAPDOORS)
                || state.getBlock().getClass().getSimpleName().contains("Door");
        boolean climb = state.is(BlockTags.CLIMBABLE);
        VoxelShape shape;
        try {
            shape = state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        } catch (RuntimeException e) {
            // a block that needs its world to tell its shape: a stone wall, as unknown
            return Voxel.UNKNOWN;
        }
        int move;
        double volume = 0, face = 0;
        if (liquid) move = Voxel.TALL;
        else if (shape.isEmpty()) move = Voxel.OPEN;
        else {
            double top = shape.max(Direction.Axis.Y);
            for (AABB box : shape.toAabbs()) volume += box.getXsize() * box.getYsize() * box.getZsize();
            // what covers a side is what is drawn, not what is bumped into (a fence's collision is a solid board
            // a block and a half high, its look a post and two rails)
            VoxelShape look;
            try {
                look = state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
            } catch (RuntimeException e) {
                look = shape;
            }
            double fx = 0, fz = 0;
            for (AABB box : look.toAabbs()) {
                // only parts thicker than THICK along the look count (a pane, bars or a fence are seen through), and
                // only their height within the block (a fence's post stands taller)
                double h = Math.max(0, Math.min(1, box.maxY) - Math.max(0, box.minY));
                if (box.getXsize() >= THICK) fx += h * box.getZsize();
                if (box.getZsize() >= THICK) fz += h * box.getXsize();
            }
            // how much of a side it covers, seen along x or along z, whichever more (a row of sandbags half a block
            // thick covers a whole side; a lone sandbag's post half of one)
            face = Math.min(1, Math.max(fx, fz));
            move = top <= 0.2 ? Voxel.OPEN : top <= 0.5 ? Voxel.LOW : top <= 1.0 ? Voxel.SOLID : Voxel.TALL;
        }
        if (door && state.hasProperty(BlockStateProperties.OPEN) && state.getValue(BlockStateProperties.OPEN)) move = Voxel.OPEN;
        // a ladder (a plate on a wall, its shape a board a block high) is stood in and climbed, not bumped into
        if (climb && !liquid && volume < CLIMB_PLATE) move = Voxel.OPEN;
        boolean blocks = move == Voxel.SOLID || move == Voxel.TALL;
        int protect = 0;
        boolean glass = false;
        if (blocks && !liquid && !BulletRules.through(state)) {
            var material = BulletRules.material(state).material();
            glass = material.glass();
            protect = switch (material) {
                case NONE, GLASS, SOFT -> 0;
                case WOOD, TOUGH_GLASS -> 1;
                case SOIL, STONE, METAL, MACHINE, REINFORCED_GLASS -> 2;
                case CONCRETE, STEEL, LAMINATE, UNBREAKABLE -> 3;
            };
            // a pane, a post, a fence: covering little of a side, it stops less
            if (face < COVERS) protect = Math.max(0, protect - 1);
        }
        // hides: an opaque block, leaves, or a solid one with a model of its own that stops bullets (sandbags, NTM's
        // machines: the game does not take their models as hiding); glass of any kind, bars, panes and fences do not
        boolean sight = blocks && face >= COVERS && (state.canOcclude() || state.is(BlockTags.LEAVES) || protect >= 1 && !glass);
        return Voxel.of(move, sight, protect, water, climb, AiDoors.byHand(state));
    }

    /**
     * NTM's finite fluids (corium) are blocks with no fluid of the game's in them: known by the class they come of,
     * by name (the mod's list of what it needs of NTM, NtmApiTest, stays as it is)
     */
    static boolean finiteFluid(Class<?> c) {
        for (; c != null && c != Block.class; c = c.getSuperclass())
            if (c.getSimpleName().equals("BlockFluidFiniteBase")) return true;
        return false;
    }

    /** for the tests and /armsai: the name of a voxel byte */
    public static String describe(int v) {
        String move = switch (Voxel.move(v)) {
            case Voxel.OPEN -> "open";
            case Voxel.SOLID -> "solid";
            case Voxel.TALL -> "tall";
            default -> "low";
        };
        return move + (Voxel.sight(v) ? " sight" : "") + " protect" + Voxel.protect(v)
                + ((v & Voxel.WATER) != 0 ? " water" : "") + ((v & Voxel.CLIMB) != 0 ? " climb" : "")
                + ((v & Voxel.DOOR) != 0 ? " door" : "");
    }
}
