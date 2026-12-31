package acup.ntmarms;

import com.hbm.main.ResourceManager;
import com.hbm.particle.QuadParticleGroup;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;

//? if >=26 {
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;

import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.RegisterParticleGroupsEvent;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
//?} else {
/*import com.hbm.backport.client.particle.ParticleRenderType;
import com.hbm.backport.client.particle.RegisterParticleGroupsEvent;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderType;
*///?}
import net.neoforged.bus.api.IEventBus;

/**
 * NTM's black powder smoke while a shader pack is on, drawn by the pack's program for particles (MixinPowderSmoke puts it
 * here). NTM's own ways lead it to other programs: Flywheel (CrankShaft) to the one for water and glass, which makes the
 * faint quads solid (26.2: Photon, BSL); without Flywheel to the one for living things, which tints by a hit's red, and
 * with no such texture bound the smoke is black or not there (1.21.1). The quads are NTM's (QuadParticleGroup).
 */
public final class PowderSmoke {
    public static final ParticleRenderType GROUP = new ParticleRenderType("ntmarms:powder_smoke", "APS");

    //? if >=26 {
    private static final RenderPipeline LAYER = RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath("ntmarms", "pipeline/powder_smoke"))
            .withVertexShader("core/particle")
            .withFragmentShader("core/particle")
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER2)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withVertexBinding(0, DefaultVertexFormat.PARTICLE)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withDepthStencilState(new DepthStencilState(DepthStencilState.DEFAULT.depthTest(), false))
            .build();
    //?}

    private PowderSmoke() {
    }

    public static void register(IEventBus modBus) {
        //? if >=26 {
        modBus.addListener(RegisterRenderPipelinesEvent.class, e -> {
            e.registerPipeline(LAYER);
            PackLayers.know(LAYER, "PARTICLES_TRANSLUCENT");
        });
        //?}
        modBus.addListener(RegisterParticleGroupsEvent.class, e -> e.register(GROUP, engine -> new QuadParticleGroup(engine, type())));
    }

    private static RenderType type() {
        //? if >=26 {
        return RenderType.create("ntmarms_powder_smoke", RenderSetup.builder(LAYER).withTexture("Sampler0", ResourceManager.particle_base_tex)
                .useLightmap().sortOnUpload().createRenderSetup());
        //?} else {
        /*return Shards.type();
        *///?}
    }

    //? if <26 {
    /*// RenderType's state shards are protected
    private static final class Shards extends RenderType {
        private Shards() {
            super("", DefaultVertexFormat.PARTICLE, VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {});
        }

        static RenderType type() {
            return RenderType.create("ntmarms_powder_smoke", DefaultVertexFormat.PARTICLE, VertexFormat.Mode.QUADS, 1536, false, true, CompositeState.builder()
                    .setShaderState(new ShaderStateShard(GameRenderer::getParticleShader))
                    .setTextureState(new TextureStateShard(ResourceManager.particle_base_tex, false, false))
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setLightmapState(LIGHTMAP)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false));
        }
    }
    *///?}
}
