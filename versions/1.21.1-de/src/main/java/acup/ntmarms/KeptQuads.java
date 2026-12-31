package acup.ntmarms;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntUnaryOperator;

import org.jspecify.annotations.Nullable;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;

/**
 * An item's quads as {@link KeptParts}: NTM's item models of many quads, each drawn whole. The game's ItemRenderer draws
 * most of them, NTM's ItemQuads some. Written as ever: a tinted model, one of another mod's or of a moving texture
 * (Sodium moves only those it is told of).
 */
public final class KeptQuads {
    // fewer quads than this are written as fast as they are kept
    private static final int FEW = 32;

    /** quads of a model one after another with one light (0: none) and one colour of their own, as a part's vertices */
    private record Lit(int light, int color, float[] src) {
    }

    /** a model's quads, in their order: of two in one place the later is seen; tints: the colours by index they ask for */
    private record Quads(List<Lit> lit, int[] tints) {
        boolean drawn(VertexConsumer to, PoseStack.Pose pose, int light, int overlay, IntUnaryOperator color) {
            for (int t : tints) if (color.applyAsInt(t) != -1) return false;
            if (!(to instanceof KeptParts.Buffer buffer)) return false;
            for (int i = 0; i < lit.size(); i++) {
                Lit part = lit.get(i);
                // the brighter of the two, of the blocks' light and of the sky's (IVertexConsumerExtension.applyBakedLighting)
                int its = Math.max(light & 0xFFFF, part.light & 0xFFFF) | Math.max(light >>> 16, part.light >>> 16) << 16;
                // the first one refused: all of them are; none is after it
                if (!buffer.ntmarms$part(part.src, PartMesh.SOURCE, part.src.length / PartMesh.SOURCE, pose, part.color, overlay, its, 1F, 1F, 0F, 0F)) return false;
            }
            return true;
        }
    }

    // what a model gave, by direction and with none, and what is kept of it (null: nothing)
    private record Model(List<List<BakedQuad>> given, @Nullable Quads quads) {
    }

    // what NTM's list held and its type; kept: null for nothing
    private record Listed(com.hbm.backport.client.blockmodel.BakedQuad[] given, @Nullable RenderType type, @Nullable Quads quads) {
    }

    private static final Map<BakedModel, Model> MODELS = new IdentityHashMap<>();
    // by their first quad: NTM fills a list of its own with the same quads each time
    private static final Map<Object, List<Listed>> LISTS = new IdentityHashMap<>();
    private static final Direction[] SIDES = Direction.values();
    private static final RandomSource RANDOM = RandomSource.create();

    private KeptQuads() {
    }

    /** more items than there are: some mod makes its models anew each time */
    static boolean many() {
        return MODELS.size() + LISTS.size() > 1 << 15;
    }

    static void clear() {
        MODELS.clear();
        LISTS.clear();
    }

    /** ItemRenderer's drawing of a model to a buffer: false when it is to be written */
    public static boolean model(BakedModel model, VertexConsumer to, PoseStack.Pose pose, int light, int overlay, IntUnaryOperator color) {
        if (!KeptParts.on || !(to instanceof KeptParts.Buffer buffer) || !buffer.ntmarms$takes()) return false;
        Model known = MODELS.get(model);
        if (known == null) MODELS.put(model, known = read(model));
        if (known.quads == null) return false;
        // the same quads as then: a model may make them by something it was told
        for (int i = 0; i <= SIDES.length; i++) if (!same(known.given.get(i), given(model, i))) return false;
        return known.quads.drawn(to, pose, light, overlay, color);
    }

    private static List<BakedQuad> given(BakedModel model, int side) {
        RANDOM.setSeed(42L);
        return model.getQuads(null, side < SIDES.length ? SIDES[side] : null, RANDOM);
    }

