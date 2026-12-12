package acup.gunfeel;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import com.hbm.blocks.generic.BlockModDoor;

import acup.gunfeel.mixins.early.TessellatorAccess;
import acup.gunfeel.mixins.early.TextureMapAccess;
import net.minecraft.block.Block;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockFence;
import net.minecraft.block.BlockPane;
import net.minecraft.block.BlockWall;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraftforge.client.ForgeHooksClient;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * The faces a block is drawn with in its chunk (26.2: the baked quads of its model). 1.7.10's blocks have no models: each
 * is drawn by RenderBlocks, or by its mod's ISimpleBlockRenderingHandler, into the Tessellator; so it is drawn there once
 * more, alone, and the vertices are taken out of it before they are drawn. The game's thread only.
 */
final class BlockModels {
    private BlockModels() {
    }

    private static final Set<Class<?>> TOLD = new HashSet<>();

    /** the block has a drawn shape of its own in the chunk (a liquid is none: 26.2's RenderShape.INVISIBLE) */
    static boolean drawn(Block block) {
        return block.getRenderType() != -1 && !BlockStates.liquid(block);
    }

    /**
     * The faces drawn for the block at (x, y, z), each in the block's own space with its sprite (null: not of the atlas of
     * blocks); {@code all}: those a neighbour hides too. None when it cannot be drawn here.
     */
    static List<ShapeFill.Quad> quads(IBlockAccess level, int x, int y, int z, boolean all) {
        Block block = level.getBlock(x, y, z);
        Tessellator tessellator = Tessellator.instance;
        TessellatorAccess t = (TessellatorAccess) tessellator;
        // asked from the middle of another draw: its vertices are not to be lost
        if (!drawn(block) || t.gunfeel$isDrawing()) return List.of();
        List<DrawCapture.Raw> raws = new ArrayList<>(2);
        taken = raws;
        into = tessellator;
        boolean whole = false;
        try {
            RenderBlocks render = new RenderBlocks(level);
            render.renderAllFaces = all;
            for (int pass = 0; pass < 2; pass++) {
                if (!block.canRenderInPass(pass)) continue;
                ForgeHooksClient.setRenderPass(pass);
                tessellator.startDrawingQuads();
                tessellator.setTranslation(-x, -y, -z);
                render.renderBlockByRenderType(block, x, y, z);
                // (a handler that ends the draw itself has begun another)
                if (t.gunfeel$isDrawing()) take(tessellator);
            }
            whole = true;
        } catch (RuntimeException | LinkageError e) {
            if (TOLD.add(block.getClass())) GunFeel.LOGGER.debug("{} is not drawn apart from its chunk: no faces of its model", block, e);
        } finally {
            taken = null;
            into = null;
            ForgeHooksClient.setRenderPass(-1);
            DrawCapture.drop(tessellator);
            tessellator.setTranslation(0, 0, 0);
        }
        if (!whole) return List.of();
        List<ShapeFill.Quad> out = new ArrayList<>();
        for (DrawCapture.Raw raw : raws) raw.faces((v, n, alpha) -> out.add(quad(v, n)));
        return out;
    }

    // a handler's own draws in the middle of a block's, kept for the block
    private static @Nullable List<DrawCapture.Raw> taken;
    // the one it is drawn into: Angelica's threads build chunks with Tessellators of their own meanwhile
    private static @Nullable Tessellator into;

    private static void take(Tessellator tessellator) {
        taken.add(DrawCapture.Raw.of(tessellator));
        DrawCapture.drop(tessellator);
    }

    /** the Tessellator asked to draw while a block is drawn here: kept, not drawn */
    static boolean tessellator(Tessellator tessellator) {
        if (taken == null || tessellator != into) return false;
        take(tessellator);
        return true;
    }

    private static ShapeFill.Quad quad(float[] xyzuv, int n) {
        float[] p = new float[12], u = new float[4], v = new float[4];
        float mu = 0, mv = 0;
        for (int i = 0; i < 4; i++) {
            // a triangle: its last corner twice, as NTM's models drawn into a chunk are
            int at = Math.min(i, n - 1) * 5;
            p[i * 3] = xyzuv[at];
            p[i * 3 + 1] = xyzuv[at + 1];
            p[i * 3 + 2] = xyzuv[at + 2];
            mu += u[i] = xyzuv[at + 3];
            mv += v[i] = xyzuv[at + 4];
        }
        return new ShapeFill.Quad(p, u, v, sprite(mu / 4, mv / 4));
    }

    // ---- the sprite under a place on the atlas of blocks: the vertices keep no more of it than that

    private static final int GRID = 64;
    private static @Nullable List<TextureAtlasSprite> @Nullable [] sprites;

    static void clear() {
        sprites = null;
    }

    static Collection<TextureAtlasSprite> on(TextureMap atlas) {
        return ((TextureMapAccess) atlas).gunfeel$sprites().values();
    }

