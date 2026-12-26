package acup.gunfeel.fire;

/**
 * The fire's LOD by its distance from the eye (12-04, the owner: «издалека комки огня на мобах становятся лучше …
 * вводим постепенные красивые LOD для всего огня»; his were the far burning mobs' cubes 2 and 3 a side, e713fde):
 * further off the fire's cubes are bigger and fewer, as many of the screen's pixels covered. Smooth, with no step to
 * jump: the size grows with the distance continuously (each step a smoothstep {@link #BAND} wide about its distance), a
 * cube takes its size when it is born and keeps it, so a fire coming nearer or going off turns into its new size as its
 * cubes burn out (a second or so); what is held a frame (a mob's lumps, the shell) shrinks its spare cubes away, each at
 * its own distance. Set in F10 by the fire's kind (FireTuneScreen's LOD page). The eye's place is the frame's
 * ({@link #viewX}: VoxelFire sets it as it draws).
 */
final class FireLod {
    private FireLod() {
    }

    /** The fire's kinds, each with its own settings: their names in F10 and the file. */
    static final int BODY = 0, GROUND = 1, STREAM = 2, LUMP = 3, SHELL = 4, AMBIENT = 5, SPARK = 6;
    static final String[] NAMES = {"Мобы", "Земля", "Струя", "Комки", "Оболочка", "Частицы", "Искры"};

    // by kind: on (1), where the first step starts (blocks; its middle), the blocks to each next, how wide a step's
    // smooth change is (blocks), its biggest cubes (a side: 1.5 half a step more)
    static final double[] ON = {1, 1, 1, 1, 1, 1, 1};
    static final double[] START = {16, 16, 20, 16, 24, 16, 24};
    static final double[] STEP = {16, 16, 20, 16, 24, 16, 24};
    static final double[] BAND = {8, 8, 8, 8, 8, 8, 8};
    // (the sparks: bright specks, not bigger but fewer: half a step at most)
    static final double[] MAX = {3, 3, 3, 3, 2, 3, 1.5};

    /** The stand's -Dntmgunfeel.standLodOld=true: X2249's LOD, the burning mobs' only, 2 a side from 16 blocks, 3 from 32. */
    static final boolean STAND_OLD = Boolean.getBoolean("ntmgunfeel.standLodOld");
    // the stand's run's own (its tune's lodOld=1: X2249 and X2250 by turns in one stand, 12-04)
    static boolean standOld = STAND_OLD;

    /** A cube's size (cubes a side, 1 and up) for its kind this far (squared, blocks) from the eye. */
    static float size(int kind, double d2) {
        if (standOld) return kind != BODY ? 1F : d2 >= 32 * 32 ? 3F : d2 >= 16 * 16 ? 2F : 1F;
        if (ON[kind] < 0.5 || MAX[kind] <= 1) return 1F;
        // (a lower quality step: the same change, all of it nearer the eye)
        double nearer = acup.gunfeel.QualityTable.FIRE_FAR.now();
        double start = START[kind] * nearer, step = Math.max(1, STEP[kind] * nearer), band = Math.max(0.5, BAND[kind] * nearer), max = MAX[kind];
        double near = start - band * 0.5;
        if (d2 <= near * near) return 1F;
        double d = Math.sqrt(d2), s = 1;
        for (int n = 0; s < max && n < 8; n++) {
            double t = (d - (start + n * step)) / band + 0.5;
            if (t <= 0) break;
            s += t >= 1 ? 1 : t * t * (3 - 2 * t);
        }
        return (float) Math.min(s, max);
    }

    /** The eye this frame (VoxelFire's view: its cone, its distances). */
    static double viewX, viewY, viewZ;
    /** Whether the view above is the game's (a frame's been drawn): the distances (none with no game: the tests'). */
    static boolean viewKnown;
    /** Where the eye looks this frame (a unit way) and the cosine the view and its margin reach to off it. */
    static double lookX, lookY, lookZ, viewCos = -1;

    /** Whether a thing {@code r} across at a place is in the view or its margin this frame (near the eye: always). */
    static boolean inView(double x, double y, double z, double r) {
        double dx = x - viewX, dy = y - viewY, dz = z - viewZ, d2 = dx * dx + dy * dy + dz * dz, near = r + 3;
        if (d2 < near * near) return true;
        double d = Math.sqrt(d2);
        return (dx * lookX + dy * lookY + dz * lookZ) / d >= viewCos - r / d;
    }

    /** {@link #size} at a point. */
    static float size(int kind, double x, double y, double z) {
        if (!viewKnown) return 1F;
        double dx = x - viewX, dy = y - viewY, dz = z - viewZ;
        return size(kind, dx * dx + dy * dy + dz * dz);
    }

    /**
     * A cube born at a point: its size, or 0 to leave it unborn (one in size² born: as many pixels covered by fewer bigger
     * cubes), {@code r} the caller's thread's.
     */
    static float thin(int kind, double x, double y, double z, FireRng r) {
        float s = size(kind, x, y, z);
        return s <= 1F || r.next() * s * s < 1F ? s : 0F;
    }

    /**
     * A cube held a frame ({@code h} its own steady 0..1, the same each frame): its size, as {@link #thin} keeps one in
     * size², but the one going shrinking away as the distance grows (0: not drawn), not gone at once.
     */
    static float held(float s, float h) {
        if (s <= 1F) return s;
        float t = (1F / (s * s) - h) / 0.12F + 1F;
        if (t <= 0F) return 0F;
        return t >= 1F ? s : s * t * t * (3F - 2F * t);
    }
}
