package acup.ntmarms;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.Map;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

// 1.21.1's HoleRender: the render types of bullet holes and of the rings on water, which 26.2 makes from its pipelines
// (1.21.1 has none). As 26.2's: entity_translucent that does not write depth, cut out below alpha 0.1, the depth bias
// of 1 and 10 (26.2's reversed depth: GREATER_THAN_OR_EQUAL; here the polygon offset layering, -1 and -10), culled or
// not, lit per face; its shader (ntmarms:bullet_hole, 1.21.1's own) adds ModelOffset to the position. As the port
// before the node drew them (origin/port/1.21.1-de: port/1.21.1-de/.../HoleRender.java).
public final class HoleRender {
    private static ShaderInstance shader;
    private static final Map<String, RenderType> TYPES = new HashMap<>();
    // the late ones, each with the type that draws its depth alone (HoleDepths)
    private static final Map<RenderType, RenderType> LATE_TYPES = new java.util.IdentityHashMap<>();
    // and every one with the type that draws it only behind water and glass (GlassAhead)
    private static final Map<RenderType, RenderType> UNDER_TYPES = new java.util.IdentityHashMap<>();
    private static final java.util.Set<RenderType> HOLES = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    private static RenderType waterRing, ribbons, ribbonsOver, ribbonsDepth, smokeCover, slicesOver;

    private HoleRender() {
    }

    public static void register(IEventBus modBus) {
        modBus.addListener(RegisterShadersEvent.class, e -> {
            try {
                e.registerShader(new ShaderInstance(e.getResourceProvider(), ResourceLocation.fromNamespaceAndPath("ntmarms", "bullet_hole"),
                        DefaultVertexFormat.NEW_ENTITY), s -> shader = s);
            } catch (IOException x) {
                throw new UncheckedIOException(x);
            }
            try {
                e.registerShader(new ShaderInstance(e.getResourceProvider(), ResourceLocation.fromNamespaceAndPath("ntmarms", "bullet_hole_under"),
                        DefaultVertexFormat.NEW_ENTITY), GlassAhead::loaded);
            } catch (Exception x) {
                GlassAhead.loaded(null);
                NtmArms.LOGGER.warn("[holes] the program of those under water did not load, water before glass hides the holes behind it: {}", x.toString());
            }
        });
    }

    // Iris lets no program it does not know draw in the level: with a shader pack the game's own for translucent entities,
    // which it takes the pack's for. That one has no ModelOffset, so there are no kept batches then (Tracers).
    private static ShaderInstance program() {
        return RenderPort1211.irisPack() ? net.minecraft.client.renderer.GameRenderer.getRendertypeEntityTranslucentShader() : shader;
    }

    /** the mod's own program, whatever pack is in use */
    static ShaderInstance own() {
        return shader;
    }

    static boolean isHole(RenderType type) {
        return HOLES.contains(type);
    }

    // late: holes on glass, drawn after the translucent terrain
    public static RenderType type(ResourceLocation texture, boolean late, boolean cull) {
        return TYPES.computeIfAbsent(texture + (late ? "|late" : "") + (cull ? "|cull" : ""), k -> {
            RenderType type = Shards.hole(late ? "ntmarms_bullet_hole_late" : "ntmarms_bullet_hole", texture, cull);
            HOLES.add(type);
            if (late) LATE_TYPES.put(type, Shards.holeDepth(texture, cull));
            UNDER_TYPES.put(type, Shards.under("ntmarms_bullet_hole_under", texture, cull, false));
            return type;
        });
    }

    // of a hole's type: the same only behind water and glass; the depth's (stop) is so already
    static RenderType under(RenderType type) {
        return UNDER_TYPES.getOrDefault(type, type);
    }

    private static RenderType stop(ResourceLocation texture, boolean cull) {
        return TYPES.computeIfAbsent(texture + "|stop" + (cull ? "|cull" : ""), k -> Shards.under("ntmarms_bullet_hole_stop", texture, cull, true));
    }

