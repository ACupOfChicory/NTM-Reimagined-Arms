package acup.gunfeel;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import javax.imageio.ImageIO;

import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

import acup.gunfeel.mixins.early.DynamicTextureAccess;
import acup.gunfeel.mixins.early.MinecraftTimerAccess;
import acup.gunfeel.mixins.early.TessellatorAccess;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

/**
 * Client: the triangles a block is drawn with (26.2: RenderedMesh). NTM's machines and doors are drawn by the renderer of
 * their block entity, which is run into {@link DrawCapture} instead of the screen in whatever pose it is in right now (a
 * door half open, a press head down); any mod's renderer drawing by OBJ models, box models or the Tessellator is covered.
 * Blocks drawn in their chunk are read from what RenderBlocks and the mods' handlers draw ({@link BlockModels}).
 *
 * <p>1.7.10's renderers read the world and draw at once, so a machine taken a piece at a time ({@link Staged}) has its
 * renderer run in one piece on the game's thread; only its triangles are made on the worker.
 */
public final class RenderedMesh {
    private RenderedMesh() {
    }

    /** what a texture shows at (u, v): core's MeshTex, the textures here implement it */
    public interface Tex extends MeshTex {
    }

    public static final Tex OPAQUE = new Tex() {
        @Override
        public boolean opaque(float u, float v) {
            return true;
        }

        @Override
        public boolean seeThrough() {
            return false;
        }
    };

    /** glass (a door's window of clear pixels): taken as solid, so holes stay on it */
    public static final Tex GLASS_TEX = new Tex() {
        @Override
        public boolean opaque(float u, float v) {
            return true;
        }

        @Override
        public boolean seeThrough() {
            return false;
        }

        @Override
        public boolean glass() {
            return true;
        }
    };

    /**
     * A drawn triangle: corners in world space, their texture coordinates, its texture; {@code oneSided}: drawn with back
     * faces culled; {@code moving}: drawn by a renderer (may move: a door's leaf), not in the chunk; {@code anchor}: the
     * part of the renderer it belongs to and that part's pose then (null: drawn in the chunk); {@code block}: the block
     * whose model it is (null: drawn by a renderer)
     */
    public record Tri(double[] p, float[] uv, Tex tex, boolean oneSided, boolean moving, @Nullable Anchor anchor, @Nullable BlockAt block) implements MeshTri {
        public boolean meets(AxisAlignedBB box) {
            return ModelTris.meets(this, box, BOXES);
        }
    }

    /**
     * One part a renderer draws (a door's leaf): the same each frame by its texture, the way it is drawn and the objects it
     * is drawn from (model, group), and how many alike came before it
     */
    public record PartKey(@Nullable Object type, Class<?> code, List<Object> from, int n) {
    }

    /** the part a triangle was drawn as, at block entity {@code be}, with the part's pose then (relative to it) */
    public record Anchor(BlockAt be, PartKey key, Matrix4fc pose) {
    }

    /**
     * where a part is now: its pose relative to its block entity, and the planes GL cuts it with (a leaf sliding into its
     * frame), in the part's own space: kept where n . p - d >= 0; null = not cut
     */
    public record PartPose(Matrix4fc pose, float @Nullable [][] planes) {
    }

    private static class Boxes implements ModelTris.BoxAccess {
        @Override public double minX(Object box) { return ((AxisAlignedBB) box).minX; }
        @Override public double minY(Object box) { return ((AxisAlignedBB) box).minY; }
        @Override public double minZ(Object box) { return ((AxisAlignedBB) box).minZ; }
        @Override public double maxX(Object box) { return ((AxisAlignedBB) box).maxX; }
        @Override public double maxY(Object box) { return ((AxisAlignedBB) box).maxY; }
        @Override public double maxZ(Object box) { return ((AxisAlignedBB) box).maxZ; }
    }

    private static final Boxes BOXES = new Boxes();

    private static final MeshCache<PartKey, PartPose, Tri> MESH_CACHE = new MeshCache<>();
    private static final MeshCache.Memos<PartKey, PartPose> MEMOS = new PoseMemos();

    private static final class PoseMemos implements MeshCache.Memos<PartKey, PartPose> {
        @Override public MeshCache.Memo<PartKey, PartPose> apply(Object key) { return new PartPoseMemo<>(); }
    }

