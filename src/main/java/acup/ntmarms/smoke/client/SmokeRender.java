package acup.ntmarms.smoke.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;

import org.joml.Matrix4f;
import org.joml.Vector4f;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;

import acup.ntmarms.host.Hook;
import acup.ntmarms.host.HookPoint;
import acup.ntmarms.Config;
import acup.ntmarms.NtmArms;
import acup.ntmarms.smoke.SmokeClouds;
import acup.ntmarms.smoke.SmokeGrid;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Client: the clouds drawn as a volume (technique A of the research). Three steps a frame, three draw calls in all:
 * <ol>
 * <li>after the opaque world and its mobs ({@code AfterOpaqueFeatures}) the depth buffer is copied: the smoke ends at
 * the first solid thing, a wall cuts it, and glass and water drawn later do not hide smoke behind them;</li>
 * <li>after the sky's clouds and the weather ({@code AfterWeather}, see {@link #afterWeather}) every drawn cloud's box goes into a target of its own at a part of the screen's
 * resolution in one draw (36 vertices a box, from {@code gl_VertexID}): the box's far side starts a ray from the camera
 * that gathers smoke through the cell atlas (Beer-Lambert) until the box ends, the depth copy says the world is there,
 * or it lets almost nothing through. Clouds whose boxes meet are one group with one box round them all, and its ray
 * gathers all of theirs at each step (their extinctions add up, the colour is theirs by share), so overlapping clouds
 * are one smoke, not two layers in a wrong order; the noise is the world's, the same in each. The groups go far to
 * near, each over the ones behind;</li>
 * <li>that target is blended over the frame. Where glass or water is in front of the world, the frame is taken apart
 * first: its alpha was cleared before they were drawn (so it ends as their cover), the smoke is marched once to the world
 * and once to the nearest of them, and the smoke behind the glass goes under it (dimmed and tinted by it), the smoke in
 * front of the glass over it ({@code smoke_composite.fsh}). Improved transparency ("fabulous"): with NTM's Flywheel
 * (crankshaft, its translucent terrain OIT on, the default) there is no vanilla transparency chain, Flywheel lays the
 * translucent things over the main target in the main pass, their cover in its alpha and the nearest of them in its
 * depth, and the smoke goes as above. With the vanilla chain glass, water, items, particles, rain and the sky's clouds
 * are in targets of their own, laid over the main one after this: where the smoke may be they are laid first by the
 * smoke as the chain would and cleared in their targets ({@link #fold}), and the smoke goes as above too. A chain whose
 * post effect or shader a resource pack (or a mod's resources) replaced keeps the way before: the smoke behind the
 * glass into the main target, the smoke in front of it into the translucent one.</li>
 * </ol>
 * With an Iris shader pack in use the smoke goes over the pack's finished picture ({@link #afterLevel}), in its own look:
 * drawn through the pack it would hide less (some throw away what is pale) and be lit as something else. The depth of
 * the opaque world is copied where it always is, so a pane of glass does not thin the smoke behind it; the glass itself
 * is under the smoke then.
 * The hand and the gun are drawn after the level and stay in front of the smoke (Iris draws them with the level: left
 * out by their depth). 26.2 draws with the depth reversed
 * (near 1, far and the sky 0) and either depth range: the shader finds where along its ray the copied depth lies by
 * the projection itself, so neither matters.
 */
public final class SmokeRender {
    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("ntmarms", path);
    }

    static final BindGroupLayout MARCH_LAYOUT = BindGroupLayout.builder()
            .withUniform("SmokeInfo", UniformType.UNIFORM_BUFFER)
            .withSampler("SmokeAtlas")
            .withSampler("SceneDepth")
            .build();
    public static final RenderPipeline MARCH = RenderPipeline.builder()
            .withLocation(id("pipeline/smoke_march"))
            .withVertexShader(id("core/smoke_march"))
            .withFragmentShader(id("core/smoke_march"))
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(MARCH_LAYOUT)
            .withColorTargetState(new ColorTargetState(Optional.of(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA), GpuFormat.RGBA8_UNORM,
                    ColorTargetState.WRITE_ALL))
            .withCull(false)
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .build();
    // the same march for the part of the ray in front of the nearest translucent surface (see afterWeather)
    static final BindGroupLayout MARCH_FRONT_LAYOUT = BindGroupLayout.builder()
            .withUniform("SmokeInfo", UniformType.UNIFORM_BUFFER)
            .withSampler("SmokeAtlas")
            .withSampler("SceneDepth")
            .withSampler("OpaqueDepth")
            .build();
    public static final RenderPipeline MARCH_FRONT = RenderPipeline.builder()
            .withLocation(id("pipeline/smoke_march_front"))
            .withVertexShader(id("core/smoke_march"))
            .withFragmentShader(id("core/smoke_march"))
            .withShaderDefine("FRONT")
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(MARCH_FRONT_LAYOUT)
            .withColorTargetState(new ColorTargetState(Optional.of(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA), GpuFormat.RGBA8_UNORM,
                    ColorTargetState.WRITE_ALL))
            .withCull(false)
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .build();
    // the frame's alpha channel alone: cleared before the translucent things are drawn, so that it ends as their cover
    public static final RenderPipeline ALPHA_ZERO = alphaPipeline("smoke_alpha_zero", false, ColorTargetState.WRITE_ALPHA);
    public static final RenderPipeline ALPHA_ONE = alphaPipeline("smoke_alpha_one", true, ColorTargetState.WRITE_ALPHA);
    // a layer of the vanilla chain laid by the fold, emptied where it was laid (colour too: see fold)
    public static final RenderPipeline LAYER_CLEAR = alphaPipeline("smoke_layer_clear", false, ColorTargetState.WRITE_ALL);

    private static RenderPipeline alphaPipeline(String name, boolean one, int write) {
        RenderPipeline.Builder b = RenderPipeline.builder().withLocation(id("pipeline/" + name))
                .withVertexShader("core/screenquad")
                .withFragmentShader(id("core/smoke_alpha"))
                .withColorTargetState(new ColorTargetState(Optional.empty(), GpuFormat.RGBA8_UNORM, write))
                .withPrimitiveTopology(PrimitiveTopology.TRIANGLES);
        if (one) b.withShaderDefine("ALPHA_ONE");
        return b.build();
    }

    static final BindGroupLayout BLEND_LAYOUT = BindGroupLayout.builder()
            .withUniform("SmokeInfo", UniformType.UNIFORM_BUFFER)
            .withSampler("FramePost")
            .withSampler("FrameOpaque")
            .withSampler("SmokeFront")
            .withSampler("SmokeFull")
            .withSampler("Depth0")
            .withSampler("Depth1")
            .build();
    // the smoke put into a frame that has glass or water in it: replaces the frame's pixels (alpha 1 again)
    public static final RenderPipeline COMPOSITE_GLASS = RenderPipeline.builder()
            .withLocation(id("pipeline/smoke_composite_glass"))
            .withVertexShader("core/screenquad")
            .withFragmentShader(id("core/smoke_composite"))
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BLEND_LAYOUT)
            .withColorTargetState(new ColorTargetState(Optional.empty(), GpuFormat.RGBA8_UNORM, ColorTargetState.WRITE_ALL))
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .build();
    // with the transparency chain (improved transparency) glass and water are in a target of their own: the smoke behind
    // them goes into the main target, the smoke in front of them into theirs (smoke_composite.fsh, CHAIN_MAIN/CHAIN_GLASS)
    static final BindGroupLayout CHAIN_MAIN_LAYOUT = BindGroupLayout.builder()
            .withUniform("SmokeInfo", UniformType.UNIFORM_BUFFER)
            .withSampler("FrameOpaque")
            .withSampler("SmokeFront")
            .withSampler("SmokeFull")
            .withSampler("Depth0")
            .withSampler("Depth1")
            .build();
    static final BindGroupLayout CHAIN_GLASS_LAYOUT = BindGroupLayout.builder()
            .withUniform("SmokeInfo", UniformType.UNIFORM_BUFFER)
            .withSampler("FramePost")
            .withSampler("SmokeFront")
            .withSampler("SmokeFull")
            .withSampler("Depth0")
            .withSampler("Depth1")
            .build();
    public static final RenderPipeline COMPOSITE_CHAIN_MAIN = chainPipeline("smoke_composite_chain_main", "CHAIN_MAIN", CHAIN_MAIN_LAYOUT);
    public static final RenderPipeline COMPOSITE_CHAIN_GLASS = chainPipeline("smoke_composite_chain_glass", "CHAIN_GLASS", CHAIN_GLASS_LAYOUT);

    private static RenderPipeline chainPipeline(String name, String define, BindGroupLayout layout) {
        return RenderPipeline.builder()
                .withLocation(id("pipeline/" + name))
                .withVertexShader("core/screenquad")
                .withFragmentShader(id("core/smoke_composite"))
                .withShaderDefine(define)
                .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                .withBindGroupLayout(layout)
                .withColorTargetState(new ColorTargetState(Optional.empty(), GpuFormat.RGBA8_UNORM, ColorTargetState.WRITE_ALL))
                .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
                .build();
    }

    // over a shader pack's picture (afterLevel)
    static final BindGroupLayout PACK_LAYOUT = BindGroupLayout.builder()
            .withUniform("SmokeInfo", UniformType.UNIFORM_BUFFER)
            .withSampler("SmokeFull")
            .withSampler("Depth0")
            .withSampler("Depth1")
            .build();
    public static final RenderPipeline COMPOSITE_PACK = RenderPipeline.builder()
            .withLocation(id("pipeline/smoke_composite_pack"))
            .withVertexShader("core/screenquad")
            .withFragmentShader(id("core/smoke_composite"))
            .withShaderDefine("PACK")
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(PACK_LAYOUT)
            .withColorTargetState(new ColorTargetState(Optional.of(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA), GpuFormat.RGBA8_UNORM,
                    ColorTargetState.WRITE_COLOR))
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .build();

    // the same with NTM's fire laid over the picture first (beforeFire, fireLaid)
    public static final RenderPipeline COMPOSITE_PACK_FIRE = RenderPipeline.builder()
            .withLocation(id("pipeline/smoke_composite_pack_fire"))
            .withVertexShader("core/screenquad")
            .withFragmentShader(id("core/smoke_composite"))
            .withShaderDefine("PACK_FIRE")
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BLEND_LAYOUT)
            .withColorTargetState(new ColorTargetState(Optional.empty(), GpuFormat.RGBA8_UNORM, ColorTargetState.WRITE_COLOR))
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .build();

    // the vanilla transparency chain's layers laid over the main target by the smoke itself (see fold): the frame and
    // the cover (smoke_fold.fsh), and the nearest layer's depth (FOLD_DEPTH)
    static final String[] LAYERS = {"Translucent", "ItemEntity", "Particles", "Weather", "Clouds"};
    // their samplers' names, made once (bindLayers binds them every frame with the chain)
    private static final String[] LAYER_SAMPLERS = java.util.Arrays.stream(LAYERS).map(l -> l + "Sampler").toArray(String[]::new),
            LAYER_DEPTH_SAMPLERS = java.util.Arrays.stream(LAYERS).map(l -> l + "DepthSampler").toArray(String[]::new);
    static final BindGroupLayout FOLD_LAYOUT = foldLayout(true);
    static final BindGroupLayout FOLD_DEPTH_LAYOUT = foldLayout(false);
    public static final RenderPipeline FOLD = RenderPipeline.builder()
            .withLocation(id("pipeline/smoke_fold"))
            .withVertexShader("core/screenquad")
            .withFragmentShader(id("core/smoke_fold"))
            .withBindGroupLayout(FOLD_LAYOUT)
            .withColorTargetState(new ColorTargetState(Optional.empty(), GpuFormat.RGBA8_UNORM, ColorTargetState.WRITE_ALL))
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .build();
    public static final RenderPipeline FOLD_DEPTH = RenderPipeline.builder()
            .withLocation(id("pipeline/smoke_fold_depth"))
            .withVertexShader("core/screenquad")
            .withFragmentShader(id("core/smoke_fold"))
            .withShaderDefine("FOLD_DEPTH")
            .withBindGroupLayout(FOLD_DEPTH_LAYOUT)
            .withColorTargetState(new ColorTargetState(Optional.empty(), GpuFormat.R32_FLOAT, ColorTargetState.WRITE_ALL))
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .build();

    private static BindGroupLayout foldLayout(boolean color) {
        BindGroupLayout.Builder b = BindGroupLayout.builder();
        if (color) b.withSampler("MainSampler");
        b.withSampler("MainDepthSampler");
        for (String l : LAYERS) b.withSampler(l + "Sampler").withSampler(l + "DepthSampler");
        return b.build();
    }

    public static final RenderPipeline COMPOSITE = RenderPipeline.builder()
            .withLocation(id("pipeline/smoke_composite"))
            .withVertexShader("core/screenquad")
            .withFragmentShader("core/blit_screen")
            .withBindGroupLayout(BindGroupLayouts.IN_SAMPLER)
            .withColorTargetState(new ColorTargetState(Optional.of(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA), GpuFormat.RGBA8_UNORM,
                    ColorTargetState.WRITE_COLOR))
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .build();

    // SmokeInfo's bytes and the noise's lattice: core's (SmokeMarch)
    static final int UBO_SIZE = SmokeMarch.INFO_SIZE;
    static final int ANCHOR = SmokeMarch.ANCHOR;
    // SmokeInfo: a params buffer of the port, written in place each frame that marches (a ring of mappable buffers)
    private static int params = acup.ntmarms.host.render.RenderPort.NONE;
    private static final SmokeMarch.Frame FRAME = new SmokeMarch.Frame();
    private static GpuTexture depth, target;
    private static GpuTextureView depthView, targetView;
    private static int depthW, depthH, targetW, targetH;
    private static GpuFormat depthFormat;
    private static boolean copied, irisPack;
    // glass and water in the frame (see afterWeather): the frame before them, the frame after them, the depth after them,
    // and the smoke in front of the nearest of them
    private static final Copy OPAQUE_COLOR = new Copy("Smoke opaque frame", GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING);

    private static final Copy POST_COLOR = new Copy("Smoke frame", GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING);
    // only for the stands' old way (standOld): the depth with glass copied instead of read where it is
    private static final Copy POST_DEPTH = new Copy("Smoke depth with glass", GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING);
    private static final Copy FRONT = new Copy("Smoke in front", GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_TEXTURE_BINDING);
    // the depth now, for SmokeFront, which draws into the frame's
    private static final Copy DEPTH_NOW = new Copy("Smoke depth before its front", GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING);
    // POST_COLOR is this frame's already (copyNow)
    private static boolean postCopied;
    // the frame's alpha was cleared in afterOpaque and not yet put back
    private static boolean alphaCleared;
    // this frame is a shader pack's: the smoke waits for its picture (afterLevel)
    private static boolean overPack;
    // the part of the screen this frame's smoke can colour (x, y from the bottom left, width, height), or null: all of
    // it (see screenRect); the copies, the alpha and the composite are only done there
    private static int[] rect;

    /**
     * The stands only: the way before 2026-11-18 (the copies and the composite over the whole screen, the depth with
     * glass copied, the smoke in front of glass marched even where all of it is, a ray stopped at 1% let through), to
     * set the same frame against it.
     */
    public static int standOld;
    /** Parts of {@link #standOld}: the whole screen, the depth with glass copied, the front marched, a ray to 1%. */
    public static final int OLD_RECT = SmokePlan.OLD_RECT, OLD_DEPTH = SmokePlan.OLD_DEPTH, OLD_FRONT = SmokePlan.OLD_FRONT,
            OLD_THROUGH = SmokePlan.OLD_THROUGH, OLD = SmokePlan.OLD;
    /** The stands only: the noise's time (seconds) and the partial tick held, so that two frames are the same; NaN: live. */
    public static float standSeconds = Float.NaN;
    /** A ray stops when this much light is let through (1% before 2026-11-18). */
    static final float THROUGH_MIN = SmokePlan.THROUGH_MIN;

    /** A texture of the frame's size (or a divisor of it) made again when that changes. */
    private static final class Copy {
        final String name;
        final int usage;
        GpuTexture tex;
        GpuTextureView view;
        int w, h;
        GpuFormat format;

        Copy(String name, int usage) {
            this.name = name;
            this.usage = usage;
        }

        GpuTextureView ensure(GpuFormat f, int width, int height) {
            if (tex == null || w != width || h != height || format != f) {
                close();
                w = width;
                h = height;
                format = f;
                tex = RenderSystem.getDevice().createTexture(() -> name, usage, f, width, height, 1, 1);
                view = RenderSystem.getDevice().createTextureView(tex);
            }
            return view;
        }

        void close() {
            if (view != null) view.close();
            if (tex != null) tex.close();
            view = null;
            tex = null;
            w = h = 0;
        }
    }
    // what the frame does (core): the quality, the passes that threw, the way with glass and its steps; the card's timer
    private static final SmokePlan PLAN = new SmokePlan();
    private static final SmokeTimer TIMER = new SmokeTimer();
    private static final java.util.function.BooleanSupplier IRIS = SmokeRender::irisPack;
    private static long irisChecked;
    private static int drawnLast, groupsLast;

    private SmokeRender() {
    }

    public static void register(net.neoforged.bus.api.IEventBus modBus) {
        modBus.addListener(net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent.class, e -> {
            e.registerPipeline(MARCH);
            e.registerPipeline(MARCH_FRONT);
            e.registerPipeline(ALPHA_ZERO);
            e.registerPipeline(ALPHA_ONE);
            e.registerPipeline(LAYER_CLEAR);
            e.registerPipeline(COMPOSITE_GLASS);
            e.registerPipeline(COMPOSITE_CHAIN_MAIN);
            e.registerPipeline(COMPOSITE_CHAIN_GLASS);
            e.registerPipeline(COMPOSITE_PACK);
            e.registerPipeline(COMPOSITE_PACK_FIRE);
            e.registerPipeline(FOLD);
            e.registerPipeline(FOLD_DEPTH);
            e.registerPipeline(COMPOSITE);
        });
    }

    /** Quality: 0 off, 1 low, 2 medium, 3 high, 4 ultra; {@code slices} counts as low (SmokePlan). */
    static int quality() {
        return SmokePlan.quality(Config.smokeQuality);
    }

    // the share of the screen's width and height the volume is drawn at
    private static int divisor(int q) {
        return SmokePlan.divisor(q);
    }

    static float stepLength(int q) {
        return SmokePlan.stepLength(q);
    }

    static int maxSteps(int q) {
        return SmokePlan.maxSteps(q);
    }

    /** Whether the volume is marched: smokeQuality not slices (or a shader pack in use), the pass did not fail. */
    public static boolean wanted() {
        return PLAN.wantedOverPack(Config.smokeQuality, IRIS, System.nanoTime());
    }

    /** Whether the clouds are drawn as slices ({@link SmokeSlices}) instead: asked for, or the march cannot be used. */
    public static boolean slicesWanted() {
        return PLAN.slicesWantedOverPack(Config.smokeQuality, IRIS, System.nanoTime());
    }

    /** Clouds and groups of them marched in the last frame (the stand). */
    public static int[] drawnLast() {
        return new int[] {drawnLast, groupsLast};
    }

    /** Whether a cloud's volume was drawn in the last frame (else the screen layer stands in when inside). */
    public static boolean drawingVolume() {
        return wanted() && drawnLast > 0;
    }

    // Iris with a shader pack draws the level into its own targets: a pass of ours in it would land in the wrong one (research 3.2)
    public static boolean irisPack() {
        long now = System.currentTimeMillis();
        if (now - irisChecked < 1000) return irisPack;
        irisChecked = now;
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            Object it = api.getMethod("getInstance").invoke(null);
            irisPack = (Boolean) api.getMethod("isShaderPackInUse").invoke(it);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            irisPack = false;
        }
        return irisPack;
    }

    private static Object irisHand;
    private static java.lang.reflect.Method irisHandActive;
    private static boolean irisHandLooked;

    /** Whether Iris is drawing the hand now: with a shader pack it does so amid the level, by a projection of its own. */
    static boolean irisHand() {
        if (!irisHandLooked) {
            irisHandLooked = true;
            try {
                Class<?> c = Class.forName("net.irisshaders.iris.pathways.HandRenderer");
                irisHandActive = c.getMethod("isActive");
                irisHand = c.getField("INSTANCE").get(null);
            } catch (ReflectiveOperationException | LinkageError e) {
                irisHandActive = null;
            }
        }
        if (irisHandActive == null) return false;
        try {
            return (Boolean) irisHandActive.invoke(irisHand);
        } catch (ReflectiveOperationException | RuntimeException e) {
            irisHandActive = null;
            return false;
        }
    }

    // the drawn clouds whose box is in the view this frame
    private static final List<SmokeAtlasSlots.Slot> VISIBLE = new ArrayList<>();
    // the render thread's arrays and matrices, refilled each frame: a cloud's occupied box, the part of the screen, a
    // copy's corner, the chain's layers, the bobbing and the projection times the view
    private static final int[] GRID_BOX = new int[6], RECT = new int[4], CORNER = new int[2];
    private static final RenderTarget[] LAYER_TARGETS = new RenderTarget[LAYERS.length];
    private static final com.mojang.blaze3d.vertex.PoseStack BOB = new com.mojang.blaze3d.vertex.PoseStack();
    private static final Matrix4f PROJ_VIEW = new Matrix4f();
    // a pass's clear colour: blaze3d takes it as Vector4fc and only reads it (x, y, z, w, get(ByteBuffer); no cast to
    // Vector4f in com.mojang.blaze3d), and Optional cannot change
    private static final org.joml.Vector4fc CLEAR = new Vector4f(0F, 0F, 0F, 0F);
    private static final Optional<org.joml.Vector4fc> CLEARED = Optional.of(CLEAR);

    // whether any of the cloud's box (the shader's: the occupied cells and one around them) is inside the view frustum
    private static boolean inView(acup.ntmarms.smoke.SmokeCloud c, net.minecraft.client.renderer.culling.Frustum frustum) {
        // a new AABB a cloud: Frustum takes only that (its cubeInFrustum is private), and an AABB cannot be refilled
        int[] b = c.grid.box(GRID_BOX);
        return frustum.isVisible(new net.minecraft.world.phys.AABB(c.baseX() + b[0] - 1, c.baseY() + b[1] - 1, c.baseZ() + b[2] - 1,
                c.baseX() + b[3] + 2, c.baseY() + b[4] + 2, c.baseZ() + b[5] + 2));
    }

    // the transparency chain's target for glass and water (improved transparency), or null without the chain
    private static RenderTarget chainTarget() {
        return Minecraft.getInstance().levelRenderer.translucentTarget();
    }

    /** Whether the frame's translucent layers go to targets of their own, laid together by their depths at its end. */
    static boolean chained() {
        return chainTarget() != null;
    }

    /**
     * The vanilla transparency chain's layers as its post effect takes them (translucent, item entity, particles,
     * weather, clouds), or null: when the chain is not the game's own (a resource pack or a mod's resources gave it
     * another post effect or shader; a mod changing it in code is not seen) or a layer is not as the main target is.
     * Then the smoke is split between the main and the translucent target as before 2026-11-19 (COMPOSITE_CHAIN_*). A layer nothing has drawn into yet this frame is
     * null in it (the frame graph makes it first for the chain, empty: the sky's clouds with the clouds off).
     */
    private static RenderTarget[] foldLayers(RenderTarget main) {
        if (!vanillaChain()) return null;
        var lr = Minecraft.getInstance().levelRenderer;
        RenderTarget[] t = LAYER_TARGETS;
        java.util.Arrays.fill(t, null);
        for (int i = 0; i < t.length; i++) {
            RenderTarget r = layer(lr, i);
            if (r == null) {
                // the chain's own target is there whenever the chain is
                if (i == 0) return null;
                continue;
            }
            if (r.width != main.width || r.height != main.height || r.getColorTexture() == null || r.getDepthTexture() == null
                    || r.getColorTexture().getFormat() != GpuFormat.RGBA8_UNORM) return null;
            t[i] = r;
        }
        return t;
    }

    // a layer's target, or null: none, or not made yet this frame (the frame graph's get() throws then)
    private static RenderTarget layer(net.minecraft.client.renderer.LevelRenderer lr, int i) {
        try {
            return switch (i) {
                case 0 -> lr.translucentTarget();
                case 1 -> lr.itemEntityTarget();
                case 2 -> lr.particlesTarget();
                case 3 -> lr.weatherTarget();
                default -> lr.cloudsTarget();
            };
        } catch (RuntimeException e) {
            return null;
        }
    }

    // a texture of one transparent texel: stands in for a layer not made yet (alpha 0, so the fold leaves it out)
    private static final Copy NO_LAYER = new Copy("Smoke no layer", GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_COPY_DST);

    private static long chainChecked;
    private static boolean chainVanilla;

    // whether the transparency chain's post effect and its shader come from the game's own resources (checked once a second)
    static boolean vanillaChain() {
        long now = System.currentTimeMillis();
        if (now - chainChecked < 1000) return chainVanilla;
        chainChecked = now;
        boolean was = chainVanilla;
        var rm = Minecraft.getInstance().getResourceManager();
        chainVanilla = fromVanilla(rm, "post_effect/transparency.json") && fromVanilla(rm, "shaders/post/transparency.fsh");
        if (was != chainVanilla) NtmArms.LOGGER.debug("Smoke: the transparency chain is {}", chainVanilla ? "the game's own" : "changed by a pack or a mod");
        return chainVanilla;
    }

    private static boolean fromVanilla(net.minecraft.server.packs.resources.ResourceManager rm, String path) {
        try {
            var r = rm.getResource(Identifier.withDefaultNamespace(path));
            return r.isPresent() && "vanilla".equals(r.get().sourcePackId());
        } catch (RuntimeException e) {
            return false;
        }
    }

    // the depth of the nearest of the chain's layers (FOLD_DEPTH), the frame's size
    private static final Copy NEAR_DEPTH = new Copy("Smoke nearest layer depth", GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_TEXTURE_BINDING);

    /**
     * With the vanilla chain: its layers laid over the main target where the smoke may be (rect), as the chain would lay
     * them, the main target's alpha left as their cover, and cleared there in their own targets, colour and alpha (the
     * chain then has nothing to lay there; with only their alpha cleared the stand still found their colour added
     * once more, on GL, though the chain's shader leaves a layer of alpha 0 out: the cause was not found).
     * So the smoke goes over a frame with everything in it, as without the chain, and the particles, the rain and the
     * sky's clouds behind it are under it (the chain laid them over it). The frame before is
     * kept in OPAQUE_COLOR, the nearest layer's depth (over the whole screen) in NEAR_DEPTH.
     */
    private static void fold(RenderTarget main, RenderTarget[] layers) {
        var device = RenderSystem.getDevice();
        var nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
        GpuTexture color = main.getColorTexture();
        OPAQUE_COLOR.ensure(color.getFormat(), main.width, main.height);
        copyPart(color, OPAQUE_COLOR.tex, main.width, main.height);
        NEAR_DEPTH.ensure(GpuFormat.R32_FLOAT, main.width, main.height);
        if (NO_LAYER.tex == null) {
            NO_LAYER.ensure(GpuFormat.RGBA8_UNORM, 1, 1);
            device.createCommandEncoder().clearColorTexture(NO_LAYER.tex, CLEAR);
        }
        // the depth first: it reads the layers before they are cleared; then the main target and the clearing one after
        // the other, so that little can fail between them (a layer left would be laid twice)
        try (RenderPass pass = device.createCommandEncoder().createRenderPass(() -> "Smoke nearest layer", NEAR_DEPTH.view, Optional.empty())) {
            pass.setPipeline(FOLD_DEPTH);
            RenderSystem.bindDefaultUniforms(pass);
            bindLayers(pass, main, layers, nearest);
            pass.draw(3, 1, 0, 0);
        }
        try (RenderPass pass = device.createCommandEncoder().createRenderPass(() -> "Smoke chain layers", main.getColorTextureView(), Optional.empty())) {
            scissor(pass);
            pass.setPipeline(FOLD);
            RenderSystem.bindDefaultUniforms(pass);
            pass.bindTexture("MainSampler", OPAQUE_COLOR.view, nearest);
            bindLayers(pass, main, layers, nearest);
            pass.draw(3, 1, 0, 0);
        }
        // each layer cleared even if one fails: one left is laid twice, by this and by the chain
        RuntimeException failed = null;
        for (RenderTarget l : layers) {
            if (l == null) continue;
            try {
                alphaPass(l, LAYER_CLEAR);
            } catch (RuntimeException ex) {
                failed = ex;
            }
        }
        if (failed != null) throw failed;
    }

    private static void bindLayers(RenderPass pass, RenderTarget main, RenderTarget[] layers, com.mojang.blaze3d.textures.GpuSampler nearest) {
        pass.bindTexture("MainDepthSampler", main.getDepthTextureView(), nearest);
        for (int i = 0; i < layers.length; i++) {
            RenderTarget l = layers[i];
            pass.bindTexture(LAYER_SAMPLERS[i], l != null ? l.getColorTextureView() : NO_LAYER.view, nearest);
            pass.bindTexture(LAYER_DEPTH_SAMPLERS[i], l != null ? l.getDepthTextureView() : NO_LAYER.view, nearest);
        }
    }

    // how glass was told from the rest in the last frame that marched: "none" (nothing marched), "alpha" (the frame's
    // alpha), "fold" (the vanilla chain's layers laid first, see fold) or "chain" (the transparency chain's target, a
    // chain changed by a pack or a mod); for the stand
    public static String glassMode() {
        return PLAN.modeName();
    }

    private static void alphaPass(RenderTarget main, RenderPipeline pipeline) {
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Smoke alpha", main.getColorTextureView(), Optional.empty())) {
            scissor(pass);
            pass.setPipeline(pipeline);
            RenderSystem.bindDefaultUniforms(pass);
            pass.draw(3, 1, 0, 0);
        }
    }

    /**
     * AfterOpaqueFeatures: the world's depth before glass and water. Only when a drawn cloud is in the view: with none
     * the depth is not copied and nothing is marched or laid over the frame.
     */
    @Hook(HookPoint.SMOKE_DRAW)
    public static void afterOpaque(RenderLevelStageEvent.AfterOpaqueFeatures e) {
        copied = postCopied = overPack = false;
        rect = null;
        VISIBLE.clear();
        if (!wanted() || SmokeAtlas.drawn().isEmpty()) return;
        var camera = e.getLevelRenderState().cameraRenderState;
        // the frustum is the camera's own unless the F4 frustum capture froze it
        boolean cull = camera.initialized && !camera.isFrustumCaptured;
        for (SmokeAtlasSlots.Slot s : SmokeAtlas.drawn()) if (!cull || inView(s.cloud(), camera.cullFrustum)) VISIBLE.add(s);
        if (VISIBLE.isEmpty()) return;
        long t0 = System.nanoTime();
        try {
            timerBegin(RenderSystem.getDevice());
            RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
            GpuTexture src = main.getDepthTexture();
            if (src == null) return;
            projView = camera.initialized ? projView(camera, e.getModelViewMatrix()) : null;
            rect = !SmokePlan.rect(standOld, projView != null) ? null : SmokeMarch.screenRect(VISIBLE, projView, camera.pos.x, camera.pos.y, camera.pos.z, main.width, main.height, divisor(quality()), RECT);
            if (depth == null || depthW != main.width || depthH != main.height || depthFormat != src.getFormat()) {
                closeDepth();
                depthW = main.width;
                depthH = main.height;
                depthFormat = src.getFormat();
                depth = RenderSystem.getDevice().createTexture(() -> "Smoke scene depth", GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
                        depthFormat, depthW, depthH, 1, 1);
                depthView = RenderSystem.getDevice().createTextureView(depth);
            }
            copyPart(src, depth, depthW, depthH);
            copied = true;
            overPack = irisPack();
            if (!overPack && SmokePlan.clearsAlpha(chainTarget() != null)) {
                // the frame before glass and water, and its alpha at 0: what they draw then leaves their cover in it
                GpuTexture color = main.getColorTexture();
                OPAQUE_COLOR.ensure(color.getFormat(), main.width, main.height);
                copyPart(color, OPAQUE_COLOR.tex, main.width, main.height);
                alphaPass(main, ALPHA_ZERO);
                alphaCleared = true;
            }
            mark(1);
        } catch (RuntimeException ex) {
            fail("depth copy", ex);
        } finally {
            SmokeStats.add(SmokeStats.COPY, System.nanoTime() - t0);
        }
    }

    /**
     * AfterWeather: the clouds marched and laid over the frame. This late because the game draws the sky's own clouds
     * after the whole main pass (its "clouds" pass, then "weather"): they test against the world's depth, which smoke
     * does not write, so smoke laid down before them would have them drawn over it wherever the sky is behind it, and
     * show them through its edges. After them the smoke covers them as it covers the sky. The price: rain in front of
     * a cloud is covered by it too (with the vanilla transparency chain, "fabulous", the sky's clouds, the rain and the
     * rest of its layers are laid first where the smoke may be, see fold; a chain a pack changed lays them after this,
     * over the smoke).
     */
    @Hook(HookPoint.SMOKE_DRAW)
    public static void afterWeather(RenderLevelStageEvent.AfterWeather e) {
        if (!overPack) lay(e);
    }

    /**
     * AfterLevel: with a shader pack the smoke goes over its finished picture, in the main target by now, with the level's
     * projection and depth still there.
     */
    @Hook(HookPoint.SMOKE_DRAW)
    public static void afterLevel(RenderLevelStageEvent.AfterLevel e) {
        if (overPack) lay(e);
        overPack = false;
        fireDepth = null;
    }

    // with a shader pack: the depth NTM's fire was laid over the picture by, before the smoke; null: no fire
    private static GpuTextureView fireDepth;

    /** With a shader pack, NTM's fire about to be laid over its picture: the picture without it kept for the smoke behind the fire. */
    public static void beforeFire() {
        if (!overPack || !copied || !wanted()) return;
        RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        OPAQUE_COLOR.ensure(main.getColorTexture().getFormat(), main.width, main.height);
        copyPart(main.getColorTexture(), OPAQUE_COLOR.tex, main.width, main.height);
    }

    /** The fire is laid: the depth it was drawn by, with it and the hand in it. */
    public static void fireLaid(GpuTextureView depth) {
        if (overPack && copied) fireDepth = depth;
    }

    private static void lay(RenderLevelStageEvent e) {
        try {
            marchAndLay(e);
        } finally {
            postCopied = false;
            SmokeLights.drop();
            // whatever happened, the frame must not leave with the alpha cleared in afterOpaque
            if (alphaCleared) {
                alphaCleared = false;
                try {
                    alphaPass(Minecraft.getInstance().gameRenderer.mainRenderTarget(), ALPHA_ONE);
                } catch (RuntimeException ex) {
                    NtmArms.LOGGER.debug("Smoke: the frame's alpha was not put back", ex);
                }
            }
            mark(7);
            TIMER.end();
        }
    }

    private static void marchAndLay(RenderLevelStageEvent e) {
        drawnLast = groupsLast = 0;
        PLAN.none();
        if (!copied || !wanted()) return;
        copied = false;
        List<SmokeAtlasSlots.Slot> slots = VISIBLE;
        if (slots.isEmpty() || SmokeAtlas.view() == null) return;
        long t0 = System.nanoTime();
        try {
            int q = quality();
            RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
            int div = divisor(q);
            // with the camera in a cloud's box the smoke fills the screen and is soft all over: marched a step coarser
            // (high: at a third of the screen, ultra: a half) and laid over the frame upscaled by depth
            Vec3 eye = e.getLevelRenderState().cameraRenderState.pos;
            boolean lowInside = SmokePlan.lowInside(div, div <= 2 && SmokeMarch.cameraInBox(slots, eye.x, eye.y, eye.z));
            if (lowInside) div++;
            int w = Math.max(1, main.width / div), h = Math.max(1, main.height / div);
            if (target == null || targetW != w || targetH != h) {
                closeTarget();
                targetW = w;
                targetH = h;
                target = RenderSystem.getDevice().createTexture(() -> "Smoke volume", GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_TEXTURE_BINDING,
                        GpuFormat.RGBA8_UNORM, w, h, 1, 1);
                targetView = RenderSystem.getDevice().createTextureView(target);
            }
            // glass or water may be in the frame: the depth and the frame as they are now, and a target for the smoke in front.
            // Without the chain they are in the main target (its alpha their cover); with it in the chain's own target,
            // over the opaque world in the main one; the vanilla chain: its layers laid first (fold), then as without it.
            // The steps are the plan's (SmokePlan.lay), each done here
            RenderTarget chain = alphaCleared || overPack ? null : chainTarget();
            RenderTarget[] layers = chain != null ? foldLayers(main) : null;
            int mode = overPack ? PLAN.layOverPack(fireDepth != null) : PLAN.lay(alphaCleared, chain != null, layers != null, standOld);
            mark(2);
            postDepthView = null;
            // the target with glass: the chain's, or the main one (after the fold too)
            RenderTarget with = mode == SmokePlan.CHAIN ? chain : main;
            for (int i = 0; i < PLAN.befores; i++) {
                switch (PLAN.before[i]) {
                    case SmokePlan.FOLD_LAYERS -> fold(main, layers);
                    // the depth with glass is read where it is: nothing draws into it while the smoke is marched and laid
                    case SmokePlan.DEPTH_NEAR -> postDepthView = NEAR_DEPTH.view;
                    case SmokePlan.DEPTH_COPY -> {
                        POST_DEPTH.ensure(depthFormat, depthW, depthH);
                        RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(with.getDepthTexture(), POST_DEPTH.tex, 0, 0, 0, 0, 0, depthW, depthH);
                        postDepthView = POST_DEPTH.view;
                    }
                    case SmokePlan.DEPTH_TARGET -> postDepthView = with.getDepthTextureView();
                    // where it is too: nothing draws into it any more
                    case SmokePlan.DEPTH_FIRE -> {
                    }
                    case SmokePlan.COPY_POST -> {
                        if (postCopied) continue;
                        POST_COLOR.ensure(with.getColorTexture().getFormat(), with.width, with.height);
                        copyPart(with.getColorTexture(), POST_COLOR.tex, with.width, with.height);
                    }
                    case SmokePlan.COPY_OPAQUE -> {
                        OPAQUE_COLOR.ensure(main.getColorTexture().getFormat(), main.width, main.height);
                        copyPart(main.getColorTexture(), OPAQUE_COLOR.tex, main.width, main.height);
                    }
                    case SmokePlan.FRONT_TARGET -> FRONT.ensure(GpuFormat.RGBA8_UNORM, w, h);
                    default -> throw new IllegalStateException("smoke step " + PLAN.before[i]);
                }
            }
            var port = acup.ntmarms.RenderPort26.INSTANCE;
            if (params == acup.ntmarms.host.render.RenderPort.NONE) params = port.params("Smoke info");
            port.prepareMap(params, UBO_SIZE);
            Vec3 cam = e.getLevelRenderState().cameraRenderState.pos;
            SmokeMarch.prepare(FRAME, slots, cam.x, cam.y, cam.z);
            boolean held = !Float.isNaN(standSeconds);
            float partial = held ? 1F : Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
            float seconds = held ? standSeconds : (float) ((System.nanoTime() / 1_000_000L) % 3_600_000L) / 1000F;
            boolean zeroToOne = RenderSystem.getDevice().getDeviceInfo().isZZeroToOne();
            SmokeMarch.Frame f = frame(FRAME, e.getModelViewMatrix(), cam, depthW, w, depthH, h, q, lowInside, partial, seconds, zeroToOne, standOld, projView);
            int groups;
            try {
                groups = SmokeMarch.write(port, params, f);
            } finally {
                f.view = f.projView = null;
            }
            var device = RenderSystem.getDevice();
            var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
            var nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
            mark(3);
            long tm = System.nanoTime(), tc = 0;
            for (int i = 0; i < PLAN.afters; i++) {
                switch (PLAN.after[i]) {
                    // the smoke from the eye to the nearest translucent surface, where there is one
                    case SmokePlan.MARCH_FRONT -> {
                        try (RenderPass pass = device.createCommandEncoder().createRenderPass(() -> "Smoke march in front", FRONT.view, CLEARED,
                                null, OptionalDouble.empty())) {
                            pass.setPipeline(MARCH_FRONT);
                            RenderSystem.bindDefaultUniforms(pass);
                            pass.setUniform("SmokeInfo", acup.ntmarms.RenderPort26.INSTANCE.mapped(params));
                            pass.bindTexture("SmokeAtlas", SmokeAtlas.view(), sampler);
                            pass.bindTexture("SceneDepth", mode == SmokePlan.PACK ? fireDepth : postDepthView, nearest);
                            pass.bindTexture("OpaqueDepth", depthView, nearest);
                            pass.draw(36 * groups, 1, 0, 0);
                        }
                    }
                    case SmokePlan.MARCH -> {
                        mark(4);
                        try (RenderPass pass = device.createCommandEncoder().createRenderPass(() -> "Smoke march", targetView, CLEARED,
                                null, OptionalDouble.empty())) {
                            pass.setPipeline(MARCH);
                            RenderSystem.bindDefaultUniforms(pass);
                            pass.setUniform("SmokeInfo", acup.ntmarms.RenderPort26.INSTANCE.mapped(params));
                            pass.bindTexture("SmokeAtlas", SmokeAtlas.view(), sampler);
                            pass.bindTexture("SceneDepth", depthView, nearest);
                            pass.draw(36 * groups, 1, 0, 0);
                        }
                        mark(5);
                        SmokeStats.add(SmokeStats.MARCH, System.nanoTime() - tm);
                        tc = System.nanoTime();
                    }
                    // the main target: the world with the smoke behind the glass; the chain's: the smoke in front over the glass
                    case SmokePlan.COMPOSITE_CHAIN_MAIN -> {
                        try (RenderPass pass = device.createCommandEncoder().createRenderPass(() -> "Smoke composite behind glass", main.getColorTextureView(), Optional.empty())) {
                            scissor(pass);
                            RenderSystem.bindDefaultUniforms(pass);
                            pass.setPipeline(COMPOSITE_CHAIN_MAIN);
                            pass.bindTexture("FrameOpaque", OPAQUE_COLOR.view, nearest);
                            bindSmoke(pass, sampler, nearest);
                            pass.draw(3, 1, 0, 0);
                        }
                    }
                    case SmokePlan.COMPOSITE_CHAIN_GLASS -> {
                        try (RenderPass pass = device.createCommandEncoder().createRenderPass(() -> "Smoke composite in front of glass", chain.getColorTextureView(), Optional.empty())) {
                            scissor(pass);
                            RenderSystem.bindDefaultUniforms(pass);
                            pass.setPipeline(COMPOSITE_CHAIN_GLASS);
                            pass.bindTexture("FramePost", POST_COLOR.view, nearest);
                            bindSmoke(pass, sampler, nearest);
                            pass.draw(3, 1, 0, 0);
                        }
                    }
                    case SmokePlan.COMPOSITE_GLASS -> {
                        try (RenderPass pass = device.createCommandEncoder().createRenderPass(() -> "Smoke composite", main.getColorTextureView(), Optional.empty())) {
                            scissor(pass);
                            RenderSystem.bindDefaultUniforms(pass);
                            pass.setPipeline(COMPOSITE_GLASS);
                            pass.bindTexture("FramePost", POST_COLOR.view, nearest);
                            pass.bindTexture("FrameOpaque", OPAQUE_COLOR.view, nearest);
                            bindSmoke(pass, sampler, nearest);
                            pass.draw(3, 1, 0, 0);
                        }
                    }
                    case SmokePlan.COMPOSITE -> {
                        try (RenderPass pass = device.createCommandEncoder().createRenderPass(() -> "Smoke composite", main.getColorTextureView(), Optional.empty())) {
                            scissor(pass);
                            RenderSystem.bindDefaultUniforms(pass);
                            pass.setPipeline(COMPOSITE);
                            pass.bindTexture("InSampler", targetView, sampler);
                            pass.draw(3, 1, 0, 0);
                        }
                    }
                    case SmokePlan.COMPOSITE_PACK -> {
                        try (RenderPass pass = device.createCommandEncoder().createRenderPass(() -> "Smoke over the shader pack", main.getColorTextureView(), Optional.empty())) {
                            scissor(pass);
                            RenderSystem.bindDefaultUniforms(pass);
                            pass.setPipeline(COMPOSITE_PACK);
                            pass.setUniform("SmokeInfo", acup.ntmarms.RenderPort26.INSTANCE.mapped(params));
                            pass.bindTexture("SmokeFull", targetView, sampler);
                            pass.bindTexture("Depth0", depthView, nearest);
                            pass.bindTexture("Depth1", postDepthView, nearest);
                            pass.draw(3, 1, 0, 0);
                        }
                    }
                    case SmokePlan.COMPOSITE_PACK_FIRE -> {
                        try (RenderPass pass = device.createCommandEncoder().createRenderPass(() -> "Smoke over the shader pack and the fire", main.getColorTextureView(), Optional.empty())) {
                            scissor(pass);
                            RenderSystem.bindDefaultUniforms(pass);
                            pass.setPipeline(COMPOSITE_PACK_FIRE);
                            pass.bindTexture("FramePost", POST_COLOR.view, nearest);
                            pass.bindTexture("FrameOpaque", OPAQUE_COLOR.view, nearest);
                            pass.setUniform("SmokeInfo", acup.ntmarms.RenderPort26.INSTANCE.mapped(params));
                            pass.bindTexture("SmokeFront", FRONT.view, sampler);
                            pass.bindTexture("SmokeFull", targetView, sampler);
                            pass.bindTexture("Depth0", depthView, nearest);
                            pass.bindTexture("Depth1", fireDepth, nearest);
                            pass.draw(3, 1, 0, 0);
                        }
                    }
                    default -> throw new IllegalStateException("smoke step " + PLAN.after[i]);
                }
            }
            // the glass composite wrote the alpha back as 1
            alphaCleared = false;
            // what the smoke behind NTM's lights took from them, by this frame's smoke info
            if (mode == SmokePlan.ALPHA || mode == SmokePlan.PACK) SmokeLights.lay(e.getModelViewMatrix(), mode == SmokePlan.PACK);
            SmokeStats.add(SmokeStats.COMPOSITE, System.nanoTime() - tc);
            mark(6);
            acup.ntmarms.RenderPort26.INSTANCE.rotate(params);
            drawnLast = slots.size();
            groupsLast = groups;
            // a pass that failed once and has drawn well for a minute since is forgiven
            PLAN.drewWell(System.nanoTime());
        } catch (RuntimeException ex) {
            fail("raymarch", ex);
        }
    }

    // SmokeInfo's numbers from the frame, worked out as marchAndLay worked them out before the port (SmokeMarchBitTest)
    static SmokeMarch.Frame frame(SmokeMarch.Frame f, org.joml.Matrix4fc view, Vec3 cam, int depthW, int w, int depthH, int h, int q,
            boolean lowInside, float partial, float seconds, boolean zeroToOne, int standOld, Matrix4f projView) {
        return SmokePlan.frame(f, view, cam.x, cam.y, cam.z, depthW, w, depthH, h, q, lowInside, partial, seconds, zeroToOne, standOld, projView);
    }

    // the two marches, the depths and the smoke info the glass composites read
    private static void bindSmoke(RenderPass pass, com.mojang.blaze3d.textures.GpuSampler linear, com.mojang.blaze3d.textures.GpuSampler nearest) {
        pass.setUniform("SmokeInfo", acup.ntmarms.RenderPort26.INSTANCE.mapped(params));
        // over a shader pack's picture all of the smoke lies before glass too
        pass.bindTexture("SmokeFront", PLAN.mode() == SmokePlan.PACK ? targetView : FRONT.view, linear);
        pass.bindTexture("SmokeFull", targetView, linear);
        pass.bindTexture("Depth0", depthView, nearest);
        pass.bindTexture("Depth1", postDepthView, nearest);
    }

    // for the lights drawn over the smoke (SmokeLights): what the composite read, and the clouds themselves
    static void bindLaid(RenderPass pass) {
        var linear = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        pass.bindTexture("SmokeAtlas", SmokeAtlas.view(), linear);
        bindSmoke(pass, linear, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
    }

    // this frame's depth with glass: the target's own, or the copy (standOld)
    private static GpuTextureView postDepthView;

    // a texture into one of the same size: from the bottom left corner up to the far corner of rect (all of it without one)
    private static void copyPart(GpuTexture from, GpuTexture to, int width, int height) {
        int[] c = SmokeMarch.copyCorner(rect, width, height, CORNER);
        RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(from, to, 0, 0, 0, 0, 0, c[0], c[1]);
    }

    static int[] copyCorner(int[] rect, int width, int height) {
        return SmokeMarch.copyCorner(rect, width, height);
    }

    /**
     * Between afterOpaque and afterWeather: whether smoke will be laid over the main target by its depth and its alpha
     * (not with the vanilla chain), for what gives it a depth first (SmokeFront). It stays so for that frame.
     */
    public static boolean waits() {
        return copied && alphaCleared && !VISIBLE.isEmpty() && SmokeAtlas.view() != null && wanted();
    }

    /** Before the frame's world is drawn: whether it may come to {@link #waits}. */
    static boolean mayWait() {
        return !SmokeAtlas.drawn().isEmpty() && SmokeAtlas.view() != null && wanted()
                && (irisPack() || !Minecraft.getInstance().gameRenderer.gameRenderState().useShaderTransparency());
    }

    /** the depth and the frame as they are now, copied where the smoke may be; only when it {@link #waits} */
    public static void copyNow() {
        RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        GpuTexture color = main.getColorTexture();
        DEPTH_NOW.ensure(depthFormat, depthW, depthH);
        copyPart(main.getDepthTexture(), DEPTH_NOW.tex, depthW, depthH);
        POST_COLOR.ensure(color.getFormat(), main.width, main.height);
        copyPart(color, POST_COLOR.tex, main.width, main.height);
        postCopied = true;
    }

    /** the depth before glass and water */
    public static GpuTextureView opaqueDepth() {
        return depthView;
    }

    /** {@link #copyNow}'s */
    public static GpuTextureView depthNow() {
        return DEPTH_NOW.view;
    }

    /** {@link #copyNow}'s; its alpha is the cover of the see-through things */
    public static GpuTextureView frameNow() {
        return POST_COLOR.view;
    }

    /** the pass kept to the part of the screen the smoke can colour, which alone is copied */
    public static void scissor(RenderPass pass) {
        if (rect != null) pass.enableScissor(rect[0], rect[1], rect[2], rect[3]);
    }

    // this frame's projection times the view, as the level is drawn (projView), or null
    private static Matrix4f projView;

    /**
     * The projection the level is drawn with times the view: the camera's projection with the hurt tilt and the view
     * bobbing on it as GameRenderer puts them. Null when nausea or a portal warps the view: then the part of the screen
     * is all of it and the smoke in front of glass is marched everywhere, as before.
     */
    static Matrix4f projView(net.minecraft.client.renderer.state.level.CameraRenderState camera, org.joml.Matrix4fc view) {
        var mc = Minecraft.getInstance();
        var player = mc.player;
        if (player != null && (player.portalEffectIntensity > 0F || player.oPortalEffectIntensity > 0F
                || player.hasEffect(net.minecraft.world.effect.MobEffects.NAUSEA))) return null;
        com.mojang.blaze3d.vertex.PoseStack bob = BOB;
        bob.setIdentity();
        var renderer = (acup.ntmarms.mixin.mc.GameRendererAccess) mc.gameRenderer;
        renderer.ntmarms$bobHurt(camera, bob);
        if (mc.gameRenderer.gameRenderState().optionsRenderState.bobView) renderer.ntmarms$bobView(camera, bob);
        return PROJ_VIEW.set(camera.projectionMatrix).mul(bob.last().pose()).mul(view);
    }

    // the card's own time on each pass (SmokeTimer: which marks, the ring of frames, the sums); the timestamps here
    private static final int MARKS = SmokeTimer.MARKS;
    private static com.mojang.blaze3d.systems.GpuQueryPool timer;

    // a frame's first mark; the slot's last frame read back first
    private static void timerBegin(com.mojang.blaze3d.systems.GpuDevice device) {
        if (!TIMER.on(SmokeStats.MEASURING)) return;
        try {
            if (timer == null) timer = device.createTimestampQueryPool(SmokeTimer.FRAMES * MARKS);
            int f = TIMER.next();
            if (TIMER.full(f)) {
                var v = timer.getValues(f * MARKS, MARKS);
                boolean all = true;
                for (var x : v) all &= x.isPresent();
                if (all) {
                    // in the card's ticks: nanoseconds on OpenGL, timestampPeriod of them on Vulkan (as TimerQuery takes them)
                    double period = device.getDeviceInfo().timestampPeriod();
                    for (int k = 0; k < MARKS; k++) TIMER.at[k] = v[k].getAsLong();
                    TIMER.add(period);
                }
            }
            TIMER.start(f);
            mark(0);
        } catch (RuntimeException ex) {
            NtmArms.LOGGER.debug("Smoke: no timestamps on this card ({}), its own time is not measured", ex.toString());
            TIMER.off();
        }
    }

    private static void mark(int k) {
        int slot = TIMER.slot();
        if (slot < 0) return;
        try {
            RenderSystem.getDevice().createCommandEncoder().writeTimestamp(timer, slot * MARKS + k);
            TIMER.marked(k);
        } catch (RuntimeException ex) {
            NtmArms.LOGGER.debug("Smoke: no timestamps on this card ({}), its own time is not measured", ex.toString());
            TIMER.off();
        }
    }

    // the groups and their box: core's (SmokeMarch); here for the tests that set them
    static int[][] groups(double[][] boxes, double cx, double cy, double cz) {
        return SmokeMarch.groups(boxes, cx, cy, cz);
    }

    static double[] union(double[][] boxes, int[] which) {
        return SmokeMarch.union(boxes, which);
    }

    // A pass that threw: for ten seconds the slices and the screen layer stand in, then the volume is tried again with
    // fresh targets; after the third failure it stays off until the next world. Logged once, then at debug.
    private static void fail(String what, RuntimeException ex) {
        int how = PLAN.fail(System.nanoTime());
        if (how == SmokePlan.FIRST) NtmArms.LOGGER.error("Smoke {} failed; the volume is off for a few seconds and tried again (3 times at most)", what, ex);
        else if (how == SmokePlan.OFF) NtmArms.LOGGER.warn("Smoke {} failed again; smoke is drawn as slices and fog only until the next world", what);
        else NtmArms.LOGGER.debug("Smoke {} failed again", what, ex);
        // what it was drawing with may be in a bad state
        release(false);
    }


    /**
     * Closes what the volume draws with: the depth copy, the target, the uniform ring and the timestamp pool (they are
     * made again when a cloud is drawn). {@code world}: the player left the world, so the failures are forgotten too.
     */
    public static void release(boolean world) {
        closeDepth();
        closeTarget();
        OPAQUE_COLOR.close();
        POST_COLOR.close();
        POST_DEPTH.close();
        DEPTH_NOW.close();
        NEAR_DEPTH.close();
        NO_LAYER.close();
        FRONT.close();
        SmokeLights.release();
        // its handle stays: the next map makes the ring again
        if (params != acup.ntmarms.host.render.RenderPort.NONE) acup.ntmarms.RenderPort26.INSTANCE.free(params);
        if (timer != null) timer.close();
        timer = null;
        TIMER.reset();
        copied = false;
        drawnLast = 0;
        if (world) PLAN.forget();
    }

    private static void closeDepth() {
        if (depthView != null) depthView.close();
        if (depth != null) depth.close();
        depthView = null;
        depth = null;
        depthW = depthH = 0;
    }

    private static void closeTarget() {
        if (targetView != null) targetView.close();
        if (target != null) target.close();
        targetView = null;
        target = null;
        targetW = targetH = 0;
    }

    /** Once a frame, after the level: the stats. */
    @Hook(HookPoint.SMOKE_DRAW)
    public static void frame() {
        SmokeClouds all = SmokeClient.current();
        SmokeStats.frame(all == null ? 0 : all.clouds().size(), Math.max(drawnLast, SmokeSlices.drawnLast()), SmokeFog.atCamera());
    }
}
