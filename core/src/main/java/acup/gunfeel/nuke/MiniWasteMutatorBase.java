package acup.gunfeel.nuke;

import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * A small nuclear blast's wasteland (MiniWasteMutator's): what each block turns into, and how far out it is laid (whole
 * to an inner ring, dying away in patches to an outer one). The blast, the blocks and their tags are the version's.
 */
public class MiniWasteMutatorBase {
    protected MiniWasteMutatorBase() {
    }

    /** the rays' resolution, as the Fat Mine's */
    public static final int RESOLUTION = 64;
    /** sand to trinitite: NTM's 1 in 20 */
    public static final int TRINITITE_ONE_IN = 20;

    /** removed (set to air) */
    public static final String AIR = "minecraft:air";
    /** uranium ore: NTM's transmuteUraniumOre, to the first (1 in VersatileConfig.getSchrabOreChance) or the second */
    static final Map<String, List<String>> URANIUM = Map.of(
            "hbm:ore_uranium", List.of("hbm:ore_schrabidium", "hbm:ore_uranium_scorched"),
            "hbm:ore_uranium_deepslate", List.of("hbm:ore_schrabidium", "hbm:ore_uranium_scorched"),
            "hbm:ore_nether_uranium", List.of("hbm:ore_nether_schrabidium", "hbm:ore_nether_uranium_scorched"),
            "hbm:ore_gneiss_uranium", List.of("hbm:ore_gneiss_schrabidium", "hbm:ore_gneiss_uranium_scorched"));
    /** block to block, always */
    static final Map<String, String> TO = Map.ofEntries(
            Map.entry("minecraft:grass_block", "hbm:waste_earth"),
            Map.entry("minecraft:podzol", "hbm:waste_earth"),
            Map.entry("minecraft:mycelium", "hbm:waste_mycelium"),
            Map.entry("minecraft:clay", "minecraft:terracotta"),
            Map.entry("minecraft:mossy_cobblestone", "minecraft:coal_ore"),
            Map.entry("hbm:leaves_layer", AIR),
            Map.entry("minecraft:short_grass", AIR),
            Map.entry("minecraft:tall_grass", AIR),
            Map.entry("minecraft:fern", AIR),
            Map.entry("minecraft:large_fern", AIR),
            Map.entry("minecraft:brown_mushroom", AIR),
            Map.entry("minecraft:red_mushroom", AIR),
            Map.entry("minecraft:brown_mushroom_block", AIR),
            Map.entry("minecraft:red_mushroom_block", AIR),
            Map.entry("minecraft:snow", AIR));
    /** block tag to block (the first that holds) */
    static final List<Map.Entry<String, String>> TAGS = List.of(
            Map.entry("minecraft:leaves", "hbm:waste_leaves"),
            Map.entry("minecraft:flowers", AIR),
            Map.entry("minecraft:saplings", AIR),
            Map.entry("minecraft:bee_growables", AIR));
    /** sand to trinitite, 1 in TRINITITE_ONE_IN */
    static final Map<String, String> TRINITITE = Map.of(
            "minecraft:sand", "hbm:waste_trinitite",
            "minecraft:red_sand", "hbm:waste_trinitite_red");

    /**
     * What the block {@code id} (in the tags {@code tagged} holds) turns into: a block id ({@link #AIR}: removed), or
     * null for left as it is. {@code roll}: 0 for the sure one of a chance (schrabidium, trinitite), else not it.
     */
    public static String waste(String id, Predicate<String> tagged, int roll) {
        if (id.equals("hbm:waste_leaves") || id.equals("hbm:waste_earth") || id.equals("hbm:waste_mycelium")) return null;
        List<String> u = URANIUM.get(id);
        if (u != null) return roll == 0 ? u.get(0) : u.get(1);
        String s = TRINITITE.get(id);
        if (s != null) return roll == 0 ? s : null;
        String to = TO.get(id);
        if (to != null) return to;
        for (Map.Entry<String, String> t : TAGS)
            if (tagged.test(t.getKey())) return t.getValue();
        return null;
    }

    /** the edge's noise: its cells, blocks */
    static final double EDGE_CELL = 4;

    /**
     * Whether a block {@code dx dz} off the blast (its seed) is laid waste: all of it within {@code inner}, none past
     * {@code outer}, between them where a smooth noise (0..1, cells EDGE_CELL across) is over how far out it is
     */
    public static boolean laid(double dx, double dz, double inner, double outer, long seed) {
        double d = Math.hypot(dx, dz);
        if (d <= inner) return true;
        if (d >= outer) return false;
        return noise(dx / EDGE_CELL, dz / EDGE_CELL, seed) > (d - inner) / (outer - inner);
    }

    /** value noise, 0..1: a value at each whole point, between them smoothly */
    static double noise(double x, double z, long seed) {
        int x0 = (int) Math.floor(x), z0 = (int) Math.floor(z);
        double fx = x - x0, fz = z - z0;
        fx = fx * fx * (3 - 2 * fx);
        fz = fz * fz * (3 - 2 * fz);
        double a = at(x0, z0, seed), b = at(x0 + 1, z0, seed), c = at(x0, z0 + 1, seed), e = at(x0 + 1, z0 + 1, seed);
        return (a + (b - a) * fx) * (1 - fz) + (c + (e - c) * fx) * fz;
    }

    private static double at(int x, int z, long seed) {
        long h = seed ^ x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL;
        h = (h ^ h >>> 33) * 0xFF51AFD7ED558CCDL;
        h = (h ^ h >>> 33) * 0xC4CEB9FE1A85EC53L;
        return ((h ^ h >>> 33) >>> 11) * 0x1.0p-53;
    }

    /**
     * The chance a block {@code id} turns as it does: 1 in what is returned (its roll 0 the sure one), 0 for none (its
     * turn is sure). Uranium ore's {@code schrab} (NTM's VersatileConfig.getSchrabOreChance), sand's
     * {@link #TRINITITE_ONE_IN}.
     */
    public static int oneIn(String id, int schrab) {
        if (URANIUM.containsKey(id)) return Math.max(1, schrab);
        if (TRINITITE.containsKey(id)) return TRINITITE_ONE_IN;
        return 0;
    }

    /** A blast's seed for its edge's noise, off where it is. */
    public static long seed(double x, double z) {
        return (long) Math.floor(x) * 31L + (long) Math.floor(z) * 1_000_003L;
    }
}
