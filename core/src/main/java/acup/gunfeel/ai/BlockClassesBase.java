package acup.gunfeel.ai;

import acup.gunfeel.Materials;

/**
 * A block state's {@link Voxel} byte, worked out once per state (what it is and why: 26.2's {@code BlockClasses}). The
 * state, its shapes and tags are the version's, reached through {@link Staff}; one instance and its cache belong to the
 * server thread. Starts over when the bullet rules are read again.
 */
public final class BlockClassesBase<S> {
    public interface Staff<S> {
        int generation();
        int number(S state);
        Object fluid(S state);
        boolean fluidEmpty(Object fluid);
        boolean water(Object fluid);
        boolean finite(S state);
        boolean door(S state);
        boolean climb(S state);
        Object collision(S state);
        boolean empty(Object shape);
        double top(Object shape);
        Object look(S state);
        /** takes the shape's boxes, in its order, for {@link #box}; how many */
        int boxes(Object shape);
        /** minX, minY, minZ, maxX, maxY, maxZ of one of them, into an array used over again */
        void box(int index, double[] into);
        boolean hasOpen(S state);
        boolean open(S state);
        boolean through(S state);
        /** the material the bullets meet in it */
        Materials.Material material(S state);
        boolean canOcclude(S state);
        boolean leaves(S state);
        boolean grass(S state);
        boolean byHand(S state);
    }

    /** a block covering this much of a side, seen along x or z, hides what is behind it and stops bullets in full */
    public static final double COVERS = 0.6;
    /** a part this thin or thinner along the look is seen through (a fence's outline is a quarter thick, a stone wall's three eighths) */
    public static final double THICK = 0.3;
    /** a climbable block taking less than this of its space is stood in (a ladder, vines), more is a block (scaffolding) */
    public static final double CLIMB_PLATE = 0.5;
    private static final int KNOWN = 1 << 16;
    private final Staff<S> staff;
    private final double[] box = new double[6];
    /** each state's byte and the marks a live look reads ({@link Voxel#LEAVES}, {@link Voxel#GRASS}); 0: not worked out yet */
    private int[] values = new int[0];
    private int rulesGeneration = Integer.MIN_VALUE;

    public BlockClassesBase(Staff<S> staff) {
        this.staff = staff;
    }

    /** server thread only */
    public byte of(S state) {
        return (byte) live(state);
    }

    /** the byte (as unsigned) with the marks a live look reads: {@link LiveVoxelsBase}; server thread only */
    public int live(S state) {
        int generation = staff.generation();
        if (generation != rulesGeneration) {
            rulesGeneration = generation;
            values = new int[0];
        }
        // by our number for the state (BlockStates), not the game's: NeoForge renumbers the game's states when a client
        // joins a server, ours stay the same all the game's run
        int id = staff.number(state);
        if (id >= values.length) values = java.util.Arrays.copyOf(values, Math.max(id + 1, Math.max(1024, values.length * 2)));
        int v = values[id];
        if (v == 0) values[id] = v = classify(state) & 0xFF | veil(state) | KNOWN;
        return v & ~KNOWN;
    }

    /**
     * Leaves, and grass, ferns and bushes (short and tall, dry ones too, a dead bush) and the tall flowers: a look goes
     * some way through them (Senses)
     */
    public int veil(S state) {
        if (staff.leaves(state)) return Voxel.LEAVES;
        return staff.grass(state) ? Voxel.GRASS : 0;
    }

    public byte classify(S state) {
        Object fluid = staff.fluid(state);
        boolean water = !staff.fluidEmpty(fluid) && staff.water(fluid);
        // lava and every other liquid (NTM's acids, mud, toxic and radioactive ones, corium): a wall, never walked into
        boolean liquid = !staff.fluidEmpty(fluid) && !water || staff.finite(state);
        boolean door = staff.door(state);
        boolean climb = staff.climb(state);
        Object shape;
        try {
            shape = staff.collision(state);
        } catch (RuntimeException e) {
            // a block that needs its world to tell its shape: a stone wall, as unknown
            return Voxel.UNKNOWN;
        }
        int move;
        double volume = 0, face = 0;
        if (liquid) move = Voxel.TALL;
        else if (staff.empty(shape)) move = Voxel.OPEN;
        else {
            double top = staff.top(shape);
            int n = staff.boxes(shape);
            for (int i = 0; i < n; i++) {
                staff.box(i, box);
                volume += (box[3] - box[0]) * (box[4] - box[1]) * (box[5] - box[2]);
            }
            // what covers a side is what is drawn, not what is bumped into (a fence's collision is a solid board
            // a block and a half high, its look a post and two rails)
            Object look;
            try {
                look = staff.look(state);
            } catch (RuntimeException e) {
                look = shape;
            }
            double fx = 0, fz = 0;
            n = staff.boxes(look);
            for (int i = 0; i < n; i++) {
                staff.box(i, box);
                // only parts thicker than THICK along the look count (a pane, bars or a fence are seen through), and
                // only their height within the block (a fence's post stands taller)
                double h = Math.max(0, Math.min(1, box[4]) - Math.max(0, box[1]));
                if (box[3] - box[0] >= THICK) fx += h * (box[5] - box[2]);
                if (box[5] - box[2] >= THICK) fz += h * (box[3] - box[0]);
            }
            // how much of a side it covers, seen along x or along z, whichever more (a row of sandbags half a block
            // thick covers a whole side; a lone sandbag's post half of one)
            face = Math.min(1, Math.max(fx, fz));
            move = top <= 0.2 ? Voxel.OPEN : top <= 0.5 ? Voxel.LOW : top <= 1.0 ? Voxel.SOLID : Voxel.TALL;
        }
        if (door && staff.hasOpen(state) && staff.open(state)) move = Voxel.OPEN;
        // a ladder (a plate on a wall, its shape a board a block high) is stood in and climbed, not bumped into
        if (climb && !liquid && volume < CLIMB_PLATE) move = Voxel.OPEN;
        boolean blocks = move == Voxel.SOLID || move == Voxel.TALL;
        int protect = 0;
        boolean glass = false;
        if (blocks && !liquid && !staff.through(state)) {
            Materials.Material material = staff.material(state);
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
        boolean sight = blocks && face >= COVERS && (staff.canOcclude(state) || staff.leaves(state) || protect >= 1 && !glass);
        return Voxel.of(move, sight, protect, water, climb, staff.byHand(state));
    }

    /**
     * NTM's finite fluids (corium) are blocks with no fluid of the game's in them: known by the class they come of, by
     * name, up to the game's own block class
     */
    public static boolean finiteFluid(Class<?> c, Class<?> block) {
        for (; c != null && c != block; c = c.getSuperclass())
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
