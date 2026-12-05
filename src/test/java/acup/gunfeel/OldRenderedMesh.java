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
// Frozen 8847645 oracle: only the mesh, pixel and sprite algorithms, never used by main.
final class OldRenderedMesh {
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

    // ---- block models bigger than their block (NTM machines: an OBJ model on the core block over the whole machine)

    private static final Map<net.minecraft.world.level.block.state.BlockState, AABB> REACH_OF = new java.util.IdentityHashMap<>();
    private static final AABB INSIDE = new AABB(0, 0, 0, 0, 0, 0);
    private static final int MODEL_REACH = 8;

    // the model's bounds in its block's space; INSIDE when it stays in the block
    private static AABB reachOf(net.minecraft.world.level.block.state.BlockState state) {
        return REACH_OF.computeIfAbsent(state, st -> {
            double x0 = 0, y0 = 0, z0 = 0, x1 = 1, y1 = 1, z1 = 1;
            for (BakedQuad q : MeshShapes.quads(st)) for (int i = 0; i < 4; i++) {
                var v = q.position(i);
                x0 = Math.min(x0, v.x()); y0 = Math.min(y0, v.y()); z0 = Math.min(z0, v.z());
                x1 = Math.max(x1, v.x()); y1 = Math.max(y1, v.y()); z1 = Math.max(z1, v.z());
            }
            boolean out = x0 < -1e-3 || y0 < -1e-3 || z0 < -1e-3 || x1 > 1 + 1e-3 || y1 > 1 + 1e-3 || z1 > 1 + 1e-3;
            return out ? new AABB(x0, y0, z0, x1, y1, z1) : INSIDE;
        });
    }

    // The block model triangles in the box: the models of the blocks in it (faces a neighbour hides left out, as the
    // game draws them), and those of blocks around whose model reaches out of their block into the box. reaches[0] is
    // set when one of the latter meets `cell`. The triangles of models that stay in their block go into `plain` too.
    public static List<Tri> models(ClientLevel level, AABB box, BlockPos own, AABB cell, boolean[] reaches, java.util.Set<Tri> plain) {
        List<Tri> out = new ArrayList<>();
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        int bx0 = Mth.floor(box.minX), bx1 = Mth.ceil(box.maxX) - 1, by0 = Mth.floor(box.minY), by1 = Mth.ceil(box.maxY) - 1;
        int bz0 = Mth.floor(box.minZ), bz1 = Mth.ceil(box.maxZ) - 1;
        int x0 = bx0 - MODEL_REACH, x1 = bx1 + MODEL_REACH;
        int y0 = Math.max(level.getMinY(), by0 - MODEL_REACH), y1 = Math.min(level.getMaxY(), by1 + MODEL_REACH);
        int z0 = bz0 - MODEL_REACH, z1 = bz1 + MODEL_REACH;
        List<BlockStateModelPart> parts = new ArrayList<>();
        List<Tri> made = new ArrayList<>();
        net.minecraft.util.RandomSource random = net.minecraft.util.RandomSource.create();
        // sections (16 cubed) with no model reaching out of its block are passed by for the blocks round the box
        Map<Long, Boolean> reaching = new HashMap<>();
        for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) {
            boolean near = x >= bx0 && x <= bx1 && y >= by0 && y <= by1 && z >= bz0 && z <= bz1;
            if (!near && !reaching.computeIfAbsent(net.minecraft.core.SectionPos.asLong(x >> 4, y >> 4, z >> 4), k -> sectionReaches(level, k))) continue;
            at.set(x, y, z);
            var st = level.getBlockState(at);
            if (st.getRenderShape() != net.minecraft.world.level.block.RenderShape.MODEL) continue;
            AABB r = reachOf(st);
            if (r == INSIDE && !near) continue;
            if (r != INSIDE && !r.move(x, y, z).intersects(box)) continue;
            // only what a bullet can hit (it goes by collision): no holes on grass, flowers, crops, torches
            if (r == INSIDE && st.getCollisionShape(level, at).isEmpty()) continue;
            BlockPos block = at.immutable();
            parts.clear();
            random.setSeed(st.getSeed(block));
            Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(st).collectParts(random, parts);
            for (BlockStateModelPart part : parts) {
                for (int side = 0; side <= 6; side++) {
                    Direction dir = side < 6 ? Direction.values()[side] : null;
                    if (dir != null && !net.minecraft.world.level.block.Block.shouldRenderFace(st, level.getBlockState(block.relative(dir)), dir)) continue;
                    for (BakedQuad q : part.getQuads(dir)) {
                        double[] p = new double[12];
                        float[] uv = new float[8];
                        for (int i = 0; i < 4; i++) {
                            p[i * 3] = x + q.position(i).x();
                            p[i * 3 + 1] = y + q.position(i).y();
                            p[i * 3 + 2] = z + q.position(i).z();
                            uv[i * 2] = UVPair.unpackU(q.packedUV(i));
                            uv[i * 2 + 1] = UVPair.unpackV(q.packedUV(i));
                        }
                        made.clear();
                        quad(made, p, uv, atlasSprite(q.materialInfo().sprite()), true, false, block);
                        for (int k = 0, n = made.size(); k < n; k++) {
                            Tri t = made.get(k);
                            Window win = windowOf(q.materialInfo().sprite(), t.uv());
                            if (win != null) made.add(new Tri(t.p(), t.uv(), win, t.oneSided(), t.moving(), t.anchor(), t.block()));
                        }
                        for (Tri t : made) {
                            if (r != INSIDE && !reaches[0] && t.meets(cell)) reaches[0] = true;
                            if (!t.meets(box)) continue;
                            out.add(t);
                            if (r == INSIDE) plain.add(t);
                        }
                    }
                }
            }
        }
        return out;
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

