package acup.gunfeel;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import org.jspecify.annotations.Nullable;

/**
 * Client: a bullet meets a block nobody listed as its model shows it. The shape is made from the block's model when a
 * bullet first comes to a block of that state, on the thread that asks, and kept by PassableClip. A clear pixel is a gap and the bullet flies on; on a face of glass (its texture is named so, or the pixel is tinted) it is a
 * pane. Left to their hitbox: full opaque blocks, glass (Materials), what a block entity's renderer draws a part of, and
 * models that take their faces from the block entity, but for a copycat's (clad), made for each cladding it is met in.
 */
final class ModelShapes {
    private ModelShapes() {
    }

    static void start() {
        PassableClip.drawnBy(ModelShapes::drawn);
        // Create is not there for the others
        //? if <26 {
        /*PassableClip.cladBy(ModelShapes::clad);
        *///?}
    }

    /** the models and their sprites are other ones now */
    static void forget() {
        load++;
        CLEAR.clear();
        LATER.clear();
        CLAD.clear();
        ASKED.clear();
        PassableClip.forgetDrawn();
    }

    // which load of the models it is: what the worker makes of an older one is dropped
    private static volatile int load;

    private static final Set<Block> FAILED = ConcurrentHashMap.newKeySet();

    static long @Nullable [] drawn(BlockState state) {
        try {
            if (!byModel(state)) return null;
            var quads = quads(state);
            return quads.size() <= AT_ONCE ? ShapeFill.drawn(quads, MeshShapes.hitbox(state), PIXELS) : later(state, quads);
        } catch (RuntimeException | LinkageError e) {
            // another mod's shape or model that wants its place in the world
            if (FAILED.add(state.getBlock())) GunFeel.LOGGER.warn("No bullet shape from the model of {}: its hitbox stays", state, e);
            return null;
        }
    }

    // a copycat's look: its state and what its parts are clad in
    private record Clad(BlockState state, List<BlockState> in) {
    }

    private static final Map<Clad, java.util.Optional<long[]>> CLAD = new ConcurrentHashMap<>();

    //? if <26 {
    /*// one of glass altogether keeps its hitbox, as glass does; a pane among its parts is a pane
    private static long @Nullable [] clad(net.minecraft.world.level.Level level, BlockPos pos, BlockState state) {
        List<BlockState> in = Cladding.all(level, pos, state);
        if (in == null) return null;
        var key = new Clad(state, in);
        var known = CLAD.get(key);
        if (known != null) return known.orElse(null);
        long[] shape = null;
        try {
            if (!in.stream().allMatch(s -> s.isAir() || BulletRules.material(s).material().glass())) {
                boolean soft = in.stream().allMatch(s -> s.isAir() || !glazed(s));
                shape = ShapeFill.drawn(quads(PlacedModel.alone(level, pos, state), !soft), MeshShapes.hitbox(state), PIXELS);
            }
        } catch (RuntimeException | LinkageError e) {
            if (FAILED.add(state.getBlock())) GunFeel.LOGGER.warn("No bullet shape from the model of {} clad in {}: its hitbox stays", state, in, e);
        }
        CLAD.put(key, java.util.Optional.ofNullable(shape));
        return shape;
    }
    *///?}

