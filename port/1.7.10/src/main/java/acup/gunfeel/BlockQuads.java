package acup.gunfeel;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import acup.gunfeel.mixins.early.ForgeHooksClientAccess;
import acup.gunfeel.mixins.early.TessellatorAccess;
import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.World;

/**
 * The faces of a block where it stands (26.2: the parts of its block state's model). 1.7.10 has no model to ask: the
 * block is drawn by the game's RenderBlocks (or the mod's renderer it calls) into the Tessellator as into the chunk, and
 * what was written there is read back and dropped, nothing reaches the card.
 */
final class BlockQuads {
    /** the Tessellator's draw mode of quads */
    private static final int QUADS = 7;
    private static final Map<Block, Boolean> FAILED = new IdentityHashMap<>();

    private BlockQuads() {
    }

    /** drawn into the chunk, not only by a block entity's renderer (26.2: RenderShape.MODEL) */
    static boolean model(Block b) {
        return b.getRenderType() != -1;
    }

    /** the faces the game draws there: those a neighbour hides are not among them */
    static List<BlockQuad> shown(World level, BlockAt at) {
        return take(level, at, false);
    }

    /** every face, each with whether the game draws it there */
    static Map<BlockQuad, Boolean> all(World level, BlockAt at) {
        Map<BlockQuad, Boolean> out = new LinkedHashMap<>();
        List<BlockQuad> shown = shown(level, at);
        for (BlockQuad q : shown) out.put(q, true);
        for (BlockQuad q : take(level, at, true)) if (!among(shown, q)) out.put(q, false);
        return out;
    }

    private static boolean among(List<BlockQuad> all, BlockQuad q) {
        for (BlockQuad o : all) if (o.same(q)) return true;
        return false;
    }

    private static List<BlockQuad> take(World level, BlockAt p, boolean hidden) {
        List<BlockQuad> out = new ArrayList<>();
        Block b = level.getBlock(p.x(), p.y(), p.z());
        if (!model(b) || FAILED.containsKey(b)) return out;
        Tessellator t = Tessellator.instance;
        TessellatorAccess raw = (TessellatorAccess) t;
        // someone is drawing: what is in it is theirs
        if (raw.gunfeel$drawing()) return out;
        RenderBlocks blocks = new RenderBlocks(level);
        blocks.setRenderAllFaces(hidden);
        double ox = raw.gunfeel$x(), oy = raw.gunfeel$y(), oz = raw.gunfeel$z();
        int pass = ForgeHooksClientAccess.gunfeel$pass();
        try {
            for (int k = 0; k < 2; k++) {
                if (!b.canRenderInPass(k)) continue;
                ForgeHooksClientAccess.gunfeel$pass(k);
                t.startDrawingQuads();
                t.setTranslation(-p.x(), -p.y(), -p.z());
                blocks.renderBlockByRenderType(b, p.x(), p.y(), p.z());
                if (raw.gunfeel$mode() == QUADS) read(raw.gunfeel$raw(), raw.gunfeel$vertices(), raw.gunfeel$index(), out);
                drop(raw);
            }
        } catch (RuntimeException | LinkageError e) {
            FAILED.put(b, true);
            GunFeel.LOGGER.warn("{} cannot be drawn for its faces: no bullet holes cut on them", Block.blockRegistry.getNameForObject(b), e);
        } finally {
            drop(raw);
            t.setTranslation(ox, oy, oz);
            ForgeHooksClientAccess.gunfeel$pass(pass);
        }
        return out;
    }

    private static void drop(TessellatorAccess raw) {
        raw.gunfeel$setDrawing(false);
        raw.gunfeel$reset();
    }

    private static void read(int[] raw, int vertices, int length, List<BlockQuad> out) {
        for (float[][] q : quads(raw, vertices, length)) out.add(new BlockQuad(q[0], q[1], sprite(q[1])));
    }

    /**
     * the quads in the Tessellator's buffer: each corner's x, y, z and u, v first, then whatever else it keeps (8 ints in
     * the game's own; a mod may make it more)
     */
    static List<float[][]> quads(int[] raw, int vertices, int length) {
        List<float[][]> out = new ArrayList<>(vertices / 4);
        if (raw == null || vertices < 4) return out;
        int stride = length / vertices;
        for (int q = 0; q + 4 <= vertices; q += 4) {
            float[] at = new float[12], uv = new float[8];
            for (int c = 0; c < 4; c++) {
                int i = (q + c) * stride;
                for (int k = 0; k < 3; k++) at[c * 3 + k] = Float.intBitsToFloat(raw[i + k]);
                uv[c * 2] = Float.intBitsToFloat(raw[i + 3]);
                uv[c * 2 + 1] = Float.intBitsToFloat(raw[i + 4]);
            }
            out.add(new float[][] {at, uv});
        }
        return out;
    }

    // by the middle of the face: its corners lie on the sprite's edges, where the next one begins
    private static TextureAtlasSprite sprite(float[] uv) {
        return BlockSprites.at((uv[0] + uv[2] + uv[4] + uv[6]) / 4F, (uv[1] + uv[3] + uv[5] + uv[7]) / 4F);
    }
}
