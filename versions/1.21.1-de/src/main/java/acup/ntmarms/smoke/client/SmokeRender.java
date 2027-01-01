package acup.ntmarms.smoke.client;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;
import org.lwjgl.opengl.GL33;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;

import acup.ntmarms.Config;
import acup.ntmarms.FrameCover;
import acup.ntmarms.NtmArms;
import acup.ntmarms.RenderPort1211;
import acup.ntmarms.host.Hook;
import acup.ntmarms.host.HookPoint;
import acup.ntmarms.smoke.SmokeClouds;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * 1.21.1's copy of the root's SmokeRender: the same steps a frame (SmokePlan's, the same core) and the root's shaders,
 * on plain OpenGL: 1.21.1 has no GpuDevice, render passes or pipelines.
 * <ul>
 * <li>The shaders are the root's {@code core/smoke_*} read from the resources, their imports put in here: the SmokeInfo
 * block stays a uniform block (bound at the port's binding, RenderPort1211's params buffer), {@code ProjMat} a uniform of
 * its own, a define after {@code #version}.</li>
 * <li>The root's shaders take the depth reversed (26.2: near 1, the sky 0). 1.21.1 draws it the usual way round: every
 * depth they read is copied here turned round ({@code 1 - depth}, into a float texture), and the projection they get is
 * turned round with it (z negated), so the projection finds the same distance from it; the shaders are not changed.</li>
 * <li>The copies of the frame are blits, the alpha is cleared and put back by a masked clear ({@link FrameCover}, which
 * NTM's clouds read too); between them the default blend adds the cover up in it.</li>
 * <li>With Fabulous the vanilla chain's layers are laid first where the smoke may be, as the root's ({@link #fold}); the
 * shader turns the layers' own depths round as it reads them (DEPTH_FORWARD). A chain a pack changed: COMPOSITE_CHAIN_*.</li>
 * <li>What GL state it changes it puts back: the program (the game skips glUseProgram for the shader it thinks is
 * bound), the framebuffers, the viewport, blend, depth, cull, scissor, the colour mask, the textures and the vertex
 * array.</li>
 * </ul>
 * Without the F4 frustum capture's check: the event's frustum is used as it is.
 */
public final class SmokeRender {
    // SmokeInfo's bytes: core's (SmokeMarch)
    static final int UBO_SIZE = SmokeMarch.INFO_SIZE;
    // the uniform buffer binding point SmokeInfo is bound to while the smoke draws (RenderPort1211's, given back as 0)
    private static final int BINDING = 7;
    private static int params = acup.ntmarms.host.render.RenderPort.NONE;
    private static final SmokeMarch.Frame FRAME = new SmokeMarch.Frame();
    private static boolean copied;

    /** A texture of the frame's size (or a divisor of it) made again when that changes; with a framebuffer to draw into it. */
    private static final class Tex {
        final int internal, format, type;
        int tex, fbo, w, h;

        Tex(int internal, int format, int type) {
            this.internal = internal;
            this.format = format;
            this.type = type;
        }

        Tex ensure(int width, int height, boolean linear) {
            if (tex == 0 || w != width || h != height) {
                close();
                w = width;
                h = height;
                tex = GlStateManager._genTexture();
                GlStateManager._bindTexture(tex);
                int filter = linear ? GL11.GL_LINEAR : GL11.GL_NEAREST;
                GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, filter);
                GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, filter);
                GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL13.GL_CLAMP_TO_EDGE);
                GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL13.GL_CLAMP_TO_EDGE);
                GlStateManager._texImage2D(GL11.GL_TEXTURE_2D, 0, internal, width, height, 0, format, type, null);
                GlStateManager._bindTexture(0);
                fbo = GlStateManager.glGenFramebuffers();
                GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);
                GlStateManager._glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, tex, 0);
                int status = GlStateManager.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER);
                if (status != GL30.GL_FRAMEBUFFER_COMPLETE) {
                    close();
                    throw new IllegalStateException("smoke framebuffer incomplete: " + status);
                }
            }
            return this;
        }

        void close() {
            if (fbo != 0) GlStateManager._glDeleteFramebuffers(fbo);
            if (tex != 0) GlStateManager._deleteTexture(tex);
            fbo = tex = w = h = 0;
        }
    }

    private static Tex rgba() {
        return new Tex(GL11.GL_RGBA8, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE);
    }

    private static Tex depthTex() {
        return new Tex(GL30.GL_R32F, GL11.GL_RED, GL11.GL_FLOAT);
    }

    // the opaque world's depth turned round (SceneDepth, Depth0), the march's target, the smoke in front of glass
    private static final Tex DEPTH = depthTex(), TARGET = rgba(), FRONT = rgba();
    // glass and water in the frame: the frame before them, the frame after them, the depth with them turned round
    private static final Tex OPAQUE_COLOR = rgba(), POST_COLOR = rgba(), POST_DEPTH = depthTex();
    // with a shader pack: the depth NTM's fire was laid over the picture by, turned round
    private static final Tex FIRE_DEPTH = depthTex();
    private static int depthW, depthH, targetW, targetH;
    // the frame's alpha was cleared in afterOpaque and not yet put back
    private static boolean alphaCleared;
    // this frame is a shader pack's: the smoke waits for its picture (afterLevel)
    private static boolean overPack;
    // the part of the screen this frame's smoke can colour (x, y from the bottom left, width, height), or null: all of it
    private static int[] rect;

    /** The stands only: the way before 2026-11-18 (SmokePlan.OLD_*). */
    public static int standOld;
    public static final int OLD_RECT = SmokePlan.OLD_RECT, OLD_DEPTH = SmokePlan.OLD_DEPTH, OLD_FRONT = SmokePlan.OLD_FRONT,
            OLD_THROUGH = SmokePlan.OLD_THROUGH, OLD = SmokePlan.OLD;
    /** The stands only: the noise's time (seconds) and the partial tick held, so that two frames are the same; NaN: live. */
    public static float standSeconds = Float.NaN;
    static final float THROUGH_MIN = SmokePlan.THROUGH_MIN;

    private static final SmokePlan PLAN = new SmokePlan();
    private static final SmokeTimer TIMER = new SmokeTimer();
    private static final java.util.function.BooleanSupplier IRIS = SmokeRender::irisPack;
    private static int drawnLast, groupsLast;

    private SmokeRender() {
    }

    /** The programs are built on first use, from the resources as they are then. */
    public static void register(net.neoforged.bus.api.IEventBus modBus) {
    }

    /** Quality: 0 off, 1 low, 2 medium, 3 high, 4 ultra; {@code slices} counts as low (SmokePlan). */
    static int quality() {
        return SmokePlan.quality(Config.smokeQuality);
    }

    private static int divisor(int q) {
        return SmokePlan.divisor(q);
    }

    static float stepLength(int q) {
        return SmokePlan.stepLength(q);
    }

    static int maxSteps(int q) {
        return SmokePlan.maxSteps(q);
    }

    /** Whether the volume is marched: smokeQuality not off or slices, no shader pack in use, the pass did not fail. */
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

    /** Iris with a shader pack draws into its own targets: the volume would land in the wrong one. */
    public static boolean irisPack() {
        return RenderPort1211.irisPack();
    }

    private static Object irisHand;
    private static java.lang.reflect.Method irisHandActive;
    private static boolean irisHandLooked;

    /** Whether Iris is drawing the hand now: with a shader pack it does so amid the level, by a projection of its own. */
    public static boolean irisHand() {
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

    /** How glass was told from the rest in the last frame that marched: "none", "alpha", "fold" or "chain" (SmokePlan). */
    public static String glassMode() {
        return PLAN.modeName();
    }

    private static final List<SmokeAtlasSlots.Slot> VISIBLE = new ArrayList<>();
    private static final int[] GRID_BOX = new int[6], RECT = new int[4], CORNER = new int[2], VIEWPORT = new int[4];
    // the projection turned round (z negated: see the class), the projection times the view as the level is drawn
    static final Matrix4f FLIP = new Matrix4f().scaling(1F, 1F, -1F);
    private static final Matrix4f PROJ = new Matrix4f(), PROJ_VIEW = new Matrix4f();
    private static Matrix4f projView;
    private static final java.nio.FloatBuffer MAT = org.lwjgl.BufferUtils.createFloatBuffer(16);

    private static boolean inView(acup.ntmarms.smoke.SmokeCloud c, net.minecraft.client.renderer.culling.Frustum frustum) {
        int[] b = c.grid.box(GRID_BOX);
        return frustum.isVisible(new net.minecraft.world.phys.AABB(c.baseX() + b[0] - 1, c.baseY() + b[1] - 1, c.baseZ() + b[2] - 1,
                c.baseX() + b[3] + 2, c.baseY() + b[4] + 2, c.baseZ() + b[5] + 2));
    }

    // the transparency chain's target for glass and water (Fabulous), or null without the chain
    private static RenderTarget chainTarget() {
        return Minecraft.getInstance().levelRenderer.getTranslucentTarget();
    }

    /**
     * AFTER_BLOCK_ENTITIES (the root's AfterOpaqueFeatures): the world's depth before glass and water. Only when a drawn
     * cloud is in the view.
     */
    @Hook(HookPoint.SMOKE_DRAW)
    public static void afterOpaque(RenderLevelStageEvent e) {
        copied = overPack = false;
        rect = null;
        VISIBLE.clear();
        if (!wanted() || SmokeAtlas.drawn().isEmpty()) return;
        var frustum = e.getFrustum();
        for (SmokeAtlasSlots.Slot s : SmokeAtlas.drawn()) if (frustum == null || inView(s.cloud(), frustum)) VISIBLE.add(s);
        if (VISIBLE.isEmpty()) return;
        long t0 = System.nanoTime();
        State saved = State.save();
        try {
            timerBegin();
            RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
            Vec3 cam = e.getCamera().getPosition();
            PROJ.set(FLIP).mul(e.getProjectionMatrix());
            projView = projView(e.getModelViewMatrix());
            rect = !SmokePlan.rect(standOld, projView != null) ? null
                    : SmokeMarch.screenRect(VISIBLE, projView, cam.x, cam.y, cam.z, main.width, main.height, divisor(quality()), RECT);
            depthW = main.width;
            depthH = main.height;
            flipDepth(main.getDepthTextureId(), DEPTH.ensure(depthW, depthH, false));
            copied = true;
            overPack = irisPack();
            if (!overPack && SmokePlan.clearsAlpha(chainTarget() != null)) {
                // the frame before glass and water, and its alpha at 0: what they draw then leaves their cover in it
                blit(main.frameBufferId, OPAQUE_COLOR.ensure(main.width, main.height, false), main.width, main.height);
                FrameCover.begin();
                alphaCleared = true;
            }
            mark(1);
        } catch (RuntimeException ex) {
            fail("depth copy", ex);
        } finally {
            saved.restore();
            SmokeStats.add(SmokeStats.COPY, System.nanoTime() - t0);
        }
    }

    /** AFTER_WEATHER (the root's AfterWeather, see there why this late): the clouds marched and laid over the frame. */
    @Hook(HookPoint.SMOKE_DRAW)
    public static void afterWeather(RenderLevelStageEvent e) {
        if (!overPack) lay(e);
    }

    /** AFTER_LEVEL (the root's AfterLevel): with a shader pack the smoke goes over its finished picture. */
    @Hook(HookPoint.SMOKE_DRAW)
    public static void afterLevel(RenderLevelStageEvent e) {
        if (overPack) lay(e);
        overPack = false;
        fireDepth = 0;
    }

    // with a shader pack: the depth texture NTM's fire was laid over the picture by, before the smoke; 0: no fire
    private static int fireDepth;

    /** With a shader pack, NTM's fire about to be laid over its picture: the picture without it kept for the smoke behind the fire. */
    public static void beforeFire() {
        if (!overPack || !copied || !wanted()) return;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        State saved = State.save();
        try {
            blit(main.frameBufferId, OPAQUE_COLOR.ensure(main.width, main.height, false), main.width, main.height);
        } finally {
            saved.restore();
        }
    }

    /** The fire is laid: the depth texture it was drawn by, with it and the hand in it. */
    public static void fireLaid(int depth) {
        if (overPack && copied) fireDepth = depth;
    }

    /** A linked program of a pass over the whole screen: the root's core/[fsh] with these defines (by a space). */
    public static int screenProgram(String fsh, String defines) throws IOException {
        return link(fsh, SCREEN_VSH, source("core/" + fsh + ".fsh", defines));
    }

    private static void lay(RenderLevelStageEvent e) {
        State saved = State.save();
        try {
            marchAndLay(e);
        } finally {
            // whatever happened, the frame must not leave with the alpha cleared (the composite put it back in its part only)
            alphaCleared = false;
            SmokeLights.drop();
            FrameCover.end();
            mark(7);
            TIMER.end();
            saved.restore();
        }
    }

    private static void marchAndLay(RenderLevelStageEvent e) {
        drawnLast = groupsLast = 0;
        PLAN.none();
        if (!copied || !wanted()) return;
        copied = false;
        List<SmokeAtlasSlots.Slot> slots = VISIBLE;
        if (slots.isEmpty() || SmokeAtlas.view() == 0) return;
        long t0 = System.nanoTime();
        try {
            if (!programs()) return;
            int q = quality();
            RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
            int div = divisor(q);
            Vec3 eye = e.getCamera().getPosition();
            boolean lowInside = SmokePlan.lowInside(div, div <= 2 && SmokeMarch.cameraInBox(slots, eye.x, eye.y, eye.z));
            if (lowInside) div++;
            int w = Math.max(1, main.width / div), h = Math.max(1, main.height / div);
            TARGET.ensure(w, h, true);
            targetW = w;
            targetH = h;
            RenderTarget chain = alphaCleared || overPack ? null : chainTarget();
            RenderTarget[] layers = chain != null ? foldLayers(main) : null;
            // with the chain the glass and the like have targets of their own, and the main one has got things of its own since
            // the copy: the flat dropped items (the game lays that batch after the block entities). They stop the smoke as
            // the world does; no cover of theirs would tell them otherwise
            if (chain != null) flipDepth(main.getDepthTextureId(), DEPTH.ensure(depthW, depthH, false));
            int mode = overPack ? PLAN.layOverPack(fireDepth != 0) : PLAN.lay(alphaCleared, chain != null, layers != null, standOld);
            mark(2);
            RenderTarget with = mode == SmokePlan.CHAIN ? chain : main;
            Tex postDepth = null;
            for (int i = 0; i < PLAN.befores; i++) {
                switch (PLAN.before[i]) {
                    case SmokePlan.FOLD_LAYERS -> fold(main, layers);
                    // written by the fold
                    case SmokePlan.DEPTH_NEAR -> postDepth = POST_DEPTH;
                    // the depth with glass, turned round as every depth the shaders read
                    case SmokePlan.DEPTH_COPY, SmokePlan.DEPTH_TARGET -> {
                        postDepth = POST_DEPTH.ensure(depthW, depthH, false);
                        flipDepth(with.getDepthTextureId(), postDepth);
                    }
                    case SmokePlan.DEPTH_FIRE -> flipDepth(fireDepth, FIRE_DEPTH.ensure(depthW, depthH, false));
                    case SmokePlan.COPY_POST -> blit(with.frameBufferId, POST_COLOR.ensure(with.width, with.height, false), with.width, with.height);
                    case SmokePlan.COPY_OPAQUE -> blit(main.frameBufferId, OPAQUE_COLOR.ensure(main.width, main.height, false), main.width, main.height);
                    case SmokePlan.FRONT_TARGET -> FRONT.ensure(w, h, true);
                    default -> throw new IllegalStateException("smoke step " + PLAN.before[i]);
                }
            }
            var port = RenderPort1211.INSTANCE;
            if (params == acup.ntmarms.host.render.RenderPort.NONE) params = port.params("Smoke info");
            port.prepareMap(params, UBO_SIZE);
            Vec3 cam = eye;
            SmokeMarch.prepare(FRAME, slots, cam.x, cam.y, cam.z);
            boolean held = !Float.isNaN(standSeconds);
            float partial = held ? 1F : Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
            float seconds = held ? standSeconds : (float) ((System.nanoTime() / 1_000_000L) % 3_600_000L) / 1000F;
            // 1.21.1's depth goes -1..1 (Screen.y 0)
            SmokeMarch.Frame f = SmokePlan.frame(FRAME, e.getModelViewMatrix(), cam.x, cam.y, cam.z, depthW, w, depthH, h, q, lowInside,
                    partial, seconds, false, standOld, projView);
            int groups;
            try {
                groups = SmokeMarch.write(port, params, f);
            } finally {
                f.view = f.projView = null;
            }
            GL30.glBindBufferBase(GL31.GL_UNIFORM_BUFFER, BINDING, port.mapped(params));
            GlStateManager._disableDepthTest();
            GlStateManager._depthMask(false);
            GlStateManager._disableCull();
            GlStateManager._glBindVertexArray(vao);
            mark(3);
            long tm = System.nanoTime(), tc = 0;
            for (int i = 0; i < PLAN.afters; i++) {
                switch (PLAN.after[i]) {
                    case SmokePlan.MARCH_FRONT -> {
                        march(MARCH_FRONT, FRONT, mode == SmokePlan.PACK ? FIRE_DEPTH.tex : postDepth.tex, groups);
                    }
                    case SmokePlan.MARCH -> {
                        mark(4);
                        march(MARCH, TARGET, DEPTH.tex, groups);
                        mark(5);
                        SmokeStats.add(SmokeStats.MARCH, System.nanoTime() - tm);
                        tc = System.nanoTime();
                    }
                    // the main target: the world with the smoke behind the glass; the chain's: the smoke in front over the glass
                    case SmokePlan.COMPOSITE_CHAIN_MAIN -> {
                        Program p = into(main, COMPOSITE_CHAIN_MAIN, false);
                        bind(p, "FrameOpaque", 0, OPAQUE_COLOR.tex);
                        smoke(p, postDepth);
                        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
                    }
                    case SmokePlan.COMPOSITE_CHAIN_GLASS -> {
                        Program p = into(chain, COMPOSITE_CHAIN_GLASS, false);
                        bind(p, "FramePost", 0, POST_COLOR.tex);
                        smoke(p, postDepth);
                        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
                    }
                    case SmokePlan.COMPOSITE_GLASS -> {
                        Program p = into(main, COMPOSITE_GLASS, false);
                        bind(p, "FramePost", 0, POST_COLOR.tex);
                        bind(p, "FrameOpaque", 1, OPAQUE_COLOR.tex);
                        smoke(p, postDepth);
                        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
                    }
                    case SmokePlan.COMPOSITE -> {
                        Program p = into(main, COMPOSITE, true);
                        bind(p, "InSampler", 0, TARGET.tex);
                        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
                    }
                    case SmokePlan.COMPOSITE_PACK -> {
                        Program p = into(main, COMPOSITE_PACK, true);
                        smoke(p, postDepth);
                        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
                    }
                    case SmokePlan.COMPOSITE_PACK_FIRE -> {
                        Program p = into(main, COMPOSITE_PACK_FIRE, false);
                        bind(p, "FramePost", 0, POST_COLOR.tex);
                        bind(p, "FrameOpaque", 1, OPAQUE_COLOR.tex);
                        bind(p, "SmokeFront", 2, FRONT.tex);
                        bind(p, "SmokeFull", 3, TARGET.tex);
                        bind(p, "Depth0", 4, DEPTH.tex);
                        bind(p, "Depth1", 5, FIRE_DEPTH.tex);
                        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
                    }
                    default -> throw new IllegalStateException("smoke step " + PLAN.after[i]);
                }
            }
            // the glass composite wrote the alpha back as 1
            alphaCleared = false;
            if (mode == SmokePlan.ALPHA || mode == SmokePlan.PACK) SmokeLights.lay(e.getModelViewMatrix(), main, mode == SmokePlan.PACK);
            SmokeStats.add(SmokeStats.COMPOSITE, System.nanoTime() - tc);
            mark(6);
            port.rotate(params);
            drawnLast = slots.size();
            groupsLast = groups;
            PLAN.drewWell(System.nanoTime());
        } catch (RuntimeException ex) {
            fail("raymarch", ex);
        }
    }

    /** The chain's layers, in the order its shader takes them (the main target's before them). */
    static final String[] LAYERS = {"Translucent", "ItemEntity", "Particles", "Weather", "Clouds"};

    /** The vanilla chain's layers, or null: a pack or a mod changed the chain, or a layer is not as the main target is. */
    private static RenderTarget[] foldLayers(RenderTarget main) {
        if (!vanillaChain()) return null;
        var lr = Minecraft.getInstance().levelRenderer;
        RenderTarget[] layers = {lr.getTranslucentTarget(), lr.getItemEntityTarget(), lr.getParticlesTarget(), lr.getWeatherTarget(), lr.getCloudsTarget()};
        for (RenderTarget l : layers) if (l == null || l.width != main.width || l.height != main.height || l.getDepthTextureId() <= 0) return null;
        return layers;
    }

    private static long chainChecked;
    private static boolean chainVanilla;

    // whether the transparency chain and its shader come from the game's own resources (checked once a second)
    private static boolean vanillaChain() {
        long now = System.currentTimeMillis();
        if (now - chainChecked < 1000) return chainVanilla;
        chainChecked = now;
        boolean was = chainVanilla;
        chainVanilla = fromVanilla("shaders/post/transparency.json") && fromVanilla("shaders/program/transparency.fsh");
        if (was != chainVanilla) NtmArms.LOGGER.debug("Smoke: the transparency chain is {}", chainVanilla ? "the game's own" : "changed by a pack or a mod");
        return chainVanilla;
    }

    private static boolean fromVanilla(String path) {
        var r = Minecraft.getInstance().getResourceManager().getResource(ResourceLocation.withDefaultNamespace(path));
        return r.isPresent() && "vanilla".equals(r.get().sourcePackId());
    }

    /**
     * The root's fold: the vanilla chain's layers laid over the main target where the smoke may be, as the chain would lay
     * them, the main target's alpha left as their cover, and cleared there in their own targets, so that the chain has
     * nothing to lay there. The smoke then goes over a frame with everything in it, and the dropped items, the particles, the
     * rain and the sky's clouds behind it are under it. The frame before is kept in OPAQUE_COLOR, the depth of the nearest
     * layer, turned round, in POST_DEPTH.
     */
    private static void fold(RenderTarget main, RenderTarget[] layers) {
        blit(main.frameBufferId, OPAQUE_COLOR.ensure(main.width, main.height, false), main.width, main.height);
        POST_DEPTH.ensure(depthW, depthH, false);
        GlStateManager._disableBlend();
        GlStateManager._disableDepthTest();
        GlStateManager._depthMask(false);
        GlStateManager._disableCull();
        GlStateManager._colorMask(true, true, true, true);
        GlStateManager._glBindVertexArray(vao);
        // the depth first: it reads the layers before they are cleared; as much of the screen as flipDepth fills
        int[] c = SmokeMarch.copyCorner(rect, POST_DEPTH.w, POST_DEPTH.h, CORNER);
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, POST_DEPTH.fbo);
        GlStateManager._viewport(0, 0, POST_DEPTH.w, POST_DEPTH.h);
        GlStateManager._enableScissorTest();
        GlStateManager._scissorBox(0, 0, c[0], c[1]);
        use(FOLD_DEPTH);
        layers(FOLD_DEPTH, main, layers);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
        Program p = into(main, FOLD, false);
        bind(p, "MainSampler", 0, OPAQUE_COLOR.tex);
        layers(p, main, layers);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
        // the state's restoring leaves the units past 5 as they are
        for (int unit = 6; unit <= 1 + 2 * layers.length; unit++) {
            GlStateManager._activeTexture(GL13.GL_TEXTURE0 + unit);
            GlStateManager._bindTexture(0);
        }
        // a layer left would be laid twice, by this and by the chain
        for (RenderTarget l : layers) {
            GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, l.frameBufferId);
            scissor();
            GlStateManager._clearColor(0F, 0F, 0F, 0F);
            GlStateManager._clear(GL11.GL_COLOR_BUFFER_BIT, Minecraft.ON_OSX);
        }
    }

    // the depths and the layers on the units from 1
    private static void layers(Program p, RenderTarget main, RenderTarget[] layers) {
        bind(p, "MainDepthSampler", 1, main.getDepthTextureId());
        for (int i = 0; i < layers.length; i++) {
            bind(p, LAYERS[i] + "Sampler", 2 + 2 * i, layers[i].getColorTextureId());
            bind(p, LAYERS[i] + "DepthSampler", 3 + 2 * i, layers[i].getDepthTextureId());
        }
    }

    // a march into a target of the smoke's resolution: cleared, the groups' boxes, premultiplied over each other
    private static void march(Program p, Tex into, int sceneDepth, int groups) {
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, into.fbo);
        GlStateManager._viewport(0, 0, into.w, into.h);
        GlStateManager._disableScissorTest();
        GlStateManager._colorMask(true, true, true, true);
        GlStateManager._clearColor(0F, 0F, 0F, 0F);
        GlStateManager._clear(GL11.GL_COLOR_BUFFER_BIT, Minecraft.ON_OSX);
        GlStateManager._enableBlend();
        GlStateManager._blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        use(p);
        // the atlas filtered (RenderPort1211 made it linear, clamped), the depths read texel by texel
        bind(p, "SmokeAtlas", 0, SmokeAtlas.view());
        bind(p, "SceneDepth", 1, sceneDepth);
        if (p == MARCH_FRONT) bind(p, "OpaqueDepth", 2, DEPTH.tex);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 36 * groups);
    }

    // a pass over the frame's target in the part of the screen: the composite's blend (premultiplied, the colour only) or none
    private static Program into(RenderTarget t, Program p, boolean blend) {
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, t.frameBufferId);
        GlStateManager._viewport(0, 0, t.width, t.height);
        scissor();
        if (blend) {
            GlStateManager._enableBlend();
            GlStateManager._blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GlStateManager._colorMask(true, true, true, false);
        } else {
            GlStateManager._disableBlend();
            GlStateManager._colorMask(true, true, true, true);
        }
        use(p);
        return p;
    }

    // the two marches and the depths the glass composites read
    private static void smoke(Program p, Tex postDepth) {
        bind(p, "SmokeFront", 2, front());
        bind(p, "SmokeFull", 3, TARGET.tex);
        bind(p, "Depth0", 4, DEPTH.tex);
        bind(p, "Depth1", 5, postDepth.tex);
    }

    // over a shader pack's picture all of the smoke lies before glass too
    private static int front() {
        return PLAN.mode() == SmokePlan.PACK ? TARGET.tex : FRONT.tex;
    }

    /** between afterOpaque and afterWeather: whether smoke will be laid over the main frame by its depth and its alpha */
    public static boolean waits() {
        return copied && alphaCleared && wanted();
    }

    /** the opaque world's depth turned round (1 - depth), kept where {@link #scissor} leaves the frame open */
    public static int opaqueDepth() {
        return DEPTH.tex;
    }

    /** what is drawn is kept to the part of the screen this frame's smoke can colour */
    public static void scissor() {
        if (rect == null) {
            GlStateManager._disableScissorTest();
            return;
        }
        GlStateManager._enableScissorTest();
        GlStateManager._scissorBox(rect[0], rect[1], rect[2], rect[3]);
    }

    // a target's colour into a texture of the same size: from the bottom left corner up to the far corner of rect
    private static void blit(int fromFbo, Tex to, int width, int height) {
        int[] c = SmokeMarch.copyCorner(rect, width, height, CORNER);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, fromFbo);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, to.fbo);
        GlStateManager._disableScissorTest();
        GlStateManager._glBlitFrameBuffer(0, 0, c[0], c[1], 0, 0, c[0], c[1], GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
    }

    // a depth texture turned round into a float one (1 - depth), up to the far corner of rect
    private static void flipDepth(int depthTexture, Tex to) {
        if (!programs()) throw new IllegalStateException("smoke programs");
        int[] c = SmokeMarch.copyCorner(rect, to.w, to.h, CORNER);
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, to.fbo);
        GlStateManager._viewport(0, 0, to.w, to.h);
        GlStateManager._enableScissorTest();
        GlStateManager._scissorBox(0, 0, c[0], c[1]);
        GlStateManager._disableBlend();
        GlStateManager._disableDepthTest();
        GlStateManager._depthMask(false);
        GlStateManager._colorMask(true, true, true, true);
        GlStateManager._glBindVertexArray(vao);
        use(DEPTH_FLIP);
        bind(DEPTH_FLIP, "In", 0, depthTexture);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
        GlStateManager._disableScissorTest();
    }

    /**
     * The projection the level is drawn with (1.21.1's has the hurt tilt and the bobbing in it) turned round, times the
     * view. Null when nausea or a portal warps the view: then the part of the screen is all of it and the smoke in front
     * of glass is marched everywhere, as the root's.
     */
    static Matrix4f projView(Matrix4fc view) {
        var player = Minecraft.getInstance().player;
        if (player != null && (player.spinningEffectIntensity > 0F || player.oSpinningEffectIntensity > 0F
                || player.hasEffect(net.minecraft.world.effect.MobEffects.CONFUSION))) return null;
        return PROJ_VIEW.set(PROJ).mul(view);
    }

    // ---- the programs

    /** A linked program and the locations it was asked for. */
    private static final class Program {
        final String name, vsh, fsh, define;
        int id, proj;
        final java.util.Map<String, Integer> samplers = new java.util.HashMap<>();

        Program(String name, String vsh, String fsh, String define) {
            this.name = name;
            this.vsh = vsh;
            this.fsh = fsh;
            this.define = define;
        }
    }

    private static final String SCREEN = "screen", BLIT = "blit", FLIP_FSH = "flip";
    private static final Program MARCH = new Program("smoke_march", "core/smoke_march.vsh", "core/smoke_march.fsh", null),
            MARCH_FRONT = new Program("smoke_march_front", "core/smoke_march.vsh", "core/smoke_march.fsh", "FRONT"),
            COMPOSITE_GLASS = new Program("smoke_composite_glass", SCREEN, "core/smoke_composite.fsh", null),
            COMPOSITE_CHAIN_MAIN = new Program("smoke_composite_chain_main", SCREEN, "core/smoke_composite.fsh", "CHAIN_MAIN"),
            COMPOSITE_CHAIN_GLASS = new Program("smoke_composite_chain_glass", SCREEN, "core/smoke_composite.fsh", "CHAIN_GLASS"),
            COMPOSITE_PACK = new Program("smoke_composite_pack", SCREEN, "core/smoke_composite.fsh", "PACK"),
            COMPOSITE_PACK_FIRE = new Program("smoke_composite_pack_fire", SCREEN, "core/smoke_composite.fsh", "PACK_FIRE"),
            COMPOSITE = new Program("smoke_composite", SCREEN, BLIT, null),
            FOLD = new Program("smoke_fold", SCREEN, "core/smoke_fold.fsh", "DEPTH_FORWARD"),
            FOLD_DEPTH = new Program("smoke_fold_depth", SCREEN, "core/smoke_fold.fsh", "FOLD_DEPTH DEPTH_FORWARD"),
            DEPTH_FLIP = new Program("smoke_depth_flip", SCREEN, FLIP_FSH, null);
    private static final Program[] PROGRAMS = {MARCH, MARCH_FRONT, COMPOSITE_GLASS, COMPOSITE_CHAIN_MAIN, COMPOSITE_CHAIN_GLASS, COMPOSITE_PACK, COMPOSITE_PACK_FIRE, COMPOSITE, FOLD, FOLD_DEPTH, DEPTH_FLIP};
    private static int vao;

    // all of them, or none (a failure throws: the slices stand in, see fail)
    private static boolean programs() {
        if (vao != 0) return true;
        try {
            for (Program p : PROGRAMS) {
                String v = SCREEN.equals(p.vsh) ? SCREEN_VSH : source(p.vsh, p.define);
                String fr = BLIT.equals(p.fsh) ? BLIT_FSH : FLIP_FSH.equals(p.fsh) ? FLIP_SRC : source(p.fsh, p.define);
                p.id = link(p.name, v, fr);
                int block = GL31.glGetUniformBlockIndex(p.id, "SmokeInfo");
                if (block != GL31.GL_INVALID_INDEX) GL31.glUniformBlockBinding(p.id, block, BINDING);
                p.proj = GlStateManager._glGetUniformLocation(p.id, "ProjMat");
            }
            vao = GL30.glGenVertexArrays();
            return true;
        } catch (IOException | RuntimeException ex) {
            closePrograms();
            throw ex instanceof RuntimeException r ? r : new IllegalStateException(ex);
        }
    }

    private static void use(Program p) {
        GlStateManager._glUseProgram(p.id);
        matrix(p.proj, PROJ);
    }

    // into the program in use; at -1: it has none
    static void matrix(int at, Matrix4fc m) {
        if (at < 0) return;
        MAT.clear();
        m.get(MAT);
        GlStateManager._glUniformMatrix4(at, false, MAT);
    }

    // ---- for the lights drawn over the smoke (SmokeLights)

    /** this frame's projection, turned round as the depths are (the class's note) */
    static Matrix4fc projection() {
        return PROJ;
    }

    /** Before the frame's things are drawn: whether the smoke may be laid over them by the depth and the frame's alpha. */
    static boolean mayWait() {
        return !SmokeAtlas.drawn().isEmpty() && SmokeAtlas.view() != 0 && wanted() && (irisPack() || chainTarget() == null);
    }

    /** what the glass composite read and the clouds themselves, for the program in use: units 1 to 5 */
    static void bindLaid(java.util.function.ToIntFunction<String> at) {
        String[] names = {"SmokeAtlas", "SmokeFront", "SmokeFull", "Depth0", "Depth1"};
        int[] textures = {SmokeAtlas.view(), front(), TARGET.tex, DEPTH.tex, POST_DEPTH.tex};
        for (int i = 0; i < names.length; i++) {
            GlStateManager._activeTexture(GL13.GL_TEXTURE1 + i);
            GlStateManager._bindTexture(textures[i]);
            int place = at.applyAsInt(names[i]);
            if (place >= 0) GlStateManager._glUniform1i(place, 1 + i);
        }
    }

    /** a program of the root's core/<name> drawing vertices of this format, the smoke info at its binding */
    static int program(String name, String defines, VertexFormat format) throws IOException {
        int id = link(name, source("core/" + name + ".vsh", defines), source("core/" + name + ".fsh", defines),
                format.getElementAttributeNames().toArray(String[]::new));
        GL31.glUniformBlockBinding(id, GL31.glGetUniformBlockIndex(id, "SmokeInfo"), BINDING);
        return id;
    }

    // a texture on a unit for the program's sampler of that name (the program in use)
    private static void bind(Program p, String sampler, int unit, int texture) {
        int at = p.samplers.computeIfAbsent(sampler, s -> GlStateManager._glGetUniformLocation(p.id, s));
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + unit);
        GlStateManager._bindTexture(texture);
        if (at >= 0) GlStateManager._glUniform1i(at, unit);
    }

    // the root's shader with its imports put in and the defines (by a space) after #version
    static String source(String path, String define) throws IOException {
        String text = read(ResourceLocation.fromNamespaceAndPath("ntmarms", "shaders/" + path));
        StringBuilder out = new StringBuilder();
        boolean first = true;
        for (String line : text.split("\n", -1)) {
            String t = line.trim();
            if (t.startsWith("#moj_import")) {
                String what = t.substring(t.indexOf('<') + 1, t.indexOf('>'));
                if (what.equals("minecraft:projection.glsl")) out.append("uniform mat4 ProjMat;\n");
                else if (SmokeLights.IMPORTS.containsKey(what)) out.append(SmokeLights.IMPORTS.get(what));
                else if (what.startsWith("ntmarms:")) out.append(include(what.substring("ntmarms:".length())));
                else throw new IllegalStateException("smoke shader " + path + ": an import it cannot put in: " + what);
                continue;
            }
            out.append(line).append('\n');
            if (first && t.startsWith("#version")) {
                first = false;
                if (define != null) for (String d : define.split(" ")) out.append("#define ").append(d).append('\n');
            }
        }
        return out.toString();
    }

    private static String include(String file) throws IOException {
        String text = read(ResourceLocation.fromNamespaceAndPath("ntmarms", "shaders/include/" + file));
        StringBuilder out = new StringBuilder();
        for (String line : text.split("\n", -1)) {
            String t = line.trim();
            if (t.startsWith("#version")) continue;
            if (t.startsWith("#moj_import")) throw new IllegalStateException("smoke shader include " + file + " imports");
            out.append(line).append('\n');
        }
        return out.toString();
    }

    private static String read(ResourceLocation at) throws IOException {
        var res = Minecraft.getInstance().getResourceManager().getResourceOrThrow(at);
        try (InputStream in = res.open()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
        }
    }

    // attributes: the vertex's parts by their places, for a program drawn from a mesh
    private static int link(String name, String vsh, String fsh, String... attributes) {
        int v = compile(name, GL20.GL_VERTEX_SHADER, vsh), f = compile(name, GL20.GL_FRAGMENT_SHADER, fsh);
        int p = GL20.glCreateProgram();
        GL20.glAttachShader(p, v);
        GL20.glAttachShader(p, f);
        for (int i = 0; i < attributes.length; i++) GL20.glBindAttribLocation(p, i, attributes[i]);
        GL20.glLinkProgram(p);
        GL20.glDeleteShader(v);
        GL20.glDeleteShader(f);
        if (GL20.glGetProgrami(p, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
            String log = GL20.glGetProgramInfoLog(p);
            GL20.glDeleteProgram(p);
            throw new IllegalStateException(name + " does not link: " + log);
        }
        return p;
    }

    private static int compile(String name, int type, String text) {
        int s = GL20.glCreateShader(type);
        GL20.glShaderSource(s, text);
        GL20.glCompileShader(s);
        if (GL20.glGetShaderi(s, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
            String log = GL20.glGetShaderInfoLog(s);
            GL20.glDeleteShader(s);
            throw new IllegalStateException(name + " does not compile: " + log);
        }
        return s;
    }

    // 26.2's screenquad: a triangle over the screen, texCoord 0..1 on it
    private static final String SCREEN_VSH = """
            #version 330
            out vec2 texCoord;
            void main() {
                vec2 uv = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2));
                texCoord = uv;
                gl_Position = vec4(uv * 2.0 - 1.0, 0.0, 1.0);
            }
            """;
    // 26.2's blit_screen
    private static final String BLIT_FSH = """
            #version 330
            uniform sampler2D InSampler;
            in vec2 texCoord;
            out vec4 fragColor;
            void main() {
                fragColor = texture(InSampler, texCoord);
            }
            """;
    // a depth turned round, as 26.2 has it (near 1, the sky 0)
    private static final String FLIP_SRC = """
            #version 330
            uniform sampler2D In;
            out vec4 fragColor;
            void main() {
                fragColor = vec4(1.0 - texelFetch(In, ivec2(gl_FragCoord.xy), 0).r);
            }
            """;

    private static void closePrograms() {
        for (Program p : PROGRAMS) {
            if (p.id != 0) GL20.glDeleteProgram(p.id);
            p.id = 0;
            p.proj = -1;
            p.samplers.clear();
        }
        if (vao != 0) GL30.glDeleteVertexArrays(vao);
        vao = 0;
    }

    // ---- the GL state the smoke changes, put back

    private record State(int program, int read, int draw, int[] viewport, boolean blend, boolean depthTest, boolean cull, boolean depthMask,
            boolean scissor, int activeTexture) {
        static State save() {
            int[] vp = new int[4];
            GL11.glGetIntegerv(GL11.GL_VIEWPORT, vp);
            return new State(GlStateManager._getInteger(GL20.GL_CURRENT_PROGRAM), GlStateManager._getInteger(GL30.GL_READ_FRAMEBUFFER_BINDING),
                    GlStateManager._getInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING), vp, GL11.glIsEnabled(GL11.GL_BLEND),
                    GL11.glIsEnabled(GL11.GL_DEPTH_TEST), GL11.glIsEnabled(GL11.GL_CULL_FACE), GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK),
                    GL11.glIsEnabled(GL11.GL_SCISSOR_TEST), GlStateManager._getActiveTexture());
        }

        void restore() {
            for (int unit = 5; unit >= 0; unit--) {
                GlStateManager._activeTexture(GL13.GL_TEXTURE0 + unit);
                GlStateManager._bindTexture(0);
            }
            GlStateManager._activeTexture(activeTexture);
            GL30.glBindBufferBase(GL31.GL_UNIFORM_BUFFER, BINDING, 0);
            VertexBuffer.unbind();
            GlStateManager._glUseProgram(program);
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, draw);
            GlStateManager._viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
            GlStateManager._colorMask(true, true, true, true);
            RenderSystem.defaultBlendFunc();
            if (blend) GlStateManager._enableBlend();
            else GlStateManager._disableBlend();
            if (depthTest) GlStateManager._enableDepthTest();
            else GlStateManager._disableDepthTest();
            if (cull) GlStateManager._enableCull();
            else GlStateManager._disableCull();
            GlStateManager._depthMask(depthMask);
            if (scissor) GlStateManager._enableScissorTest();
            else GlStateManager._disableScissorTest();
        }
    }

    // ---- the card's own time (SmokeTimer): GL timestamps, a ring of FRAMES frames of MARKS each

    private static final int MARKS = SmokeTimer.MARKS;
    private static int[] timer;

    private static void timerBegin() {
        if (!TIMER.on(SmokeStats.MEASURING)) return;
        try {
            if (timer == null) {
                timer = new int[SmokeTimer.FRAMES * MARKS];
                GL15.glGenQueries(timer);
            }
            int f = TIMER.next();
            if (TIMER.full(f)) {
                // nanoseconds on OpenGL
                for (int k = 0; k < MARKS; k++) TIMER.at[k] = GL33.glGetQueryObjecti64(timer[f * MARKS + k], GL15.GL_QUERY_RESULT);
                TIMER.add(1.0);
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
            GL33.glQueryCounter(timer[slot * MARKS + k], GL33.GL_TIMESTAMP);
            TIMER.marked(k);
        } catch (RuntimeException ex) {
            NtmArms.LOGGER.debug("Smoke: no timestamps on this card ({}), its own time is not measured", ex.toString());
            TIMER.off();
        }
    }

    // ---- failures and the GPU side let go

    // A pass that threw: for ten seconds the slices and the screen layer stand in, then the volume is tried again with
    // fresh targets; after the third failure it stays off until the next world. Logged once, then at debug.
    private static void fail(String what, RuntimeException ex) {
        int how = PLAN.fail(System.nanoTime());
        if (how == SmokePlan.FIRST) NtmArms.LOGGER.error("Smoke {} failed; the volume is off for a few seconds and tried again (3 times at most)", what, ex);
        else if (how == SmokePlan.OFF) NtmArms.LOGGER.warn("Smoke {} failed again; smoke is drawn as slices and fog only until the next world", what);
        else NtmArms.LOGGER.debug("Smoke {} failed again", what, ex);
        release(false);
    }

    /**
     * Closes what the volume draws with: the copies, the targets, the programs, the params buffer and the timestamps
     * (made again when a cloud is drawn). {@code world}: the player left the world, so the failures are forgotten too.
     */
    public static void release(boolean world) {
        DEPTH.close();
        TARGET.close();
        FRONT.close();
        OPAQUE_COLOR.close();
        POST_COLOR.close();
        POST_DEPTH.close();
        FIRE_DEPTH.close();
        depthW = depthH = targetW = targetH = 0;
        closePrograms();
        SmokeLights.release();
        if (params != acup.ntmarms.host.render.RenderPort.NONE) RenderPort1211.INSTANCE.free(params);
        if (timer != null) GL15.glDeleteQueries(timer);
        timer = null;
        TIMER.reset();
        copied = false;
        drawnLast = 0;
        if (world) PLAN.forget();
    }

    /** Once a frame, after the level: the stats. */
    @Hook(HookPoint.SMOKE_DRAW)
    public static void frame() {
        SmokeClouds all = SmokeClient.current();
        SmokeStats.frame(all == null ? 0 : all.clouds().size(), Math.max(drawnLast, SmokeSlices.drawnLast()), SmokeFog.atCamera());
    }
}
