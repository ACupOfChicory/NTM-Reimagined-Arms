package acup.gunfeel;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.jspecify.annotations.Nullable;

import com.hbm.blocks.BlockDummyable;

import acup.gunfeel.compat.PortVersions;
import net.minecraft.block.Block;
import net.minecraft.block.BlockFence;
import net.minecraft.block.BlockPane;
import net.minecraft.block.BlockWall;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * Client: the 3D shapes bullets meet in blocks drawn inside their hitbox (26.2: MeshShapes). The server has no models, so
 * on joining a world the client turns what the blocks listed under "generate" in ntmgunfeel-bullet-shapes.properties are
 * drawn with into 16 x 16 x 16 cells (set where a face shows a pixel) and exact faces, writes them to
 * config/ntm-gunfeel-bullet-shapes.properties, and a server sends its own to its clients. NTM's big machines and doors
 * are taken from what their renderers draw as they are met, a little each frame (CaptureSteps, core).
 *
 * <p>26.2's block state is here a block, its metadata and what is worked out from around it ({@link Placed}): each of
 * these the table keeps under a key of its own is made.
 */
public final class MeshShapes extends CaptureSteps {
    private static boolean done;

    private MeshShapes() {
    }

    // seen through pixel by pixel: 26.2 keeps masks of them (PassableClip.needsModelMask), the port's table has their
    // cells like any model's
    private static final List<String> MASKED = List.of("hbm:steel_grate", "hbm:steel_grate_wide", "minecraft:iron_bars");

    /** the blocks whose cells are made here, each with the metadata that names it (26.2: one block an id) */
    public static List<BlockStates.State> listed() {
        Set<String> ids = new HashSet<>(MASKED);
        try (InputStream in = MeshShapes.class.getResourceAsStream("/ntmgunfeel-bullet-shapes.properties")) {
            if (in != null) {
                Properties p = new Properties();
                p.load(new InputStreamReader(in, StandardCharsets.UTF_8));
                for (String id : p.getProperty("generate", "").split(",")) if (!id.trim().isEmpty()) ids.add(id.trim());
            }
        } catch (IOException | RuntimeException e) {
            GunFeel.LOGGER.warn("Could not read the bullet shape list", e);
        }
        List<BlockStates.State> out = new ArrayList<>();
        for (Object o : Block.blockRegistry) {
            Block b = (Block) o;
            String raw = Block.blockRegistry.getNameForObject(b);
            if (raw == null || !BlockModels.drawn(b)) continue;
            Item item = Item.getItemFromBlock(b);
            boolean kinds = item != null && item.getHasSubtypes(), model = false;
            for (int meta = 0; meta < 16; meta++) {
                // (the blocks a "path ... model" bullet rule names are told by their kinds: a block of one by its first)
                if (meta == 0 || kinds) model = "model".equals(BulletRules.path(BlockStates.number(b, meta)));
                if (model || !Collections.disjoint(BlockIds.names(raw, meta), ids)) out.add(BlockStates.state(BlockStates.number(b, meta)));
            }
        }
        return out;
    }

    /** every way such a state is drawn that has a key of its own */
    static List<Placed> placed(List<BlockStates.State> states) {
        List<Placed> out = new ArrayList<>();
        Set<String> keys = new HashSet<>();
        for (BlockStates.State s : states) {
            Block b = s.block();
            int number = BlockStates.number(b, s.meta());
            for (int around : arounds(b)) {
                Placed at = new Placed(number, around);
                if (keys.add(at.key())) out.add(at);
            }
        }
        return out;
    }

    static int[] arounds(Block b) {
        if (BlockModels.door(b)) return range(0, 32);
        if (b instanceof BlockPane || b instanceof BlockFence) return range(0, 16);
        // a wall: with a post, and the two straight ones without (Placed.around)
        if (b instanceof BlockWall) {
            int[] all = Arrays.copyOf(range(16, 32), 18);
            all[16] = 1 | 8;
            all[17] = 2 | 4;
            return all;
        }
        return new int[] {0};
    }

    private static int[] range(int from, int to) {
        int[] out = new int[to - from];
        for (int i = 0; i < out.length; i++) out[i] = from + i;
        return out;
    }

