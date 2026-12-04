package acup.gunfeel.nuke;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.function.Predicate;

import org.junit.jupiter.api.Test;

/**
 * MiniWasteMutatorBase in core turns blocks and lays the edge as MiniWasteMutator did on 26.2 (MiniWasteMutatorOld):
 * every block of the tables and others, under each tag, each roll; the edge's noise and laid all over, rings of all
 * sizes and seeds; the chance a block is drawn with and the blast's seed as mutatePre had them.
 */
class MiniWasteMutatorCoreTest {
    // what mutatePre drew a block's roll with on 26.2: 1 in so many, 0 none
    private static int oneInOld(String id, int schrab) {
        if (MiniWasteMutatorOld.URANIUM.containsKey(id)) return Math.max(1, schrab);
        else if (MiniWasteMutatorOld.TRINITITE.containsKey(id)) return MiniWasteMutatorOld.TRINITITE_ONE_IN;
        return 0;
    }

    @Test
    void tableAsOn262() {
        List<String> ids = new ArrayList<>(List.of("hbm:waste_leaves", "hbm:waste_earth", "hbm:waste_mycelium", "minecraft:stone", "minecraft:oak_log",
                "minecraft:oak_leaves", "minecraft:dandelion", "minecraft:air", ""));
        ids.addAll(MiniWasteMutatorOld.URANIUM.keySet());
        ids.addAll(MiniWasteMutatorOld.TO.keySet());
        ids.addAll(MiniWasteMutatorOld.TRINITITE.keySet());
        List<Predicate<String>> tags = new ArrayList<>(List.of(t -> false, t -> true));
        for (var t : MiniWasteMutatorOld.TAGS) tags.add(Set.of(t.getKey())::contains);
        tags.add(Set.of("minecraft:flowers", "minecraft:leaves")::contains);
        int turned = 0;
        for (String id : ids)
            for (Predicate<String> tag : tags)
                for (int roll = -1; roll < 25; roll++) {
                    String o = MiniWasteMutatorOld.waste(id, tag, roll);
                    assertEquals(o, MiniWasteMutatorBase.waste(id, tag, roll), id + " roll " + roll);
                    if (o != null) turned++;
                }
        for (String id : ids)
            for (int schrab : new int[] {-3, 0, 1, 2, 100})
                assertEquals(oneInOld(id, schrab), MiniWasteMutatorBase.oneIn(id, schrab), id + " " + schrab);
        assertEquals(MiniWasteMutatorOld.AIR, MiniWasteMutatorBase.AIR);
        assertEquals(MiniWasteMutatorOld.RESOLUTION, MiniWasteMutatorBase.RESOLUTION);
        assertEquals(MiniWasteMutatorOld.EDGE_CELL, MiniWasteMutatorBase.EDGE_CELL);
        assertTrue(turned > 1000, "" + turned);
    }

    @Test
    void edgeAsOn262() {
        Random r = new Random(37);
        int laid = 0, edge = 0;
        for (int blast = 0; blast < 200; blast++) {
            double bx = r.nextGaussian() * 30000, bz = r.nextGaussian() * 30000;
            long seed = (long) Math.floor(bx) * 31L + (long) Math.floor(bz) * 1_000_003L;
            assertEquals(seed, MiniWasteMutatorBase.seed(bx, bz), "seed");
            double inner = r.nextInt(5) == 0 ? Double.MAX_VALUE : r.nextDouble() * 20, outer = inner == Double.MAX_VALUE ? Double.MAX_VALUE : inner + r.nextDouble() * 30;
            for (int k = 0; k < 2000; k++) {
                double dx = (r.nextDouble() * 2 - 1) * (outer == Double.MAX_VALUE ? 50 : outer * 1.2), dz = (r.nextDouble() * 2 - 1) * (outer == Double.MAX_VALUE ? 50 : outer * 1.2);
                boolean o = MiniWasteMutatorOld.laid(dx, dz, inner, outer, seed);
                assertEquals(o, MiniWasteMutatorBase.laid(dx, dz, inner, outer, seed), "blast " + blast + " at " + dx + " " + dz);
                assertEquals(MiniWasteMutatorOld.noise(dx, dz, seed), MiniWasteMutatorBase.noise(dx, dz, seed), 0, "noise");
                if (o) laid++;
                double d = Math.hypot(dx, dz);
                if (d > inner && d < outer) edge++;
            }
        }
        assertTrue(laid > 10000 && edge > 10000, laid + " " + edge);
    }
}