    private static int cell(float f) {
        return GameMath.clamp((int) (f * GRID), 0, GRID - 1);
    }

    @SuppressWarnings("unchecked")
    private static @Nullable TextureAtlasSprite sprite(float u, float v) {
        if (sprites == null) {
            if (!(TextureNames.present(TextureMap.locationBlocksTexture) instanceof TextureMap atlas)) return null;
            List<TextureAtlasSprite>[] grid = new List[GRID * GRID];
            for (TextureAtlasSprite s : on(atlas))
                for (int y = cell(s.getMinV()); y <= cell(s.getMaxV()); y++) for (int x = cell(s.getMinU()); x <= cell(s.getMaxU()); x++) {
                    int at = y * GRID + x;
                    if (grid[at] == null) grid[at] = new ArrayList<>(4);
                    grid[at].add(s);
                }
            sprites = grid;
        }
        List<TextureAtlasSprite> here = sprites[cell(v) * GRID + cell(u)];
        if (here != null) for (TextureAtlasSprite s : here) if (u >= s.getMinU() && u <= s.getMaxU() && v >= s.getMinV() && v <= s.getMaxV()) return s;
        return null;
    }

    // ---- a state with no world (26.2: a block state's model)

    static final int Y = 64;

    /** all the faces of the state where it would stand so, a neighbour hides none; its place is (0, {@link #Y}, 0) */
    static List<ShapeFill.Quad> quads(Placed at) {
        return quads(new Lone(at), 0, Y, 0, true);
    }

    static boolean door(Block block) {
        return block instanceof BlockDoor || block instanceof BlockModDoor;
    }

    /** the state as its block and metadata tell it, joined to nothing (a door's half: the other half's side unknown, 0) */
    static List<ShapeFill.Quad> quads(BlockStates.State state) {
        int meta = state.meta(), around = !door(state.block()) ? 0 : (meta & 8) != 0 ? 8 | (meta & 1) << 4 : meta & 7;
        return quads(new Lone(state.block(), meta, around), 0, Y, 0, true);
    }

    /**
     * A block alone in the air with what its {@link Placed#around} says is round it: the blocks its sides join, a door's
     * other half. Full light, no block entities: a handler that wants one throws, and the state has no faces.
     */
    static final class Lone implements IBlockAccess {
        private static final int EAST = 1, NORTH = 2, SOUTH = 4, WEST = 8, POST = 16;
        private final Block block;
        private final int meta, around;
        private final boolean door, joins;

        Lone(Placed at) {
            this(at.block(), at.meta(), at.around());
        }

        private Lone(Block block, int meta, int around) {
            this.block = block;
            this.around = around;
            door = BlockModels.door(block);
            joins = block instanceof BlockPane || block instanceof BlockFence || block instanceof BlockWall;
            // a door's two halves keep its state between them: side and open below, the hinge above
            this.meta = door ? (around & 8) != 0 ? upper() : around & 7 : meta;
        }

        private int upper() {
            return 8 | around >> 4 & 1;
        }

        private boolean here(int x, int y, int z) {
            return x == 0 && y == Y && z == 0;
        }

        // the door's other half
        private boolean other(int x, int y, int z) {
            return door && x == 0 && z == 0 && y == ((around & 8) != 0 ? Y - 1 : Y + 1);
        }

        private boolean joined(int x, int y, int z) {
            if (!joins) return false;
            if (y == Y + 1) return x == 0 && z == 0 && block instanceof BlockWall && (around & POST) != 0;
            if (y != Y || Math.abs(x) + Math.abs(z) != 1) return false;
            return (around & (x > 0 ? EAST : x < 0 ? WEST : z < 0 ? NORTH : SOUTH)) != 0;
        }

        @Override
        public Block getBlock(int x, int y, int z) {
            return here(x, y, z) || other(x, y, z) || joined(x, y, z) ? block : Blocks.air;
        }

        @Override
        public int getBlockMetadata(int x, int y, int z) {
            if (other(x, y, z)) return (around & 8) != 0 ? around & 7 : upper();
            return here(x, y, z) || joined(x, y, z) ? meta : 0;
        }

        @Override public @Nullable TileEntity getTileEntity(int x, int y, int z) { return null; }
        @Override public int getLightBrightnessForSkyBlocks(int x, int y, int z, int least) { return 15 << 20 | 15 << 4; }
        @Override public int isBlockProvidingPowerTo(int x, int y, int z, int side) { return 0; }
        @Override public boolean isAirBlock(int x, int y, int z) { return getBlock(x, y, z) == Blocks.air; }
        @Override public BiomeGenBase getBiomeGenForCoords(int x, int z) { return BiomeGenBase.plains; }
        @Override public int getHeight() { return 256; }
        @Override public boolean extendedLevelsInChunkCache() { return false; }

        @Override
        public boolean isSideSolid(int x, int y, int z, ForgeDirection side, boolean none) {
            return getBlock(x, y, z).isSideSolid(this, x, y, z, side);
        }
    }
}