    /** renderers can be run: they ask the dispatcher for the world and who looks, set at the first frame drawn in it */
    static boolean ready() {
        var dispatcher = TileEntityRendererDispatcher.instance;
        return dispatcher.field_147551_g != null && dispatcher.field_147550_f != null && dispatcher.field_147550_f == Minecraft.getMinecraft().theWorld;
    }

    private static @Nullable TileEntitySpecialRenderer renderer(@Nullable TileEntity be) {
        if (be == null || be.isInvalid()) return null;
        TileEntitySpecialRenderer renderer = TileEntityRendererDispatcher.instance.getSpecialRenderer(be);
        return renderer == null || FAILED.contains(renderer.getClass()) ? null : renderer;
    }

    /**
     * the parts the block entity at {@code pos} draws now, run once a frame (only the poses: nothing is drawn); null = no
     * block entity there with a renderer that can be read
     */
    public static @Nullable Map<PartKey, PartPose> poses(World level, BlockAt pos, long frame) {
        MESH_CACHE.frame(frame);
        if (MESH_CACHE.hasPose(pos)) return MESH_CACHE.pose(pos);
        Map<PartKey, PartPose> got = null;
        TileEntity be = level.getTileEntity(pos.x(), pos.y(), pos.z());
        TileEntitySpecialRenderer renderer = renderer(be);
        if (renderer != null) {
            DrawCapture rec = record(be, renderer, false);
            if (rec != null) {
                if (HoleBenchMetrics.legacy()) got = rec.poses;
                else {
                    MESH_CACHE.trimStable();
                    got = MESH_CACHE.stable(pos, rec.poses, MEMOS);
                }
            }
        }
        MESH_CACHE.pose(pos, got);
        return got;
    }

    private static final Set<Class<?>> FAILED = ConcurrentHashMap.newKeySet();
    private static final int REACH = 16;

    private static void failed(TileEntitySpecialRenderer renderer, Throwable t) {
        FAILED.add(renderer.getClass());
        GunFeel.LOGGER.warn("Could not read what {} draws: bullet holes go on the hitbox of its blocks", renderer.getClass().getName(), t);
    }

    public static void clear() {
        MESH_CACHE.clear();
        SECTIONS.clear();
    }

    /** the textures were loaded anew: sprites stand elsewhere on their atlas, files may be another pack's */
    static void texturesChanged() {
        clear();
        TEXTURES.clear();
        SPRITES.clear();
        TextureNames.clear();
        SpritePixels.clear();
        BlockModels.clear();
    }

    /** the triangles of every block entity whose renderer draws into the box (their render bounds meet it) */
    public static List<Tri> within(World level, AxisAlignedBB box) {
        List<Tri> out = new ArrayList<>();
        if (!ready()) return out;
        long now = System.nanoTime();
        MESH_CACHE.expire(now);
        int cx0 = GameMath.floor(box.minX) - REACH >> 4, cx1 = GameMath.floor(box.maxX) + REACH >> 4;
        int cz0 = GameMath.floor(box.minZ) - REACH >> 4, cz1 = GameMath.floor(box.maxZ) + REACH >> 4;
        for (int cx = cx0; cx <= cx1; cx++) for (int cz = cz0; cz <= cz1; cz++) {
            // (a chunk the client has not is an empty one)
            Map<?, ?> here = level.getChunkFromChunkCoords(cx, cz).chunkTileEntityMap;
            if (here.isEmpty()) continue;
            // a copy: a renderer that asks for a block's entity may have it made
            for (Object o : here.values().toArray()) {
                TileEntity be = (TileEntity) o;
                TileEntitySpecialRenderer renderer = renderer(be);
                if (renderer == null) continue;
                AxisAlignedBB bounds;
                try {
                    bounds = be.getRenderBoundingBox();
                } catch (RuntimeException e) {
                    continue;
                }
                if (bounds == null || !bounds.intersectsWith(box)) continue;
                BlockAt pos = new BlockAt(be.xCoord, be.yCoord, be.zCoord);
                MeshCache.Got<Tri> got = MESH_CACHE.get(pos);
                if (got == null || now - got.at() > MeshCache.FRESH) {
                    got = new MeshCache.Got<>(now, capture(be, renderer));
                    MESH_CACHE.put(pos, got);
                }
                for (Tri t : got.tris()) if (t.meets(box)) out.add(t);
            }
        }
        return out;
    }

