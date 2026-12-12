package acup.gunfeel.ai.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

import org.jspecify.annotations.Nullable;

import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelBox;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.model.PositionTextureVertex;
import net.minecraft.client.model.TexturedQuad;
import net.minecraft.client.renderer.Tessellator;

/**
 * The bots' model (26.2: BotModel): vanilla's biped, its 64 x 32 skin, with each arm and leg of two boxes. The upper
 * arm and the thigh are the vanilla limb cut at half its length (4 x 6 x 4); the forearm and the shin hang from them as
 * children, hinged on the limb's middle line, so a straight limb is vanilla's to the pixel and the skin is the same.
 * The forearm and the shin go on 2 px up into the part above them (inside it while straight, 0.01 px in from its
 * faces), filling the corner a bent joint opens on its outside.
 * <p>
 * 1.7.10: ModelRenderer draws its childModels in its own frame, and builds its display list at the first draw: the
 * split is made before it, when the renderer is made (MixinBotModel). Each limb keeps a box in its cubeList (arrows
 * stuck in the body pick one at random). The armour's models (ModelBiped(1) and (.5)) are cut the same way, grown as
 * they were.
 */
public final class BotModel {
    static final int TEX_W = 64, TEX_H = 32;
    static final int ARM_U = 40, ARM_V = 16, LEG_U = 0, LEG_V = 16;
    static final float HALF = 6F, OVERLAP = 2F, INSET = 0.01F;
    static final float ELBOW_X = 1F, ELBOW_Y = 4F, KNEE_Y = 6F;

    /** the forearms and shins made here, by their limb */
    private static final java.util.Map<ModelRenderer, ModelRenderer> LOWER = Collections.synchronizedMap(new WeakHashMap<>());
    /** each forearm's and shin's rest pivot on its limb (px): where it hangs straight */
    private static final java.util.Map<ModelRenderer, float[]> REST = Collections.synchronizedMap(new WeakHashMap<>());
    /** the models already cut */
    private static final Set<ModelBiped> SPLIT = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

    private BotModel() {}

    /** the forearm or the shin of a split limb, or null for any other part */
    public static @Nullable ModelRenderer lower(ModelRenderer limb) {
        return LOWER.get(limb);
    }

    /** a forearm's or shin's rest pivot on its limb (px), or null for a part not made here */
    public static float @Nullable [] rest(ModelRenderer lower) {
        return REST.get(lower);
    }

    /** The biped's arms and legs of two boxes ({@code grow}: the model's own, 0 for the body, 1 and .5 for armour). */
    public static void split(ModelBiped m, float grow) {
        if (!SPLIT.add(m)) return;
        limb(m, m.bipedRightArm, grow, true, false);
        limb(m, m.bipedLeftArm, grow, true, true);
        limb(m, m.bipedRightLeg, grow, false, false);
        limb(m, m.bipedLeftLeg, grow, false, true);
        // the parts' rest is the model as it stands now, before any pose
        ((BotPoseModel) m).gunfeel$setBotParts(BotPoseCache.Model.of(BotPoser.Parts.of(m)));
    }

    private static void limb(ModelBiped m, ModelRenderer limb, float grow, boolean arm, boolean left) {
        int u = arm ? ARM_U : LEG_U, v = arm ? ARM_V : LEG_V;
        // vanilla's boxes: the right arm from x -3, the left from -1 (mirrored), a leg from -2; the arm from y -2
        float x0 = arm ? (left ? -1F : -3F) : -2F, y0 = arm ? -2F : 0F;
        boolean armour = grow > 0F;
        limb.cubeList.clear();
        // the halves grown on their sides and their far end, not where they meet
        limb.cubeList.add(new Box(limb, u, v, x0, -2F, 4, 4, y0 - grow, y0 + HALF, (int) HALF, grow, left,
                armour ? ~(1 << Box.BOTTOM) : Box.ALL, -1, false));
        ModelRenderer lower = new ModelRenderer(m, 0, 0);
        // not one of the model's own boxes (arrows stuck in the body, which draw in a part's own frame alone)
        m.boxList.remove(lower);
        lower.textureWidth = limb.textureWidth;
        lower.textureHeight = limb.textureHeight;
        lower.mirror = left;
        // the lower half in its own frame, its top on the joint; its far end (the hand, the foot) vanilla's end
        lower.cubeList.add(new Box(lower, u, v + (int) HALF, -2F, -2F, 4, 4, 0F, HALF + grow, (int) HALF, grow, left,
                armour ? ~(1 << Box.TOP) : Box.ALL, v, false));
        // the overlap, inside the upper half and in from its faces; an armour piece's shows its last row alone
        lower.cubeList.add(new Box(lower, u, v + (int) (HALF - OVERLAP), -2F, -2F, 4, 4, -OVERLAP + INSET, -INSET,
                (int) OVERLAP, grow - INSET, left, armour ? ~((1 << Box.TOP) | (1 << Box.BOTTOM)) : Box.ALL, -1, armour));
        lower.setRotationPoint(arm ? (left ? ELBOW_X : -ELBOW_X) : 0F, arm ? ELBOW_Y : KNEE_Y, 0F);
        limb.addChild(lower);
        LOWER.put(limb, lower);
        REST.put(lower, new float[] {lower.rotationPointX, lower.rotationPointY, lower.rotationPointZ});
    }

