package acup.gunfeel.smoke.client;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import acup.gunfeel.host.render.RecordingRenderPort;
import acup.gunfeel.smoke.SmokeCloud;
import acup.gunfeel.smoke.SmokeGrid;

/**
 * The march passes a point by without reading the atlas when its brick is not marked (smoke_march.fsh, bricked): that
 * may change no pixel, so every texel the filter at such a point reads must have no smoke, a tick ago or now. Checked
 * against the texture as the uploads left it, over 2000 ticks of drifting clouds, and the shader's own sums in floats.
 */
class SmokeAtlasBricksTest {
    static final int W = SmokeAtlasSlots.WIDTH, H = SmokeAtlasSlots.HEIGHT, TILE_W = SmokeAtlasSlots.TILE_W, TILE_H = SmokeAtlasSlots.TILE_H;

    /** the texture as the uploads leave it */
    static final class Texture extends RecordingRenderPort {
        final byte[] texels = new byte[W * H * 4];
        int writes;

        @Override
        public void texels(int texture, int x, int y, int w, int h, ByteBuffer b) {
            ByteBuffer d = b.duplicate();
            for (int row = 0; row < h; row++) d.get(texels, ((y + row) * W + x) * 4, w * 4);
            writes++;
        }

        // R or G of a texel (tile coordinates in the slot's row of tiles)
        boolean smoke(int slot, int layer, int tx, int ty) {
            int at = ((slot * TILE_H + ty) * W + layer * TILE_W + tx) * 4;
            return texels[at] != 0 || texels[at + 1] != 0;
        }
    }

    /** the shader's bricked(): the brick of a point of the grid, its bit marked */
    static boolean bricked(float gx, float gy, float gz, int[] bricks) {
        int bx = Math.clamp((int) Math.floor(gx / 5F), 0, 4), by = Math.clamp((int) Math.floor(gy / 5F), 0, 2),
                bz = Math.clamp((int) Math.floor(gz / 5F), 0, 4);
        int bit = bx + 5 * (bz + 5 * by);
        return (bricks[bit / 24] >> (bit % 24) & 1) != 0;
    }

    /**
     * Whether a texel the shader's smokeAt filters from at this point has smoke: the layers floor(c.y) and the next
     * (none out of 0..12), in each the texels round c.xz (clamped to -1..25, a tile's border), every one the hardware's
     * fixed-point weights could give some weight to (any within a texel of c, a little more).
     */
    static boolean readsSmoke(Texture t, int slot, float gx, float gy, float gz) {
        float cx = Math.clamp(gx - 0.5F, -1F, 25F), cy = gy - 0.5F, cz = Math.clamp(gz - 0.5F, -1F, 25F);
        int y0 = (int) Math.floor(cy);
        for (int y = y0; y <= y0 + 1; y++) {
            if (y < 0 || y > 12) continue;
            for (int x = (int) Math.floor(cx - 1.01F) + 1; x <= Math.floor(cx + 1.01F); x++)
                for (int z = (int) Math.floor(cz - 1.01F) + 1; z <= Math.floor(cz + 1.01F); z++) {
                    // a cell's texel is one in from the tile's border
                    int tx = Math.clamp(x + 1, 0, TILE_W - 1), tz = Math.clamp(z + 1, 0, TILE_H - 1);
                    if (t.smoke(slot, y, tx, tz)) return true;
                }
        }
        return false;
    }

    @Test
    void aBrickDefinitionByHand() {
        Random r = new Random(5);
        for (int round = 0; round < 300; round++) {
            boolean[] smoke = new boolean[SmokeGrid.CELLS];
            int n = r.nextInt(6);
            for (int i = 0; i < n; i++) smoke[r.nextInt(SmokeGrid.CELLS)] = true;
            int[] got = SmokeAtlasTexels.bricks(smoke, new int[4]);
            for (int by = 0; by < 3; by++) for (int bz = 0; bz < 5; bz++) for (int bx = 0; bx < 5; bx++) {
                boolean want = false;
                for (int y = 0; y < SmokeGrid.SY; y++) for (int z = 0; z < SmokeGrid.SZ; z++) for (int x = 0; x < SmokeGrid.SX; x++)
                    if (smoke[SmokeGrid.index(x, y, z)] && x >= bx * 5 - 1 && x <= bx * 5 + 5 && y >= by * 5 - 1 && y <= by * 5 + 5
                            && z >= bz * 5 - 1 && z <= bz * 5 + 5) want = true;
                int bit = bx + 5 * (bz + 5 * by);
                assertEquals(want, (got[bit / 24] >> (bit % 24) & 1) != 0, "brick " + bx + "," + by + "," + bz + ", round " + round);
            }
            for (int w : got) assertTrue(w >= 0 && w < 1 << 24, "a float holds it whole");
        }
    }

