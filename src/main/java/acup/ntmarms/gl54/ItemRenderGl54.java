package acup.ntmarms.gl54;

import com.hbm.client.model.Meshes;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.items.weapon.sedna.mags.MagazineSingleTypeBase;
import com.hbm.main.ResourceManager;
import com.hbm.render.anim.AnimationEnums.GunAnimation;
//? if >=26 {
import com.hbm.render.anim.BusAnimation;
//?} else {
/*import com.hbm.render.anim.HbmAnimations;
*///?}
//? if >=26 {
import com.hbm.render.item.weapon.sedna.GunAnimationChannels;
import com.hbm.render.item.weapon.sedna.GunRenderState;
//?}
import com.hbm.render.item.weapon.sedna.WeaponItemRenderer;
import com.hbm.render.item.weapon.sedna.RestBody;
import com.hbm.render.loader.HFRWavefrontObject;
import com.hbm.render.loader.UnitQuad;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import acup.ntmarms.AmmoLock;
import acup.ntmarms.HipPlace;
import acup.ntmarms.NtmApi;
import acup.ntmarms.NtmClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

// The GL-54 in the hand: every part of the model (models/weapons/gl54.hbm_mesh) drawn on its own bus, the bus named as the
// part (nothing for a part with no animation), so a new model with other parts
// or other moving ones needs no change here. The placing is Congo Lake's with the sights lined up.
public final class ItemRenderGl54 extends WeaponItemRenderer {
    public static final Identifier MESH = Identifier.fromNamespaceAndPath("ntmarms", "models/weapons/gl54.obj");
    public static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("ntmarms", "textures/models/weapons/gl54.png");
    // the part that gives the muzzle (its far end); without it the whole model's
    public static final String BARREL = "TitaniumBarrel";
    static final String MAGAZINE = "Magazine";

    // Where the gun is held at the hip (before NTM's 0.8) and aimed; the stand tries others (Gl54Stand)
    public static float hipX = -1.5F, hipY = -2.2F, hipZ = 1.25F;
    // Aimed: the eye looks along the sight's axis, through the middle of the reflex pane (ReflexMarks.DOT_U/V, 0.5 each) to the
    // middle of the screen, level with the bore, 0.6 blocks of the hand's space (1.2 model units) from the pane. The dot is on that
    // line, so the housing's opening is centred on the screen and the gun's body is down by the opening's lower edge (before this
    // the eye looked through the top of the pane and the body filled most of the glass). Solved by the stand (Gl54ReflexStand).
    public static float aimX = 0.0F, aimY = -1.05F, aimZ = 0.3373F;

    final HFRWavefrontObject mesh;
    private final Gl54Selector selector = new Gl54Selector();
    final String[] names;
    private final RenderType body = RenderTypes.entityCutout(TEXTURE);
    // the grenade seen in the magazine out of the gun: the round NTM's Congo Lake is loaded with, put into the top of the well
    // of the magazine (GRENADE_AT, in the model) from where it lies in its own model (SHELL_AT)
    private static final float[] SHELL_AT = {0F, 1.7459F, 1.365F}, GRENADE_AT = {0F, 0.47F, -1.92F};
    private static final float GRENADE_SCALE = 0.92F;
    private static final int CASE_COLOR = 0xFF000000 | Gl54Grenade.CASE_COLOR;
    private final RenderType casings = RenderTypes.entityCutout(ResourceManager.casings_tex);
    private final int shell = group(ResourceManager.congolake, "Shell"), shellFore = group(ResourceManager.congolake, "ShellFore");
    // the muzzle in the model
    final float muzzleY, muzzleZ;

