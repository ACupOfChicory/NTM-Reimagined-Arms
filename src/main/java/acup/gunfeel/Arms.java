package acup.gunfeel;

import java.util.BitSet;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.render.loader.HFRWavefrontObject;
import com.hbm.render.item.weapon.sedna.WeaponItemRenderer;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelPart;
//? if >=26
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import acup.gunfeel.host.Hook;
import acup.gunfeel.host.HookPoint;

// Player arms holding the first-person NTM gun with both hands.
// The first model NTM submits for a gun is its body; the parts it draws give the gun's shape
// (GunGeometry). Hands sit on that shape (Grips), follow the body through NTM's animations, and the
// arms are the player's skinned arms reaching back from the hands along directions fixed to the camera. Arm
// orientation is built against the camera's up axis so arms don't twist when the view turns.
public final class Arms {
    // the frame's capture and where the gun and grips are: core's ArmsFrame on NTM's models
    static final Frame F = new Frame();

    static final class Frame extends ArmsFrame<Item, HFRWavefrontObject, GunGeometry> {
        @Override
        protected int groups(HFRWavefrontObject model) {
            return model.groups.length;
        }

        @Override
        protected String groupName(HFRWavefrontObject model, int group) {
            return model.groups[group].name;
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
            return NtmClient.playing();
        }

        @Override
        protected String id(Item item) {
            return BuiltInRegistries.ITEM.getKey(item).toString();
        }
    }

    // each arm at rest, per gun variant: during animations the arm keeps this length and thickness
    private static final Map<GunGeometry, ArmRest[]> ARM_REST = new IdentityHashMap<>();
    private static boolean pistolHoldFrame;

    private Arms() {
    }

    // A gun's rest pose is read while no animation moves it. Taken in hand for the first time it plays its draw
    // animation, so the arms would wait for it to end: that frame the gun is first run through its renderer with
    // the animations held still and drawn nowhere (measuring), only to read the pose.
    public static boolean measuring;
    public static final net.minecraft.client.renderer.SubmitNodeCollector NOWHERE = (net.minecraft.client.renderer.SubmitNodeCollector)
            java.lang.reflect.Proxy.newProxyInstance(Arms.class.getClassLoader(), new Class<?>[] {net.minecraft.client.renderer.SubmitNodeCollector.class},
                    (proxy, m, args) -> {
                        Class<?> t = m.getReturnType();
                        if (t.isInstance(proxy)) return proxy;
                        if (m.getDeclaringClass() == Object.class) {
                            return switch (m.getName()) {
                                case "hashCode" -> System.identityHashCode(proxy);
                                case "equals" -> proxy == args[0];
                                default -> "Arms.NOWHERE";
                            };
                        }
                        if (t == boolean.class) return false;
                        if (t == int.class) return 0;
                        if (t == long.class) return 0L;
                        if (t == float.class) return 0F;
                        if (t == double.class) return 0.0;
                        return null;
                    });

    // The gun run through its renderer the same way with its animation at the first moment (start): where the hands' own
    // way begins, for an animation whose first frame came late.
    public static boolean starting;
    private static boolean startPlaced;

    /** The gun is only run through its renderer, drawn nowhere: the frame's own pass comes after. */
    public static boolean aside() {
        return measuring || starting;
    }

    /** The frame about to draw this gun is the first of an animation begun before it (ArmPoses.asksStart). */
    public static boolean asksStart(Item drawn) {
        var player = Minecraft.getInstance().player;
        return player != null && player.getMainHandItem().getItem() == drawn && ArmPoses.asksStart(drawn);
    }

    /** pass: this gun through its renderer (starting). */
    public static void start(Runnable pass) {
        ArmPoses.start(slim(), () -> {
            startPlaced = false;
            starting = true;
            try {
                pass.run();
            } finally {
                starting = false;
            }
            return startPlaced;
        });
    }

    // its rest pose not read yet (a few tries per gun: one whose pose cannot be read is not run twice every frame)
    public static boolean needsMeasure(Item held) {
        return F.needsMeasure(held);
    }

    // the variant of the gun last drawn in hand
    public static GunGeometry geometry(Item item) {
        return F.geometry(item);
    }