    /** the triangles this block entity's renderer draws now (none: no renderer, or it could not be read) */
    public static List<Tri> of(TileEntity be) {
        TileEntitySpecialRenderer renderer = renderer(be);
        return renderer == null || !ready() ? List.of() : capture(be, renderer);
    }

    /** true while a renderer is run here, on this thread: nothing it draws reaches the screen */
    public static boolean capturingHere() {
        return DrawCapture.on();
    }

    private static List<Tri> capture(TileEntity be, TileEntitySpecialRenderer renderer) {
        DrawCapture rec = record(be, renderer, true);
        if (rec == null) return List.of();
        try {
            List<Tri> out = new ArrayList<>();
            BlockAt o = new BlockAt(be.xCoord, be.yCoord, be.zCoord);
            for (DrawCapture.Part part : rec.parts) emit(part, o, out);
            return out;
        } catch (RuntimeException | LinkageError e) {
            failed(renderer, e);
            return List.of();
        }
    }

    // the renderer run into a recorder at once (the game's thread), as the dispatcher runs it
    private static @Nullable DrawCapture record(TileEntity be, TileEntitySpecialRenderer renderer, boolean geometry) {
        // asked by a renderer that is itself run here, in the middle of another draw, or before the world is drawn: no
        // answer now, and no fault of its own
        if (DrawCapture.on() || !ready() || ((TessellatorAccess) Tessellator.instance).gunfeel$isDrawing()) return null;
        try {
            float partial = ((MinecraftTimerAccess) Minecraft.getMinecraft()).gunfeel$timer().renderPartialTicks;
            return DrawCapture.run(geometry, () -> renderer.renderTileEntityAt(be, 0, 0, 0, partial));
        } catch (Throwable t) {
            failed(renderer, t);
            return null;
        }
    }

    // a part's triangles, cut by the planes GL cut it with
    private static void emit(DrawCapture.Part part, BlockAt origin, List<Tri> out) {
        Capture c = new Capture(texOf(part.texture), part.cull, origin, out, new Anchor(origin, part.key, part.pose.pose()));
        Matrix4fc pose = part.pose.pose();
        float[][] planes = part.pose.planes();
        Vector3f at = new Vector3f();
        part.shape.faces((v, n, alpha) -> {
            if (n < 3) return;
            int[] shown = alpha;
            if (shown == null) Arrays.fill(shown = new int[n], part.alpha);
            PlaneCut.Poly p = PlaneCut.cut(new PlaneCut.Poly(v, shown, n), planes);
            for (int i = 1; i + 1 < p.n; i++) for (int k = 0; k < 3; k++) {
                int corner = k == 0 ? 0 : i + k - 1;
                pose.transformPosition(p.v[corner * 5], p.v[corner * 5 + 1], p.v[corner * 5 + 2], at);
                c.vertex(at.x, at.y, at.z);
                c.uv(p.v[corner * 5 + 3], p.v[corner * 5 + 4]);
                c.color(255, 255, 255, p.alpha[corner]);
            }
        });
        c.finish(c);
    }

    /** what the last machine's pieces cost, nanoseconds (ShapesStand's report) */
    record Cost(long extract, long submit, int textures, long prepare, int here, long longest) {
        @Override
        public String toString() {
            return StagedMesh.describeCost(extract, submit, textures, prepare, here, longest);
        }
    }

    static volatile @Nullable Cost lastCost;

    // the texture of a part drawn with none, in the list of those to look up
    private static final Object NO_TEXTURE = new Object();