    // a material of the render port (RenderPort1211) as the render type the holes have on 26.2: only what this
    // shader draws (the spec says how; a spec it does not draw is the caller's mistake)
    static RenderType of(acup.ntmarms.host.render.MaterialSpec spec) {
        boolean late = spec.name().equals("ntmarms_bullet_hole_late"), stop = spec.name().equals("ntmarms_bullet_hole_stop");
        if (!spec.program().equals("ntmarms:core/bullet_hole") || !late && !stop && !spec.name().equals("ntmarms_bullet_hole")
                || spec.layout() != acup.ntmarms.host.render.Layouts.DECAL
                || spec.blend() != (stop ? acup.ntmarms.host.render.Blend.DEPTH : acup.ntmarms.host.render.Blend.TRANSLUCENT)
                || spec.alphaCutout() != (stop ? HolePasses.STOPS : 0.1F) || !spec.depthTest() || spec.depthWrite() != stop || spec.biasScale() != 1.0F || spec.biasConstant() != 10.0F
                || !spec.lightmap() || !spec.overlay() || spec.texture() == null)
            throw new IllegalArgumentException("no render type here draws " + spec);
        ResourceLocation texture = ResourceLocation.parse(spec.texture());
        return stop ? stop(texture, spec.cull()) : type(texture, late, spec.cull());
    }

    // the rings on water: 26.2's TRANSLUCENT_PARTICLE (the particle shader: colour times the world's light, no
    // normal), the particle atlas, culled. No output target of its own: drawn at AFTER_PARTICLES, where the target
    // bound is the particles' under Fabulous and the main one otherwise (26.2: the particles' target)
    static RenderType waterRing(acup.ntmarms.host.render.MaterialSpec spec) {
        if (!spec.program().equals("particle") || spec.layout() != acup.ntmarms.host.render.Layouts.PARTICLE
                || spec.blend() != acup.ntmarms.host.render.Blend.TRANSLUCENT || !spec.cull() || !spec.lightmap()
                || !"minecraft:textures/atlas/particles.png".equals(spec.texture()))
            throw new IllegalArgumentException("no render type here draws " + spec);
        if (waterRing == null) waterRing = Shards.particle(spec.name());
        return waterRing;
    }

    // the tracers', the laser's and the fragments' ribbons: the game's debugQuads without the depth it writes on 1.21.1
    // (26.2's does not): glass, water and clouds behind a tracer were cut out along it
    public static RenderType ribbons() {
        if (ribbons == null) ribbons = Shards.ribbon();
        return ribbons;
    }

    // their second pass (RibbonPasses): the program goes by the frame's depth, so none is bound
    static RenderType ribbonsOver() {
        if (ribbonsOver == null) ribbonsOver = Shards.over("ntmarms_ribbons_over", false, RibbonPasses::bindColour, RibbonPasses::bindMain);
        return ribbonsOver;
    }

    // their depth alone, for the smoke (RibbonPasses.beforeSmoke)
    static RenderType ribbonsDepth() {
        if (ribbonsDepth == null) ribbonsDepth = Shards.ribbonDepth();
        return ribbonsDepth;
    }

    // the smoke's slices once more, by the same program (SlicePasses)
    static RenderType slicesOver() {
        if (slicesOver == null) slicesOver = Shards.over("ntmarms_smoke_slices_over", true, SlicePasses::bind, SlicePasses::unbind);
        return slicesOver;
    }

    // the depth alone of the smoke's slices that cover (SmokeSliceCover)
    public static RenderType smokeCover() {
        if (smokeCover == null) smokeCover = Shards.smokeCover();
        return smokeCover;
    }

    public static boolean isLate(RenderType type) {
        return !LATE_TYPES.isEmpty() && LATE_TYPES.containsKey(type);
    }

    // of a late type: the same holes, their depth alone
    static RenderType depth(RenderType late) {
        return LATE_TYPES.get(late);
    }

    // RenderType's state shards are protected
    private static final class Shards extends RenderType {
        private Shards() {
            super("", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {});
        }

