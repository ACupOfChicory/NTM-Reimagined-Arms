package acup.gunfeel.smoke.client;

import acup.gunfeel.GunFeel;
import acup.gunfeel.HoleRender;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/**
 * 26.2: the layer the smoke's slices go through with an Iris shader pack in use. Iris 1.11 draws with the pack only the
 * layers it knows, and the game's debug_quads is not one of them: what goes through it lands beside the pack's picture and
 * is never seen, the smoke hid nothing. A mod's own layer is made known by Iris's API, to be drawn by the pack's program
 * for plain textured quads. That one, without a colour at the corners, is the only one Iris lets faint quads through
 * (the others drop what is under a tenth: most of a gas cloud), so opacity and colour come from a picture ({@link SmokeRamp}).
 * Depth, blending and order are debug_quads's.
 */
final class SmokePackSlices {
    static final RenderPipeline PIPELINE = RenderPipeline.builder()
            .withLocation(id("pipeline/smoke_slices"))
            .withVertexShader("core/position_tex")
            .withFragmentShader("core/position_tex")
            .withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION)
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
            .withCull(false)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build();
    private static final Identifier PICTURE = id("dynamic/smoke_slices");

    private static final SmokeRamp RAMP = new SmokeRamp();
    private static DynamicTexture texture;
    private static RenderType type;
    // whether Iris was told of the layer: null not asked yet
    private static Boolean known;

    private SmokePackSlices() {
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("ntmgunfeel", path);
    }

    static void register(net.neoforged.bus.api.IEventBus modBus) {
        modBus.addListener(net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent.class, e -> e.registerPipeline(PIPELINE));
    }

    /** Whether the slices go through this layer now; an Iris without the call takes them as it always did. */
    static boolean wanted() {
        return SmokeRender.irisPack() && known();
    }

    private static boolean known() {
        if (known == null) {
            known = false;
            try {
                Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi"), program = Class.forName("net.irisshaders.iris.api.v0.IrisProgram");
                api.getMethod("assignPipeline", RenderPipeline.class, program)
                        .invoke(api.getMethod("getInstance").invoke(null), PIPELINE, program.getField("TEXTURED").get(null));
                known = true;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                GunFeel.LOGGER.warn("Smoke: Iris does not take the slices' layer, a shader pack may leave the smoke out", e);
            }
        }
        return known;
    }

    /** Before a frame's {@link #colour}s. */
    static void frame() {
        RAMP.frame();
    }

    /** The number of a cloud's colour in the picture ({@link SmokeRamp#v}). */
    static int colour(int rgb) {
        return RAMP.row(rgb);
    }

    /** The layer, its picture painted with the colours asked for. */
    static RenderType type() {
        if (texture == null) {
            texture = new DynamicTexture(PICTURE::toString, new NativeImage(SmokeRamp.WIDTH, SmokeRamp.ROWS, true));
            Minecraft.getInstance().getTextureManager().register(PICTURE, texture);
        }
        if (RAMP.unpainted() < RAMP.used()) {
            NativeImage image = texture.getPixels();
            for (int y = RAMP.unpainted() * SmokeRamp.SHADES; y < RAMP.used() * SmokeRamp.SHADES; y++)
                for (int x = 0; x < SmokeRamp.WIDTH; x++) image.setPixel(x, y, RAMP.pixel(x, y));
            texture.upload();
            RAMP.painted();
        }
        if (type == null)
            type = HoleRender.create("ntmgunfeel_smoke_slices", RenderSetup.builder(PIPELINE)
                    .withTexture("Sampler0", PICTURE, () -> RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR))
                    .sortOnUpload()
                    .createRenderSetup());
        return type;
    }
}