    public ItemRenderGl54() {
        mesh = Meshes.load(MESH);
        Gl54CaseModel.reload();
        names = new String[mesh.groups.length];
        int[] all = new int[names.length];
        for (int i = 0; i < names.length; i++) {
            names[i] = mesh.groups[i].name;
            all[i] = i;
        }
        //? if >=26 {
        // a renderer made anew (another model) starts with channels of its own
        rig = new GunAnimationChannels();
        KNOWN.clear();
        whole = part(GUN);
        parts = new GunAnimationChannels.Part[names.length];
        for (int i = 0; i < names.length; i++) parts[i] = part(names[i]);
        //?}
        int barrel = -1;
        for (int i = 0; i < names.length; i++) if (names[i].equalsIgnoreCase(BARREL)) barrel = i;
        float[] b = mesh.boundsOfParts(barrel >= 0 ? new int[] {barrel} : all);
        muzzleY = (b[1] + b[4]) / 2F;
        muzzleZ = b[5];
    }

    //? if >=26 {
    // NTM NEXT binds a clip's buses to the channels its renderer declares: one for each part of the model and the whole gun's
    private static final String GUN = "Gun";
    private static GunAnimationChannels rig = new GunAnimationChannels();
    // the buses the channels know, with no channel for one that moves nothing
    private static final java.util.Map<String, GunAnimationChannels.Part> KNOWN = new java.util.HashMap<>();
    private final GunAnimationChannels.Part[] parts;
    private final GunAnimationChannels.Part whole;

    // the same one for parts of one name
    private static GunAnimationChannels.Part part(String bus) {
        return KNOWN.computeIfAbsent(bus, rig::part);
    }

    // a clip about to be played: a bus of no part of the model (a resource pack's model with other parts) plays nothing,
    // where NTM would throw
    static void know(BusAnimation clip) {
        clip.forEachBus((bus, sequence) -> {
            if (KNOWN.containsKey(bus)) return;
            KNOWN.put(bus, null);
            rig.carries(bus);
        });
    }

    @Override
    public GunAnimationChannels rig() {
        return rig;
    }

    private void move(GunRenderState frame, PoseStack pose, int part) {
        frame.apply(pose, 0, part < 0 ? whole : parts[part]);
    }
    //?} else {
    /*private static void move(PoseStack pose, String bus) {
        HbmAnimations.applyRelevantTransformation(pose, bus);
    }
    *///?}

    private static int group(HFRWavefrontObject mesh, String name) {
        for (int i = 0; i < mesh.groups.length; i++) if (mesh.groups[i].name.equals(name)) return i;
        return -1;
    }

    @Override
    //? if >=26 {
    public void setupFirstPerson(GunRenderState frame, PoseStack pose) {
    //?} else {
    /*public void setupFirstPerson(ItemStack stack, PoseStack pose) {
    *///?}
        pose.translate(0.0, 0.0, 0.875);
        float offset = 0.8F;
        //? if >=26 {
        float x = hipX * offset, y = hipY * offset, z = hipZ * offset, aim = frame.aim();
        if (HipPlace.placed(frame.getItemStack(), pose, x, y, z, aimX, aimY, aimZ)) return;
        pose.translate(x + (aimX - x) * aim, y + (aimY - y) * aim, z + (aimZ - z) * aim);
        //?} else {
        /*standardAimingTransform(stack, pose, hipX * offset, hipY * offset, hipZ * offset, aimX, aimY, aimZ);
        *///?}
    }