    /** a way a block is drawn: its faces and its collision boxes, what its cells are made from */
    record Model(List<ShapeFill.Quad> quads, List<double[]> boxes) {
        /** the same for two states drawn alike (26.2: the same model object) */
        Object content(Map<Object, Integer> sprites) {
            int[] out = new int[quads.size() * 21 + boxes.size() * 6];
            int n = 0;
            for (ShapeFill.Quad q : quads) {
                for (float f : q.p()) out[n++] = Float.floatToIntBits(f);
                for (float f : q.u()) out[n++] = Float.floatToIntBits(f);
                for (float f : q.v()) out[n++] = Float.floatToIntBits(f);
                Integer sprite = sprites.get(q.sprite());
                if (sprite == null) sprites.put(q.sprite(), sprite = sprites.size());
                out[n++] = sprite;
            }
            for (double[] b : boxes) for (double d : b) out[n++] = Float.floatToIntBits((float) d);
            return IntBuffer.wrap(out);
        }
    }

    public static void generate() {
        forget();
        if (done) return;
        done = true;
        long start = System.nanoTime();
        // states drawn the same share their cells: each drawing's first state makes them
        Map<Object, Integer> modelIndex = new HashMap<>();
        Map<Object, Integer> sprites = new IdentityHashMap<>();
        List<Model> firsts = new ArrayList<>();
        List<Placed> states = new ArrayList<>();
        List<Integer> modelOf = new ArrayList<>();
        for (Placed at : placed(listed())) {
            List<ShapeFill.Quad> quads = BlockModels.quads(at);
            // a metadata it is never placed with, or a block not drawn without its world: NTM's hitbox stays
            if (quads.isEmpty()) continue;
            Model m = new Model(quads, boxes(at));
            Object content = m.content(sprites);
            Integer index = modelIndex.get(content);
            if (index == null) {
                modelIndex.put(content, index = firsts.size());
                firsts.add(m);
            }
            modelOf.add(index);
            states.add(at);
        }
        if (states.isEmpty()) return;
        List<String> keys = new ArrayList<>(states.size());
        for (Placed s : states) keys.add(s.key());
        int[] model = new int[modelOf.size()];
        for (int i = 0; i < model.length; i++) model[i] = modelOf.get(i);
        // made on an earlier start with the same build, models and textures (ShapeCache): read, not made again
        byte[] key = cacheKey(firsts, keys, model);
        Path file = new PortPaths().game().resolve(CACHE_FILE);
        ShapeCache.Shapes cached = key == null ? null : ShapeCache.read(file, key);
        if (cached != null && !(cached.keys().equals(keys) && Arrays.equals(cached.model(), model) && cached.models().size() == firsts.size())) cached = null;
        ShapeCache.Shapes shapes = cached;
        if (shapes == null) {
            List<long[]> cells = new ArrayList<>(firsts.size());
            for (Model m : firsts) cells.add(ShapeFill.cells(m.quads(), m.boxes(), PIXELS));
            shapes = new ShapeCache.Shapes(cells, keys, model);
        }
        Map<String, long[]> made = new TreeMap<>(shapes.byKey());
        boolean differs = false;
        for (int i = 0; i < states.size(); i++) {
            long[] had = PassableClip.shape(states.get(i));
            if (had == null || !Arrays.equals(had, shapes.models().get(model[i]))) differs = true;
        }
        GunFeel.LOGGER.info("Made {} bullet shapes ({} models) in {} ms{}", made.size(), firsts.size(), (System.nanoTime() - start) / 1_000_000,
                cached != null ? ", from the cache" : "");
        if (cached == null && key != null) {
            ShapeCache.Shapes toWrite = shapes;
            Thread t = new Thread(() -> {
                try {
                    ShapeCache.write(file, key, toWrite);
                } catch (Exception e) {
                    GunFeel.LOGGER.warn("Could not keep the bullet shapes for the next start", e);
                }
            }, "ntmgunfeel shape cache");
            t.setDaemon(true);
            t.start();
        }
        PassableClip.putShapes(made);
        if (differs) write();
    }

