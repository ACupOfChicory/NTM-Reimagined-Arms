package acup.gunfeel;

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
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/**
 * 26.2: the layer the ribbons (RibbonPasses26) go through with an Iris shader pack in use, the game's debug_quads being
 * unknown to Iris ({@link PackLayers}). The pack's program for textured quads without a colour is the only one that lets the
 * faint end of a tracer through and does not give a whole quad the colour of one corner, so opacity and colour come from a
 * picture ({@link PackQuads}). Depth, blending and order are debug_quads's. The GL-54's sight (ReflexDraw) goes the same way.
 */
public final class PackRibbons {
    static final RenderPipeline PIPELINE = RenderPipeline.builder()
            .withLocation(id("pipeline/pack_ribbons"))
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
    private static final Identifier PICTURE = id("dynamic/pack_colours");

    private static Boolean known;
    private static RenderType type, light;

    private PackRibbons() {
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("ntmgunfeel", path);
    }

    static boolean known() {
        if (known == null) known = PackLayers.know(PIPELINE, "TEXTURED");
        return known;
    }

    /** The light of the sight with a shader pack in use: the layer its quads go through, in the order they are written. */
    public static RenderType light() {
        if (!acup.gunfeel.smoke.client.SmokeRender.irisPack() || !known()) return null;
        type();
        return light;
    }

    /** What writes that light's places and premultiplied colours. */
    public static VertexConsumer lit(VertexConsumer to) {
        return new Coloured(to) {
            @Override
            public VertexConsumer setColor(int argb) {
                return super.setColor(PackQuads.straight(argb));
            }
        };
    }

    /** The layer; its picture is painted once. */
    static RenderType type() {
        if (type == null) {
            NativeImage image = new NativeImage(PackQuads.WIDTH, PackQuads.HEIGHT, false);
            for (int y = 0; y < PackQuads.HEIGHT; y++) for (int x = 0; x < PackQuads.WIDTH; x++) image.setPixel(x, y, PackQuads.pixel(x, y));
            Minecraft.getInstance().getTextureManager().register(PICTURE, new DynamicTexture(PICTURE::toString, image));
            light = HoleRender.create("ntmgunfeel_pack_light", setup().createRenderSetup());
            type = HoleRender.create("ntmgunfeel_pack_ribbons", setup().sortOnUpload().createRenderSetup());
        }
        return type;
    }

    private static RenderSetup.RenderSetupBuilder setup() {
        return RenderSetup.builder(PIPELINE).withTexture("Sampler0", PICTURE, () -> RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
    }

    /** What writes a ribbon's places and colours, onto the layer's own consumer. */
    static class Coloured implements VertexConsumer {
        private final PackQuads quads = new PackQuads();
        private final PackQuads.Out out;
        private float x, y, z;

        Coloured(VertexConsumer to) {
            out = (px, py, pz, u, v) -> to.addVertex(px, py, pz).setUv(u, v);
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            this.x = x;
            this.y = y;
            this.z = z;
            return this;
        }

        @Override
        public VertexConsumer setColor(int argb) {
            quads.corner(x, y, z, argb, out);
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            return setColor(a << 24 | r << 16 | g << 8 | b);
        }

        // position and colour are all a ribbon has
        @Override
        public VertexConsumer setUv(float u, float v) {
            throw new UnsupportedOperationException();
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            throw new UnsupportedOperationException();
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            throw new UnsupportedOperationException();
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            throw new UnsupportedOperationException();
        }

        @Override
        public VertexConsumer setLineWidth(float width) {
            throw new UnsupportedOperationException();
        }
    }
}
