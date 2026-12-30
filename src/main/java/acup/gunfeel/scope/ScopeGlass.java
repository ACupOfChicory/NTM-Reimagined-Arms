package acup.gunfeel.scope;

import acup.gunfeel.Config;
import acup.gunfeel.GunScope;
import acup.gunfeel.NtmClient;
import acup.gunfeel.compat.Feature;
//? if <26 {
/*import acup.gunfeel.moreguns.GunMoves;
import acup.gunfeel.moreguns.ItemRenderOwnGun;
import acup.gunfeel.moreguns.OwnGuns;
*///?}
import net.minecraft.client.renderer.SubmitNodeCollector;
import com.hbm.items.ModItems;
import com.hbm.main.ResourceManager;
import com.hbm.render.loader.HFRWavefrontObject;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * The scopes one looks through: the gun stays before the eye as it is aimed, the glass at the near end of its scope opens
 * on the world, enlarged as NTM enlarges it, with a reticle in the glass and nowhere else. NTM's own way, a picture over
 * the whole screen in place of the gun, is left out for these guns.
 */
public final class ScopeGlass {
    /**
     * The glass at the eye's end of a scope, in the units of the gun's model, whose barrel is its z but for {@code turn}
     * degrees about y: the part it is of, its middle, its radius; {@code size}: a unit of the model in blocks, {@code ahead}:
     * where NTM begins to place the gun; {@code far}: from the eye to the glass once aimed, in blocks; {@code zoom}: how many
     * times nearer all is; {@code reticle}: textures/scope/; {@code cold}: how grey the picture is
     */
    private record Lens(HFRWavefrontObject model, int part, float turn, float x, float y, float z, float radius, float size, float ahead, float far, float zoom,
            Identifier reticle, float cold) {
        static Lens of(HFRWavefrontObject model, String part, float x, float y, float z, float radius, float size, float zoom, String reticle) {
            return new Lens(model, model.partId(part), 0F, x, y, z, radius, size, 0.875F, radius * size / WIDE, zoom, texture(reticle), 0F);
        }

        /** a share of the way from the glass to the eye, in the model's units */
        float near(float share) {
            return far * share / size;
        }
    }

    /** the glass's radius by its distance: all scopes are as large before the eye; the reticle's half by the screen's half height */
    private static final float WIDE = 0.294F, SIGHT = 0.4F;
    /** the most a shot brings a scope nearer, by its distance: TaCZ's scopes grow by a sixth */
    private static final float PUSH = 0.115F;
    private static final int POINTS = 40;
    /** from what part of the aiming on the glass opens */
    private static final float OPENS = 0.55F;
    private static final Identifier BLACK = texture("black"), METAL = texture("metal");
    /** the eyepiece's rim: its steps outwards, of the glass's radius, how light each is, and how much its top is lighter */
    private static final float[] STEPS = {1.02F, 1.045F, 1.06F, 1.105F, 1.12F, 1.165F};
    private static final int[] LIGHT = {26, 62, 78, 40, 58}, TOP = {-8, 26, 40, 14, 26};
    private static final int EDGES = 96;

    private static LensCapture capture;
    private static Lens lens;
    private static PoseStack.Pose at;
    /** how much nearer than at rest the gun is drawn, in blocks */
    private static float nearer;

    private ScopeGlass() {
    }

