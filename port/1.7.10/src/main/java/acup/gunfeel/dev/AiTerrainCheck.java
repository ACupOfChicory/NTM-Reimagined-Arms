package acup.gunfeel.dev;

import java.util.ArrayList;
import java.util.List;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import acup.gunfeel.ai.AiTerrain;
import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;

/**
 * The lie of the land read from a running server's chunks (ai.AiTerrain, 1.7.10-ai-body.md section 4): a built chunk
 * of stone with a pool three deep and a crown of leaves over open ground; its columns' ground, water, canopy and the
 * air under the crown as 26.2's heightmaps give them. A block changed afterwards is seen once it has settled.
 */
public final class AiTerrainCheck {
    private static final Logger LOG = LogManager.getLogger("AiTerrainCheck");
    private static final int TOP = 99;

    private final WorldServer level;
    private final List<String> wrong = new ArrayList<>();
    private final int x0, z0;

    private AiTerrainCheck(WorldServer level) {
        this.level = level;
        x0 = (level.getSpawnPoint().posX + 160) & ~15;
        z0 = level.getSpawnPoint().posZ & ~15;
    }

    public static void run(MinecraftServer server) throws InterruptedException {
        AiTerrainCheck c = new AiTerrainCheck(server.worldServerForDimension(0));
        c.build();
        c.check();
        if (!c.wrong.isEmpty()) throw new AssertionError(String.join("; ", c.wrong));
    }

    private void put(int x, int y, int z, Block b) {
        level.setBlock(x, y, z, b, 0, 2);
    }

    // one chunk: stone to TOP, air over it; a pool at 3..5 three deep; leaves 104..106 over 10, 10
    private void build() {
        for (int x = x0; x < x0 + 16; x++)
            for (int z = z0; z < z0 + 16; z++) {
                for (int y = 90; y <= TOP; y++) put(x, y, z, Blocks.stone);
                for (int y = TOP + 1; y < 256; y++) if (!level.isAirBlock(x, y, z)) put(x, y, z, Blocks.air);
            }
        for (int x = x0 + 3; x <= x0 + 5; x++)
            for (int z = z0 + 3; z <= z0 + 5; z++)
                for (int y = TOP - 2; y <= TOP; y++) put(x, y, z, Blocks.water);
        for (int y = 104; y <= 106; y++) put(x0 + 10, y, z0 + 10, Blocks.leaves);
    }

    private void settle(AiTerrain t) throws InterruptedException {
        long end = System.currentTimeMillis() + 10_000;
        do {
            t.want(x0 + 8, z0 + 8);
            AiTerrain.tickLevel(level);
            Thread.sleep(5);
        } while (!(t.settled() && t.tile(x0, z0) != null) && System.currentTimeMillis() < end);
        if (t.tile(x0, z0) == null) wrong.add("no tile in 10 s");
    }

    private void expect(String what, int got, int want) {
        if (got != want) wrong.add(what + " " + got + ", not " + want);
    }

    private void check() throws InterruptedException {
        AiTerrain t = AiTerrain.of(level);
        try {
            settle(t);
            long ns = System.nanoTime();
            LOG.info("ground {} {} {}, pool {} water {}, crown canopy {} under {}", t.ground(x0 + 1, z0 + 1), t.ground(x0 + 4, z0 + 4),
                    t.ground(x0 + 10, z0 + 10), t.ground(x0 + 4, z0 + 4), t.water(x0 + 4, z0 + 4), t.canopy(x0 + 10, z0 + 10), t.under(x0 + 10, z0 + 10));
            expect("ground", t.ground(x0 + 1, z0 + 1), TOP + 1);
            expect("water", t.water(x0 + 1, z0 + 1), 0);
            expect("canopy", t.canopy(x0 + 1, z0 + 1), 0);
            expect("pool ground", t.ground(x0 + 4, z0 + 4), TOP - 2);
            expect("pool water", t.water(x0 + 4, z0 + 4), 3);
            expect("crown ground", t.ground(x0 + 10, z0 + 10), TOP + 1);
            expect("crown canopy", t.canopy(x0 + 10, z0 + 10), 107 - (TOP + 1));
            expect("under the crown", t.under(x0 + 10, z0 + 10), 104 - (TOP + 1));
            // a block dug: the column is read again once it has settled
            put(x0 + 1, TOP, z0 + 1, Blocks.air);
            AiTerrain.blockChanging(level, x0 + 1, TOP, z0 + 1);
            long end = System.currentTimeMillis() + 10_000;
            while (t.ground(x0 + 1, z0 + 1) != TOP && System.currentTimeMillis() < end) {
                AiTerrain.tickLevel(level);
                Thread.sleep(5);
            }
            expect("dug ground", t.ground(x0 + 1, z0 + 1), TOP);
            LOG.info("{}; {} µs", t.info(), (System.nanoTime() - ns) / 1000);
        } finally {
            AiTerrain.forget(level);
        }
    }
}