    @Override
    //? if >=26 {
    public void renderFirstPerson(GunRenderState frame, PoseStack pose, SubmitNodeCollector collector, int light) {
        ItemStack stack = frame.getItemStack();
    //?} else {
    /*public void renderFirstPerson(ItemStack stack, PoseStack pose, SubmitNodeCollector collector, int light) {
    *///?}
        GunBaseNTItem gun = (GunBaseNTItem) stack.getItem();
        pose.scale(0.5F, 0.5F, 0.5F);
        //? if >=26 {
        move(frame, pose, -1);
        //?} else {
        /*move(pose, "Gun");
        *///?}
        acup.ntmarms.Wiring.checks().gl54Drawn(pose, mesh, names);
        Gl54CaseClient.drawn(pose);
        for (int i = 0; i < names.length; i++) {
            pose.pushPose();
            //? if >=26 {
            move(frame, pose, i);
            //?} else {
            /*move(pose, names[i]);
            *///?}
            if (names[i].equals(Gl54Selector.PART)) pose.rotateAround(Axis.XP.rotationDegrees(selector.turned(Gl54Range.smart(stack), acup.ntmarms.GunClock.nanos())),
                    0F, Gl54Selector.PIN_Y, Gl54Selector.PIN_Z);
            submitPart(collector, pose, body, mesh, i, light);
            if (names[i].equals(MAGAZINE)) grenade(stack, pose, collector, light);
            if (names[i].equals(Gl54Screen.PART)) screen(ReflexDraw.number(stack), pose, collector, light);
            pose.popPose();
        }
        ReflexDraw.render(collector, pose, stack);
        Gl54Laser.render(collector, pose);
        double smokeScale = 0.25;
        pose.pushPose();
        pose.translate(0.0, muzzleY, muzzleZ);
        //? if >=26 {
        double turnX = frame.rotation(0, whole, 0), turnY = frame.rotation(0, whole, 1), turnZ = frame.rotation(0, whole, 2);
        //?} else {
        /*double[] transform = HbmAnimations.getRelevantTransformation("Gun");
        double turnX = transform[3], turnY = transform[4], turnZ = transform[5];
        *///?}
        pose.mulPose(Axis.ZN.rotationDegrees((float) turnZ));
        pose.mulPose(Axis.YN.rotationDegrees((float) turnY));
        pose.mulPose(Axis.XN.rotationDegrees((float) turnX));
        pose.mulPose(Axis.YP.rotationDegrees(90.0F));
        pose.scale((float) smokeScale, (float) smokeScale, (float) smokeScale);
        //? if >=26 {
        renderSmokeNodes(collector, pose, frame.smoke(0), 1.0, light);
        double roll = frame.shotRandom();
        //?} else {
        /*renderSmokeNodes(collector, pose, gun.getConfig(stack, 0).smokeNodes, 1.0, light);
        double roll = gun.shotRand;
        *///?}
        pose.popPose();
        pose.pushPose();
        pose.translate(0.0, muzzleY, muzzleZ);
        pose.mulPose(Axis.YP.rotationDegrees(90.0F));
        pose.mulPose(Axis.XP.rotationDegrees((float) (90.0 * roll)));
        pose.scale(0.5F, 0.5F, 0.5F);
        renderMuzzleFlash(collector, pose, NtmClient.lastShot(gun, 0), 150, 7.5);
        pose.popPose();
    }

    // in the magazine's place: the grenade on top of it, while it is out of the gun (core: Gl54Reload, Gl54Inspect)
    private void grenade(ItemStack stack, PoseStack pose, SubmitNodeCollector collector, int light) {
        if (!NtmClient.playing() || shell < 0) return;
        boolean inspect = NtmClient.lastAnimation(0) == GunAnimation.INSPECT;
        if (!inspect && NtmClient.lastAnimation(0) != GunAnimation.RELOAD) return;
        if (!(AmmoLock.primary(stack) instanceof MagazineSingleTypeBase mag)) return;
        var inv = Minecraft.getInstance().player.getInventory();
        // a magazine not fired out goes on with what is in it
        String left = mag.getAmount(stack, inv) > 0 ? kind(mag.getType(stack, inv)) : null;
        String kind = inspect ? Gl54Inspect.grenadeShown(NtmClient.writtenMillis()) ? left : null : Gl54Reload.grenadeShown(true, NtmClient.writtenMillis(), left, left != null ? left : kind(mag.getFirstConfig(stack, inv)));
        if (kind == null) return;
        pose.translate(GRENADE_AT[0], GRENADE_AT[1], GRENADE_AT[2]);
        pose.scale(GRENADE_SCALE, GRENADE_SCALE, GRENADE_SCALE);
        pose.translate(-SHELL_AT[0], -SHELL_AT[1], -SHELL_AT[2]);
        submitPart(collector, pose, casings, ResourceManager.congolake, shell, light, CASE_COLOR);
        if (shellFore >= 0) submitPart(collector, pose, casings, ResourceManager.congolake, shellFore, light, GrenadeKind.argbOf(kind));
    }