    private static boolean same(List<?> a, List<?> b) {
        if (a == b) return true;
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) if (a.get(i) != b.get(i)) return false;
        return true;
    }

    private static Model read(BakedModel model) {
        List<List<BakedQuad>> given = new ArrayList<>();
        List<BakedQuad> all = new ArrayList<>();
        for (int i = 0; i <= SIDES.length; i++) {
            given.add(given(model, i));
            all.addAll(given.getLast());
        }
        Quads quads = quads(all);
        return new Model(quads == null ? List.of() : given, quads);
    }

    /** NTM's drawing of an item's quads: false when they are to be written */
    public static boolean list(MultiBufferSource buffers, PoseStack.Pose pose, int light, int overlay, int[] tints, List<?> quads) {
        if (!KeptParts.on || quads.size() < FEW) return false;
        Listed known = null;
        var all = LISTS.computeIfAbsent(quads.getFirst(), q -> new ArrayList<>(1));
        for (Listed l : all) if (same(java.util.Arrays.asList(l.given), quads)) {
            known = l;
            break;
        }
        if (known == null) all.add(known = read(quads));
        return known.quads != null && KeptParts.takes(known.type)
                && known.quads.drawn(buffers.getBuffer(known.type), pose, light, overlay, t -> t < tints.length ? tints[t] : -1);
    }

    private static Listed read(List<?> list) {
        var given = new com.hbm.backport.client.blockmodel.BakedQuad[list.size()];
        List<BakedQuad> all = new ArrayList<>();
        RenderType type = null;
        boolean one = true;
        for (int i = 0; i < given.length; i++) {
            if (!(list.get(i) instanceof com.hbm.backport.client.blockmodel.BakedQuad quad)) {
                one = false;
                continue;
            }
            given[i] = quad;
            RenderType its = quad.materialInfo().itemRenderType();
            if (i == 0) type = its;
            one &= its != null && its == type;
            all.add(quad.toVanilla());
        }
        return new Listed(given, type, one ? quads(all) : null);
    }

    // the quads' vertices as VertexConsumer.putBulkData reads them: place 3, colour, texture 2, light, normal
    private static @Nullable Quads quads(List<BakedQuad> quads) {
        if (quads.size() < FEW) return null;
        List<Lit> lit = new ArrayList<>();
        var tints = new java.util.TreeSet<Integer>();
        TextureAtlasSprite sprite = null;
        boolean ours = false;
        int from = 0;
        for (int i = 0; i < quads.size(); i++) {
            BakedQuad quad = quads.get(i);
            int[] v = quad.getVertices(), before = quads.get(from).getVertices();
            if (v.length != 32) return null;
            if (quad.getSprite() != sprite) {
                sprite = quad.getSprite();
                String mod = sprite.contents().name().getNamespace();
                boolean its = mod.equals("hbm") || mod.equals("ntmarms");
                ours |= its;
                if (!its && !mod.equals("minecraft") || sprite.contents().getUniqueFrames().count() > 1) return null;
            }
            if (quad.isTinted()) tints.add(quad.getTintIndex());
            for (int a = 0; a < 32; a += 8) if (v[a + 3] != v[3] || v[a + 6] != v[6]) return null;
            if (v[3] != before[3] || v[6] != before[6]) {
                lit.add(lit(quads.subList(from, i)));
                from = i;
            }
        }
        lit.add(lit(quads.subList(from, quads.size())));
        // too few together to be worth it
        if (!ours || lit.size() * FEW > quads.size()) return null;
        return new Quads(lit, tints.stream().mapToInt(t -> t).toArray());
    }

    private static Lit lit(List<BakedQuad> quads) {
        int[] v = quads.getFirst().getVertices();
        int abgr = v[3];
        return new Lit(v[6], abgr & 0xFF00FF00 | abgr >>> 16 & 0xFF | (abgr & 0xFF) << 16, src(quads));
    }

    private static float[] src(List<BakedQuad> quads) {
        float[] src = new float[quads.size() * 4 * PartMesh.SOURCE];
        int o = 0;
        for (BakedQuad quad : quads) {
            int[] v = quad.getVertices();
            var face = quad.getDirection().getNormal();
            for (int a = 0; a < 32; a += 8, o += PartMesh.SOURCE) {
                src[o] = Float.intBitsToFloat(v[a]);
                src[o + 1] = Float.intBitsToFloat(v[a + 1]);
                src[o + 2] = Float.intBitsToFloat(v[a + 2]);
                src[o + 3] = Float.intBitsToFloat(v[a + 4]);
                src[o + 4] = Float.intBitsToFloat(v[a + 5]);
                int n = v[a + 7];
                boolean own = (n & 0xFFFFFF) != 0;
                src[o + 5] = own ? (byte) n / 127F : face.getX();
                src[o + 6] = own ? (byte) (n >> 8) / 127F : face.getY();
                src[o + 7] = own ? (byte) (n >> 16) / 127F : face.getZ();
            }
        }
        return src;
    }
}