    public static void begin(ItemStack stack) {
        resetPistolHoldFrame();
        F.begin(stack.getItem());
        ArmLayers.newFrame();
    }

    static void resetPistolHoldFrame() {
        pistolHoldFrame = false;
    }

    // a standardAimingTransform call: only NTM's placing call sets it, a later one in the frame (the heavy
    // revolver's kick) keeps what the placing call set
    public static void pistolHoldFrame(boolean placing, boolean placed) {
        if (placing) pistolHoldFrame = placed;
    }

    static boolean pistolHoldFrame() {
        return pistolHoldFrame;
    }

    // frame before NTM's setupFirstPerson: camera-fixed, +X left, +Y up, +Z forward
    public static void cameraFrame(PoseStack pose) {
        F.cameraFrame(pose.last().pose());
    }

    // gun frame after aiming, before the model kick
    public static void aimFrame(PoseStack pose) {
        F.aimFrame(pose.last().pose());
    }

    // gun frame after the kick, right before NTM draws the model
    public static void gunFrame(PoseStack pose) {
        F.gunFrame(pose.last().pose());
    }

    // the stand (ScopeSmokeStand): the gun's origin as drawn last, in the camera's frame and in the pose's own
    static Vector3f[] standGun() {
        return F.standGun();
    }

    public static void part(PoseStack pose, HFRWavefrontObject model, int part) {
        F.part(pose.last().pose(), model, part);
    }

    // the right-hand grip as drawn this frame, in the pose stack's space (after end())
    public static boolean rightGripRendered(Item held, Vector3f out) {
        return F.rightGripRendered(held, out);
    }

    // the gun's two ends along its length as placed this frame without the model kick, in the pose stack's space
    public static boolean gunEndsAimed(Item held, Vector3f back, Vector3f front) {
        return F.gunEndsAimed(held, back, front);
    }

    // the corners of the gun's cloud of vertices (GunGeometry.extremes) as placed this frame without the model kick, in
    // the pose stack's space; null while the gun is not known yet
    public static Vector3f[] gunExtremesAimed(Item held) {
        return F.gunExtremesAimed(held);
    }

    // the middle of the gun's cloud of vertices (their mean across, halfway along) as placed this frame without the
    // model kick, in the pose stack's space
    public static boolean gunMiddleAimed(Item held, Vector3f out) {
        return F.gunMiddleAimed(held, out);
    }

    // the same as drawn this frame
    public static boolean gunMiddleRendered(Item held, Vector3f out) {
        return F.gunMiddleRendered(held, out);
    }

    // the gun's two ends along its length (model z min / max) as drawn this frame, in the pose stack's space
    public static boolean gunEndsRendered(Item held, Vector3f back, Vector3f front) {
        return F.gunEndsRendered(held, back, front);
    }

    // pivot (right-hand grip) and gun length in the gun frame, for the model kick
    public static float kickFrame(Item held, Vector3f pivot) {
        return F.kickFrame(held, pivot);
    }

    @Hook(HookPoint.ARMS_DRAW)
    public static void end(ItemStack stack, SubmitNodeCollector collector, int light, boolean drawArms) {
        if (!F.end(measuring)) return;
        if (starting) startPlaced = F.haveCamera && place(slim(), false);
        else if (drawArms && F.haveCamera && Config.arms) draw(collector, light);
    }

    public static boolean slim() {
        var player = Minecraft.getInstance().player;
        //? if >=26 {
        return player != null && player.getSkin().model() == PlayerModelType.SLIM;
        //?} else {
        /*return player != null && player.getSkin().model() == net.minecraft.client.resources.PlayerSkin.Model.SLIM;
        *///?}
    }

    // the arms' frame: where the gun, its parts and its grips are now
    private static boolean place(boolean slim, boolean atRest) {
        GunGeometry geometry = F.geometry;
        Item held = F.item;
        return ArmPoses.begin(F.CAMERA, F.AIMED, F.BODY, F.FOLLOW, F.HAVE_FOLLOW, F.FROM_ALIGNED,
                F.GUN_REST.computeIfAbsent(geometry, k -> new ArmPoses.GunRest()), geometry, geometry.toAligned,
                h -> F.profiles(held)[h], Arms::partPose, F.grips(held), slim, PistolHold.curve(NtmClient.aim(NtmClient.partial())), atRest,
                pistolHoldFrame, debugArms);
    }