    private static String kind(BulletConfig round) {
        return round instanceof GrenadeType g ? g.kind : null;
    }

    // the gun's place at the hip, the model's scale in it
    private static Matrix4f rest() {
        float offset = 0.8F;
        return new Matrix4f().translate(0F, 0F, 0.875F).translate(hipX * offset, hipY * offset, hipZ * offset).scale(0.5F);
    }

    // the rangefinder's lever on its pin
    private static Matrix4f selector(Matrix4f gun, boolean on) {
        return new Matrix4f(gun).rotateAround(Axis.XP.rotationDegrees(Gl54Selector.turned(on)), 0F, Gl54Selector.PIN_Y, Gl54Selector.PIN_Z);
    }

    // the number on the little screen of the gun's side, in the gun's own render type: lit as the gun, with shader packs too
    private void screen(String text, PoseStack pose, SubmitNodeCollector collector, int light) {
        var strips = Gl54Screen.strips(text);
        if (strips.isEmpty()) return;
        collector.submitCustomGeometry(pose, body, (p, buffer) -> {
            for (Gl54Screen.Strip s : strips) {
                ink(p, buffer, s.top(), s.z0(), 0, light);
                ink(p, buffer, s.bottom(), s.z0(), 1, light);
                ink(p, buffer, s.bottom(), s.z1(), 2, light);
                ink(p, buffer, s.top(), s.z1(), 3, light);
            }
        });
    }

    private static void ink(PoseStack.Pose pose, com.mojang.blaze3d.vertex.VertexConsumer buffer, float y, float z, int corner, int light) {
        buffer.addVertex(pose, Gl54Screen.X, y, z).setColor(-1).setUv(INK[corner * 2], INK[corner * 2 + 1])
                .setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 1F, 0F, 0F);
    }

    // the middle of the pixel of ink, corner by corner (not one point: a shader pack works out the surface's axes from them)
    private static final float[] INK = ink();

    private static float[] ink() {
        float u0 = (Gl54Screen.INK_U + 0.25F) / Gl54Screen.TEXTURE_W, u1 = (Gl54Screen.INK_U + 0.75F) / Gl54Screen.TEXTURE_W;
        float v0 = (Gl54Screen.INK_V + 0.25F) / Gl54Screen.TEXTURE_H, v1 = (Gl54Screen.INK_V + 0.75F) / Gl54Screen.TEXTURE_H;
        return new float[] {u0, v0, u0, v1, u1, v1, u1, v0};
    }

    // the gun is being submitted here, and the screen's number with it in one piece; otherwise restBody gives it
    private boolean submitting;

    @Override
    public void submitRestBody(ItemStack stack, PoseStack pose, SubmitNodeCollector collector, int light) {
        submitting = true;
        try {
            super.submitRestBody(stack, pose, collector, light);
        } finally {
            submitting = false;
        }
        pose.pushPose();
        pose.mulPose(rest());
        screen(Gl54Range.number(stack), pose, collector, light);
        if (GunBaseNTItem.getIsAiming(stack)) Gl54Laser.render(collector, pose);
        pose.popPose();
    }

    @Override
    public void restBody(ItemStack stack, RestBody body) {
        Matrix4f m = rest();
        for (int i = 0; i < names.length; i++) body.part(names[i].equals(Gl54Selector.PART) ? selector(m, Gl54Range.smart(stack)) : m, mesh, i, TEXTURE);
        if (submitting) return;
        float x = Gl54Screen.X;
        for (Gl54Screen.Strip s : Gl54Screen.strips(Gl54Range.number(stack))) {
            Matrix4f corners = new Matrix4f();
            if (UnitQuad.matrix(x, s.top(), s.z0(), x, s.bottom(), s.z0(), x, s.bottom(), s.z1(), x, s.top(), s.z1(), corners))
                body.quad(m, corners, UnitQuad.of(INK, 0F, 0F, 1F), TEXTURE);
        }
    }
}