    @Test
    @Tag("slow")
    void anUnmarkedBrickReadsNoSmokeOverTwoThousandTicks() {
        Texture t = new Texture();
        SmokeAtlasBitTest.Lights light = new SmokeAtlasBitTest.Lights();
        SmokeAtlasSlots.close();
        SmokeAtlasSlots.init(t, light);
        Random r = new Random(20261212L);
        List<SmokeCloud> active = new ArrayList<>();
        int id = 0, points = 0, skipped = 0, marked = 0, checks = 0;
        for (int i = 0; i < 4; i++) active.add(SmokeAtlasBitTest.cloud(id++, r));
        try {
            for (int tick = 0; tick < 2000; tick++) {
                if (tick % 80 == 0) {
                    active.removeFirst();
                    active.add(SmokeAtlasBitTest.cloud(id++, r));
                    java.util.Collections.shuffle(active, r);
                }
                if (tick % 137 == 0) active.add(SmokeAtlasBitTest.cloud(id++, r));
                if (active.size() > 6) active.removeFirst();
                for (SmokeCloud c : active) {
                    c.grid.step();
                    c.grid.drift((x, y, z) -> y < SmokeGrid.OY - 1);
                }
                for (int i = 0; i < active.size(); i++) if (!active.get(i).grid.occupied()) active.set(i, SmokeAtlasBitTest.cloud(id++, r));
                light.tick = tick;
                SmokeAtlasSlots.update(active);
                for (SmokeAtlasSlots.Slot s : SmokeAtlasSlots.drawn()) {
                    int[] bricks = s.bricks();
                    // the marks are the texture's: what the slot's tile rows hold now, filtered by the brick's rule
                    boolean[] fromTexture = new boolean[SmokeGrid.CELLS];
                    for (int y = 0; y < SmokeGrid.SY; y++) for (int z = 0; z < SmokeGrid.SZ; z++) for (int x = 0; x < SmokeGrid.SX; x++)
                        fromTexture[SmokeGrid.index(x, y, z)] = t.smoke(s.index(), y, x + 1, z + 1);
                    assertArrayEquals(SmokeAtlasTexels.bricks(fromTexture, new int[4]), bricks, "bricks of slot " + s.index() + ", tick " + tick);
                    checks++;
                    // points of the march's box (cells(): -1 .. 26 across, -1 .. 14 up), in floats as the shader has them
                    if (tick % 10 != 0) continue;
                    for (int k = 0; k < 4000; k++) {
                        float gx = -1F + r.nextFloat() * 27F, gy = -1F + r.nextFloat() * 15F, gz = -1F + r.nextFloat() * 27F;
                        // and right at the bricks' edges
                        if (k % 4 == 0) gx = Math.round(gx / 5F) * 5F + (r.nextInt(3) - 1) * Math.ulp(5F) * r.nextInt(4);
                        if (k % 4 == 1) gy = Math.round(gy / 5F) * 5F + (r.nextInt(3) - 1) * Math.ulp(5F) * r.nextInt(4);
                        points++;
                        if (bricked(gx, gy, gz, bricks)) {
                            marked++;
                            continue;
                        }
                        skipped++;
                        assertFalse(readsSmoke(t, s.index(), gx, gy, gz),
                                "unmarked brick reads smoke at " + gx + "," + gy + "," + gz + ", slot " + s.index() + ", tick " + tick);
                    }
                }
            }
        } finally {
            SmokeAtlasSlots.close();
        }
        assertTrue(t.writes > 4000, "writes " + t.writes);
        assertTrue(skipped > points / 10 && marked > points / 10, "skipped " + skipped + ", marked " + marked + " of " + points);
        System.out.println("bricks: " + checks + " slots checked; points " + points + ", skipped " + skipped + ", marked " + marked);
    }
}