    /**
     * A block entity's drawing taken a piece at a time (MeshShapes, no frame given more than its budget). On the game's
     * thread the renderer's run ({@link #stage}) and the textures it draws with looked up, one a piece (resolve); the files
     * of its textures and its parts made into triangles on the worker (prepare). No part poses a model shared with the
     * game's own drawing: its matrix is kept with it.
     */
    public static final class Staged extends StagedMesh<DrawCapture, Object, ResourceLocation, DynamicTexture, DrawCapture.Part, Tex, Tri>
            implements StagedMesh.Pieces<DrawCapture, Object, ResourceLocation, DynamicTexture, DrawCapture.Part, Tex, Tri> {
        private final TileEntitySpecialRenderer renderer;
        private final DrawCapture rec;
        private final BlockAt origin;

        private Staged(TileEntitySpecialRenderer renderer, DrawCapture rec, BlockAt origin, long extractNanos) {
            this.renderer = renderer;
            this.rec = rec;
            this.origin = origin;
            this.extractNanos = extractNanos;
            pieces = this;
        }

        @Override public DrawCapture submitInto() { return rec; }

        @Override
        public Iterable<Object> types(DrawCapture rec) {
            Set<Object> types = new LinkedHashSet<>();
            for (DrawCapture.Part part : rec.parts) types.add(part.texture == null ? NO_TEXTURE : part.texture);
            return types;
        }

        @Override public @Nullable ResourceLocation textureOf(Object type) { return type == NO_TEXTURE ? null : (ResourceLocation) type; }
        @Override public boolean glass(ResourceLocation loc) { return GLASS.contains(TextureNames.of26(loc)); }
        @Override public Map<ResourceLocation, Tex> textures() { return TEXTURES; }
        @Override public @Nullable Object present(ResourceLocation loc) { return TextureNames.present(loc); }
        @Override public boolean atlas(Object texture) { return texture instanceof TextureMap; }
        @Override public Tex atlasTex(Object texture) throws Exception { return new AtlasTex((TextureMap) texture); }
        @Override public boolean dynamic(Object texture) { return texture instanceof DynamicTexture; }
        @Override public DynamicTexture pixels(Object texture) { return (DynamicTexture) texture; }
        @Override public Tex read(ResourceLocation loc) { return RenderedMesh.read(loc); }
        @Override public Tex image(DynamicTexture pixels) { return RenderedMesh.image(pixels); }
        @Override public Tex opaque() { return OPAQUE; }
        @Override public List<DrawCapture.Part> parts(DrawCapture rec) { return rec.parts; }
        @Override public boolean shared(DrawCapture rec, int index) { return false; }
        @Override public void emit(DrawCapture.Part part, List<Tri> out) { RenderedMesh.emit(part, origin, out); }
        @Override public void fail(Throwable t) { failed(renderer, t); }

        @Override
        public void cost(long extract, long submit, int textures, long prepare, int here, long longest) {
            lastCost = new Cost(extract, submit, textures, prepare, here, longest);
        }
    }

    /** the block entity's renderer run (the game's thread), or null: no renderer, or it could not be read */
    public static @Nullable Staged stage(TileEntity be) {
        TileEntitySpecialRenderer renderer = renderer(be);
        if (renderer == null) return null;
        long t0 = System.nanoTime();
        DrawCapture rec = record(be, renderer, true);
        return rec == null ? null : new Staged(renderer, rec, new BlockAt(be.xCoord, be.yCoord, be.zCoord), System.nanoTime() - t0);
    }

    // ---- what blocks draw in their chunk, some bigger than their block

    private static final ModelTris.Box INSIDE = ModelTris.INSIDE;
    private static final ModelBounds MODEL_BOUNDS = new ModelBounds();
    // (a corner is read at once where it is asked for: the game's thread has one to fill)
    private static final Vector3f CORNER = new Vector3f();

    private static Vector3fc corner(ShapeFill.Quad quad, int corner) {
        return CORNER.set(quad.p()[corner * 3], quad.p()[corner * 3 + 1], quad.p()[corner * 3 + 2]);
    }

    private static final class ModelBounds implements ModelTris.Bounds<ShapeFill.Quad> {
        @Override public Iterable<ShapeFill.Quad> quads(Object state) { return MeshShapes.quads((BlockStates.State) state); }
        @Override public Vector3fc position(ShapeFill.Quad quad, int corner) { return corner(quad, corner); }
    }

    // the model's bounds in its block's space; INSIDE when it stays in the block
    private static ModelTris.Box reachOf(BlockStates.State state) {
        return ModelTris.reachOf(state, MODEL_BOUNDS);
    }

    private static final TriFactory TRI_FACTORY = new TriFactory();

