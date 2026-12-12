package acup.gunfeel;

import java.util.BitSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

import com.hbm.main.ResourceManager;
import com.hbm.render.anim.HbmAnimations;
import com.hbm.render.item.weapon.sedna.ItemRenderWeaponBase;
import com.hbm.render.loader.HFRWavefrontObject;
import com.hbm.render.loader.S_GroupObject;

import acup.gunfeel.host.Hook;
import acup.gunfeel.host.HookPoint;
import acup.gunfeel.render.HandGl;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * Player arms holding the first-person NTM gun with both hands (26.2: Arms). The parts NTM draws of a gun's model give
 * its shape (GunGeometry), the hands sit on it (Grips) and follow it through NTM's animations: all that is core's
 * (ArmsFrame, ArmPoses). Here NTM's calls are read with GL's modelview at each, and the arms are drawn with the player's
 * skin.
 */
public final class Arms {
    static final Frame F = new Frame();

    static final class Frame extends ArmsFrame<Item, HFRWavefrontObject, GunGeometry> {
        @Override
        protected int groups(HFRWavefrontObject model) {
            return model.groupObjects.size();
        }

        @Override
        protected String groupName(HFRWavefrontObject model, int group) {
            return model.groupObjects.get(group).name;
        }

        @Override
        protected GunGeometry geometry(HFRWavefrontObject model, BitSet drawn, int variant) {
            return new GunGeometry(model, drawn, variant);
        }

        @Override
        protected HFRWavefrontObject model(GunGeometry geometry) {
            return geometry.model;
        }

        @Override
        protected boolean animating() {
            return HbmAnimations.getRelevantAnim(0) != null;
        }

        @Override
        protected String id(Item item) {
            return GunFeelClient.gunId(item);
        }
    }

    // each arm at rest, per gun variant: during animations the arm keeps this length and thickness
    private static final Map<GunGeometry, ArmRest[]> ARM_REST = new IdentityHashMap<>();
    private static boolean pistolHoldFrame;

    /**
     * A gun taken in hand for the first time plays its draw animation, and the arms would wait for it to end: that frame
     * the gun is first run through its renderer with the animations held still and nothing drawn, only to read its pose.
     */
    public static boolean measuring;

    /** /gunfeel armdebug: every frame, how each arm was placed, to the log ("[armdebug]") */
    public static boolean debugArms;

    private Arms() {
    }

    /** its rest pose not read yet (a few tries per gun) */
    public static boolean needsMeasure(Item held) {
        return F.needsMeasure(held);
    }

    /** the variant of the gun last drawn in hand */
    public static @Nullable GunGeometry geometry(Item item) {
        return F.geometry(item);
    }

    public static void begin(ItemStack stack) {
        pistolHoldFrame = false;
        ArmLayers.newFrame();
        F.begin(stack.getItem());
    }

    /** a standardAimingTransform call: only NTM's placing call sets it, a later one in the frame keeps it */
    public static void pistolHoldFrame(boolean placing, boolean placed) {
        if (placing) pistolHoldFrame = placed;
    }

    /** before NTM's setupFirstPerson: camera-fixed, +X left, +Y up, +Z forward */
    public static void cameraFrame() {
        F.cameraFrame(HandGl.pose());
    }

    /** the gun's frame after aiming, before the model kick */
    public static void aimFrame() {
        F.aimFrame(HandGl.pose());
    }

    /** the gun's frame after the kick, right before NTM draws the model */
    public static void gunFrame() {
        F.gunFrame(HandGl.pose());
    }

    // ---- the parts NTM draws

    /** renderAll, renderOnly and renderPart, renderAllExcept */
    public static final int ALL = 0, ONLY = 1, EXCEPT = 2;

    // Drawn with the gun but not the gun, which 26.2 draws past its hooked model calls: here they would count as its
    // shape. A model with no names is left out as a whole.
    private record Side(Object model, String... names) {
    }

    private static Side @Nullable [] sides;

    /**
     * NTM 1.7.10 draws several groups in one call, each a part (26.2: a call a part), all with the matrix of the call, in
     * the model's order: renderOnly a group once for each time it is named.
     */
    public static void parts(@Nullable HFRWavefrontObject model, int mode, String... names) {
        if (model == null) return;
        Side side = side(model);
        if (side != null && side.names.length == 0) return;
        Matrix4f pose = null;
        List<S_GroupObject> groups = model.groupObjects;
        for (int p = 0; p < groups.size(); p++) {
            String n = groups.get(p).name;
            int named = count(names, n);
            int times = mode == ALL ? 1 : mode == ONLY ? named : named > 0 ? 0 : 1;
            if (times == 0 || side != null && count(side.names, n) > 0) continue;
            if (pose == null) pose = HandGl.pose();
            for (int t = 0; t < times; t++) F.part(pose, model, p);
        }
    }

    private static int count(String[] names, String n) {
        int c = 0;
        for (String s : names) if (n.equalsIgnoreCase(s)) c++;
        return c;
    }

