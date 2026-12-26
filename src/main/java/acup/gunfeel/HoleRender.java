package acup.gunfeel;

import java.util.HashMap;
import java.util.Map;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;

import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;

// Client: the render type of bullet holes. Like entity_translucent but it does not write depth (overlapping holes
// would hide each other's soft edges, flickering as the camera moves), with a small depth bias that keeps it on top
// of the face it lies on. Holes on glass (glass blocks, a door's clear window) are drawn "late", after the
// translucent terrain and the clouds and rain (Tracers.afterWeather), so what is seen through the glass behind them
// is already there.
// Not sorted by distance: holes overlap in one plane, and sorting their triangles by distance flips which hole's soft
// edge lies on top as the camera turns (patches of other shades along the triangles). They are drawn in the order
// they were made, a newer hole over an older one.
public final class HoleRender {
    public static final RenderPipeline PIPELINE = pipeline("pipeline/bullet_hole", false);
    // one-sided: holes on a full cube (copper grate), seen only from outside like the cube's own faces; from inside,
    // through its see-through pixels, the far face is not drawn and neither are its holes
    public static final RenderPipeline PIPELINE_CULL = pipeline("pipeline/bullet_hole_cull", true);

    // how far it is drawn before the face it lies on
    static final float BIAS_SCALE = 1.0F, BIAS_CONSTANT = 10.0F;

    private static RenderPipeline pipeline(String location, boolean cull) {
        return builder(cull).withLocation(Identifier.fromNamespaceAndPath("ntmgunfeel", location)).build();
    }

    // SmokeFront draws the same with no colour
    static RenderPipeline.Builder builder(boolean cull) {
        return RenderPipeline.builder(entitySnippet())
            .withVertexShader(Identifier.fromNamespaceAndPath("ntmgunfeel", "core/bullet_hole"))
            .withShaderDefine("ALPHA_CUTOUT", 0.1F)
            .withShaderDefine("PER_FACE_LIGHTING")
            .withBindGroupLayout(BindGroupLayouts.SAMPLER1)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false, BIAS_SCALE, BIAS_CONSTANT))
            .withCull(cull);
    }
    private static final Map<String, RenderType> TYPES = new HashMap<>();
    private static final java.util.Set<RenderType> LATE_TYPES = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    private static Boolean known;

    private HoleRender() {
    }

    /**
     * An Iris shader pack draws the holes, with its program for translucent entities (Iris told of them at the first
     * need: {@link PackLayers}; within the level's frame, where the entities' vertices are Iris's longer ones). That
     * program knows nothing of ModelOffset, and the vertices kept on the card are the game's shorter ones: no batches.
     */
    static boolean packed() {
        if (!acup.gunfeel.smoke.client.SmokeRender.irisPack()) return false;
        if (known == null) known = PackLayers.know(PIPELINE, "ENTITIES_TRANSLUCENT") & PackLayers.know(PIPELINE_CULL, "ENTITIES_TRANSLUCENT");
        return known;
    }

    public static void register(IEventBus modBus) {
        modBus.addListener(RegisterRenderPipelinesEvent.class, e -> {
            e.registerPipeline(PIPELINE);
            e.registerPipeline(PIPELINE_CULL);
        });
    }

    // late: drawn after the translucent terrain (holes on glass), see MixinSubmitNodeCollection
    public static RenderType type(Identifier texture, boolean late, boolean cull) {
        return TYPES.computeIfAbsent(texture + (late ? "|late" : "") + (cull ? "|cull" : ""), k -> {
            RenderSetup setup = RenderSetup.builder(cull ? PIPELINE_CULL : PIPELINE)
                    .withTexture("Sampler0", texture)
                    .useLightmap()
                    .useOverlay()
                    .createRenderSetup();
            RenderType type = create(late ? "ntmgunfeel_bullet_hole_late" : "ntmgunfeel_bullet_hole", setup);
            if (late) LATE_TYPES.add(type);
            return type;
        });
    }

    // a material of the render port (RenderPort26) as the render type the holes had before the port: only what these
    // pipelines draw (the spec says how; a spec they do not draw is the caller's mistake)
    static RenderType of(acup.gunfeel.host.render.MaterialSpec spec) {
        boolean late = spec.name().equals("ntmgunfeel_bullet_hole_late");
        if (!spec.program().equals("ntmgunfeel:core/bullet_hole") || !late && !spec.name().equals("ntmgunfeel_bullet_hole")
                || spec.layout() != acup.gunfeel.host.render.Layouts.DECAL || spec.blend() != acup.gunfeel.host.render.Blend.TRANSLUCENT
                || spec.alphaCutout() != 0.1F || !spec.depthTest() || spec.depthWrite() || spec.biasScale() != 1.0F || spec.biasConstant() != 10.0F
                || !spec.lightmap() || !spec.overlay() || spec.texture() == null)
            throw new IllegalArgumentException("no pipeline here draws " + spec);
        return type(Identifier.parse(spec.texture()), late, spec.cull());
    }

    public static boolean isLate(RenderType type) {
        return !LATE_TYPES.isEmpty() && LATE_TYPES.contains(type);
    }

    // RenderPipelines.ENTITY_SNIPPET and RenderType.create are made public by NeoForge only at run time
    private static RenderPipeline.Snippet entitySnippet() {
        try {
            var f = RenderPipelines.class.getDeclaredField("ENTITY_SNIPPET");
            f.setAccessible(true);
            return (RenderPipeline.Snippet) f.get(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("no RenderPipelines.ENTITY_SNIPPET", e);
        }
    }

    public static RenderType create(String name, RenderSetup setup) {
        try {
            var m = RenderType.class.getDeclaredMethod("create", String.class, RenderSetup.class);
            m.setAccessible(true);
            return (RenderType) m.invoke(null, name, setup);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("no RenderType.create", e);
        }
    }
}