    private static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath("ntmgunfeel", "textures/scope/" + name + ".png");
    }

    // the models are there only once the game's resources are
    private static final class Lenses {
        // NTM's shares of the field of view as TaCZ counts nearness: 0.66 of 70 degrees is 3.3 times, 0.75 4.55, 0.8 5.7
        static final Lens G3 = Lens.of(ResourceManager.g3, "Scope", 0F, 1.84F, -5.76F, 0.34F, 0.375F, 3.3F, "g3"),
                AMAT = Lens.of(ResourceManager.amat, "Scope", 0F, 1.625F, -7.01F, 0.328F, 0.375F, 5.7F, "amat"),
                PENANCE = new Lens(AMAT.model, AMAT.part, 0F, AMAT.x, AMAT.y, AMAT.z, AMAT.radius, AMAT.size, AMAT.ahead, AMAT.far, AMAT.zoom, texture("penance"), 0.8F),
                LASRIFLE = Lens.of(ResourceManager.lasrifle, "Scope", 0F, 2.9375F, -4.76F, 0.45F, 0.3125F, 4.55F, "lasrifle"),
                STG77 = Lens.of(ResourceManager.stg77, "Gun", 0F, 1.4375F, -2.76F, 0.283F, 0.5F, 3.3F, "stg77"),
                CARBINE = Lens.of(ResourceManager.carbine, "Scope", 0F, 2F, -1.885F, 0.34F, 0.5F, 3.3F, "carbine"),
                MAS36 = Lens.of(ResourceManager.mas36, "Scope", 0.5625F, 1.969F, -4.948F, 0.4535F, 0.375F, 3.3F, "mas36"),
                THROWER = Lens.of(ResourceManager.charge_thrower, "Scope", 0.3125F, 1.625F, -5.01F, 0.17F, 0.5F, 3.3F, "thrower"),
                REVOLVER = new Lens(ResourceManager.lilmac, ResourceManager.lilmac.partId("Scope"), -90F, 0F, 4.875F, -5.135F, 0.68F, 0.125F, 1F, 0.68F * 0.125F / WIDE, 3.3F,
                        texture("revolver"), 0F);
    }

    // apart: the three guns' classes are there only with their system on
    //? if <26 {
    /*private static final class OwnLenses {
        static final Lens MANDRAKE = Lens.of(ItemRenderOwnGun.mesh(GunMoves.MANDRAKE), "Scope", 0F, 2.167F, -0.52F, 0.365F, 0.5F, 2.2F, "mandrake"),
                SELF_CHARGER = Lens.of(ItemRenderOwnGun.mesh(GunMoves.SELF_CHARGER), "Scope", 0.168F, 2.562F, -1.03F, 0.158F, 0.5F, 4.55F, "selfcharger");
    }
    *///?}

    private static Lens of(ItemStack stack) {
        if (!Feature.SCOPES.on() || !Config.enabled || !GunScope.scoped(stack)) return null;
        if (stack.is(ModItems.GUN_G3_ZEBRA.get()) || stack.is(ModItems.GUN_G3.get())) return Lenses.G3;
        if (stack.is(ModItems.GUN_AMAT.get()) || stack.is(ModItems.GUN_AMAT_SUBTLETY.get())) return Lenses.AMAT;
        if (stack.is(ModItems.GUN_AMAT_PENANCE.get())) return Lenses.PENANCE;
        if (stack.is(ModItems.GUN_LASRIFLE.get())) return Lenses.LASRIFLE;
        if (stack.is(ModItems.GUN_STG77.get())) return Lenses.STG77;
        if (stack.is(ModItems.GUN_CARBINE.get())) return Lenses.CARBINE;
        if (stack.is(ModItems.GUN_MAS36.get())) return Lenses.MAS36;
        if (stack.is(ModItems.GUN_CHARGE_THROWER.get())) return Lenses.THROWER;
        if (stack.is(ModItems.GUN_HEAVY_REVOLVER.get()) || stack.is(ModItems.GUN_HEAVY_REVOLVER_LILMAC.get())) return Lenses.REVOLVER;
        //? if <26 {
        /*if (Feature.MORE_GUNS.on()) {
            String own = OwnGuns.name(stack);
            if (GunMoves.MANDRAKE.equals(own)) return OwnLenses.MANDRAKE;
            if (GunMoves.SELF_CHARGER.equals(own)) return OwnLenses.SELF_CHARGER;
        }
        *///?}
        return null;
    }

    /** this gun's scope is looked through, not NTM's picture */
    public static boolean on(ItemStack stack) {
        return of(stack) != null;
    }

    static float zoom(ItemStack stack) {
        return of(stack).zoom;
    }

    /** the glass's middle straight before the eye, {@code far} from it */
    static boolean place(ItemStack stack, Vector3f aimed) {
        Lens l = of(stack);
        if (l == null) return false;
        aimed.set(-l.x * l.size, -l.y * l.size, l.far - l.ahead - l.z * l.size);
        return true;
    }

    static float push(ItemStack stack) {
        Lens l = of(stack);
        return l == null ? 0F : l.far * PUSH;
    }

    static void pushed(float back) {
        nearer = back;
    }

    static float open() {
        float aimed = NtmClient.aim(NtmClient.partial());
        float t = Mth.clamp((aimed - OPENS) / (1F - OPENS), 0F, 1F);
        return t * t * (3F - 2F * t);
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
        capture = new LensCapture();
        return capture.collector(to);
    }

    /** a part of a gun is drawn: the scope's tells where its glass is */
    public static void part(PoseStack pose, HFRWavefrontObject model, int part) {
        if (lens == null || lens.model != model || lens.part != part) return;
        pose.pushPose();
        if (lens.turn != 0F) pose.mulPose(Axis.YP.rotationDegrees(lens.turn));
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
        LensCut cut = place == null ? null : cut(glass, place, open);
        all.draw(collector, cut);
        if (cut == null) return;
        PoseStack pose = new PoseStack();
        pose.last().pose().set(place.pose());
        pose.last().normal().set(place.normal());
        float r = glass.radius * open;
        collector.submitCustomGeometry(pose, cutout(BLACK), (p, buffer) -> ring(p, buffer, glass, r * 0.98F, r + glass.radius * 0.02F, glass.near(0.017F), light));
        collector.submitCustomGeometry(pose, cutout(METAL), (p, buffer) -> rim(p, buffer, glass, light));
        Matrix4f screen = projection().mul(view()).mul(place.pose());
        Vector4f middle = screen.transform(new Vector4f(glass.x, glass.y, glass.z, 1F)), side = screen.transform(new Vector4f(glass.x - r, glass.y, glass.z, 1F)),
                top = screen.transform(new Vector4f(glass.x, glass.y + r, glass.z, 1F));
        if (middle.w <= 0F || side.w <= 0F || top.w <= 0F) return;
        float x = middle.x / middle.w, y = middle.y / middle.w;
        ScopeLens.seen(new ScopeLens.Glass(x, y, (float) Math.hypot(side.x / side.w - x, side.y / side.w - y), (float) Math.hypot(top.x / top.w - x, top.y / top.w - y),
                open, glass.reticle, SIGHT, swell(glass, middle.w, open), glass.cold));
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
        return new Matrix4f().setPerspective((float) Math.toRadians(acup.gunfeel.Tracers.hudFov(game.mainCamera())), (float) main.width / main.height, 0.05F, 100F);
        //?} else {
        /*return new Matrix4f(RenderSystem.getProjectionMatrix());
        *///?}
    }

    // whatever brings the scope nearer, a shot or the hand at the bolt, brings its picture nearer too
    private static float swell(Lens glass, float distance, float open) {
        float shot = (distance + nearer) / distance;
        return Math.max(1F, Mth.lerp(open, shot, glass.far / distance));
    }

    private static LensCut cut(Lens glass, PoseStack.Pose place, float open) {
        // without a shader pack the hand is drawn with the camera's turn in the game's own matrix, and the poses undo it
        Matrix4f view = view();
        Vector3f eye = view.invert(new Matrix4f()).transformPosition(new Vector3f());
        float[][] rim = new float[POINTS][];
        for (int i = 0; i < POINTS; i++) {
            float a = Mth.TWO_PI * i / POINTS;
            Vector3f v = place.pose().transformPosition(glass.x + Mth.cos(a) * glass.radius * open, glass.y + Mth.sin(a) * glass.radius * open, glass.z, new Vector3f());
            // the glass is not all before the eye: nothing is seen through it
            if (view.transformPosition(v, new Vector3f()).z > -0.02F) return null;
            rim[i] = new float[] {v.x, v.y, v.z};
        }
        return new LensCut(new float[] {eye.x, eye.y, eye.z}, rim);
    }

    // a flat ring before the glass, {@code near} of the way to the eye, with the whole glass's part of the picture on it
    private static void ring(PoseStack.Pose pose, VertexConsumer buffer, Lens glass, float inner, float outer, float near, int light) {
        inner = Math.max(0F, inner);
        for (int i = 0; i < POINTS; i++) {
            float a = Mth.TWO_PI * i / POINTS, b = Mth.TWO_PI * (i + 1) / POINTS;
            // its face to the eye: a shader pack goes by the order of the corners
            point(pose, buffer, glass, a, inner, near, light);
            point(pose, buffer, glass, b, inner, near, light);
            point(pose, buffer, glass, b, outer, near, light);
            point(pose, buffer, glass, a, outer, near, light);
        }
    }

    // the eyepiece's rim before the scope's own end, stepped, light from above, its outer step milled
    private static void rim(PoseStack.Pose pose, VertexConsumer buffer, Lens glass, int light) {
        for (int step = 0; step < LIGHT.length; step++) for (int i = 0; i < EDGES; i++) {
            float a = Mth.TWO_PI * i / EDGES, b = Mth.TWO_PI * (i + 1) / EDGES, inner = STEPS[step] * glass.radius, outer = STEPS[step + 1] * glass.radius;
            int cut = step == LIGHT.length - 1 && i % 3 == 0 ? 30 : 0;
            int from = LIGHT[step] - cut + Math.round(TOP[step] * Mth.sin(a)), to = LIGHT[step] - cut + Math.round(TOP[step] * Mth.sin(b));
            metal(pose, buffer, glass, a, inner, from, light);
            metal(pose, buffer, glass, b, inner, to, light);
            metal(pose, buffer, glass, b, outer, to, light);
            metal(pose, buffer, glass, a, outer, from, light);
        }
    }

    private static void metal(PoseStack.Pose pose, VertexConsumer buffer, Lens glass, float angle, float r, int shade, int light) {
        float x = Mth.cos(angle) * r, y = Mth.sin(angle) * r;
        buffer.addVertex(pose, glass.x + x, glass.y + y, glass.z - glass.near(0.013F)).setColor(shade, shade, shade + 3, 255).setUv(0.5F - x * 1.2F, 0.5F - y * 1.2F)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0F, 0F, -1F);
    }

    private static void point(PoseStack.Pose pose, VertexConsumer buffer, Lens glass, float angle, float r, float near, int light) {
        float x = Mth.cos(angle) * r, y = Mth.sin(angle) * r;
        // the model's +x is the eye's left
        buffer.addVertex(pose, glass.x + x, glass.y + y, glass.z - near).setColor(255, 255, 255, 255).setUv(0.5F - x / glass.radius / 2F, 0.5F - y / glass.radius / 2F)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0F, 0F, -1F);
    }
}