        static RenderType particle(String name) {
            CompositeState state = CompositeState.builder()
                    .setShaderState(new ShaderStateShard(net.minecraft.client.renderer.GameRenderer::getParticleShader))
                    .setTextureState(new TextureStateShard(net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_PARTICLES, false, false))
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setLightmapState(LIGHTMAP)
                    .createCompositeState(false);
            return RenderType.create(name, DefaultVertexFormat.PARTICLE, VertexFormat.Mode.QUADS, 1536, false, true, state);
        }

        static RenderType ribbon() {
            CompositeState state = CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false);
            return RenderType.create("ntmarms_ribbons", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1536, false, true, state);
        }

        static RenderType smokeCover() {
            CompositeState state = CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(DEPTH_WRITE)
                    .createCompositeState(false);
            return RenderType.create("ntmarms_smoke_slices_cover", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1536, false, false, state);
        }

        static RenderType ribbonDepth() {
            CompositeState state = CompositeState.builder()
                    .setShaderState(new ShaderStateShard(RibbonPasses::depthShader))
                    .setCullState(NO_CULL)
                    .setWriteMaskState(DEPTH_WRITE)
                    .setOutputState(new OutputStateShard("ntmarms_depth_only", CoverDepths::bindDepthAlone, RibbonPasses::bindMain))
                    .createCompositeState(false);
            return RenderType.create("ntmarms_ribbons_depth", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1536, false, false, state);
        }

        static RenderType over(String name, boolean sorted, Runnable bind, Runnable unbind) {
            CompositeState state = CompositeState.builder()
                    .setShaderState(new ShaderStateShard(RibbonPasses::shader))
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setDepthTestState(NO_DEPTH_TEST)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE)
                    .setOutputState(new OutputStateShard("ntmarms_colour_only", bind, unbind))
                    .createCompositeState(false);
            return RenderType.create(name, DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1536, false, sorted, state);
        }

        // hole's, the depth written and no colour
        static RenderType holeDepth(ResourceLocation texture, boolean cull) {
            CompositeState state = CompositeState.builder()
                    .setShaderState(new ShaderStateShard(HoleDepths::shader))
                    .setTextureState(new TextureStateShard(texture, false, false))
                    .setCullState(cull ? CULL : NO_CULL)
                    .setWriteMaskState(DEPTH_WRITE)
                    .setLayeringState(POLYGON_OFFSET_LAYERING)
                    .setOutputState(new OutputStateShard("ntmarms_depth_only", CoverDepths::bindDepthAlone, RibbonPasses::bindMain))
                    .createCompositeState(false);
            return RenderType.create("ntmarms_bullet_hole_depth", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, false, false, state);
        }

        // hole's only behind water and glass: its colour, or ({@code stop}) its depth alone
        static RenderType under(String name, ResourceLocation texture, boolean cull, boolean stop) {
            CompositeState state = CompositeState.builder()
                    .setShaderState(new ShaderStateShard(() -> GlassAhead.program(stop ? HolePasses.STOPS : 0F)))
                    .setTextureState(new TextureStateShard(texture, false, false))
                    .setTransparencyState(stop ? NO_TRANSPARENCY : TRANSLUCENT_TRANSPARENCY)
                    .setCullState(cull ? CULL : NO_CULL)
                    .setLightmapState(LIGHTMAP)
                    .setOverlayState(OVERLAY)
                    .setWriteMaskState(stop ? DEPTH_WRITE : COLOR_WRITE)
                    .setLayeringState(POLYGON_OFFSET_LAYERING)
                    .createCompositeState(false);
            return RenderType.create(name, DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, false, false, state);
        }

        static RenderType hole(String name, ResourceLocation texture, boolean cull) {
            CompositeState state = CompositeState.builder()
                    .setShaderState(new ShaderStateShard(HoleRender::program))
                    .setTextureState(new TextureStateShard(texture, false, false))
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(cull ? CULL : NO_CULL)
                    .setLightmapState(LIGHTMAP)
                    .setOverlayState(OVERLAY)
                    .setWriteMaskState(COLOR_WRITE)
                    .setLayeringState(POLYGON_OFFSET_LAYERING)
                    .createCompositeState(false);
            return RenderType.create(name, DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, false, false, state);
        }
    }
}