    private static void quad(List<Tri> out, double[] p, float[] uv, Tex tex, boolean cull, boolean moving) {
        quad(out, p, uv, tex, cull, moving, null);
    }

    private static void quad(List<Tri> out, double[] p, float[] uv, Tex tex, boolean cull, boolean moving, @Nullable BlockPos block) {
        out.add(new Tri(new double[] {p[0], p[1], p[2], p[3], p[4], p[5], p[6], p[7], p[8]}, new float[] {uv[0], uv[1], uv[2], uv[3], uv[4], uv[5]}, tex, cull, moving, null, block));
        out.add(new Tri(new double[] {p[0], p[1], p[2], p[6], p[7], p[8], p[9], p[10], p[11]}, new float[] {uv[0], uv[1], uv[4], uv[5], uv[6], uv[7]}, tex, cull, moving, null, block));
    }

    // collects the vertices a renderer writes (position, texture coordinates), then cuts them into triangles
    private static final class Capture implements VertexConsumer {
        private final PrimitiveTopology topology;
        private final Tex tex;
        private final boolean cull;
        private final BlockPos origin;
        private final List<Tri> out;
        private final @Nullable Anchor anchor;
        private float[] v = new float[5 * 64];
        // each vertex's alpha (0..255; 255 until the renderer gives a colour)
        private int[] alpha = new int[64];
        private int n;

        Capture(RenderType type, Tex tex, BlockPos origin, List<Tri> out) {
            this(type, tex, origin, out, null);
        }

        Capture(RenderType type, Tex tex, BlockPos origin, List<Tri> out, @Nullable Anchor anchor) {
            this.topology = type.primitiveTopology();
            this.tex = tex;
            this.cull = type.pipeline().isCull();
            this.origin = origin;
            this.out = out;
            this.anchor = anchor;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            if ((n + 1) * 5 > v.length) v = java.util.Arrays.copyOf(v, v.length * 2);
            if (n + 1 > alpha.length) alpha = java.util.Arrays.copyOf(alpha, alpha.length * 2);
            alpha[n] = 255;
            v[n * 5] = x;
            v[n * 5 + 1] = y;
            v[n * 5 + 2] = z;
            n++;
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float vv) {
            if (n > 0) {
                v[(n - 1) * 5 + 3] = u;
                v[(n - 1) * 5 + 4] = vv;
            }
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            if (n > 0) alpha[n - 1] = a & 255;
            return this;
        }

