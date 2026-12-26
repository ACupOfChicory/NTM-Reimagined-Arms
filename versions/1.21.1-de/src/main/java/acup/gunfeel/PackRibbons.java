package acup.gunfeel;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;

/**
 * 1.21.1's PackRibbons: the layer the ribbons go through with an Iris shader pack in use. Iris gives the game's debugQuads the
 * pack's program for plain colours, and some packs (BSL) paint every triangle there with the colour of one of its corners: a
 * tracer was bright at its tail. Its program for textured quads without a colour does not: opacity and colour come from a
 * picture ({@link PackQuads}), as on 26.2. All else is debugQuads's, the depth it writes too.
 */
final class PackRibbons {
    private static final ResourceLocation PICTURE = ResourceLocation.fromNamespaceAndPath("ntmgunfeel", "dynamic/pack_colours");
    private static RenderType type;

    private PackRibbons() {
    }

    /** The layer; its picture is painted once. */
    static RenderType type() {
        if (type == null) {
            NativeImage image = new NativeImage(PackQuads.WIDTH, PackQuads.HEIGHT, false);
            for (int y = 0; y < PackQuads.HEIGHT; y++)
                for (int x = 0; x < PackQuads.WIDTH; x++) image.setPixelRGBA(x, y, FastColor.ABGR32.fromArgb32(PackQuads.pixel(x, y)));
            Minecraft.getInstance().getTextureManager().register(PICTURE, new DynamicTexture(image));
            type = Shards.ribbons();
        }
        return type;
    }

    // RenderType's state shards are protected
    static final class Shards extends RenderType {
        private Shards() {
            super("", DefaultVertexFormat.POSITION_TEX, VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {});
        }

        static RenderType ribbons() {
            CompositeState state = CompositeState.builder()
                    .setShaderState(new ShaderStateShard(GameRenderer::getPositionTexShader))
                    // read evenly between the clear and the full texel of a colour
                    .setTextureState(new TextureStateShard(PICTURE, true, false))
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .createCompositeState(false);
            return RenderType.create("ntmgunfeel_pack_ribbons", DefaultVertexFormat.POSITION_TEX, VertexFormat.Mode.QUADS, 1536, false, true, state);
        }
    }

    /** What writes a ribbon's places and colours, onto the layer's own consumer. */
    static final class Coloured implements VertexConsumer {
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
        public VertexConsumer setColor(int r, int g, int b, int a) {
            quads.corner(x, y, z, a << 24 | r << 16 | g << 8 | b, out);
            return this;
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
    }
}
