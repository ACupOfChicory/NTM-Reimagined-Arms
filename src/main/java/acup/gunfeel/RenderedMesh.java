package acup.gunfeel;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font.DisplayMode;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState.LeashState;
import net.minecraft.client.renderer.entity.state.EntityRenderState.ShadowPiece;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer.CrumblingOverlay;
import net.minecraft.client.renderer.gizmos.DrawableGizmoPrimitives.Group;
import net.minecraft.client.renderer.item.ItemStackRenderState.FoilType;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

// Client: the triangles that block entity renderers draw (NTM's machines and doors are OBJ models drawn by their
// renderer, not block models; their other blocks are invisible). A block entity's renderer is run into a recorder
// instead of the screen, the same way the game runs it each frame, so any mod's renderer drawing through
// submitCustomGeometry, submitModel or submitBlockModel is covered, in whatever pose it is in right now (a door half
// open, a press head down).
public final class RenderedMesh {
    private RenderedMesh() {
    }

    // what a texture shows at (u, v): core's MeshTex, the textures here implement it
    public interface Tex extends MeshTex {
    }

    public static final Tex OPAQUE = new Tex() {
        public boolean opaque(float u, float v) {
            return true;
        }

        public boolean seeThrough() {
            return false;
        }
    };

    // glass (a glass block, a door's window of clear pixels): taken as solid, so holes stay on it
    public static final Tex GLASS_TEX = new Tex() {
        public boolean opaque(float u, float v) {
            return true;
        }

        public boolean seeThrough() {
            return false;
        }

        public boolean glass() {
            return true;
        }
    };

    // a drawn triangle: corners in world space, their texture coordinates, its texture; oneSided = drawn with back
    // faces culled; moving = drawn by a renderer (may move: a door's leaf), not a block model; anchor = the part of
    // the renderer it belongs to and that part's pose then (null: a block model, or a part that can not be followed)
    // block = the block whose model it is (null: drawn by a renderer)
    public record Tri(double[] p, float[] uv, Tex tex, boolean oneSided, boolean moving, @Nullable Anchor anchor, @Nullable BlockPos block) implements MeshTri {
        public boolean meets(AABB box) {
            double x0 = Math.min(p[0], Math.min(p[3], p[6])), x1 = Math.max(p[0], Math.max(p[3], p[6]));
            double y0 = Math.min(p[1], Math.min(p[4], p[7])), y1 = Math.max(p[1], Math.max(p[4], p[7]));
            double z0 = Math.min(p[2], Math.min(p[5], p[8])), z1 = Math.max(p[2], Math.max(p[5], p[8]));
            return x1 >= box.minX && x0 <= box.maxX && y1 >= box.minY && y0 <= box.maxY && z1 >= box.minZ && z0 <= box.maxZ;
        }
    }

    // One part a renderer submits (a door's leaf): the same each frame by its render type, the drawing code and the
    // objects it draws from (model, mesh), and how many alike came before it
    public record PartKey(Object type, Class<?> code, List<Object> from, int n) {
    }

    // the part a triangle was drawn as, at block entity `be`, with the part's pose then (relative to `be`)
    public record Anchor(BlockPos be, PartKey key, org.joml.Matrix4fc pose) {
    }

    // where a part is now: its pose relative to its block entity, and the planes NTM cuts it with (a leaf sliding
    // into its frame), in the part's own space: kept where n . p - d >= 0; null = not cut
    public record PartPose(org.joml.Matrix4fc pose, float @Nullable [][] planes) {
    }

    private static final MeshCache<PartKey,PartPose,Tri> MESH_CACHE = new MeshCache<>();
    private static final MeshCache.Memos<PartKey,PartPose> MEMOS = new PoseMemos();
    private static final class PoseMemos implements MeshCache.Memos<PartKey,PartPose> {
        public MeshCache.Memo<PartKey,PartPose> apply(Object key) { return new PartPoseMemo<>(); }
    }

    // the parts block entity `pos` draws now, run once a frame (only the poses: nothing is drawn); null = no block
    // entity there with a renderer that can be read
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static @Nullable Map<PartKey, PartPose> poses(ClientLevel level, BlockPos pos, long frame) {
        MESH_CACHE.frame(frame);
        if (MESH_CACHE.hasPose(pos)) return MESH_CACHE.pose(pos);
        Map<PartKey, PartPose> got = null;
        BlockEntity be = level.getBlockEntity(pos);
        BlockEntityRenderer renderer = be == null ? null : Minecraft.getInstance().getBlockEntityRenderDispatcher().getRenderer(be);
        if (renderer != null && !FAILED.contains(renderer.getClass())) {
            Recorder rec = record(be, renderer);
            if (rec != null) {
                if(HoleBenchMetrics.legacy()) got=rec.poses;
                else {
                    MESH_CACHE.trimStable();
                    got=MESH_CACHE.stable(pos.immutable(),rec.poses,MEMOS);
                }
            }
        }
        MESH_CACHE.pose(pos.immutable(), got);
        return got;
    }

    private static final Set<Class<?>> FAILED = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static final int REACH = 16;

    public static void clear() {
        MESH_CACHE.clear();
    }

    /** the game loaded its resources anew: textures, sprites and what was read from them are of the old ones */
    public static void reloaded() {
        clear();
        TEXTURES.clear();
        SPRITE_WINDOWS.clear();
        FAILED.clear();
    }

