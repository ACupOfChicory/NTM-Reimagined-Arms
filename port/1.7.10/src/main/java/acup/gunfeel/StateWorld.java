package acup.gunfeel;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * A world of one block, for what 1.7.10's blocks tell only of a place in a world (26.2: EmptyBlockGetter): the block
 * stands alone at (0, 64, 0), air all around, no block entities. Made without World's constructor, which wants a save
 * and fires Forge's events: what a block finds missing here throws, and its asker has an answer for that. One for the
 * game, used under its own lock: the facts are asked once a state.
 */
final class StateWorld extends World {
    static final int X = 0, Y = 64, Z = 0;

    private static final class Holder {
        static final StateWorld W = make();
    }

    private Block block;
    private int meta;

    // never called (make): World has no other way to be extended
    private StateWorld() {
        super(null, null, (net.minecraft.world.WorldSettings) null, null, null);
    }

    private static StateWorld make() {
        try {
            Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            f.setAccessible(true);
            StateWorld w = (StateWorld) ((sun.misc.Unsafe) f.get(null)).allocateInstance(StateWorld.class);
            w.rand = new Random(0);
            w.block = Blocks.air;
            return w;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("no world for the block states", e);
        }
    }

    /** What is asked of a state alone. */
    interface Ask<T> {
        T of(StateWorld world, Block block);
    }

    /** The answer of the state standing alone; {@code otherwise} when the block needs more of a world than there is. */
    static <T> T ask(BlockStates.State s, T otherwise, Ask<T> ask) {
        StateWorld w = Holder.W;
        synchronized (w) {
            w.block = s.block();
            w.meta = s.meta();
            try {
                return ask.of(w, s.block());
            } catch (RuntimeException | LinkageError e) {
                return otherwise;
            } finally {
                w.block = Blocks.air;
                w.meta = 0;
            }
        }
    }

    /** its collision boxes in its own frame; null when it needs a real world */
    static List<AxisAlignedBB> boxes(BlockStates.State s) {
        return ask(s, null, (w, b) -> {
            List<AxisAlignedBB> found = new ArrayList<>(), out = new ArrayList<>();
            b.addCollisionBoxesToList(w, X, Y, Z, AxisAlignedBB.getBoundingBox(X - 1, Y - 1, Z - 1, X + 2, Y + 2, Z + 2), found, null);
            for (AxisAlignedBB a : found) out.add(a.getOffsetBoundingBox(-X, -Y, -Z));
            return out;
        });
    }

    static float hardness(BlockStates.State s) {
        return ask(s, 1F, (w, b) -> b.getBlockHardness(w, X, Y, Z));
    }

    static boolean climbable(BlockStates.State s) {
        return ask(s, false, (w, b) -> b.isLadder(w, X, Y, Z, null));
    }

    private boolean here(int x, int y, int z) {
        return x == X && y == Y && z == Z;
    }

    @Override public Block getBlock(int x, int y, int z) { return here(x, y, z) ? block : Blocks.air; }
    @Override public int getBlockMetadata(int x, int y, int z) { return here(x, y, z) ? meta : 0; }
    @Override public TileEntity getTileEntity(int x, int y, int z) { return null; }
    @Override public boolean isAirBlock(int x, int y, int z) { return getBlock(x, y, z) == Blocks.air; }
    @Override public boolean blockExists(int x, int y, int z) { return true; }
    @Override protected boolean chunkExists(int x, int z) { return true; }
    // panes and bars ask it of their neighbours; World's own looks for the chunk first
    @Override public boolean isSideSolid(int x, int y, int z, ForgeDirection side) { return isSideSolid(x, y, z, side, false); }
    @Override public boolean isSideSolid(int x, int y, int z, ForgeDirection side, boolean none) { return getBlock(x, y, z).isSideSolid(this, x, y, z, side); }
    @Override public boolean setBlock(int x, int y, int z, Block b, int m, int flags) { return false; }
    @Override public boolean setBlockMetadataWithNotify(int x, int y, int z, int m, int flags) { return false; }
    @Override public BiomeGenBase getBiomeGenForCoords(int x, int z) { return BiomeGenBase.plains; }
    @Override public Chunk getChunkFromChunkCoords(int x, int z) { throw new UnsupportedOperationException("no chunks here"); }
    @Override protected IChunkProvider createChunkProvider() { return null; }
    @Override protected int func_152379_p() { return 0; }
    @Override public Entity getEntityByID(int id) { return null; }
}