    // the bullet shapes kept for the next start (ShapeCache), in the game's folder
    static final String CACHE_FILE = "cache/ntmgunfeel/bullet-shapes.bin";

    /**
     * What the shapes are made from, hashed (SHA-256): the mod's build and its shape code (these classes' bytes), the
     * states' keys and models, and each model's faces (positions, texture coordinates, the texture's place and its
     * pixels' alpha) and hitbox; null if it cannot be worked out (then no cache)
     */
    static byte @Nullable [] cacheKey(List<Model> firsts, List<String> keys, int[] model) {
        try {
            KeyFeed f = new KeyFeed(MessageDigest.getInstance("SHA-256"), ByteBuffer.allocate(1 << 16));
            f.str(BuildInfo.VERSION);
            f.str(new PortVersions().ntm());
            for (Class<?> c : new Class<?>[] {MeshShapes.class, BlockModels.class, ModelSurface.class, ModelSurfaceBase.class, ShapeCells.class}) {
                try (InputStream in = c.getResourceAsStream("/" + c.getName().replace('.', '/') + ".class")) {
                    if (in == null) return null;
                    f.bytes(all(in));
                }
            }
            f.i(keys.size());
            for (int i = 0; i < keys.size(); i++) {
                f.str(keys.get(i));
                f.i(model[i]);
            }
            Map<Object, Integer> sprites = new IdentityHashMap<>();
            f.i(firsts.size());
            for (Model m : firsts) {
                f.i(m.boxes().size());
                for (double[] b : m.boxes()) for (double d : b) f.d(d);
                f.i(m.quads().size());
                for (ShapeFill.Quad q : m.quads()) {
                    for (float v : q.p()) f.fl(v);
                    for (float v : q.u()) f.fl(v);
                    for (float v : q.v()) f.fl(v);
                    Integer known = sprites.get(q.sprite());
                    if (known != null) {
                        f.i(known);
                        continue;
                    }
                    sprites.put(q.sprite(), sprites.size());
                    f.i(-1);
                    if (q.sprite() == null) continue;
                    SpriteView s = new SpriteView((TextureAtlasSprite) q.sprite());
                    f.str(s.texture());
                    f.fl(s.u0());
                    f.fl(s.u1());
                    f.fl(s.v0());
                    f.fl(s.v1());
                    int w = s.width(), h = s.height();
                    f.i(w);
                    f.i(h);
                    long bits = 0;
                    int n = 0;
                    for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                        if (s.isTransparent(x, y)) bits |= 1L << n;
                        if (++n == 64) {
                            f.l(bits);
                            bits = 0;
                            n = 0;
                        }
                    }
                    f.l(bits);
                }
            }
            return f.done();
        } catch (Exception e) {
            GunFeel.LOGGER.warn("Could not key the bullet shapes for the cache, made as before", e);
            return null;
        }
    }

    private static byte[] all(InputStream in) throws IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] b = new byte[8192];
        for (int n; (n = in.read(b)) > 0;) out.write(b, 0, n);
        return out.toByteArray();
    }

    // a hash fed through a buffer
    private record KeyFeed(MessageDigest md, ByteBuffer buf) {
        private void room(int n) {
            if (buf.remaining() < n) flush();
        }

        private void flush() {
            // (Java 8's ByteBuffer has these two from Buffer)
            ((Buffer) buf).flip();
            md.update(buf);
            ((Buffer) buf).clear();
        }

        void i(int v) { room(4); buf.putInt(v); }
        void l(long v) { room(8); buf.putLong(v); }
        void fl(float v) { room(4); buf.putFloat(v); }
        void d(double v) { room(8); buf.putDouble(v); }

        void bytes(byte[] b) {
            i(b.length);
            flush();
            md.update(b);
        }

        void str(String s) {
            bytes(s.getBytes(StandardCharsets.UTF_8));
        }

        byte[] done() {
            flush();
            return md.digest();
        }
    }

    private static final ShapeStore STORE = ShapeStore.background();

    private static void write() {
        STORE.request(new PortPaths().config().resolve(ShapeTable.FILE), ShapeTable.all());
    }

    // ---- big NTM models (cargo door, machines): their cells from what is drawn, see Structures

    private static int ticks;

    record QuadsCost(long nanos, int of, BlockAt at) {
    }

    static volatile @Nullable QuadsCost lastQuads;

    /** this machine taken now, not waited for */
    static void take(World level, BlockAt core) {
        if (QUEUED.add(core)) QUEUE.addLast(new Candidate(core, Structures.coreAt(level, core)));
    }

    /** every two seconds only finds the machines; their geometry is taken between frames ({@link #frame}) */
    public static void tick() {
        Minecraft mc = Minecraft.getMinecraft();
        World level = mc.theWorld;
        world(level);
        EntityPlayer me = mc.thePlayer;
        if (level == null || me == null || ++ticks % 40 != 0 || !ShapePack.ready()) return;
        Map<BlockAt, Structures.Core> seen = new HashMap<>();
        int cx = GameMath.floor(me.posX) >> 4, cz = GameMath.floor(me.posZ) >> 4;
        for (int x = cx - 3; x <= cx + 3; x++) for (int z = cz - 3; z <= cz + 3; z++) {
            if (!level.getChunkProvider().chunkExists(x, z)) continue;
            Map<?, ?> entities = level.getChunkFromChunkCoords(x, z).chunkTileEntityMap;
            if (entities.isEmpty()) continue;
            for (Object o : entities.values().toArray()) {
                TileEntity be = (TileEntity) o;
                if (be.isInvalid() || !Structures.taken(level.getBlock(be.xCoord, be.yCoord, be.zCoord), level.getBlockMetadata(be.xCoord, be.yCoord, be.zCoord)))
                    continue;
                BlockAt pos = new BlockAt(be.xCoord, be.yCoord, be.zCoord);
                Structures.Core core = Structures.coreAt(level, pos);
                if (far(pos, me) || !Structures.atRest(level, pos, core)) continue;
                // the jar's pack has it, made with this NTM (ShapePack): unpacked meanwhile, not taken
                if (ShapePack.has(Structures.key(core, 0, 0, 0))) continue;
                seen.put(pos, core);
                if (core.equals(CAPTURED.get(pos)) || !core.equals(LAST_SEEN.get(pos)) || !QUEUED.add(pos)) continue;
                QUEUE.addLast(new Candidate(pos, core));
            }
        }
        LAST_SEEN.clear();
        LAST_SEEN.putAll(seen);
    }

    private static boolean far(BlockAt pos, EntityPlayer me) {
        long dx = pos.x() - GameMath.floor(me.posX), dy = pos.y() - GameMath.floor(me.boundingBox.minY), dz = pos.z() - GameMath.floor(me.posZ);
        return dx * dx + dy * dy + dz * dz > 48 * 48;
    }

    public static void frame() {
        Minecraft mc = Minecraft.getMinecraft();
        World level = mc.theWorld;
        world(level);
        // (a renderer asks the dispatcher who looks: the first frame of a world sets it)
        if (level == null || mc.thePlayer == null || !RenderedMesh.ready()) return;
        if (!warmed) {
            warmed = true;
            WORKER.execute(new Warm());
        }
        CaptureSteps.frame(level, FRAME_HOST);
    }

    private static boolean valid(World level, BlockAt pos, Structures.Core core) {
        EntityPlayer me = Minecraft.getMinecraft().thePlayer;
        return me != null && level.getChunkProvider().chunkExists(pos.x() >> 4, pos.z() >> 4) && !far(pos, me)
                && Structures.coreAt(level, pos).equals(core) && Structures.atRest(level, pos, core);
    }

    // the thread a machine's cells are made on (Capture's last stage)
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "ntm-gunfeel machine take");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });
    private static final CaptureSteps.Host FRAME_HOST = new FrameHost();
    private static boolean warmed;

    // The classes a machine's first frame makes, loaded and linked before there is one (at the first frame in a world):
    // together they cost the frame that meets the first machine some milliseconds.
    private static final class Warm implements Runnable {
        @Override
        public void run() {
            for (String name : new String[] {"CaptureSteps$Candidate", "CaptureSteps$Capture", "MeshShapes$MachineCapture"})
                try {
                    Class.forName("acup.gunfeel." + name, true, MeshShapes.class.getClassLoader());
                } catch (Throwable e) {
                    GunFeel.LOGGER.warn("Could not load {} ahead", name, e);
                }
        }
    }

    private static final class FrameHost implements CaptureSteps.Host {
        @Override
        public boolean valid(Object level, Object core, Object state) {
            return MeshShapes.valid((World) level, (BlockAt) core, (Structures.Core) state);
        }

        @Override
        public CaptureSteps.Capture create(Object state, Object core) {
            MachineCapture pieces = new MachineCapture((Structures.Core) state, (BlockAt) core);
            return new CaptureSteps.Capture(state, core, pieces);
        }

        @Override
        public void lastQuads(CaptureSteps.Pieces pieces) {
            lastQuads = ((MachineCapture) pieces).quadsCost;
        }

        @Override
        public void publish(Map<String, long[]> made) {
            WORKER.execute(new Publish(made));
        }
    }

    // Plain classes, not lambdas, for what a frame's piece makes: a lambda's first call links it there (over a
    // millisecond in a client that has taken no machine yet).
    private record Publish(Map<String, long[]> made) implements Runnable {
        @Override
        public void run() {
            try {
                Map<String, long[]> changed = new TreeMap<>();
                for (Map.Entry<String, long[]> entry : made.entrySet())
                    if (!Arrays.equals(ShapeTable.localByKey(entry.getKey()), entry.getValue())) changed.put(entry.getKey(), entry.getValue());
                if (!changed.isEmpty()) {
                    PassableClip.putShapes(changed);
                    write();
                }
            } catch (Throwable e) {
                GunFeel.LOGGER.warn("Could not keep the bullet shapes taken", e);
            }
        }
    }

    private static final class MachineCapture implements CaptureSteps.Pieces, MachineCells.Access {
        private final BlockAt core;
        private final Structures.Core state;
        private final boolean rendered;
        private final int rotation;
        private @Nullable List<BlockAt> blocks;
        private final Map<BlockAt, long[]> bits = new HashMap<>();
        private final Map<String, long[]> out = new TreeMap<>();
        private List<RenderedMesh.Tri> drawn = List.of();
        private final List<MachineCells.BlockQuads> blockQuads = new ArrayList<>();
        private RenderedMesh.@Nullable Staged staged;
        private @Nullable QuadsCost quadsCost;

        MachineCapture(Structures.Core state, BlockAt core) {
            this.core = core;
            this.state = state;
            rendered = Structures.rendered(state);
            rotation = Structures.toModel(state);
        }

        @Override public boolean rendered() { return rendered; }

        @Override
        public void blocks(Object world) {
            blocks = structure((World) world, core, state.block());
            for (BlockAt pos : blocks) if (Structures.layer(state, pos.y() - core.y()) == pos.y() - core.y()) bits.put(pos, new long[65]);
        }

        @Override
        public boolean extract(Object world) {
            TileEntity be = ((World) world).getTileEntity(core.x(), core.y(), core.z());
            staged = be == null ? null : RenderedMesh.stage(be);
            return staged != null;
        }

        private record Submit(RenderedMesh.Staged staged) implements Runnable {
            @Override public void run() { staged.submit(); }
        }

        private record Prepare(RenderedMesh.Staged staged) implements Runnable {
            @Override public void run() { staged.prepare(); }
        }

        private record Cells(MachineCapture of) implements Runnable {
            @Override public void run() { of.makeCells(); }
        }

        @Override public Future<?> submit() { return WORKER.submit(new Submit(staged)); }
        @Override public boolean resolve() { return staged.resolve(); }
        @Override public Future<?> prepare() { return WORKER.submit(new Prepare(staged)); }

        @Override
        public boolean emit() {
            if (!staged.emit()) return false;
            drawn = staged.tris();
            staged = null;
            return true;
        }

        @Override public int blockCount() { return blocks == null ? 0 : blocks.size(); }

        @Override
        public void quad(Object world, int index) {
            BlockAt pos = blocks.get(index);
            World level = (World) world;
            if (!BlockModels.drawn(level.getBlock(pos.x(), pos.y(), pos.z()))) return;
            long t0 = System.nanoTime();
            // where it stands: a machine's block may ask its core how it is drawn
            List<ShapeFill.Quad> q = BlockModels.quads(level, pos.x(), pos.y(), pos.z(), true);
            long t = System.nanoTime() - t0;
            if (quadsCost == null || t > quadsCost.nanos()) quadsCost = new QuadsCost(t, q.size(), pos);
            if (!q.isEmpty()) blockQuads.add(new MachineCells.BlockQuads(new MachineCells.Pos(pos.x(), pos.y(), pos.z()), q));
        }

        @Override public Future<?> cells() { return WORKER.submit(new Cells(this)); }

        private void makeCells() {
            List<MachineCells.Pos> positions = new ArrayList<>();
            for (BlockAt pos : blocks) positions.add(new MachineCells.Pos(pos.x(), pos.y(), pos.z()));
            new MachineCells(new MachineCells.Pos(core.x(), core.y(), core.z()), positions, rendered, new BitMap(bits), this, drawn, blockQuads, out).cells();
        }

        @Override public Map<String, long[]> out() { return out; }
        @Override public boolean glass(MeshTex tex) { return tex instanceof RenderedMesh.Window; }
        @Override public boolean window(Object sprite, float[] uv) { return RenderedMesh.windowOf((TextureAtlasSprite) sprite, uv) != null; }
        @Override public boolean opaque(Object sprite, float u, float v) { return PIXELS.opaque(sprite, u, v); }
        @Override public ModelSurfaceBase.Face surface(double[] p, float[] u, float[] v, Object sprite, boolean glass) { return PIXELS.surface(p, u, v, sprite, glass); }
        @Override public int[] turn(int x, int z) { return ModelSurfaceBase.turn(x, z, rotation); }
        @Override public boolean overlaps(ModelSurfaceBase.Face face, int x, int y, int z) { return ModelSurfaceBase.overlaps(face, x, y, z); }
        @Override public ModelSurfaceBase.Face local(ModelSurfaceBase.Face face, int x, int y, int z) { return ModelSurfaceBase.local(face, x, y, z, rotation); }
        @Override public String key(int x, int y, int z) { return Structures.key(state, x, y, z); }
    }

    /** the blocks of the multiblock: each points at the next one on the way to the core (BlockDummyable.findCore) */
    static List<BlockAt> structure(World level, BlockAt core, Block block) {
        List<BlockAt> out = new ArrayList<>();
        ArrayDeque<BlockAt> open = new ArrayDeque<>();
        open.add(core);
        while (!open.isEmpty()) {
            BlockAt at = open.poll();
            out.add(at);
            for (ForgeDirection d : ForgeDirection.VALID_DIRECTIONS) {
                int x = at.x() + d.offsetX, y = at.y() + d.offsetY, z = at.z() + d.offsetZ;
                if (level.getBlock(x, y, z) != block) continue;
                int meta = level.getBlockMetadata(x, y, z);
                // (an extra block's metadata is its way plus 6, a core's is past both)
                if (meta >= BlockDummyable.extra) meta -= BlockDummyable.extra;
                if (meta == d.ordinal()) open.add(new BlockAt(x, y, z));
            }
        }
        return out;
    }

    private static final class BitMap implements MachineCells.Bits {
        private final Map<BlockAt, long[]> bits;

        BitMap(Map<BlockAt, long[]> bits) {
            this.bits = bits;
        }

        @Override public long @Nullable [] at(int x, int y, int z) { return bits.get(new BlockAt(x, y, z)); }
        @Override public boolean contains(int x, int y, int z) { return bits.containsKey(new BlockAt(x, y, z)); }
    }

    private record SpriteView(TextureAtlasSprite sprite, @Nullable SpritePixels pixels) implements FaceMasks.Sprite {
        SpriteView(TextureAtlasSprite sprite) {
            this(sprite, SpritePixels.of(sprite));
        }

        @Override public Object key() { return sprite; }
        @Override public int width() { return pixels == null ? 1 : pixels.width(); }
        @Override public int height() { return pixels == null ? 1 : pixels.height(); }

        // 26.2's name: MachineGlass lists them by it
        @Override
        public String texture() {
            ResourceLocation name = SpritePixels.name(sprite);
            return name.getResourceDomain() + ":textures/block/" + name.getResourcePath() + ".png";
        }

        @Override public boolean isTransparent(int x, int y) { return pixels != null && pixels.transparent(x, y); }
        @Override public float u0() { return sprite.getMinU(); }
        @Override public float u1() { return sprite.getMaxU(); }
        @Override public float v0() { return sprite.getMinV(); }
        @Override public float v1() { return sprite.getMaxV(); }
    }

    private static final ShapeFill.Pixels PIXELS = new Pixels();

    private static final class Pixels implements ShapeFill.Pixels {
        @Override
        public boolean opaque(Object sprite, float u, float v) {
            return sprite == null || MeshShapes.opaque((TextureAtlasSprite) sprite, u, v);
        }

        // glass: the face of a machine's window, its clear pixels shown (MachineGlass)
        @Override
        public ModelSurfaceBase.Face surface(double[] p, float[] u, float[] v, Object sprite, boolean glass) {
            if (sprite == null) return FaceMasks.surface(p, new float[] {u[0], v[0], u[1], v[1], u[2], v[2]}, RenderedMesh.OPAQUE, glass);
            return FaceMasks.surface(p, u, v, new SpriteView((TextureAtlasSprite) sprite), glass);
        }
    }

    /** all the faces the block and its metadata are drawn with, joined to nothing */
    public static List<ShapeFill.Quad> quads(BlockStates.State state) {
        return BlockModels.quads(state);
    }

    // the block's collision boxes (whether its faces close them: ShapeFill.shell). A door's and a pane's go by what is
    // round them; any other's as it stands alone in an empty world, a whole cube when it cannot be asked so
    private static List<double[]> boxes(Placed at) {
        Block b = at.block();
        if (b instanceof BlockPane) return paneBoxes(at.around());
        if (BlockModels.door(b)) {
            b.setBlockBoundsBasedOnState(new BlockModels.Lone(at), 0, BlockModels.Y, 0);
            return List.of(new double[] {b.getBlockBoundsMinX(), b.getBlockBoundsMinY(), b.getBlockBoundsMinZ(), b.getBlockBoundsMaxX(), b.getBlockBoundsMaxY(),
                    b.getBlockBoundsMaxZ()});
        }
        List<AxisAlignedBB> boxes = StateWorld.boxes(BlockStates.state(at.number()));
        if (boxes == null) return List.of(new double[] {0, 0, 0, 1, 1, 1});
        List<double[]> out = new ArrayList<>();
        for (AxisAlignedBB a : boxes) out.add(new double[] {a.minX, a.minY, a.minZ, a.maxX, a.maxY, a.maxZ});
        return out;
    }

    // BlockPane.addCollisionBoxesToList: a bar from side to side each way, half a bar to a lone side, a cross joined to none
    static List<double[]> paneBoxes(int around) {
        boolean east = (around & 1) != 0, north = (around & 2) != 0, south = (around & 4) != 0, west = (around & 8) != 0;
        boolean alone = around == 0;
        List<double[]> out = new ArrayList<>(2);
        if (alone || east || west) out.add(new double[] {alone || west ? 0 : .5, 0, .4375, alone || east ? 1 : .5, 1, .5625});
        if (alone || north || south) out.add(new double[] {.4375, 0, alone || north ? 0 : .5, .5625, 1, alone || south ? 1 : .5});
        return out;
    }

    /** the sprite's pixel colour at atlas coordinates (u, v), ARGB (0 = not readable) */
    public static int color(TextureAtlasSprite sprite, float u, float v) {
        return SpritePixels.color(sprite, u, v);
    }

    /** the sprite's pixel at atlas coordinates (u, v) is shown */
    public static boolean opaque(TextureAtlasSprite sprite, float u, float v) {
        return SpritePixels.opaque(sprite, u, v);
    }
}