    private static @Nullable Side side(HFRWavefrontObject model) {
        if (sides == null) sides = new Side[] {
                new Side(source(ResourceManager.whiskey)), // Sexy's bottle
                new Side(source(ResourceManager.n_i_4_n_i), "Coin1", "Coin2", "Coin3", "Coin4"),
                new Side(source(ResourceManager.spas_12), "Shell", "ShellFore"),
                new Side(source(ResourceManager.mas36), "Bullets")};
        for (Side s : sides) if (s.model == model) return s;
        return null;
    }

    /** the OBJ model a drawn one was made from (NTM draws most of its guns from buffers); itself when it is one */
    public static @Nullable HFRWavefrontObject source(Object drawn) {
        return drawn instanceof HFRWavefrontObject o ? o : HFRWavefrontObject.allVBOs.get(drawn);
    }

    /** pivot (right-hand grip) and gun length in the gun frame, for the model kick */
    public static float kickFrame(Item held, Vector3f pivot) {
        return F.kickFrame(held, pivot);
    }

    // ---- the arms

    @Hook(HookPoint.ARMS_DRAW)
    public static void end(ItemStack stack, boolean drawArms) {
        if (F.end(measuring) && drawArms && F.haveCamera && Config.arms) draw(stack);
    }

    private static void draw(ItemStack stack) {
        EntityClientPlayerMP player = Minecraft.getMinecraft().thePlayer;
        if (player == null || player.isInvisible()) return;
        float aimWeight = PistolHold.curve(GunFeelClient.aiming(ItemRenderWeaponBase.interp));
        Item held = F.item;
        float[][] grip = F.grips(held);
        boolean slim = PlayerSkins.slim(player);
        boolean atRest = HbmAnimations.getRelevantAnim(0) == null && ModelRecoil.idle();
        GunGeometry geometry = F.geometry;
        ArmPoses.GunRest gr = F.GUN_REST.computeIfAbsent(geometry, k -> new ArmPoses.GunRest());
        if (!ArmPoses.begin(F.CAMERA, F.AIMED, F.BODY, F.FOLLOW, F.HAVE_FOLLOW, F.FROM_ALIGNED, gr, geometry, geometry.toAligned,
                h -> F.profiles(held)[h], Arms::partPose, grip, slim, aimWeight, atRest, pistolHoldFrame, debugArms)) return;
        ArmRest[] rests = ARM_REST.computeIfAbsent(geometry, k -> new ArmRest[] {new ArmRest(), new ArmRest()});
        Minecraft.getMinecraft().getTextureManager().bindTexture(player.getLocationSkin());
        boolean square = PlayerSkins.square();
        PlayerSkins.say(square, slim);
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE), blend = GL11.glIsEnabled(GL11.GL_BLEND), normalize = GL11.glIsEnabled(GL11.GL_NORMALIZE),
                texture = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
        int src = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB), dst = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
        // 26.2's entityTranslucent: blended, both sides; the arm is stretched unevenly, so normals are renormalized
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glEnable(GL11.GL_NORMALIZE);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glColor4f(1F, 1F, 1F, 1F);
        GL11.glPushMatrix();
        try {
            for (int i = 0; i < 2; i++) {
                boolean right = i == 0;
                int placed = ArmPoses.hand(i, rests[i]);
                if (placed == ArmPoses.HIDDEN) {
                    Wiring.checks().armBranch(right, "hidden");
                    if (TestLog.frames()) TestLog.c(-1, "arm_hidden", "right", right, "anim", NtmAnims.type(0), "t", ArmTimeline.animMillis());
                    if (debugArms) GunFeel.LOGGER.info("[armdebug] {} {} t={} hidden", right ? "R" : "L", NtmAnims.type(0), ArmScreenMath.fmt(ArmTimeline.animMillis()));
                } else if (placed == ArmPoses.DRAWN) {
                    arm(ArmPoses.out, ArmPoses.outCrop, right, slim, square, stack.getItem());
                }
            }
        } finally {
            GL11.glPopMatrix();
            GL11.glBlendFunc(src, dst);
            if (!normalize) GL11.glDisable(GL11.GL_NORMALIZE);
            if (!blend) GL11.glDisable(GL11.GL_BLEND);
            if (!texture) GL11.glDisable(GL11.GL_TEXTURE_2D);
            if (cull) GL11.glEnable(GL11.GL_CULL_FACE);
        }
    }

    // the part's pose this frame (in the gun's aligned frame), or null when it was not drawn
    private static Matrix4f partPose(String name, int nth) {
        return F.partPose(name, nth);
    }

    private static void arm(Matrix4f m, int crop, boolean right, boolean slim, boolean square, Item held) {
        ArmPoses.finish(m, crop, right, slim, held);
        m = ArmPoses.out;
        crop = ArmPoses.outCrop;
        String branch = ArmScreenMath.branchName(ArmPoses.branch);
        Wiring.checks().armBranch(right, branch);
        if (TestLog.frames()) {
            HbmAnimations.Animation playing = HbmAnimations.getRelevantAnim(0);
            Vector3f contact = ArmPoses.pathContact[right ? 0 : 1];
            Matrix4f inCamera = ArmScreenMath.inCamera(F.CAMERA, m);
            Vector3f grip = ArmScreenMath.grip(right, slim, contact);
            Vector3f axis = ArmScreenMath.axis(right, slim);
            Vector3f wrist = ArmScreenMath.wrist(inCamera, axis);
            Vector3f elbow = ArmScreenMath.elbow(inCamera, axis, crop);
            TestLog.c(-1, "arm", "right", right, "anim", playing == null ? "none" : NtmAnims.type(0),
                    "t", playing == null ? -1L : NtmAnims.now() - playing.startMillis, "crop", crop, "slim", slim,
                    "branch", branch, "contact", new Vector3f(contact),
                    "grip", inCamera.transformPosition(grip), "wrist", wrist, "elbow", elbow, "m", inCamera);
        }
        if (debugArms) {
            GunFeel.LOGGER.info("[armdebug] {} {} t={} {} | {} | origin={} up={} crop={}", right ? "R" : "L",
                    HbmAnimations.getRelevantAnim(0) == null ? "-" : NtmAnims.type(0), ArmScreenMath.fmt(ArmTimeline.animMillis()), ArmPoses.branch,
                    right ? "" : ArmPoses.branchNote, ArmScreenMath.fmt(m.transformPosition(new Vector3f())),
                    ArmScreenMath.fmt(m.transformDirection(new Vector3f(0F, 1F, 0F))), crop);
            ArmPoses.branchNote = "";
        }
        HandGl.load(m);
        ArmBox box = ArmBox.cut(right, slim, crop);
        GL11.glTranslatef(box.offsetX() / 16F, box.offsetY() / 16F, box.offsetZ() / 16F);
        GL11.glScalef(1F / 16F, 1F / 16F, 1F / 16F);
        if (square) {
            box(box.arm(), false);
            if (!Boolean.FALSE.equals(ArmLayers.sleeve(right))) box(box.sleeve(), false);
        } else {
            // a 64 x 32 skin has the right arm only, the left one is it mirrored, and no sleeves (ModelBiped)
            ArmBox.Box a = box.arm();
            ArmBox.Box r = ArmBox.cut(true, slim, crop).arm();
            box(new ArmBox.Box(a.x0(), a.y0(), a.z0(), a.w(), a.n(), a.depth(), r.u(), r.v(), r.capV(), 0F, 64F, 32F), !right);
        }
        // what is worn on it, in the same frame; the skin is bound again after
        ArmLayers.submit(m, right, crop);
    }

    // a ModelBox of the arm's hand end, in pixels: the sides' texture from its end, the caps' from their usual place
    private static void box(ArmBox.Box b, boolean mirror) {
        float g = b.grow(), xa = b.x0() - g, xb = b.x0() + b.w() + g, ya = b.y0() - g, yb = b.y0() + b.n() + g, za = b.z0() - g, zb = b.z0() + b.depth() + g;
        if (mirror) {
            float t = xa;
            xa = xb;
            xb = t;
        }
        float u = b.u(), v = b.v(), cap = b.capV(), w = b.w(), d = b.depth(), n = b.n();
        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        float out = mirror ? -1F : 1F;
        // each face's corners as TexturedQuad's: at (u2, v1), (u1, v1), (u1, v2), (u2, v2)
        face(t, b, out, 0, 0, u + d + w, v + d, u + d + w + d, v + d + n, xb, ya, zb, xb, ya, za, xb, yb, za, xb, yb, zb);
        face(t, b, -out, 0, 0, u, v + d, u + d, v + d + n, xa, ya, za, xa, ya, zb, xa, yb, zb, xa, yb, za);
        face(t, b, 0, -1, 0, u + d, cap, u + d + w, cap + d, xb, ya, zb, xa, ya, zb, xa, ya, za, xb, ya, za);
        face(t, b, 0, 1, 0, u + d + w, cap + d, u + d + w + w, cap, xb, yb, za, xa, yb, za, xa, yb, zb, xb, yb, zb);
        face(t, b, 0, 0, -1, u + d, v + d, u + d + w, v + d + n, xb, ya, za, xa, ya, za, xa, yb, za, xb, yb, za);
        face(t, b, 0, 0, 1, u + d + w + d, v + d, u + d + w + d + w, v + d + n, xa, ya, zb, xb, ya, zb, xb, yb, zb, xa, yb, zb);
        t.draw();
    }

    private static void face(Tessellator t, ArmBox.Box b, float nx, float ny, float nz, float u1, float v1, float u2, float v2, float... c) {
        float tw = b.textureW(), th = b.textureH();
        t.setNormal(nx, ny, nz);
        t.addVertexWithUV(c[0], c[1], c[2], u2 / tw, v1 / th);
        t.addVertexWithUV(c[3], c[4], c[5], u1 / tw, v1 / th);
        t.addVertexWithUV(c[6], c[7], c[8], u1 / tw, v2 / th);
        t.addVertexWithUV(c[9], c[10], c[11], u2 / tw, v2 / th);
    }
}