    private static class TriFactory extends Boxes implements ModelTris.Sink<Tri> {
        @Override
        public Tri tri(double[] p, float[] uv, MeshTex tex, boolean cull, boolean moving, Object block) {
            return new Tri(p, uv, (Tex) tex, cull, moving, null, (BlockAt) block);
        }
    }

    private static final ModelWorld MODEL_WORLD = new ModelWorld();

    private static final class SectionReader implements java.util.function.Function<Long, Boolean> {
        private final World level;

        SectionReader(World level) {
            this.level = level;
        }

        @Override public Boolean apply(Long key) { return sectionReaches(level, key); }
    }

    private static final class Cursor {
        int x, y, z;
    }

    // no side is asked for by itself: 1.7.10 leaves hidden faces out itself while it draws
    private static final class ModelWorld extends TriFactory implements ModelTris.Source<List<ShapeFill.Quad>, ShapeFill.Quad, Object, Object, Tri> {
        // a block is drawn where it stands: the level of the question being answered
        @Nullable World level;

        @Override public Object cursor() { return new Cursor(); }

        @Override
        public void set(Object cursor, int x, int y, int z) {
            Cursor c = (Cursor) cursor;
            c.x = x;
            c.y = y;
            c.z = z;
        }

        @Override public int minBuildY(Object level) { return 0; }
        @Override public int maxBuildY(Object level) { return 255; }
        @Override public Object random() { return this; }
        @Override public long section(int x, int y, int z) { return PosLong.section(x, y, z); }
        @Override public java.util.function.Function<Long, Boolean> reaching(Object level) { return new SectionReader((World) level); }

        @Override
        public Object state(Object level, Object cursor) {
            Cursor c = (Cursor) cursor;
            return stateAt((World) level, c.x, c.y, c.z);
        }

        @Override public boolean model(Object state) { return BlockModels.drawn(((BlockStates.State) state).block()); }
        @Override public ModelTris.Box reach(Object state) { return reachOf((BlockStates.State) state); }

        @Override
        public boolean collisionEmpty(Object level, Object state, Object cursor) {
            return PassableClip.collision((World) level, (BlockAt) immutable(cursor), ((BlockStates.State) state).block()).isEmpty();
        }

        @Override
        public Object immutable(Object cursor) {
            Cursor c = (Cursor) cursor;
            return new BlockAt(c.x, c.y, c.z);
        }

        @Override
        public void collect(Object state, Object block, Object random, List<List<ShapeFill.Quad>> parts) {
            BlockAt at = (BlockAt) block;
            parts.add(BlockModels.quads(level, at.x(), at.y(), at.z(), false));
        }

        @Override public Object direction(int side) { return side; }
        @Override public boolean shouldRenderFace(Object level, Object state, Object block, Object side) { return false; }
        @Override public Iterable<ShapeFill.Quad> faces(List<ShapeFill.Quad> part, Object direction) { return part; }
        @Override public Vector3fc position(ShapeFill.Quad quad, int corner) { return corner(quad, corner); }
        @Override public float u(ShapeFill.Quad quad, int corner) { return quad.u()[corner]; }
        @Override public float v(ShapeFill.Quad quad, int corner) { return quad.v()[corner]; }
        @Override public MeshTex tex(ShapeFill.Quad quad) { return atlasSprite((TextureAtlasSprite) quad.sprite()); }

        @Override
        public MeshPixels.@Nullable Window window(ShapeFill.Quad quad, float[] uv) {
            return quad.sprite() == null ? null : windowOf((TextureAtlasSprite) quad.sprite(), uv);
        }

        @Override
        public Tri windowTri(Tri t, MeshPixels.Window window) {
            return new Tri(t.p(), t.uv(), (Window) window, t.oneSided(), t.moving(), t.anchor(), t.block());
        }
    }

    private static BlockStates.State stateAt(World level, int x, int y, int z) {
        Block b = level.getBlock(x, y, z);
        return BlockStates.state(BlockStates.number(b, b == Blocks.air ? 0 : level.getBlockMetadata(x, y, z)));
    }