    /**
     * A limb's box, w x h x d px on the skin, grown {@code grow} on its sides, from y {@code y1} to {@code y2} (its
     * ends placed by hand: not grown where the halves meet), drawn from the faces in {@code faces}. Sides as
     * 1.7.10's ModelBox lays them out; {@code endV} (when not -1) the skin's row the far end (the hand, the foot) is
     * taken from; {@code lastRow}: the sides show their last row alone, stretched.
     */
    static final class Box extends ModelBox {
        static final int EAST = 0, WEST = 1, TOP = 2, BOTTOM = 3, NORTH = 4, SOUTH = 5, ALL = 0x3F;
        private final TexturedQuad[] quads;

        Box(ModelRenderer r, int u, int v, float x, float z, int w, int d, float y1, float y2, int h, float grow, boolean mirror,
                int faces, int endV, boolean lastRow) {
            super(r, u, v, x, y1, z, w, Math.max(1, Math.round(y2 - y1)), d, 0F);
            float x1 = x - grow, x2 = x + w + grow, z1 = z - grow, z2 = z + d + grow;
            if (mirror) {
                float t = x2;
                x2 = x1;
                x1 = t;
            }
            PositionTextureVertex p0 = new PositionTextureVertex(x1, y1, z1, 0F, 0F), p1 = new PositionTextureVertex(x2, y1, z1, 0F, 8F),
                    p2 = new PositionTextureVertex(x2, y2, z1, 8F, 8F), p3 = new PositionTextureVertex(x1, y2, z1, 8F, 0F),
                    p4 = new PositionTextureVertex(x1, y1, z2, 0F, 0F), p5 = new PositionTextureVertex(x2, y1, z2, 0F, 8F),
                    p6 = new PositionTextureVertex(x2, y2, z2, 8F, 8F), p7 = new PositionTextureVertex(x1, y2, z2, 8F, 0F);
            float tw = r.textureWidth, th = r.textureHeight;
            // the sides' rows: all h of them, or the last alone
            int sv1 = lastRow ? v + d + h - 1 : v + d, sv2 = v + d + h;
            int ev = endV >= 0 ? endV : v;
            TexturedQuad[] all = {
                    new TexturedQuad(new PositionTextureVertex[] {p5, p1, p2, p6}, u + d + w, sv1, u + d + w + d, sv2, tw, th),
                    new TexturedQuad(new PositionTextureVertex[] {p0, p4, p7, p3}, u, sv1, u + d, sv2, tw, th),
                    new TexturedQuad(new PositionTextureVertex[] {p5, p4, p0, p1}, u + d, v, u + d + w, v + d, tw, th),
                    new TexturedQuad(new PositionTextureVertex[] {p2, p3, p7, p6}, u + d + w, ev + d, u + d + w + w, ev, tw, th),
                    new TexturedQuad(new PositionTextureVertex[] {p1, p0, p3, p2}, u + d, sv1, u + d + w, sv2, tw, th),
                    new TexturedQuad(new PositionTextureVertex[] {p4, p5, p6, p7}, u + d + w + d, sv1, u + d + w + d + w, sv2, tw, th) };
            List<TexturedQuad> out = new ArrayList<>(6);
            for (int i = 0; i < 6; i++) {
                if ((faces & (1 << i)) == 0) continue;
                if (mirror) all[i].flipFace();
                out.add(all[i]);
            }
            quads = out.toArray(new TexturedQuad[0]);
        }

        @Override
        public void render(Tessellator t, float scale) {
            for (TexturedQuad q : quads) q.draw(t, scale);
        }
    }
}