    private static void draw(SubmitNodeCollector collector, int light) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || player.isInvisible()) return;
        //? if >=26 {
        Identifier skin = player.getSkin().body().texturePath();
        //?} else {
        /*Identifier skin = player.getSkin().texture();
        *///?}
        boolean slim = slim();
        if (!place(slim, !NtmClient.playing() && ModelRecoil.idle())) return;
        if (TestLog.frames()) F.trace();
        ArmRest[] rests = ARM_REST.computeIfAbsent(F.geometry, k -> new ArmRest[] {new ArmRest(), new ArmRest()});
        for (int i = 0; i < 2; i++) {
            boolean right = i == 0;
            ModelPart[] parts = CUT.computeIfAbsent((right ? 1000 : 0) + (slim ? 100 : 0) + 12,
                    k -> cutArm(right, slim, 12));
            ModelPart arm = parts[0];
            ModelPart sleeve = parts[1];
            boolean sleeveShown = player.isModelPartShown(right ? PlayerModelPart.RIGHT_SLEEVE : PlayerModelPart.LEFT_SLEEVE);
            int placed = ArmPoses.hand(i, rests[i]);
            if (placed == ArmPoses.HIDDEN) {
                Wiring.checks().armBranch(right, "hidden");
                if (TestLog.frames()) TestLog.c(-1, "arm_hidden", "right", right, "anim", ArmTimeline.ANIM.type(), "t", ArmTimeline.animMillis());
                if (debugArms) GunFeel.LOGGER.info("[armdebug] {} {} t={} hidden", right ? "R" : "L", ArmTimeline.ANIM.type(), fmt(ArmTimeline.animMillis()));
                continue;
            }
            if (placed == ArmPoses.DRAWN) submit(collector, light, arm, skin, ArmPoses.out, ArmPoses.outCrop, right, slim, sleeveShown, sleeve);
        }
    }

    // /gunfeel armdebug: every frame, how each arm was placed, to the log ("[armdebug]")
    public static boolean debugArms;

    private static String branchName() { return ArmScreenMath.branchName(ArmPoses.branch); }
    private static String fmt(float v) { return ArmScreenMath.fmt(v); }
    private static String fmt(Vector3f v) { return ArmScreenMath.fmt(v); }

    // the arm editor: the parts of the model drawn last
    static List<String> editorParts() {
        return F.editorParts();
    }

    // the arm editor: the part was drawn in the last frame (a path key on it moves the hand); no frame yet = drawn
    static boolean editorPartDrawn(String name, int nth) {
        return F.editorPartDrawn(name, nth);
    }

    // the part's pose this frame (in the gun's aligned frame), or null when it was not drawn (a static reference for
    // ArmPoses: no object a frame)
    private static Matrix4f partPose(String name, int nth) {
        return F.partPose(name, nth);
    }

    private static String onScreen(Matrix4f m, int crop, boolean right, boolean slim) {
        var mc = Minecraft.getInstance();
        float fov = com.hbm.render.item.weapon.sedna.WeaponItemRenderer.adjustHudFov(70F);
        float aspect = (float) mc.getWindow().getWidth() / Math.max(1, mc.getWindow().getHeight());
        return ArmScreenMath.onScreen(m, crop, right, slim, fov, aspect, com.mojang.blaze3d.systems.RenderSystem.getModelViewStack());
    }

    private static void submit(SubmitNodeCollector collector, int light, ModelPart arm, Identifier skin, Matrix4f m,
            int crop, boolean right, boolean slim, boolean sleeveShown, ModelPart sleeve) {
        int hand = right ? 0 : 1;
        var holder = Minecraft.getInstance().player;
        ArmPoses.finish(m, crop, right, slim, holder == null ? null : holder.getMainHandItem().getItem());
        m = ArmPoses.out;
        crop = ArmPoses.outCrop;
        final int shown = crop;
        Wiring.checks().armBranch(right, branchName());
        if (TestLog.frames()) {
            boolean playing = NtmClient.playing();
            Matrix4f inCamera = ArmScreenMath.inCamera(F.CAMERA, m);
            Vector3f grip = ArmScreenMath.grip(right, slim, ArmPoses.pathContact[hand]);
            Vector3f axis = ArmScreenMath.axis(right, slim);
            Vector3f wrist = ArmScreenMath.wrist(inCamera, axis);
            Vector3f elbow = ArmScreenMath.elbow(inCamera, axis, crop);
            TestLog.c(-1, "arm", "right", right, "anim", !playing ? "none" : ArmTimeline.ANIM.type(),
                    "t", !playing ? -1L : (long) ArmTimeline.animMillis(), "crop", crop, "slim", slim,
                    "branch", branchName(), "contact", new Vector3f(ArmPoses.pathContact[hand]),
                    "grip", inCamera.transformPosition(grip), "wrist", wrist, "elbow", elbow, "m", inCamera);
            ArmPoses.trace(hand);
        }
        if (debugArms) {
            String type = ArmTimeline.ANIM.type();
            Vector3f origin = m.transformPosition(new Vector3f());
            Vector3f along = m.transformDirection(new Vector3f(0F, 1F, 0F));
            GunFeel.LOGGER.info("[armdebug] {} {} t={} {} | {} | origin={} up={} crop={} | {}", right ? "R" : "L",
                    !NtmClient.playing() ? "-" : type, fmt(ArmTimeline.animMillis()), ArmPoses.branch, right ? "" : ArmPoses.branchNote,
                    fmt(origin), fmt(along), shown, onScreen(m, shown, right, slim));
            ArmPoses.branchNote = "";
        }
        PoseStack pose = new PoseStack();
        pose.mulPose(m);
        // 1.21.1: DE's collector copies the pose without the game's mark that its normals are to be brought to length 1
        //? if <26 {
        /*UnitNormals.of(pose.last());
        *///?}
        if (shown < 12) {
            ModelPart[] cut = CUT.computeIfAbsent((right ? 1000 : 0) + (slim ? 100 : 0) + shown, k -> cutArm(right, slim, shown));
            arm = cut[0];
            sleeve = cut[1];
        }
        arm.resetPose();
        arm.visible = true;
        // armArmor: the skin's second layer as the third-person model has it (NTM's suits hide it)
        Boolean modelSleeve = ArmLayers.sleeve(right);
        sleeve.visible = modelSleeve != null ? modelSleeve : sleeveShown;
        collector.submitModelPart(arm, pose, RenderTypes.entityTranslucent(skin), light, OverlayTexture.NO_OVERLAY, null);
        ArmLayers.submit(collector, light, m, right, shown);
    }

    private static final Map<Integer, ModelPart[]> CUT = new HashMap<>();

    private static ModelPart[] cutArm(boolean right, boolean slim, int n) {
        ArmBox box = ArmBox.cut(right, slim, n);
        java.util.Set<net.minecraft.core.Direction> sides = java.util.EnumSet.of(net.minecraft.core.Direction.NORTH,
                net.minecraft.core.Direction.SOUTH, net.minecraft.core.Direction.EAST, net.minecraft.core.Direction.WEST);
        java.util.Set<net.minecraft.core.Direction> caps = java.util.EnumSet.of(net.minecraft.core.Direction.UP, net.minecraft.core.Direction.DOWN);
        ArmBox.Box sleeveBox = box.sleeve();
        ModelPart sleeve = new ModelPart(List.of(cube(sleeveBox, false, sides), cube(sleeveBox, true, caps)), Map.of());
        ArmBox.Box armBox = box.arm();
        ModelPart arm = new ModelPart(List.of(cube(armBox, false, sides), cube(armBox, true, caps)), Map.of("sleeve", sleeve));
        arm.setInitialPose(net.minecraft.client.model.geom.PartPose.offset(box.offsetX(), box.offsetY(), box.offsetZ()));
        sleeve.setInitialPose(net.minecraft.client.model.geom.PartPose.ZERO);
        return new ModelPart[] {arm, sleeve};
    }

    private static ModelPart.Cube cube(ArmBox.Box box, boolean cap, java.util.Set<net.minecraft.core.Direction> faces) {
        return new ModelPart.Cube(box.u(), cap ? box.capV() : box.v(), box.x0(), box.y0(), box.z0(), box.w(), box.n(), box.depth(),
                box.grow(), box.grow(), box.grow(), false, box.textureW(), box.textureH(), faces);
    }
}
