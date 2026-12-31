package acup.ntmarms.scope;

import acup.ntmarms.Config;
import acup.ntmarms.GunScope;
import acup.ntmarms.NtmClient;
import acup.ntmarms.compat.Feature;
import acup.ntmarms.moreguns.GunMoves;
import acup.ntmarms.moreguns.ItemRenderOwnGun;
import net.minecraft.client.renderer.SubmitNodeCollector;
import com.hbm.main.ResourceManager;
import com.hbm.render.loader.HFRWavefrontObject;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

/**
 * The scopes one looks through: the gun stays before the eye as it is aimed, the glass at the near end of its scope opens
 * on the world, enlarged as NTM enlarges it, with a reticle in the glass and nowhere else. NTM's own way, a picture over
 * the whole screen in place of the gun, is left out for these guns.
 */
public final class ScopeGlass {
    private static final Identifier BLACK = texture("black"), METAL = texture("metal");

    /** a lens's part of its gun's model */
    private record Mesh(HFRWavefrontObject model, int part) {
    }

    // the models are there only once the game's resources are
    private static final Map<String, Mesh> MESHES = new HashMap<>();

    private static LensCapture capture;
    private static Lens lens;
    private static Mesh mesh;
    private static PoseStack.Pose at;
    /** how much nearer than at rest the gun is drawn, in blocks */
    private static float nearer;

    private ScopeGlass() {
    }

    static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath("ntmarms", "textures/scope/" + name + ".png");
    }

    private static Mesh mesh(Lens l) {
        return MESHES.computeIfAbsent(l.model(), name -> {
            HFRWavefrontObject model = switch (name) {
                case "g3" -> ResourceManager.g3;
                case "amat" -> ResourceManager.amat;
                case "lasrifle" -> ResourceManager.lasrifle;
                case "stg77" -> ResourceManager.stg77;
                case "carbine" -> ResourceManager.carbine;
                case "mas36" -> ResourceManager.mas36;
                case "charge_thrower" -> ResourceManager.charge_thrower;
                case "lilmac" -> ResourceManager.lilmac;
                // one of the three guns: their classes are there only with their system on
                default -> ItemRenderOwnGun.mesh(name);
            };
            return new Mesh(model, model.partId(l.part()));
        });
    }

    /** the glass of the gun's scope (core's Lens), null if one does not look through it */
    static Lens of(ItemStack stack) {
        if (!Feature.SCOPES.on() || !Config.enabled || !GunScope.scoped(stack)) return null;
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        boolean own = GunMoves.NAMES.containsKey(id.getPath());
        if (!id.getNamespace().equals(own ? "ntmarms" : "hbm") || own && !Feature.MORE_GUNS.on()) return null;
        return Lens.of(id.getPath());
    }

    /** this gun's scope is looked through, not NTM's picture */
    public static boolean on(ItemStack stack) {
        return of(stack) != null;
    }

    static void pushed(float back) {
        nearer = back;
    }

    static float open() {
        return Lens.open(NtmClient.aim(NtmClient.partial()));
    }

    /** the gun is about to be drawn: into what is given back, or as always if null */
    public static SubmitNodeCollector begin(ItemStack stack, SubmitNodeCollector to) {
        lens = of(stack);
        at = null;
        nearer = 0F;
        if (lens == null || open() <= 0.01F) {
            lens = null;
            return null;
        }
        mesh = mesh(lens);
        capture = new LensCapture();
        return capture.collector(to);
    }

    /** a part of a gun is drawn: the scope's tells where its glass is */
    public static void part(PoseStack pose, HFRWavefrontObject model, int part) {
        if (lens == null || mesh.model != model || mesh.part != part) return;
        pose.pushPose();
        if (lens.turn() != 0F) pose.mulPose(Axis.YP.rotationDegrees(lens.turn()));
        at = pose.last().copy();
        pose.popPose();
    }

    /** the gun and the arms are all there: they are drawn, and the glass */
    public static void end(SubmitNodeCollector collector, int light) {
        LensCapture all = capture;
        Lens glass = lens;
        PoseStack.Pose place = at;
        capture = null;
        lens = null;
        at = null;
        float open = open();
        // without a shader pack the hand is drawn with the camera's turn in the game's own matrix, and the poses undo it
        LensCut cut = place == null ? null : glass.cut(view(), place.pose(), open);
        all.draw(collector, cut);
        if (cut == null) return;
        PoseStack pose = new PoseStack();
        pose.last().pose().set(place.pose());
        pose.last().normal().set(place.normal());
        collector.submitCustomGeometry(pose, cutout(BLACK), (p, buffer) -> Eyepiece.ring(glass, open, to(p, buffer, light)));
        collector.submitCustomGeometry(pose, cutout(METAL), (p, buffer) -> Eyepiece.rim(glass, to(p, buffer, light)));
        Lens.Glass seen = glass.seen(projection().mul(view()).mul(place.pose()), nearer, open);
        if (seen != null) ScopeLens.seen(seen);
    }

    private static Eyepiece.Corner to(PoseStack.Pose pose, VertexConsumer buffer, int light) {
        return (x, y, z, r, g, b, u, v) -> buffer.addVertex(pose, x, y, z).setColor(r, g, b, 255).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0F, 0F, -1F);
    }

    private static RenderType cutout(Identifier texture) {
        //? if >=26 {
        return net.minecraft.client.renderer.rendertype.RenderTypes.entityCutout(texture);
        //?} else {
        /*return RenderType.entityCutoutNoCull(texture);
        *///?}
    }

    private static Matrix4f view() {
        //? if >=26 {
        return RenderSystem.getModelViewMatrixCopy();
        //?} else {
        /*return new Matrix4f(RenderSystem.getModelViewMatrix());
        *///?}
    }

    /** the hand's: only where things are across the screen is asked of it */
    private static Matrix4f projection() {
        //? if >=26 {
        // the game keeps no matrix, only what is on the GPU: GameRenderer.renderLevel's, of this frame's camera
        var game = net.minecraft.client.Minecraft.getInstance().gameRenderer;
        var main = game.mainRenderTarget();
        return new Matrix4f().setPerspective((float) Math.toRadians(acup.ntmarms.Tracers.hudFov(game.mainCamera())), (float) main.width / main.height, 0.05F, 100F);
        //?} else {
        /*return new Matrix4f(RenderSystem.getProjectionMatrix());
        *///?}
    }
}