    /**
     * The triangles drawn in the chunk in the box: those of the blocks in it (faces a neighbour hides left out, as the game
     * draws them), and those of blocks around that are drawn out of their block into the box. {@code reaches[0]} is set when
     * one of the latter meets {@code cell}. The triangles of blocks drawn within themselves go into {@code plain} too.
     */
    public static List<Tri> models(World level, AxisAlignedBB box, BlockAt own, AxisAlignedBB cell, boolean[] reaches, Set<Tri> plain) {
        MODEL_WORLD.level = level;
        try {
            return ModelTris.models(MODEL_WORLD, level, box, cell, reaches, plain);
        } finally {
            MODEL_WORLD.level = null;
        }
    }

    // what sections hold a block drawn out of itself, kept a moment: 1.7.10's chunk has no list of its states, every block
    // of the section is to be looked at
    private static final Map<Long, long[]> SECTIONS = new HashMap<>();

    private static boolean sectionReaches(World level, long key) {
        long now = System.nanoTime();
        long[] had = SECTIONS.get(key);
        if (had != null && now - had[0] < MeshCache.FRESH) return had[1] != 0;
        if (SECTIONS.size() > 1024) SECTIONS.clear();
        boolean reaches = sectionReaches0(level, key);
        SECTIONS.put(key, new long[] {now, reaches ? 1 : 0});
        return reaches;
    }

