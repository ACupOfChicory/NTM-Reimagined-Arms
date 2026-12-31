package acup.ntmarms;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.hbm.backport.client.blockmodel.BakedQuad;
import com.hbm.backport.client.blockmodel.BlockModelAdapter;
import com.hbm.backport.client.blockmodel.BlockStateModelPart;
import com.hbm.backport.client.blockmodel.BlockStateModelSet;
import com.hbm.backport.client.blockmodel.Layers;
import com.hbm.backport.client.blockmodel.Material;
import com.hbm.backport.client.blockmodel.QuadCollection;
import com.hbm.backport.client.blockmodel.SimpleModelWrapper;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jspecify.annotations.Nullable;

/**
 * A block's model as the chunk draws it at its place. NTM DE's BlockStateModelSet asks another mod's model with no model
 * data, and a model that takes its faces from its block entity then answers with others than those drawn: a Create
 * copycat with its bare frame, a Copycats+ block with none at all, so a bullet left no hole on it. Such a model is asked
 * here with its data, as the chunk's mesh asks it. Every other block keeps NTM DE's parts, made once for its state.
 * The game's thread only, but for {@link #alone}.
 */
public final class PlacedModel {
    private PlacedModel() {}

    // the parts made this tick: the holes of one shot ask the same blocks many times over
    private static final Map<BlockPos, Placed> MADE = new HashMap<>();
    private static long madeAt = Long.MIN_VALUE;
    private static int madeIn;

    private record Placed(BlockState state, BlockStateModelPart part) {}

    private static final Set<Class<?>> FAILED = new HashSet<>();

    /** Adds the parts of the block's model at that place; random is for a model that does not depend on the place. */
    public static void collect(ClientLevel level, BlockPos pos, BlockState state, RandomSource random, List<BlockStateModelPart> out) {
        BlockStateModelPart placed = placed(level, pos, state);
        if (placed != null) out.add(placed);
        else BlockStateModelSet.current().get(state).collectParts(random, out);
    }

    /** The block shows translucent faces its state does not tell of (a copycat of stained glass). */
    public static boolean translucent(ClientLevel level, BlockPos pos, BlockState state) {
        if (state.getRenderShape() != RenderShape.MODEL) return false;
        BlockStateModelPart placed = placed(level, pos, state);
        if (placed == null) return false;
        for (Direction d : Direction.values()) if (translucent(placed.getQuads(d))) return true;
        return translucent(placed.getQuads(null));
    }

    private static boolean translucent(List<BakedQuad> quads) {
        for (BakedQuad q : quads) if (Layers.isTranslucent(q.materialInfo().layer())) return true;
        return false;
    }

    // null: the model has no data at that place, its state tells all of it
    private static @Nullable BlockStateModelPart placed(ClientLevel level, BlockPos pos, BlockState state) {
        BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(state);
        if (model instanceof BlockModelAdapter || FAILED.contains(model.getClass())) return null;
        long now = level.getGameTime();
        int in = System.identityHashCode(level);
        if (now != madeAt || in != madeIn) {
            MADE.clear();
            madeAt = now;
            madeIn = in;
        }
        Placed had = MADE.get(pos);
        if (had != null && had.state == state) return had.part;
        BlockStateModelPart part = null;
        try {
            ModelData data = model.getModelData(level, pos, state, level.getModelData(pos));
            if (!data.getProperties().isEmpty()) part = bake(model, state, state.getSeed(pos), data);
        } catch (RuntimeException e) {
            FAILED.add(model.getClass());
            NtmArms.LOGGER.warn("Could not read the model of {} at its place: bullet holes follow the model of its state", state, e);
        }
        MADE.put(pos.immutable(), new Placed(state, part));
        return part;
    }

    /** The faces of a copycat as it stands there with nothing round it: none left out for a neighbour's sake. Any thread. */
    static List<BakedQuad> alone(net.minecraft.world.level.Level level, BlockPos pos, BlockState state) {
        var entity = level.getBlockEntity(pos);
        if (entity == null) return List.of();
        BlockPos at = pos.immutable();
        BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(state);
        ModelData data = entity.getModelData();
        BlockStateModelPart part = bake(model, state, 42L, model.getModelData(new Alone(level, at, state, entity, data), at, state, data));
        List<BakedQuad> out = new java.util.ArrayList<>(part.getQuads(null));
        for (Direction d : Direction.values()) out.addAll(part.getQuads(d));
        return out;
    }

    // a world of one block
    private record Alone(net.minecraft.world.level.Level level, BlockPos at, BlockState state, net.minecraft.world.level.block.entity.BlockEntity entity, ModelData data)
            implements net.minecraft.world.level.BlockAndTintGetter {
        @Override public BlockState getBlockState(BlockPos p) { return p.equals(at) ? state : net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(); }
        @Override public net.minecraft.world.level.block.entity.@Nullable BlockEntity getBlockEntity(BlockPos p) { return p.equals(at) ? entity : null; }
        @Override public ModelData getModelData(BlockPos p) { return p.equals(at) ? data : ModelData.EMPTY; }
        @Override public net.minecraft.world.level.material.FluidState getFluidState(BlockPos p) { return getBlockState(p).getFluidState(); }
        @Override public float getShade(Direction d, boolean shaded) { return 1F; }
        @Override public net.minecraft.world.level.lighting.LevelLightEngine getLightEngine() { return level.getLightEngine(); }
        @Override public int getBlockTint(BlockPos p, net.minecraft.world.level.ColorResolver resolver) { return -1; }
        @Override public int getHeight() { return level.getHeight(); }
        @Override public int getMinBuildHeight() { return level.getMinBuildHeight(); }
    }

    // A connected texture (Create's girders, casings) moves the face's corners to another sprite of the atlas and leaves
    // it the name of the old one: read by that name its pixels are none of the face's. The face with the sprite it shows.
    private static net.minecraft.client.renderer.block.model.BakedQuad shown(net.minecraft.client.renderer.block.model.BakedQuad q) {
        int[] v = q.getVertices();
        int size = v.length / 4;
        float x = 0, y = 0;
        for (int i = 0; i < 4; i++) {
            x += Float.intBitsToFloat(v[i * size + 4]) / 4;
            y += Float.intBitsToFloat(v[i * size + 5]) / 4;
        }
        var named = q.getSprite();
        if (x >= named.getU0() && x <= named.getU1() && y >= named.getV0() && y <= named.getV1()) return q;
        var sprite = RenderedMesh.blockSprite(x, y);
        return sprite == null || sprite == named ? q
                : new net.minecraft.client.renderer.block.model.BakedQuad(v, q.getTintIndex(), q.getDirection(), sprite, q.isShade(), q.hasAmbientOcclusion());
    }

    // as NTM DE's BlockStateModels.convert, with the place's data and seed
    private static BlockStateModelPart bake(BakedModel model, BlockState state, long seed, ModelData data) {
        QuadCollection.Builder quads = new QuadCollection.Builder();
        RandomSource random = RandomSource.create(seed);
        for (RenderType type : model.getRenderTypes(state, random, data)) {
            var layer = Layers.layer(type);
            random.setSeed(seed);
            for (var q : model.getQuads(state, null, random, data, type)) quads.addUnculledFace(BakedQuad.fromVanilla(shown(q), layer));
            for (Direction d : Direction.values()) {
                random.setSeed(seed);
                for (var q : model.getQuads(state, d, random, data, type)) quads.addCulledFace(d, BakedQuad.fromVanilla(shown(q), layer));
            }
        }
        return new SimpleModelWrapper(quads.build(), true, new Material.Baked(model.getParticleIcon(data)));
    }
}