    // a model of so many faces is made within a millisecond or two, where the bullet flies; a bigger one (a statue, a
    // capsule: up to seconds) on a thread of its own, and till then its hitbox counts
    private static final int AT_ONCE = 400;
    private static final Map<BlockState, java.util.Optional<long[]>> LATER = new ConcurrentHashMap<>();
    private static final Set<BlockState> ASKED = ConcurrentHashMap.newKeySet();
    private static final java.util.concurrent.ExecutorService WORKER = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "ntm-gunfeel model shapes");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });

    private static long @Nullable [] later(BlockState state, List<ShapeFill.Quad> quads) {
        var made = LATER.get(state);
        if (made != null) return made.orElse(null);
        int of = load;
        if (ASKED.add(state)) WORKER.execute(() -> {
            long[] shape = null;
            try {
                shape = ShapeFill.drawn(quads, MeshShapes.hitbox(state), PIXELS);
            } catch (RuntimeException e) {
                GunFeel.LOGGER.warn("No bullet shape from the model of {}: its hitbox stays", state, e);
            }
            if (of != load) return;
            LATER.put(state, java.util.Optional.ofNullable(shape));
            if (shape != null) PassableClip.forgetDrawn();
        });
        return null;
    }

    // ---- for a dedicated server

    private static volatile boolean writing;

    /** every block's shape written down for a server (ModelShapesFile), on the worker; told: how it goes. False: at it already */
    static boolean write(java.util.function.BiConsumer<String, Object[]> told) {
        if (writing) return false;
        writing = true;
        WORKER.execute(() -> {
            try {
                var file = net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get().resolve(ModelShapesFile.FILE);
                var out = new ModelShapesFile.Maker();
                int blocks = BuiltInRegistries.BLOCK.size(), at = 0, said = 0;
                for (Block block : BuiltInRegistries.BLOCK) {
                    for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                        long[] shape = whole(state);
                        if (shape != null) out.add(PassableClip.key(state), shape);
                    }
                    int part = ++at * 4 / blocks;
                    if (part > said && part < 4) told.accept("commands.ntmgunfeel.shapes.going", new Object[] {25 * (said = part)});
                }
                out.write(file, ServerModelShapes.versions());
                told.accept("commands.ntmgunfeel.shapes.done", new Object[] {out.states(), java.nio.file.Files.size(file) / 1024, "config/" + ModelShapesFile.FILE});
            } catch (Exception | LinkageError e) {
                GunFeel.LOGGER.warn("Could not write the block shapes for a server", e);
                told.accept("commands.ntmgunfeel.shapes.failed", new Object[] {e.toString()});
            } finally {
                writing = false;
            }
        });
        return true;
    }

    private static long @Nullable [] whole(BlockState state) {
        try {
            return byModel(state) ? ShapeFill.drawn(quads(state), MeshShapes.hitbox(state), PIXELS) : null;
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    private static boolean byModel(BlockState state) {
        if (state.isAir() || state.getRenderShape() != RenderShape.MODEL || state.hasOffsetFunction()) return false;
        var box = state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        if (box.isEmpty() || state.canOcclude() && Block.isShapeFullBlock(box)) return false;
        var material = BulletRules.material(state).material();
        if (material.glass() || material == Materials.Material.NONE || Structures.taken(state)) return false;
        // the lectern's renderer draws its open book only
        return !state.hasBlockEntity() || state.is(net.minecraft.world.level.block.Blocks.LECTERN) || !rendered(state) && plain(state);
    }

    // a block entity's renderer draws some of the block: its model alone is not what one sees
    private static boolean rendered(BlockState state) {
        for (BlockEntityType<?> type : BuiltInRegistries.BLOCK_ENTITY_TYPE)
            if (type.isValid(state)) return Renderers.of(Minecraft.getInstance().getBlockEntityRenderDispatcher()).containsKey(type);
        return true;
    }

    // the dispatcher's renderers by type: it answers only for a block entity in the world
    private static final class Renderers {
        private static final java.lang.reflect.Field FIELD;

        static {
            try {
                FIELD = BlockEntityRenderDispatcher.class.getDeclaredField("renderers");
                FIELD.setAccessible(true);
            } catch (NoSuchFieldException e) {
                throw new IllegalStateException(e);
            }
        }

        static Map<?, ?> of(BlockEntityRenderDispatcher dispatcher) {
            try {
                return (Map<?, ?>) FIELD.get(dispatcher);
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    // the game's or NTM's own kind of model, which its state tells all of; another mod's may ask the block entity
    private static boolean plain(BlockState state) {
        //? if >=26 {
        Object model = Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(state);
        //?} else {
        /*Object model = Minecraft.getInstance().getBlockRenderer().getBlockModel(state);
        *///?}
        String name = model.getClass().getName();
        return name.startsWith("net.minecraft.") || name.startsWith("com.hbm.");
    }

    // a sprite as a face is drawn with it. tinted: in the translucent layer, where a half clear pixel shows as such;
    // window: its clear pixels are glass; wire: its shown ones are a wire mesh's
    private record Paint(TextureAtlasSprite sprite, boolean tinted, boolean window, boolean wire) {
    }

    private static List<ShapeFill.Quad> quads(BlockState state) {
        return quads(MeshShapes.quads(state), glazed(state));
    }

    // slime and honey are tinted and no glass
    private static boolean glazed(BlockState state) {
        return switch (BulletRules.material(state).material()) {
            case SOFT, SOIL -> false;
            default -> true;
        };
    }

    private static List<ShapeFill.Quad> quads(List<BakedQuad> quads, boolean glazed) {
        List<ShapeFill.Quad> bare = MeshShapes.bare(quads), out = new ArrayList<>(quads.size());
        for (int i = 0; i < quads.size(); i++) {
            var q = bare.get(i);
            var sprite = (TextureAtlasSprite) q.sprite();
            var name = sprite.contents().name();
            // the water in a cauldron stops no bullet here
            if (name.getPath().startsWith("block/water_")) continue;
            boolean machine = name.getNamespace().equals("hbm") && name.getPath().startsWith("block/models/");
            boolean window = (machine || WindowTextures.named(name.getPath())) && !MachineGlass.empty(texture(sprite));
            out.add(new ShapeFill.Quad(q.p(), q.u(), q.v(), new Paint(sprite, glazed && quads.get(i).materialInfo().layer() == ChunkSectionLayer.TRANSLUCENT, window, WireTextures.named(name.getPath()))));
        }
        return out;
    }

    private static String texture(TextureAtlasSprite sprite) {
        var name = sprite.contents().name();
        return name.getNamespace() + ":textures/" + name.getPath() + ".png";
    }

    // a pixel of the translucent layer at least so opaque is the thing itself, a fainter one glass
    private static final int SOLID = 200;

    private static int alpha(TextureAtlasSprite s, int x, int y) {
        float u = s.getU0() + (x + 0.5F) / s.contents().width() * (s.getU1() - s.getU0());
        float v = s.getV0() + (y + 0.5F) / s.contents().height() * (s.getV1() - s.getV0());
        return MeshShapes.color(s, u, v) >>> 24;
    }

    private static boolean shown(Paint paint, int x, int y) {
        return paint.tinted() ? alpha(paint.sprite(), x, y) >= SOLID : !MeshShapes.clear(paint.sprite().contents(), x, y);
    }

    private static boolean pane(Paint paint, int x, int y) {
        if (shown(paint, x, y)) return false;
        return paint.window() || paint.tinted() && alpha(paint.sprite(), x, y) > 0;
    }

    // which pixels of a sprite are not shown; empty: none (most sprites)
    private static final Map<Paint, java.util.BitSet> CLEAR = new ConcurrentHashMap<>();

    private static java.util.BitSet clear(Paint paint) {
        return CLEAR.computeIfAbsent(paint, p -> {
            int w = p.sprite().contents().width(), h = p.sprite().contents().height();
            var out = new java.util.BitSet();
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) if (!shown(p, x, y)) out.set(y * w + x);
            return out;
        });
    }

    private static final ShapeFill.Drawn PIXELS = new ShapeFill.Drawn() {
        @Override
        public boolean opaque(Object sprite, float u, float v) {
            var paint = (Paint) sprite;
            var s = paint.sprite();
            var clear = ModelShapes.clear(paint);
            if (clear.isEmpty()) return true;
            int w = s.contents().width(), h = s.contents().height();
            int x = Math.clamp((int) ((u - s.getU0()) / (s.getU1() - s.getU0()) * w), 0, w - 1);
            int y = Math.clamp((int) ((v - s.getV0()) / (s.getV1() - s.getV0()) * h), 0, h - 1);
            return !clear.get(y * w + x);
        }

        @Override
        public boolean clear(Object sprite, float[] u, float[] v) {
            var paint = (Paint) sprite;
            var s = paint.sprite();
            var clear = ModelShapes.clear(paint);
            if (clear.isEmpty()) return false;
            int w = s.contents().width(), h = s.contents().height();
            float u0 = 1, u1 = 0, v0 = 1, v1 = 0;
            for (int i = 0; i < u.length; i++) {
                float a = (u[i] - s.getU0()) / (s.getU1() - s.getU0()), b = (v[i] - s.getV0()) / (s.getV1() - s.getV0());
                u0 = Math.min(u0, a);
                u1 = Math.max(u1, a);
                v0 = Math.min(v0, b);
                v1 = Math.max(v1, b);
            }
            // a corner lies on a pixel's edge, or a rounding error off it
            int x0 = Math.clamp((int) Math.floor(u0 * w + 0.05), 0, w - 1), x1 = Math.clamp((int) Math.ceil(u1 * w - 0.05) - 1, x0, w - 1);
            int y0 = Math.clamp((int) Math.floor(v0 * h + 0.05), 0, h - 1), y1 = Math.clamp((int) Math.ceil(v1 * h - 0.05) - 1, y0, h - 1);
            for (int y = y0; y <= y1; y++) {
                int next = clear.nextSetBit(y * w + x0);
                if (next >= 0 && next <= y * w + x1) return true;
            }
            return false;
        }

        @Override
        public boolean window(Object sprite) {
            return ((Paint) sprite).window() || ((Paint) sprite).tinted();
        }

        @Override
        public ModelSurface.Face surface(double[] p, float[] u, float[] v, Object sprite, boolean glass) {
            var face = FaceMasks.surface(p, u, v, new View((Paint) sprite, glass), glass);
            // a sheet without a gap is no mesh, whatever its name
            return !glass && ((Paint) sprite).wire() && !ModelShapes.clear((Paint) sprite).isEmpty() ? face.asWire() : face;
        }
    };

    // the sprite as FaceMasks reads it: the pixels it takes for a face of glass are the panes, for any other the shown ones
    private record View(Paint paint, boolean glass) implements FaceMasks.Sprite {
        @Override public Object key() { return paint; }
        @Override public int width() { return paint.sprite().contents().width(); }
        @Override public int height() { return paint.sprite().contents().height(); }
        @Override public String texture() { return ModelShapes.texture(paint.sprite()); }
        @Override public boolean isTransparent(int x, int y) { return glass ? pane(paint, x, y) : !shown(paint, x, y); }
        @Override public float u0() { return paint.sprite().getU0(); }
        @Override public float u1() { return paint.sprite().getU1(); }
        @Override public float v0() { return paint.sprite().getV0(); }
        @Override public float v1() { return paint.sprite().getV1(); }
    }
}