    private static boolean sectionReaches0(World level, long key) {
        Chunk chunk = level.getChunkFromChunkCoords(PosLong.sectionX(key), PosLong.sectionZ(key));
        ExtendedBlockStorage[] sections = chunk.getBlockStorageArray();
        int index = PosLong.sectionY(key);
        if (index < 0 || index >= sections.length) return true;
        ExtendedBlockStorage section = sections[index];
        if (section == null || section.isEmpty()) return false;
        Block last = null;
        int lastMeta = -1;
        for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            Block b = section.getBlockByExtId(x, y, z);
            if (b == Blocks.air) continue;
            int meta = section.getExtBlockMetadata(x, y, z);
            if (b == last && meta == lastMeta) continue;
            last = b;
            lastMeta = meta;
            if (BlockModels.drawn(b) && reachOf(BlockStates.state(BlockStates.number(b, meta))) != INSIDE) return true;
        }
        return false;
    }

    // collects a part's corners (core's TriCapture), then cuts them into triangles of the world
    private static final class Capture extends TriCapture implements TriCapture.Sink {
        private final BlockAt origin;
        private final List<Tri> out;
        private final @Nullable Anchor anchor;

        Capture(Tex tex, boolean cull, BlockAt origin, List<Tri> out, @Nullable Anchor anchor) {
            this.topology = Topology.TRIANGLES;
            this.tex = tex;
            this.cull = cull;
            this.origin = origin;
            this.out = out;
            this.anchor = anchor;
        }

        @Override public int x() { return origin.x(); }
        @Override public int y() { return origin.y(); }
        @Override public int z() { return origin.z(); }
        @Override public void add(double[] p, float[] uv, MeshTex tex, boolean cull) { out.add(new Tri(p, uv, (Tex) tex, cull, true, anchor, null)); }

        @Override
        public void dropped(MeshTex tex, int a, int b, int c) {
            if (dropped != null) dropped.add(texName((Tex) tex) + " alpha " + a + "/" + b + "/" + c);
        }
    }

    /** a check (MachineGlassCheck) lists here the triangles dropped as light while it reads a renderer */
    static @Nullable List<String> dropped;

    // ---- textures

    // (a texture may be read on the thread MeshShapes takes machines on: Staged)
    private static final Map<ResourceLocation, Tex> TEXTURES = new ConcurrentHashMap<>();
    private static final Map<TextureAtlasSprite, Tex> SPRITES = Collections.synchronizedMap(new IdentityHashMap<>());

    // alpha 0 that still reads as glass: holes stay on it (QE sliding door window); 26.2's names (TextureNames)
    private static final Set<String> GLASS = Set.of("hbm:textures/block/models/pheodoors/sliding_door.png",
            // sliding blast door: its armoured window
            "hbm:textures/block/models/pheodoors/blast_door.png");

    /** a texture's name, for /gunfeel holedebug */
    public static String texName(Tex tex) {
        if (tex == OPAQUE) return "OPAQUE(no texture read)";
        if (tex == GLASS_TEX) return "GLASS";
        if (tex instanceof Window win) return "window of " + texName((Tex) win.of);
        for (var e : TEXTURES.entrySet()) if (e.getValue() == tex) return e.getKey().toString();
        TextureAtlasSprite sprite = spriteOf(tex);
        if (sprite != null) return "sprite " + sprite.getIconName();
        return tex.getClass().getSimpleName() + (tex.seeThrough() ? "(see-through)" : "");
    }

    private static Tex texOf(@Nullable ResourceLocation loc) {
        if (loc == null) return OPAQUE;
        if (GLASS.contains(TextureNames.of26(loc))) return GLASS_TEX;
        return TEXTURES.computeIfAbsent(loc, RenderedMesh::load);
    }

    /**
     * a machine's texture whose clear pixels are glass (MachineGlass): NTM's own model textures, but the ones listed there
     * as really empty (grates, nets, cut-outs)
     */
    static boolean windowed(ResourceLocation loc) {
        return loc.getResourceDomain().equals("hbm") && !MachineGlass.empty(TextureNames.of26(loc));
    }

    private static Tex load(ResourceLocation loc) {
        Tex had = loaded(loc);
        return had != null ? had : read(loc);
    }

    // a texture the game holds itself (an atlas, a texture drawn into), or null: its file is to be read
    private static @Nullable Tex loaded(ResourceLocation loc) {
        try {
            Object t = TextureNames.present(loc);
            if (t instanceof TextureMap atlas) return new AtlasTex(atlas);
            return t instanceof DynamicTexture d ? image(d) : null;
        } catch (Exception e) {
            GunFeel.LOGGER.debug("No pixels for {}: counted as solid", loc, e);
            return OPAQUE;
        }
    }

    // the texture's file decoded (needs neither the game's thread nor GL)
    private static Tex read(ResourceLocation loc) {
        try (var in = Minecraft.getMinecraft().getResourceManager().getResource(loc).getInputStream()) {
            BufferedImage image = ImageIO.read(in);
            if (image == null) return OPAQUE;
            int w = image.getWidth(), h = image.getHeight();
            return new Image(w, h, image.getRGB(0, 0, w, h, null, 0, w), windowed(loc) ? TextureNames.of26(loc) : null);
        } catch (Exception e) {
            GunFeel.LOGGER.debug("No pixels for {}: counted as solid", loc, e);
            return OPAQUE;
        }
    }

    private static Tex image(DynamicTexture texture) {
        DynamicTextureAccess size = (DynamicTextureAccess) texture;
        return new Image(size.gunfeel$width(), size.gunfeel$height(), texture.getTextureData().clone(), null);
    }

    /** {@code glass}: the texture's name when its clear pixels are glass (all but the areas MachineGlass lists), or null */
    static final class Image extends MeshPixels.Image<Window> implements Tex {
        final @Nullable Window window;

        Image(int w, int h, int[] argb, @Nullable String glass) {
            super(w, h, argb, glass, WINDOW_FACTORY);
            window = super.window;
        }
    }

    private static final MeshPixels.WindowFactory<Window> WINDOW_FACTORY = new WindowFactory();

    private static final class WindowFactory implements MeshPixels.WindowFactory<Window> {
        @Override
        public Window create(MeshTex of, java.util.function.BiPredicate<Float, Float> empty) {
            return new Window((Tex) of, empty);
        }
    }

    private static final SpriteAccess SPRITE_ACCESS = new SpriteAccess();
    private static final SpriteWindows<TextureAtlasSprite, SpritePixels, ResourceLocation, Window> SPRITE_WINDOWS = new SpriteWindows<>(SPRITE_ACCESS, WINDOW_FACTORY);

    // a sprite with no pixels to read counts as a solid one
    private static final SpritePixels SOLID = new SpritePixels(1, 1, new int[] {-1});

    private static SpritePixels pixels(TextureAtlasSprite sprite) {
        SpritePixels p = SpritePixels.of(sprite);
        return p == null ? SOLID : p;
    }

    private static final class SpriteAccess implements SpriteWindows.Access<TextureAtlasSprite, SpritePixels, ResourceLocation>, AtlasGrid.Source<TextureAtlasSprite> {
        @Override public ResourceLocation name(TextureAtlasSprite sprite) { return SpritePixels.name(sprite); }
        @Override public String namespace(ResourceLocation name) { return name.getResourceDomain(); }
        @Override public String path(ResourceLocation name) { return "block/" + name.getResourcePath(); }
        @Override public SpritePixels contents(TextureAtlasSprite sprite) { return pixels(sprite); }
        @Override public int width(SpritePixels contents) { return contents.width(); }
        @Override public int height(SpritePixels contents) { return contents.height(); }
        @Override public boolean isTransparent(SpritePixels contents, int x, int y) { return contents.transparent(x, y); }
        @Override public float u0(TextureAtlasSprite sprite) { return sprite.getMinU(); }
        @Override public float u1(TextureAtlasSprite sprite) { return sprite.getMaxU(); }
        @Override public float v0(TextureAtlasSprite sprite) { return sprite.getMinV(); }
        @Override public float v1(TextureAtlasSprite sprite) { return sprite.getMaxV(); }
        @Override public MeshTex tex(TextureAtlasSprite sprite) { return atlasSprite(sprite); }
        @Override public boolean opaque(TextureAtlasSprite sprite, float u, float v) { return MeshShapes.opaque(sprite, u, v); }
        @Override public int color(TextureAtlasSprite sprite, float u, float v) { return MeshShapes.color(sprite, u, v); }
        @Override public void open(Object atlas) { }
        @Override public Iterable<TextureAtlasSprite> sprites(Object atlas) { return BlockModels.on((TextureMap) atlas); }
    }

    /**
     * the window over a triangle drawn in the chunk with this sprite (atlas coordinates uv), or null: not a model texture of
     * NTM's, or no clear pixel under it
     */
    public static @Nullable Window windowOf(TextureAtlasSprite sp, float[] uv) {
        return SPRITE_WINDOWS.windowOf(sp, uv);
    }

    /** such a triangle covers one of the sprite's clear pixels, whether they count as glass or as empty (GlassStand) */
    static boolean clearUnder(TextureAtlasSprite sp, float[] uv) {
        return SPRITE_WINDOWS.clearUnder(sp, uv);
    }

    /** the sprite a triangle drawn in the chunk has (its Tex from atlasSprite), or null */
    static @Nullable TextureAtlasSprite spriteOf(Tex tex) {
        synchronized (SPRITES) {
            for (var e : SPRITES.entrySet()) if (e.getValue() == tex) return e.getKey();
        }
        return null;
    }

    /** a machine's windows: the clear pixels of its texture, as glass (the bullet pierces them as glass, holes stay) */
    public static final class Window extends MeshPixels.Window implements Tex {
        Window(Tex of, java.util.function.@Nullable BiPredicate<Float, Float> empty) {
            super(of, empty);
        }
    }

    /** a sprite of an atlas, atlas coordinates (what is drawn in the chunk); null: {@link #OPAQUE} */
    static Tex atlasSprite(@Nullable TextureAtlasSprite sprite) {
        return sprite == null ? OPAQUE : SPRITES.computeIfAbsent(sprite, sp -> {
            SpritePixels c = pixels(sp);
            boolean clear = false;
            for (int argb : c.argb()) clear |= argb >>> 24 == 0;
            return new SpriteTex(sp, c, clear);
        });
    }

    private static final class SpriteTex implements Tex {
        private final TextureAtlasSprite sprite;
        private final SpritePixels pixels;
        private final boolean clear;

        SpriteTex(TextureAtlasSprite sprite, SpritePixels pixels, boolean clear) {
            this.sprite = sprite;
            this.pixels = pixels;
            this.clear = clear;
        }

        @Override public boolean opaque(float u, float v) { return MeshShapes.opaque(sprite, u, v); }
        @Override public int color(float u, float v) { return MeshShapes.color(sprite, u, v); }
        @Override public boolean seeThrough() { return clear; }

        @Override
        public double[] grid() {
            return new double[] {sprite.getMinU(), (sprite.getMaxU() - sprite.getMinU()) / (double) pixels.width(), sprite.getMinV(),
                    (sprite.getMaxV() - sprite.getMinV()) / (double) pixels.height()};
        }
    }

    // a renderer drawing straight with an atlas: the sprite under (u, v)
    private static final class AtlasTex extends AtlasGrid<TextureAtlasSprite> implements Tex {
        AtlasTex(TextureMap atlas) throws Exception {
            super(atlas, SPRITE_ACCESS);
        }
    }
}