    // the triangles of every block entity whose renderer draws into the box (their render bounds meet it)
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static List<Tri> within(ClientLevel level, AABB box) {
        List<Tri> out = new ArrayList<>();
        long now = System.nanoTime();
        MESH_CACHE.expire(now);
        var dispatcher = Minecraft.getInstance().getBlockEntityRenderDispatcher();
        int cx0 = SectionPos.blockToSectionCoord(Mth.floor(box.minX) - REACH), cx1 = SectionPos.blockToSectionCoord(Mth.floor(box.maxX) + REACH);
        int cz0 = SectionPos.blockToSectionCoord(Mth.floor(box.minZ) - REACH), cz1 = SectionPos.blockToSectionCoord(Mth.floor(box.maxZ) + REACH);
        for (int cx = cx0; cx <= cx1; cx++) for (int cz = cz0; cz <= cz1; cz++) {
            LevelChunk chunk = level.getChunkSource().getChunk(cx, cz, false);
            if (chunk == null) continue;
            for (BlockEntity be : chunk.getBlockEntities().values()) {
                BlockEntityRenderer renderer = dispatcher.getRenderer(be);
                if (renderer == null || FAILED.contains(renderer.getClass())) continue;
                AABB bounds;
                try {
                    // NeoForge adds this to every renderer when it loads the game (not in the jar compiled against)
                    bounds = ((net.neoforged.neoforge.client.extensions.IBlockEntityRendererExtension) (Object) renderer).getRenderBoundingBox(be);
                } catch (Throwable t) {
                    continue;
                }
                if (bounds == null || !bounds.intersects(box)) continue;
                MeshCache.Got<Tri> got = MESH_CACHE.get(be.getBlockPos());
                if (got == null || now - got.at() > MeshCache.FRESH) {
                    got = new MeshCache.Got<>(now, capture(be, renderer));
                    MESH_CACHE.put(be.getBlockPos().immutable(), got);
                }
                for (Tri t : got.tris()) if (t.meets(box)) out.add(t);
            }
        }
        return out;
    }

    // the triangles this block entity's renderer draws now (none: no renderer, or it could not be read)
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static List<Tri> of(BlockEntity be) {
        BlockEntityRenderer renderer = Minecraft.getInstance().getBlockEntityRenderDispatcher().getRenderer(be);
        if (renderer == null || FAILED.contains(renderer.getClass())) return List.of();
        return capture(be, renderer);
    }

    // true while a renderer is run here: NTM's hasVisual answers no, so its renderer draws what Flywheel would (the
    // press head, at its height)
    // (only on the thread reading it: Flywheel may ask from its own threads meanwhile)
    private static final ThreadLocal<Boolean> CAPTURING = ThreadLocal.withInitial(() -> false);