        @Override
        public VertexConsumer setColor(int color) {
            if (n > 0) alpha[n - 1] = color >>> 24;
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int vv) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int vv) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }

        @Override
        public VertexConsumer setLineWidth(float width) {
            return this;
        }

        private void tri(int a, int b, int c) {
            // drawn (almost) clear at every corner: light, not something there (the solar boiler's mirror beams,
            // alpha 1 %): bullets and holes go through it
            if (alpha[a] < CLEAR && alpha[b] < CLEAR && alpha[c] < CLEAR) {
                if (dropped != null) dropped.add(texName(tex) + " alpha " + alpha[a] + "/" + alpha[b] + "/" + alpha[c]);
                return;
            }
            double[] p = new double[9];
            float[] uv = new float[6];
            int[] idx = {a, b, c};
            for (int i = 0; i < 3; i++) {
                int k = idx[i] * 5;
                // in double: int + float adds in float, and a world number past 16 keeps a few bits of the model's
                // own (the same machine came out one step apart on two spots)
                p[i * 3] = origin.getX() + (double) v[k];
                p[i * 3 + 1] = origin.getY() + (double) v[k + 1];
                p[i * 3 + 2] = origin.getZ() + (double) v[k + 2];
                uv[i * 2] = v[k + 3];
                uv[i * 2 + 1] = v[k + 4];
            }
            out.add(new Tri(p, uv, tex, cull, true, anchor, null));
            // a machine's clear pixels are its windows: a second triangle, the same, showing only those as glass
            if (tex instanceof Image img && img.window != null && img.glassIn(uv)) out.add(new Tri(p, uv, img.window, cull, true, anchor, null));
        }

        void finish() {
            switch (topology) {
                case QUADS -> {
                    for (int i = 0; i + 3 < n; i += 4) {
                        tri(i, i + 1, i + 2);
                        tri(i, i + 2, i + 3);
                    }
                }
                case TRIANGLES -> {
                    for (int i = 0; i + 2 < n; i += 3) tri(i, i + 1, i + 2);
                }
                case TRIANGLE_STRIP -> {
                    for (int i = 0; i + 2 < n; i++) tri(i, i + 1, i + 2);
                }
                case TRIANGLE_FAN -> {
                    for (int i = 1; i + 1 < n; i++) tri(0, i, i + 1);
                }
                default -> {
                }
            }
        }
    }

    // a check (MachineGlassCheck) lists here the triangles dropped as light while it reads a renderer
    static @Nullable List<String> dropped;

    // ---- textures

    // (a texture may be read on the thread MeshShapes takes machines on, Staged.readTextures)
    private static final Map<Identifier, Tex> TEXTURES = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<TextureAtlasSprite, Tex> SPRITES = java.util.Collections.synchronizedMap(new java.util.IdentityHashMap<>());
    private static Field typeState, setupTextures;
    private static Method bindingLocation;
    private static boolean toldTextures;

    // a texture shows nothing below this alpha (the cutout shaders drop it)
    private static final int CLEAR = 26;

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
        if (tex instanceof Window win) return "window of " + texName(win.of);
        for (var e : TEXTURES.entrySet()) if (e.getValue() == tex) return e.getKey().toString();
        synchronized (SPRITES) {
            for (var e : SPRITES.entrySet()) if (e.getValue() == tex) return "sprite " + e.getKey().contents().name();
        }
        return tex.getClass().getSimpleName() + (tex.seeThrough() ? "(see-through)" : "");
    }

    private static Tex texOf(RenderType type) {
        Identifier loc = textureOf(type);
        if (loc == null) return OPAQUE;
        if (GLASS.contains(loc.toString())) return GLASS_TEX;
        return TEXTURES.computeIfAbsent(loc, OldRenderedMesh::load);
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

    // a texture of its own (not an atlas): its pixels, which show (alpha CLEAR and up); windowed: its clear pixels are
    // glass, drawn as the second triangle `window` (Capture.tri)
    static final class Image implements Tex {
        final int w, h;
        private final boolean[] shown;
        private final int[] argb;
        private final boolean clear;
        private final Mask mask, glassMask;
        final @Nullable Window window;

        Image(int w, int h, int[] argb, @Nullable String glass) {
            this.w = w;
            this.h = h;
            this.argb = argb;
            shown = new boolean[w * h];
            boolean any = false;
            for (int i = 0; i < w * h; i++) {
                shown[i] = (argb[i] >>> 24) >= CLEAR;
                any |= !shown[i];
            }
            clear = any;
            mask = new Mask(w, h, shown);
            // the window: clear pixels but those in the areas listed as empty
            boolean[] notGlass = shown;
            boolean anyGlass = any;
            java.util.function.BiPredicate<Float, Float> empty = null;
            if (glass != null && !MachineGlass.areas(glass).isEmpty()) {
                notGlass = new boolean[w * h];
                anyGlass = false;
                for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                    notGlass[y * w + x] = shown[y * w + x] || MachineGlass.emptyAt(glass, x, y);
                    anyGlass |= !notGlass[y * w + x];
                }
                empty = (u, v) -> MachineGlass.emptyAt(glass, Math.floorMod((int) Math.floor(u * w), w), Math.floorMod((int) Math.floor(v * h), h));
            }
            glassMask = notGlass == shown ? mask : new Mask(w, h, notGlass);
            window = glass != null && anyGlass ? new Window(this, empty) : null;
        }

        private int at(float u, float v) {
            int x = Math.floorMod((int) Math.floor(u * w), w), y = Math.floorMod((int) Math.floor(v * h), h);
            return y * w + x;
        }

        public boolean opaque(float u, float v) {
            return shown[at(u, v)];
        }

        public int color(float u, float v) {
            return argb[at(u, v)];
        }

        public boolean seeThrough() {
            return clear;
        }

        public double[] grid() {
            return new double[] {0, 1.0 / w, 0, 1.0 / h};
        }

        boolean shown(int x, int y) {
            return shown[Math.floorMod(y, h) * w + Math.floorMod(x, w)];
        }

        // a triangle with these texture coordinates covers a clear pixel (more than a sliver of one)
        boolean clearIn(float[] uv) {
            return mask.covers(uv);
        }

        // ... a clear pixel that is glass
        boolean glassIn(float[] uv) {
            return glassMask.covers(uv);
        }
    }

    // which pixels of a texture show, and the clear ones counted for MachineGlass.covers
    static final class Mask {
        final int w, h;
        private final boolean[] shown;
        // clear pixels in the rectangle from (0, 0) to (x, y), x and y not included ((w + 1) x (h + 1))
        private final int[] sum;
        private final Map<UvKey, Boolean> covers = new java.util.concurrent.ConcurrentHashMap<>();

        Mask(int w, int h, boolean[] shown) {
            this.w = w;
            this.h = h;
            this.shown = shown;
            sum = new int[(w + 1) * (h + 1)];
            for (int y = 0; y < h; y++) {
                int row = 0;
                for (int x = 0; x < w; x++) {
                    if (!shown[y * w + x]) row++;
                    sum[(y + 1) * (w + 1) + x + 1] = sum[y * (w + 1) + x + 1] + row;
                }
            }
        }

        // uv: the triangle's coordinates in this texture, 0..1
        boolean covers(float[] uv) {
            UvKey key = new UvKey(uv[0], uv[1], uv[2], uv[3], uv[4], uv[5]);
            Boolean had = covers.get(key);
            if (had != null) return had;
            boolean got = MachineGlass.covers(uv, w, h, shown, sum);
            if (covers.size() > 100_000) covers.clear();
            covers.put(key, got);
            return got;
        }
    }

    // ---- the windows of a machine's block model (NTM bakes a machine's body into the chunk: the chemical plant's
    // window is there, not in what its renderer draws): sprites of NTM's model textures, block/models/...

    // window: null when the texture is listed as really empty (its mask kept for GlassStand)
    // glassMask: its clear pixels but those in areas listed as empty
    private record SpriteWindow(Mask mask, Mask glassMask, @Nullable Window window) {
    }

    // (also read on the thread MeshShapes takes machines on)
    private static final Map<TextureAtlasSprite, java.util.Optional<SpriteWindow>> SPRITE_WINDOWS = new java.util.concurrent.ConcurrentHashMap<>();

    private static java.util.Optional<SpriteWindow> spriteWindow(TextureAtlasSprite sp) {
        return SPRITE_WINDOWS.computeIfAbsent(sp, k -> {
            Identifier name = sp.contents().name();
            if (!name.getNamespace().equals("hbm") || !name.getPath().startsWith("block/models/")) return java.util.Optional.empty();
            String texture = name.getNamespace() + ":textures/" + name.getPath() + ".png";
            boolean empty = MachineGlass.empty(texture);
            var c = sp.contents();
            boolean[] shown = new boolean[c.width() * c.height()];
            boolean any = false;
            for (int y = 0; y < c.height(); y++) for (int x = 0; x < c.width(); x++) {
                shown[y * c.width() + x] = !c.isTransparent(0, x, y);
                any |= !shown[y * c.width() + x];
            }
            if (!any) return java.util.Optional.empty();
            Mask mask = new Mask(c.width(), c.height(), shown);
            if (empty) return java.util.Optional.of(new SpriteWindow(mask, mask, null));
            if (MachineGlass.areas(texture).isEmpty()) return java.util.Optional.of(new SpriteWindow(mask, mask, new Window(atlasSprite(sp), null)));
            boolean[] notGlass = new boolean[shown.length];
            boolean anyGlass = false;
            for (int y = 0; y < c.height(); y++) for (int x = 0; x < c.width(); x++) {
                notGlass[y * c.width() + x] = shown[y * c.width() + x] || MachineGlass.emptyAt(texture, x, y);
                anyGlass |= !notGlass[y * c.width() + x];
            }
            float u0 = sp.getU0(), v0 = sp.getV0(), du = sp.getU1() - u0, dv = sp.getV1() - v0;
            int w = c.width(), h = c.height();
            Window win = anyGlass ? new Window(atlasSprite(sp), (u, v) -> MachineGlass.emptyAt(texture,
                    Math.clamp((int) Math.floor((u - u0) / du * w), 0, w - 1), Math.clamp((int) Math.floor((v - v0) / dv * h), 0, h - 1))) : null;
            return java.util.Optional.of(new SpriteWindow(mask, new Mask(w, h, notGlass), win));
        });
    }

    // the window over a triangle of a block model drawn with this sprite (atlas coordinates uv), or null: not an NTM
    // model texture, or no clear pixel under it
    public static @Nullable Window windowOf(TextureAtlasSprite sp, float[] uv) {
        var got = spriteWindow(sp);
        if (got.isEmpty() || got.get().window() == null) return null;
        float[] local = local(sp, uv);
        return local != null && got.get().glassMask().covers(local) ? got.get().window() : null;
    }

    private static float @Nullable [] local(TextureAtlasSprite sp, float[] uv) {
        float du = sp.getU1() - sp.getU0(), dv = sp.getV1() - sp.getV0();
        if (du == 0F || dv == 0F) return null;
        float[] local = new float[6];
        for (int i = 0; i < 3; i++) {
            local[2 * i] = (uv[2 * i] - sp.getU0()) / du;
            local[2 * i + 1] = (uv[2 * i + 1] - sp.getV0()) / dv;
        }
        return local;
    }

    // a triangle of a block model drawn with this NTM model sprite (atlas coordinates uv) covers one of its clear
    // pixels, whether they count as glass or as empty (GlassStand)
    static boolean clearUnder(TextureAtlasSprite sp, float[] uv) {
        var got = spriteWindow(sp);
        if (got.isEmpty()) return false;
        float[] local = local(sp, uv);
        return local != null && got.get().mask().covers(local);
    }

    // the sprite a block model triangle is drawn with (its Tex from atlasSprite), or null
    static @Nullable TextureAtlasSprite spriteOf(Tex tex) {
        for (var e : SPRITES.entrySet()) if (e.getValue() == tex) return e.getKey();
        return null;
    }

    private record UvKey(float u0, float v0, float u1, float v1, float u2, float v2) {
    }

    // a machine's windows: the clear pixels of its texture, as glass (the bullet pierces them as glass, holes stay)
    public static final class Window implements Tex {
        private final Tex of;
        // its clear pixels listed as empty (MachineGlass areas), or null: none
        private final java.util.function.@Nullable BiPredicate<Float, Float> empty;

        Window(Tex of, java.util.function.@Nullable BiPredicate<Float, Float> empty) {
            this.of = of;
            this.empty = empty;
        }

        public boolean opaque(float u, float v) {
            return !of.opaque(u, v) && (empty == null || !empty.test(u, v));
        }

        public boolean seeThrough() {
            return true;
        }

        public double[] grid() {
            return of.grid();
        }

        public boolean glass() {
            return true;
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
        return SPRITES.computeIfAbsent(sprite, sp -> {
            var c = sp.contents();
            boolean clear = false;
            for (int y = 0; y < c.height() && !clear; y++) for (int x = 0; x < c.width(); x++) if (c.isTransparent(0, x, y)) {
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
    private static final class AtlasTex implements Tex {
        private static Field byName;
        private final List<TextureAtlasSprite>[] grid;
        private static final int G = 32;

        @SuppressWarnings("unchecked")
        AtlasTex(TextureAtlas atlas) throws Exception {
            if (byName == null) {
                byName = TextureAtlas.class.getDeclaredField("texturesByName");
                byName.setAccessible(true);
            }
            grid = new List[G * G];
            for (TextureAtlasSprite sp : ((Map<Identifier, TextureAtlasSprite>) byName.get(atlas)).values()) {
                int x0 = cell(sp.getU0()), x1 = cell(sp.getU1()), y0 = cell(sp.getV0()), y1 = cell(sp.getV1());
                for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) {
                    if (grid[y * G + x] == null) grid[y * G + x] = new ArrayList<>();
                    grid[y * G + x].add(sp);
                }
            }
        }

        private static int cell(float f) {
            return Math.clamp((int) (f * G), 0, G - 1);
        }

        public boolean opaque(float u, float v) {
            List<TextureAtlasSprite> l = grid[cell(v) * G + cell(u)];
            if (l != null) for (TextureAtlasSprite sp : l) {
                if (u >= sp.getU0() && u <= sp.getU1() && v >= sp.getV0() && v <= sp.getV1()) return MeshShapes.opaque(sp, u, v);
            }
            return true;
        }

        public int color(float u, float v) {
            List<TextureAtlasSprite> l = grid[cell(v) * G + cell(u)];
            if (l != null) for (TextureAtlasSprite sp : l) {
                if (u >= sp.getU0() && u <= sp.getU1() && v >= sp.getV0() && v <= sp.getV1()) return MeshShapes.color(sp, u, v);
            }
            return 0;
        }

        public boolean seeThrough() {
            return true;
        }
    }

}