    public static boolean capturingHere() {
        return CAPTURING.get();
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static List<Tri> capture(BlockEntity be, BlockEntityRenderer renderer) {
        Recorder rec = record(be, renderer);
        if (rec == null) return List.of();
        try {
            List<Tri> out = new ArrayList<>();
            BlockPos o = be.getBlockPos();
            for (Recorder.Part part : rec.parts) part.emit(out, o);
            return out;
        } catch (Throwable t) {
            FAILED.add(renderer.getClass());
            GunFeel.LOGGER.warn("Could not read what {} draws: bullet holes go on the hitbox of its blocks", renderer.getClass().getName(), t);
            return List.of();
        }
    }

    // what the last machine's pieces cost, nanoseconds (ShapesStand's report)
    record Cost(long extract, long submit, int textures, long prepare, int here, long longest) {
        @Override
        public String toString() {
            return StagedMesh.describeCost(extract, submit, textures, prepare, here, longest);
        }
    }

    static volatile @Nullable Cost lastCost;

    // A block entity's drawing taken a piece at a time (MeshShapes, no frame given more than its budget). On the game's
    // thread only what reads the world or the game's textures: the renderer's state taken from the block entity
    // (stage), the textures it draws with looked up one a piece (resolve), the parts that pose a shared model one a
    // piece (emit). The renderer's submit, which reads only that state (submit), the files of its textures, and the
    // rest of its parts made into triangles (prepare) go on the worker.
    public static final class Staged extends StagedMesh<Recorder,RenderType,Identifier,NativeImage,Recorder.Part,Tex,Tri>
            implements StagedMesh.Pieces<Recorder,RenderType,Identifier,NativeImage,Recorder.Part,Tex,Tri> {
        @SuppressWarnings("rawtypes")
        private final BlockEntityRenderer renderer;
        private final BlockEntityRenderState state;
        private final CameraRenderState camera;
        private final BlockPos origin;
        private final Map<Identifier,Tex> textures = TEXTURES.textures();

        @SuppressWarnings("rawtypes")
        private Staged(BlockEntityRenderer renderer, BlockEntityRenderState state, CameraRenderState camera, BlockPos origin, long extractNanos) {
            this.renderer = renderer;
            this.state = state;
            this.camera = camera;
            this.origin = origin.immutable();
            this.extractNanos = extractNanos;
            pieces = this;
        }

        public Recorder submitInto() { return RenderedMesh.submitInto(renderer, state, camera); }
        public Iterable<RenderType> types(Recorder rec) { return rec.types; }
        public Identifier textureOf(RenderType type) { return RenderedMesh.textureOf(type); }
        public boolean glass(Identifier loc) { return GLASS.contains(loc.toString()); }
        public Map<Identifier,Tex> textures() { return textures; }
        public Object present(Identifier loc) throws Exception { return RenderedMesh.present(loc); }
        public boolean atlas(Object texture) { return texture instanceof TextureAtlas; }
        public Tex atlasTex(Object texture) throws Exception { return new AtlasTex((TextureAtlas)texture); }
        public boolean dynamic(Object texture) { return texture instanceof DynamicTexture; }
        public NativeImage pixels(Object texture) { return ((DynamicTexture)texture).getPixels(); }
        public Tex read(Identifier loc) { return RenderedMesh.read(loc); }
        public Tex image(NativeImage pixels) { return RenderedMesh.image(pixels, null); }
        public Tex opaque() { return OPAQUE; }
        public List<Recorder.Part> parts(Recorder rec) { return rec.parts; }
        public boolean shared(Recorder rec, int index) { return rec.shared.get(index); }
        public void emit(Recorder.Part part, List<Tri> out) { part.emit(out, origin); }
        public void fail(Throwable t) {
            FAILED.add(renderer.getClass());
            GunFeel.LOGGER.warn("Could not read what {} draws: bullet holes go on the hitbox of its blocks", renderer.getClass().getName(), t);
        }
        public void cost(long extract, long submit, int textures, long prepare, int here, long longest) {
            lastCost = new Cost(extract, submit, textures, prepare, here, longest);
        }
    }

    // the texture the game holds under this name, not loaded when it has none (TextureManager.getTexture would load it)
    private static Field byPath;

    private static @Nullable AbstractTexture present(Identifier loc) throws ReflectiveOperationException {
        var manager = Minecraft.getInstance().getTextureManager();
        if (byPath == null) {
            Field f = manager.getClass().getDeclaredField("byPath");
            f.setAccessible(true);
            byPath = f;
        }
        return (AbstractTexture) ((Map<?, ?>) byPath.get(manager)).get(loc);
    }

    // the renderer's state taken from the block entity (on the game's thread), or null: no renderer, or it could not be read
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static @Nullable Staged stage(BlockEntity be) {
        BlockEntityRenderer renderer = Minecraft.getInstance().getBlockEntityRenderDispatcher().getRenderer(be);
        if (renderer == null || FAILED.contains(renderer.getClass())) return null;
        long t0 = System.nanoTime();
        CameraRenderState camera = camera();
        BlockEntityRenderState state = extract(be, renderer, camera.pos);
        return state == null ? null : new Staged(renderer, state, camera, be.getBlockPos(), System.nanoTime() - t0);
    }

    private static CameraRenderState camera() {
        Vec3 cam = Minecraft.getInstance().gameRenderer.mainCamera().position();
        CameraRenderState camera = new CameraRenderState();
        camera.pos = cam;
        camera.blockPos = BlockPos.containing(cam);
        camera.initialized = true;
        return camera;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static @Nullable BlockEntityRenderState extract(BlockEntity be, BlockEntityRenderer renderer, Vec3 cam) {
        CAPTURING.set(true);
        try {
            float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
            BlockEntityRenderState state = (BlockEntityRenderState) renderer.createRenderState();
            renderer.extractRenderState(be, state, partial, cam, null);
            drawItself(state);
            return state;
        } catch (Throwable t) {
            FAILED.add(renderer.getClass());
            GunFeel.LOGGER.warn("Could not read what {} draws: bullet holes go on the hitbox of its blocks", renderer.getClass().getName(), t);
            return null;
        } finally {
            CAPTURING.set(false);
        }
    }

    // what the renderer submits for that state, not drawn yet (any thread: it reads only the state)
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static @Nullable Recorder submitInto(BlockEntityRenderer renderer, BlockEntityRenderState state, CameraRenderState camera) {
        CAPTURING.set(true);
        try {
            Recorder rec = new Recorder();
            renderer.submit(state, new PoseStack(), rec, camera);
            return rec;
        } catch (Throwable t) {
            FAILED.add(renderer.getClass());
            GunFeel.LOGGER.warn("Could not read what {} draws: bullet holes go on the hitbox of its blocks", renderer.getClass().getName(), t);
            return null;
        } finally {
            CAPTURING.set(false);
        }
    }

    // the renderer run into a recorder at once (on the game's thread)
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static @Nullable Recorder record(BlockEntity be, BlockEntityRenderer renderer) {
        CameraRenderState camera = camera();
        BlockEntityRenderState state = extract(be, renderer, camera.pos);
        return state == null ? null : submitInto(renderer, state, camera);
    }

    // ---- block models bigger than their block (NTM machines: an OBJ model on the core block over the whole machine)

    private static final ModelTris.Box INSIDE = ModelTris.INSIDE;
    private static final ModelBounds MODEL_BOUNDS = new ModelBounds();
    private static final class ModelBounds implements ModelTris.Bounds<BakedQuad> {
        public Iterable<BakedQuad> quads(Object state) { return MeshShapes.quads((net.minecraft.world.level.block.state.BlockState)state); }
        public org.joml.Vector3fc position(BakedQuad quad,int corner) { return quad.position(corner); }
    }
    // the model's bounds in its block's space; INSIDE when it stays in the block
    private static ModelTris.Box reachOf(net.minecraft.world.level.block.state.BlockState state) {
        return ModelTris.reachOf(state,MODEL_BOUNDS);
    }

    private static final TriFactory TRI_FACTORY = new TriFactory();
    private static class TriFactory implements ModelTris.Sink<Tri> {
        public Tri tri(double[] p,float[] uv,MeshTex tex,boolean cull,boolean moving,Object block) {
            return new Tri(p,uv,(Tex)tex,cull,moving,null,(BlockPos)block);
        }
    }
    private static final ModelWorld MODEL_WORLD = new ModelWorld();
    private static final class SectionReader implements java.util.function.Function<Long,Boolean> {
        private final ClientLevel level;
        SectionReader(ClientLevel level) { this.level=level; }
        public Boolean apply(Long key) { return sectionReaches(level,key); }
    }
    private static final class ModelWorld extends TriFactory implements ModelTris.Source<BlockStateModelPart,BakedQuad,net.minecraft.util.RandomSource,Direction,Tri> {
        public double minX(Object box) { return ((AABB)box).minX; }
        public double minY(Object box) { return ((AABB)box).minY; }
        public double minZ(Object box) { return ((AABB)box).minZ; }
        public double maxX(Object box) { return ((AABB)box).maxX; }
        public double maxY(Object box) { return ((AABB)box).maxY; }
        public double maxZ(Object box) { return ((AABB)box).maxZ; }
        public Object cursor() { return new BlockPos.MutableBlockPos(); }
        public void set(Object cursor,int x,int y,int z) { ((BlockPos.MutableBlockPos)cursor).set(x,y,z); }
        public int minBuildY(Object level) { return ((ClientLevel)level).getMinY(); }
        public int maxBuildY(Object level) { return ((ClientLevel)level).getMaxY(); }
        public net.minecraft.util.RandomSource random() { return net.minecraft.util.RandomSource.create(); }
        public long section(int x,int y,int z) { return SectionPos.asLong(x,y,z); }
        public java.util.function.Function<Long,Boolean> reaching(Object level) { return new SectionReader((ClientLevel)level); }
        public Object state(Object level,Object cursor) { return ((ClientLevel)level).getBlockState((BlockPos)cursor); }
        public boolean model(Object state) { return ((net.minecraft.world.level.block.state.BlockState)state).getRenderShape()==net.minecraft.world.level.block.RenderShape.MODEL; }
        public ModelTris.Box reach(Object state) { return reachOf((net.minecraft.world.level.block.state.BlockState)state); }
        public boolean collisionEmpty(Object level,Object state,Object cursor) { return ((net.minecraft.world.level.block.state.BlockState)state).getCollisionShape((ClientLevel)level,(BlockPos)cursor).isEmpty(); }
        public Object immutable(Object cursor) { return ((BlockPos)cursor).immutable(); }
        public void collect(Object state,Object block,net.minecraft.util.RandomSource random,List<BlockStateModelPart> parts) {
            var st=(net.minecraft.world.level.block.state.BlockState)state;
            random.setSeed(st.getSeed((BlockPos)block));
            Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(st).collectParts(random,parts);
        }
        public Direction direction(int side) { return Direction.values()[side]; }
        public boolean shouldRenderFace(Object level,Object state,Object block,Direction dir) {
            return net.minecraft.world.level.block.Block.shouldRenderFace((net.minecraft.world.level.block.state.BlockState)state,((ClientLevel)level).getBlockState(((BlockPos)block).relative(dir)),dir);
        }
        public Iterable<BakedQuad> faces(BlockStateModelPart part,Direction direction) { return part.getQuads(direction); }
        public org.joml.Vector3fc position(BakedQuad quad,int corner) { return quad.position(corner); }
        public float u(BakedQuad quad,int corner) { return UVPair.unpackU(quad.packedUV(corner)); }
        public float v(BakedQuad quad,int corner) { return UVPair.unpackV(quad.packedUV(corner)); }
        public MeshTex tex(BakedQuad quad) { return atlasSprite(quad.materialInfo().sprite()); }
        public MeshPixels.Window window(BakedQuad quad,float[] uv) { return windowOf(quad.materialInfo().sprite(),uv); }
        public Tri windowTri(Tri t,MeshPixels.Window window) {
            return new Tri(t.p(),t.uv(),(Window)window,t.oneSided(),t.moving(),t.anchor(),t.block());
        }
    }

    // The block model triangles in the box: the models of the blocks in it (faces a neighbour hides left out, as the
    // game draws them), and those of blocks around whose model reaches out of their block into the box. reaches[0] is
    // set when one of the latter meets `cell`. The triangles of models that stay in their block go into `plain` too.
    public static List<Tri> models(ClientLevel level,AABB box,BlockPos own,AABB cell,boolean[] reaches,java.util.Set<Tri> plain) {
        return ModelTris.models(MODEL_WORLD,level,box,cell,reaches,plain);
    }

    // a section holds a block whose model reaches out of its block (or it is not loaded: then nothing is there)
    private static boolean sectionReaches(ClientLevel level, long key) {
        int sx = net.minecraft.core.SectionPos.x(key), sy = net.minecraft.core.SectionPos.y(key), sz = net.minecraft.core.SectionPos.z(key);
        var chunk = level.getChunkSource().getChunk(sx, sz, false);
        if (chunk == null) return true;
        int index = level.getSectionIndexFromSectionY(sy);
        if (index < 0 || index >= chunk.getSections().length) return true;
        var section = chunk.getSection(index);
        if (section.hasOnlyAir()) return false;
        return section.maybeHas(st -> st.getRenderShape() == net.minecraft.world.level.block.RenderShape.MODEL && reachOf(st) != INSIDE);
    }

    // NTM leaves parts to Flywheel (CrankShaft) when a visual draws them ("visualized"): draw them here too
    private static final Map<Class<?>, Field> VISUALIZED = new java.util.concurrent.ConcurrentHashMap<>();
    // marks a state class with no such field (the map holds no nulls)
    private static final Field NOT_VISUALIZED;

    static {
        try {
            NOT_VISUALIZED = RenderedMesh.class.getDeclaredField("NOT_VISUALIZED");
        } catch (NoSuchFieldException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private static Field visualized(Class<?> c) {
        for (Class<?> k = c; k != null && k != Object.class; k = k.getSuperclass()) {
            try {
                Field v = k.getDeclaredField("visualized");
                if (v.getType() != boolean.class) return NOT_VISUALIZED;
                v.setAccessible(true);
                return v;
            } catch (NoSuchFieldException e) {
                // up
            } catch (Exception e) {
                return NOT_VISUALIZED;
            }
        }
        return NOT_VISUALIZED;
    }

    private static void drawItself(BlockEntityRenderState state) {
        // no lambda here: its first call links it in the frame of a machine being taken (MeshShapes)
        Field f = VISUALIZED.get(state.getClass());
        if (f == null) {
            f = visualized(state.getClass());
            VISUALIZED.put(state.getClass(), f);
        }
        if (f == NOT_VISUALIZED) return;
        try {
            f.setBoolean(state, false);
        } catch (Exception e) {
            // leave it
        }
    }

    private static final Map<Class<?>, Field[]> FIELDS = new java.util.concurrent.ConcurrentHashMap<>();

    private static PartKeys.Captured captured(Object lambda) {
        Field[] fields = FIELDS.computeIfAbsent(lambda.getClass(), c -> {
            try {
                Field[] fs = c.getDeclaredFields();
                for (Field f : fs) f.setAccessible(true);
                return fs;
            } catch (Throwable t) {
                return null;
            }
        });
        return PartKeys.captured(lambda,fields,FIELD_ACCESS);
    }
    private static final PartKeys.Fields<Field> FIELD_ACCESS = new FieldAccess();
    private static final class FieldAccess implements PartKeys.Fields<Field> {
        public boolean skip(Field f) {
            return java.lang.reflect.Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive();
        }
        public Object get(Field f,Object lambda) throws IllegalAccessException { return f.get(lambda); }
    }

    // ---- the recorder: keeps what is submitted, then draws it into Capture

    private static final class Recorder implements SubmitNodeCollector {
        interface Part {
            void emit(List<Tri> out, BlockPos origin);
        }

        final List<Part> parts = new ArrayList<>();
        // a part that poses a model the game's own drawing shares (setupAnim): made into triangles on the game's thread
        final List<Boolean> shared = new ArrayList<>();
        // the render types its parts draw with: their textures read before the parts are made into triangles (Staged)
        final Set<RenderType> types = new HashSet<>();
        final Map<PartKey, PartPose> poses = new HashMap<>();
        private final PartKeys keys = new PartKeys();

        @Override
        public OrderedSubmitNodeCollector order(int order) {
            return this;
        }

        @Override
        public void submitCustomGeometry(PoseStack poseStack, RenderType type, CustomGeometryRenderer renderer) {
            PoseStack.Pose pose = poseStack.last().copy();
            PartKeys.Captured got = captured(renderer);
            int n = keys.number(type,renderer.getClass(),got.from());
            PartKey key = got.known() ? new PartKey(type, renderer.getClass(), got.from(), n) : null;
            org.joml.Matrix4f now = new org.joml.Matrix4f(pose.pose());
            if (key != null) poses.put(key, new PartPose(now, got.planes()));
            types.add(type);
            shared.add(false);
            parts.add((out, o) -> {
                Capture c = new Capture(type, texOf(type), o, out, key == null ? null : new Anchor(o.immutable(), key, now));
                renderer.render(pose, c);
                c.finish();
            });
        }

        @Override
        public <S> void submitModel(Model<? super S> model, S state, PoseStack poseStack, RenderType type, int light, int overlay, int tint,
                @Nullable TextureAtlasSprite sprite, int outline, @Nullable CrumblingOverlay crumbling) {
            PoseStack.Pose pose = poseStack.last().copy();
            if (sprite == null) types.add(type);
            shared.add(true);
            parts.add((out, o) -> {
                PoseStack ps = new PoseStack();
                ps.last().pose().set(pose.pose());
                ps.last().normal().set(pose.normal());
                model.setupAnim(state);
                Capture c = new Capture(type, sprite != null ? spriteTex(sprite) : texOf(type), o, out);
                model.renderToBuffer(ps, c, light, overlay, tint);
                c.finish();
            });
        }

        @Override
        public void submitBlockModel(PoseStack poseStack, RenderType type, List<BlockStateModelPart> modelParts, int[] tints, int light, int overlay, int outline) {
            PoseStack.Pose pose = poseStack.last().copy();
            boolean cull = type.pipeline().isCull();
            shared.add(false);
            parts.add((out, o) -> {
                for (BlockStateModelPart part : modelParts) {
                    List<BakedQuad> quads = new ArrayList<>(part.getQuads(null));
                    for (Direction d : Direction.values()) quads.addAll(part.getQuads(d));
                    for (BakedQuad q : quads) {
                        Tex tex = atlasSprite(q.materialInfo().sprite());
                        double[] p = new double[12];
                        float[] uv = new float[8];
                        for (int i = 0; i < 4; i++) {
                            var v = pose.pose().transformPosition(q.position(i).x(), q.position(i).y(), q.position(i).z(), new org.joml.Vector3f());
                            p[i * 3] = o.getX() + (double) v.x;
                            p[i * 3 + 1] = o.getY() + (double) v.y;
                            p[i * 3 + 2] = o.getZ() + (double) v.z;
                            uv[i * 2] = UVPair.unpackU(q.packedUV(i));
                            uv[i * 2 + 1] = UVPair.unpackV(q.packedUV(i));
                        }
                        quad(out, p, uv, tex, cull, true);
                    }
                }
            });
        }

        @Override
        public void submitShadow(PoseStack poseStack, float radius, List<ShadowPiece> pieces) {
        }

        @Override
        public void submitNameTag(PoseStack poseStack, @Nullable Vec3 at, int offset, Component name, boolean seeThrough, int light, CameraRenderState camera) {
        }

        @Override
        public void submitText(PoseStack poseStack, float x, float y, FormattedCharSequence string, boolean dropShadow, DisplayMode mode, int light, int color,
                int background, int outline) {
        }

        @Override
        public void submitFlame(PoseStack poseStack, EntityRenderState state, Quaternionf rotation) {
        }

        @Override
        public void submitLeash(PoseStack poseStack, LeashState state) {
        }

        @Override
        public void submitMovingBlock(PoseStack poseStack, MovingBlockRenderState state, int outline) {
        }

        @Override
        public void submitBreakingBlockModel(PoseStack poseStack, List<BlockStateModelPart> parts, int progress) {
        }

        @Override
        public void submitShapeOutline(PoseStack poseStack, VoxelShape shape, RenderType type, int color, float width, boolean afterTerrain) {
        }

        @Override
        public void submitItem(PoseStack poseStack, ItemDisplayContext context, int light, int overlay, int outline, int[] tints, List<BakedQuad> quads,
                FoilType foil) {
        }

        @Override
        public void submitQuadParticleGroup(QuadParticleRenderState particles) {
        }

        @Override
        public void submitGizmoPrimitives(Group group, CameraRenderState camera, boolean onTop) {
        }
    }

    private static void quad(List<Tri> out, double[] p, float[] uv, Tex tex, boolean cull, boolean moving) {
        quad(out, p, uv, tex, cull, moving, null);
    }

    private static void quad(List<Tri> out, double[] p, float[] uv, Tex tex, boolean cull, boolean moving, @Nullable BlockPos block) {
        ModelTris.quad(out,p,uv,tex,cull,moving,block,TRI_FACTORY);
    }

    // collects the vertices a renderer writes (position, texture coordinates), then cuts them into triangles
    private static final class Capture extends TriCapture implements VertexConsumer, TriCapture.Sink {
        private final BlockPos origin;
        private final List<Tri> out;
        private final @Nullable Anchor anchor;

        Capture(RenderType type, Tex tex, BlockPos origin, List<Tri> out) {
            this(type, tex, origin, out, null);
        }
        Capture(RenderType type, Tex tex, BlockPos origin, List<Tri> out, @Nullable Anchor anchor) {
            this.topology = topology(type.primitiveTopology());
            this.tex = tex;
            this.cull = type.pipeline().isCull();
            this.origin = origin;
            this.out = out;
            this.anchor = anchor;
        }
        private static Topology topology(PrimitiveTopology topology) {
            return switch (topology) {
                case QUADS -> Topology.QUADS;
                case TRIANGLES -> Topology.TRIANGLES;
                case TRIANGLE_STRIP -> Topology.TRIANGLE_STRIP;
                case TRIANGLE_FAN -> Topology.TRIANGLE_FAN;
                default -> Topology.OTHER;
            };
        }
        public VertexConsumer addVertex(float x, float y, float z) { vertex(x,y,z); return this; }
        public VertexConsumer setUv(float u, float v) { uv(u,v); return this; }
        public VertexConsumer setColor(int r, int g, int b, int a) { color(r,g,b,a); return this; }
        public VertexConsumer setColor(int color) { color(color); return this; }
        public VertexConsumer setUv1(int u, int v) { return this; }
        public VertexConsumer setUv2(int u, int v) { return this; }
        public VertexConsumer setNormal(float x, float y, float z) { return this; }
        public VertexConsumer setLineWidth(float width) { return this; }
        public int x() { return origin.getX(); }
        public int y() { return origin.getY(); }
        public int z() { return origin.getZ(); }
        public void add(double[] p, float[] uv, MeshTex tex, boolean cull) {
            out.add(new Tri(p,uv,(Tex)tex,cull,true,anchor,null));
        }
        public void dropped(MeshTex tex, int a, int b, int c) {
            if (dropped != null) dropped.add(texName((Tex)tex) + " alpha " + a + "/" + b + "/" + c);
        }
        void finish() { finish(this); }
    }

    // a check (MachineGlassCheck) lists here the triangles dropped as light while it reads a renderer
    static @Nullable List<String> dropped;

    // ---- textures

    // (a texture may be read on the thread MeshShapes takes machines on, Staged.readTextures)
    private static final MeshTextures<Identifier, TextureAtlasSprite, Tex> TEXTURES = new MeshTextures<>();
    private static Field typeState, setupTextures;
    private static Method bindingLocation;
    private static boolean toldTextures;


    // the texture a render type draws with (its Sampler0)
    private static @Nullable Identifier textureOf(RenderType type) {
        try {
            if (typeState == null) {
                typeState = RenderType.class.getDeclaredField("state");
                typeState.setAccessible(true);
            }
            Object setup = typeState.get(type);
            if (setup == null) return null;
            if (setupTextures == null) {
                setupTextures = setup.getClass().getDeclaredField("textures");
                setupTextures.setAccessible(true);
            }
            Map<?, ?> map = (Map<?, ?>) setupTextures.get(setup);
            Object binding = map.containsKey("Sampler0") ? map.get("Sampler0") : map.values().stream().findFirst().orElse(null);
            if (binding == null) return null;
            if (bindingLocation == null) {
                bindingLocation = binding.getClass().getDeclaredMethod("location");
                bindingLocation.setAccessible(true);
            }
            return (Identifier) bindingLocation.invoke(binding);
        } catch (Exception e) {
            if (!toldTextures) {
                toldTextures = true;
                GunFeel.LOGGER.warn("Could not read the textures renderers draw with: their see-through pixels count as solid", e);
            }
            return null;
        }
    }

    // alpha 0 that still reads as glass: holes stay on it (QE sliding door window)
    private static final java.util.Set<String> GLASS = java.util.Set.of("hbm:textures/block/models/pheodoors/sliding_door.png",
            // sliding blast door: its armoured window
            "hbm:textures/block/models/pheodoors/blast_door.png");

    // a texture's name, for /gunfeel holedebug
    public static String texName(Tex tex) {
        if (tex == OPAQUE) return "OPAQUE(no texture read)";
        if (tex == GLASS_TEX) return "GLASS";
        if (tex instanceof Window win) return "window of " + texName((Tex)win.of);
        for (var e : TEXTURES.textures().entrySet()) if (e.getValue() == tex) return e.getKey().toString();
        synchronized (TEXTURES.sprites()) {
            for (var e : TEXTURES.sprites().entrySet()) if (e.getValue() == tex) return "sprite " + e.getKey().contents().name();
        }
        return tex.getClass().getSimpleName() + (tex.seeThrough() ? "(see-through)" : "");
    }

    private static Tex texOf(RenderType type) {
        Identifier loc = textureOf(type);
        if (loc == null) return OPAQUE;
        if (GLASS.contains(loc.toString())) return GLASS_TEX;
        return TEXTURES.textures().computeIfAbsent(loc, RenderedMesh::load);
    }

    // a machine's texture whose clear pixels are glass (MachineGlass): NTM's own model textures, but the ones listed
    // there as really empty (grates, nets, cut-outs)
    static boolean windowed(Identifier loc) {
        return loc.getNamespace().equals("hbm") && !MachineGlass.empty(loc.toString());
    }

    private static Tex load(Identifier loc) {
        Tex had = loaded(loc);
        return had != null ? had : read(loc);
    }

    // a texture the game holds itself (an atlas, a texture drawn into), or null: its file is to be read
    private static @Nullable Tex loaded(Identifier loc) {
        try {
            AbstractTexture t = Minecraft.getInstance().getTextureManager().getTexture(loc);
            if (t instanceof TextureAtlas atlas) return new AtlasTex(atlas);
            NativeImage img = t instanceof DynamicTexture d ? d.getPixels() : null;
            return img != null ? image(img, null) : null;
        } catch (Exception e) {
            GunFeel.LOGGER.debug("No pixels for {}: counted as solid", loc, e);
            return OPAQUE;
        }
    }

    // the texture's file decoded (needs neither the game's thread nor GL)
    private static Tex read(Identifier loc) {
        try (var in = Minecraft.getInstance().getResourceManager().open(loc); NativeImage read = NativeImage.read(in)) {
            return image(read, windowed(loc) ? loc.toString() : null);
        } catch (Exception e) {
            GunFeel.LOGGER.debug("No pixels for {}: counted as solid", loc, e);
            return OPAQUE;
        }
    }

    // glass: the texture's name when its clear pixels are glass (all but the areas MachineGlass lists), or null
    private static Tex image(NativeImage img, @Nullable String glass) {
        int w = img.getWidth(), h = img.getHeight();
        int[] argb = new int[w * h];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) argb[y * w + x] = img.getPixel(x, y);
        return new Image(w, h, argb, glass);
    }

    static final class Image extends MeshPixels.Image<Window> implements Tex {
        final @Nullable Window window;
        Image(int w, int h, int[] argb, @Nullable String glass) {
            super(w,h,argb,glass,WINDOW_FACTORY);
            window=super.window;
        }
    }


    private static final MeshPixels.WindowFactory<Window> WINDOW_FACTORY = new WindowFactory();
    private static final class WindowFactory implements MeshPixels.WindowFactory<Window> {
        public Window create(MeshTex of, java.util.function.BiPredicate<Float,Float> empty) {
            return new Window((Tex)of,empty);
        }
    }

    private static final SpriteAccess SPRITE_ACCESS = new SpriteAccess();
    private static final SpriteWindows<TextureAtlasSprite,net.minecraft.client.renderer.texture.SpriteContents,Identifier,Window> SPRITE_WINDOWS =
            new SpriteWindows<>(SPRITE_ACCESS,WINDOW_FACTORY);
    private static final class SpriteAccess implements SpriteWindows.Access<TextureAtlasSprite,net.minecraft.client.renderer.texture.SpriteContents,Identifier>, AtlasGrid.Source<TextureAtlasSprite> {
        public Identifier name(TextureAtlasSprite sprite) { return sprite.contents().name(); }
        public String namespace(Identifier name) { return name.getNamespace(); }
        public String path(Identifier name) { return name.getPath(); }
        public net.minecraft.client.renderer.texture.SpriteContents contents(TextureAtlasSprite sprite) { return sprite.contents(); }
        public int width(net.minecraft.client.renderer.texture.SpriteContents contents) { return contents.width(); }
        public int height(net.minecraft.client.renderer.texture.SpriteContents contents) { return contents.height(); }
        public boolean isTransparent(net.minecraft.client.renderer.texture.SpriteContents contents,int x,int y) { return MeshShapes.clear(contents,x,y); }
        public float u0(TextureAtlasSprite sprite) { return sprite.getU0(); }
        public float u1(TextureAtlasSprite sprite) { return sprite.getU1(); }
        public float v0(TextureAtlasSprite sprite) { return sprite.getV0(); }
        public float v1(TextureAtlasSprite sprite) { return sprite.getV1(); }
        public MeshTex tex(TextureAtlasSprite sprite) { return atlasSprite(sprite); }
        public boolean opaque(TextureAtlasSprite sprite,float u,float v) { return MeshShapes.opaque(sprite,u,v); }
        public int color(TextureAtlasSprite sprite,float u,float v) { return MeshShapes.color(sprite,u,v); }
        public void open(Object atlas) throws Exception {
            if (AtlasTex.byName == null) {
                AtlasTex.byName = TextureAtlas.class.getDeclaredField("texturesByName");
                AtlasTex.byName.setAccessible(true);
            }
        }
        @SuppressWarnings("unchecked")
        public Iterable<TextureAtlasSprite> sprites(Object atlas) throws Exception {
            return ((Map<Identifier,TextureAtlasSprite>)AtlasTex.byName.get(atlas)).values();
        }
    }

    // the window over a triangle of a block model drawn with this sprite (atlas coordinates uv), or null: not an NTM
    // model texture, or no clear pixel under it
    public static @Nullable Window windowOf(TextureAtlasSprite sp,float[] uv) { return SPRITE_WINDOWS.windowOf(sp,uv); }

    // a triangle of a block model drawn with this NTM model sprite (atlas coordinates uv) covers one of its clear
    // pixels, whether they count as glass or as empty (GlassStand)
    static boolean clearUnder(TextureAtlasSprite sp,float[] uv) { return SPRITE_WINDOWS.clearUnder(sp,uv); }

    // the sprite a block model triangle is drawn with (its Tex from atlasSprite), or null
    static @Nullable TextureAtlasSprite spriteOf(Tex tex) {
        for (var e : TEXTURES.sprites().entrySet()) if (e.getValue() == tex) return e.getKey();
        return null;
    }

    // a machine's windows: the clear pixels of its texture, as glass (the bullet pierces them as glass, holes stay)
    public static final class Window extends MeshPixels.Window implements Tex {
        Window(Tex of, java.util.function.@Nullable BiPredicate<Float,Float> empty) {
            super(of,empty);
        }
    }

    // a sprite of an atlas, its own coordinates 0..1 (a model drawn with a sprite)
    private static Tex spriteTex(TextureAtlasSprite sprite) {
        return new Tex() {
            public boolean opaque(float u, float v) {
                return MeshShapes.opaque(sprite, sprite.getU(u), sprite.getV(v));
            }

            public int color(float u, float v) {
                return MeshShapes.color(sprite, sprite.getU(u), sprite.getV(v));
            }

            public boolean seeThrough() {
                return atlasSprite(sprite).seeThrough();
            }

            public double[] grid() {
                var c = sprite.contents();
                return new double[] {0, 1.0 / c.width(), 0, 1.0 / c.height()};
            }
        };
    }

    // a sprite of an atlas, atlas coordinates (block model quads)
    static Tex atlasSprite(TextureAtlasSprite sprite) {
        return TEXTURES.sprites().computeIfAbsent(sprite, sp -> {
            var c = sp.contents();
            boolean clear = false;
            for (int y = 0; y < c.height() && !clear; y++) for (int x = 0; x < c.width(); x++) if (MeshShapes.clear(c, x, y)) {
                clear = true;
                break;
            }
            boolean any = clear;
            return new Tex() {
                public boolean opaque(float u, float v) {
                    return MeshShapes.opaque(sp, u, v);
                }

                public int color(float u, float v) {
                    return MeshShapes.color(sp, u, v);
                }

                public boolean seeThrough() {
                    return any;
                }

                public double[] grid() {
                    return new double[] {sp.getU0(), (sp.getU1() - sp.getU0()) / (double) c.width(), sp.getV0(), (sp.getV1() - sp.getV0()) / (double) c.height()};
                }
            };
        });
    }

    // custom geometry drawn straight onto an atlas: the sprite under (u, v)
    private static final class AtlasTex extends AtlasGrid<TextureAtlasSprite> implements Tex {
        private static Field byName;
        AtlasTex(TextureAtlas atlas) throws Exception { super(atlas,SPRITE_ACCESS); }
    }
}
