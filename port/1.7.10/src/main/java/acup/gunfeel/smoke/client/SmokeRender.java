package acup.gunfeel.smoke.client;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;
import org.lwjgl.opengl.GL33;
import org.lwjgl.opengl.GLContext;

import acup.gunfeel.Config;
import acup.gunfeel.GunFeel;
import acup.gunfeel.host.Hook;
import acup.gunfeel.host.HookPoint;
import acup.gunfeel.host.render.RenderPort;
import acup.gunfeel.render.GlProgram;
import acup.gunfeel.render.RenderFrame1710;
import acup.gunfeel.render.SceneDepth;
import acup.gunfeel.render.ShaderPacks;
import acup.gunfeel.smoke.SmokeCloud;
import acup.gunfeel.smoke.SmokeClouds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.texture.TextureMap;

/**
 * 1.7.10's copy of the root's SmokeRender (26.2; the 1.21.1 one is the nearest): the same steps a frame (SmokePlan's,
 * the same core) and the root's shaders, over raw OpenGL 3.3.
 * <ul>
 * <li>The world is drawn into whatever framebuffer is bound when the game calls in (the game's, Angelica's); its depth
 * is copied ({@link SceneDepth}) and turned round ({@code 1 - depth}, into a float texture), for the shaders take it as
 * 26.2 has it (near 1, the sky 0); the projection they get is turned round with it (z negated).</li>
 * <li>1.7.10's glass and water write no depth. The smoke in front of them needs it, so while a cloud is in the view they
 * are drawn once more into the copy of the depth alone, with no colour. Under Angelica they write it themselves.</li>
 * <li>Their cover is told by the frame's alpha, cleared after the solid world ({@link #glassBegin}: the game would write
 * the alpha as it is, not as a cover).</li>
 * <li>There is no transparency chain: the root's fold and its chain composites have nothing to do here.</li>
 * <li>Off, with {@link SmokeSlices} in its place: a shader pack in use, framebuffers off, no OpenGL 3.3, a depth that
 * cannot be copied, the anaglyph (two worlds in a frame).</li>
 * <li>What GL state it changes it puts back ({@link #save}).</li>
 * </ul>
 */
public final class SmokeRender {
    // SmokeInfo's bytes: core's (SmokeMarch)
    static final int UBO_SIZE = SmokeMarch.INFO_SIZE;
    // the uniform buffer binding point SmokeInfo is bound to while the smoke draws (given back as 0)
    private static final int BINDING = 7;
    private static int params = RenderPort.NONE;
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
                tex = GL11.glGenTextures();
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, tex);
                int filter = linear ? GL11.GL_LINEAR : GL11.GL_NEAREST;
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, filter);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, filter);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
                GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, internal, width, height, 0, format, type, (ByteBuffer) null);
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
                fbo = GL30.glGenFramebuffers();
                GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);
                GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, tex, 0);
                int status = GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER);
                if (status != GL30.GL_FRAMEBUFFER_COMPLETE) {
                    close();
                    throw new IllegalStateException("smoke framebuffer incomplete: " + status);
                }
            }
            return this;
        }

        void close() {
            if (fbo != 0) GL30.glDeleteFramebuffers(fbo);
            if (tex != 0) GL11.glDeleteTextures(tex);
            fbo = tex = w = h = 0;
        }
    }

    private static Tex rgba() {
        return new Tex(GL11.GL_RGBA8, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE);
    }

    private static Tex depthTex() {
        return new Tex(GL30.GL_R32F, GL11.GL_RED, GL11.GL_FLOAT);
    }

    // the world's depth as it is; turned round: the opaque world's (SceneDepth, Depth0); the march's target, the smoke in
    // front of glass
    private static final SceneDepth WORLD = new SceneDepth();
    private static final Tex DEPTH = depthTex(), TARGET = rgba(), FRONT = rgba();
    // glass and water in the frame: the frame before them, the frame after them, the depth with them turned round
    private static final Tex OPAQUE_COLOR = rgba(), POST_COLOR = rgba(), POST_DEPTH = depthTex();
    private static int depthW, depthH;
    // the framebuffer the world is drawn into and its size
    private static int main, mainW, mainH;
    // the frame's alpha was cleared in afterOpaque and not yet put back
    private static boolean alphaCleared;
    // the glass and water of this frame wrote their depth (glassEnd); they are being drawn again into the depth's copy
    private static boolean glassDepth, again;
    // the world's depth cannot be copied here: until the next world
    private static boolean noDepth;
    // the part of the screen this frame's smoke can colour (x, y from the bottom left, width, height), or null: all of it
    private static int[] rect;

    /** The stands only: the way before 2026-11-18 (SmokePlan.OLD_*). */
    public static int standOld;
    /** The stands only: the noise's time (seconds) and the partial tick held, so that two frames are the same; NaN: live. */
    public static float standSeconds = Float.NaN;

    private static final SmokePlan PLAN = new SmokePlan();
    private static final SmokeTimer TIMER = new SmokeTimer();
    private static final BooleanSupplier UNUSABLE = SmokeRender::unusable;
    private static int drawnLast, groupsLast;

    private SmokeRender() {
    }

    // where the volume cannot be drawn: a pack draws into its own targets, the rest the class says
    private static boolean unusable() {
        return noDepth || ShaderPacks.inUse() || !OpenGlHelper.isFramebufferEnabled() || !GLContext.getCapabilities().OpenGL33
                || Minecraft.getMinecraft().gameSettings.anaglyph;
    }

    /** Whether the volume is marched: smokeQuality not off or slices, it can be used here, the pass did not fail. */
    public static boolean wanted() {
        return PLAN.wanted(Config.smokeQuality, UNUSABLE, System.nanoTime());
    }

    /** Whether the clouds are drawn as slices ({@link SmokeSlices}) instead: asked for, or the march cannot be used. */
    public static boolean slicesWanted() {
        return PLAN.slicesWanted(Config.smokeQuality, UNUSABLE, System.nanoTime());
    }

    /** Clouds and groups of them marched in the last frame (the stand). */
    public static int[] drawnLast() {
        return new int[] {drawnLast, groupsLast};
    }

    /** Whether a cloud's volume was drawn in the last frame (else the screen layer stands in when inside). */
    public static boolean drawingVolume() {
        return drawnLast > 0 && wanted();
    }

    /** How glass was told from the rest in the last frame that marched: "none" or "alpha" (SmokePlan). */
    public static String glassMode() {
        return PLAN.modeName();
    }

    private static final List<SmokeAtlasSlots.Slot> VISIBLE = new ArrayList<>();
    private static final int[] GRID_BOX = new int[6], RECT = new int[4], CORNER = new int[2];
    // the projection turned round (z negated: see the class), the projection times the view as the level is drawn
    private static final Matrix4f FLIP = new Matrix4f().scaling(1F, 1F, -1F);
    private static final Matrix4f PROJ = new Matrix4f(), PROJ_VIEW = new Matrix4f(), DRAWN = new Matrix4f();
    private static final FrustumIntersection FRUSTUM = new FrustumIntersection();
    private static final FloatBuffer MAT = BufferUtils.createFloatBuffer(16);

    private static boolean inView(SmokeCloud c, double x, double y, double z) {
        int[] b = c.grid.box(GRID_BOX);
        return FRUSTUM.testAab((float) (c.baseX() + b[0] - 1 - x), (float) (c.baseY() + b[1] - 1 - y), (float) (c.baseZ() + b[2] - 1 - z),
                (float) (c.baseX() + b[3] + 2 - x), (float) (c.baseY() + b[4] + 2 - y), (float) (c.baseZ() + b[5] + 2 - z));
    }

    /**
     * After the solid world and the mobs (the root's AfterOpaqueFeatures): the world's depth before glass and water. Only
     * when a drawn cloud is in the view. {@code projection}, {@code view}: the level's, the camera at x, y, z.
     */
    @Hook(HookPoint.SMOKE_DRAW)
    public static void afterOpaque(Matrix4fc view, Matrix4fc projection, double x, double y, double z, float partial) {
        copied = glassDepth = false;
        rect = null;
        VISIBLE.clear();
        if (SmokeAtlas.drawn().isEmpty() || !wanted()) return;
        FRUSTUM.set(DRAWN.set(projection).mul(view));
        for (SmokeAtlasSlots.Slot s : SmokeAtlas.drawn()) if (inView(s.cloud(), x, y, z)) VISIBLE.add(s);
        if (VISIBLE.isEmpty()) return;
        long t0 = System.nanoTime();
        save();
        try {
            timerBegin();
            target();
            PROJ.set(FLIP).mul(projection);
            // the game warps the view by nausea and bobs it in these very matrices: they are always the drawn ones
            PROJ_VIEW.set(PROJ).mul(view);
            rect = !SmokePlan.rect(standOld, true) ? null
                    : SmokeMarch.screenRect(VISIBLE, PROJ_VIEW, x, y, z, mainW, mainH, SmokePlan.divisor(quality()), RECT);
            depthW = mainW;
            depthH = mainH;
            int depth = WORLD.copy(mainW, mainH);
            if (depth == 0) {
                noDepth = true;
                return;
            }
            flipDepth(depth, DEPTH.ensure(depthW, depthH, false));
            copied = true;
            // the frame before glass and water, and its alpha at 0: what they draw then leaves their cover in it
            blit(OPAQUE_COLOR.ensure(mainW, mainH, false));
            clearAlpha(0F);
            alphaCleared = true;
            mark(1);
        } catch (RuntimeException ex) {
            fail("depth copy", ex);
        } finally {
            restore();
            SmokeStats.add(SmokeStats.COPY, System.nanoTime() - t0);
        }
    }

    /** glass and water are about to be drawn: their cover goes into the alpha while the smoke waits for it */
    public static void glassBegin() {
        if (alphaCleared && !again) OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
    }

    /** they are drawn: the game's blending again */
    public static void glassEnd() {
        if (!alphaCleared || again) return;
        glassDepth = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
    }

    /** After water, glass, rain and the clouds of the sky (the root's AfterWeather): the clouds marched and laid over the frame. */
    @Hook(HookPoint.SMOKE_DRAW)
    public static void afterLast(Matrix4fc view, Matrix4fc projection, double x, double y, double z, float partial) {
        if (!copied && !alphaCleared) {
            drawnLast = groupsLast = 0;
            PLAN.none();
            return;
        }
        save();
        try {
            target();
            marchAndLay(view, x, y, z, partial);
        } finally {
            // whatever happened, the frame must not leave with the alpha cleared in afterOpaque
            if (alphaCleared) {
                alphaCleared = false;
                clearAlpha(1F);
            }
            mark(7);
            TIMER.end();
            restore();
        }
    }

    private static void marchAndLay(Matrix4fc view, double x, double y, double z, float partialTick) {
        drawnLast = groupsLast = 0;
        PLAN.none();
        if (!copied || !wanted()) return;
        copied = false;
        List<SmokeAtlasSlots.Slot> slots = VISIBLE;
        // a window resized between the two is the next frame's
        if (slots.isEmpty() || SmokeAtlas.view() == 0 || mainW != depthW || mainH != depthH) return;
        long t0 = System.nanoTime();
        try {
            programs();
            int q = quality();
            int div = SmokePlan.divisor(q);
            boolean lowInside = SmokePlan.lowInside(div, div <= 2 && SmokeMarch.cameraInBox(slots, x, y, z));
            if (lowInside) div++;
            int w = Math.max(1, mainW / div), h = Math.max(1, mainH / div);
            TARGET.ensure(w, h, true);
            PLAN.lay(alphaCleared, false, false, standOld);
            mark(2);
            for (int i = 0; i < PLAN.befores; i++) {
                switch (PLAN.before[i]) {
                    case SmokePlan.DEPTH_COPY, SmokePlan.DEPTH_TARGET -> depthWithGlass(partialTick);
                    case SmokePlan.COPY_POST -> blit(POST_COLOR.ensure(mainW, mainH, false));
                    case SmokePlan.FRONT_TARGET -> FRONT.ensure(w, h, true);
                    default -> throw new IllegalStateException("smoke step " + PLAN.before[i]);
                }
            }
            RenderPort port = RenderFrame1710.PORT;
            if (params == RenderPort.NONE) params = port.params("Smoke info");
            SmokeMarch.prepare(FRAME, slots, x, y, z);
            boolean held = !Float.isNaN(standSeconds);
            float partial = held ? 1F : partialTick;
            float seconds = held ? standSeconds : (float) ((System.nanoTime() / 1_000_000L) % 3_600_000L) / 1000F;
            // OpenGL's depth goes -1..1
            SmokeMarch.Frame f = SmokePlan.frame(FRAME, view, x, y, z, depthW, w, depthH, h, q, lowInside, partial, seconds, false, standOld,
                    PROJ_VIEW);
            int groups;
            try {
                groups = SmokeMarch.write(port, params, f);
            } finally {
                f.view = f.projView = null;
            }
            GL30.glBindBufferBase(GL31.GL_UNIFORM_BUFFER, BINDING, RenderFrame1710.PORT.paramsBuffer(params));
            plain();
            mark(3);
            long tm = System.nanoTime(), tc = 0;
            for (int i = 0; i < PLAN.afters; i++) {
                switch (PLAN.after[i]) {
                    case SmokePlan.MARCH_FRONT -> march(marchFront, FRONT, POST_DEPTH.tex, groups);
                    case SmokePlan.MARCH -> {
                        mark(4);
                        march(march, TARGET, DEPTH.tex, groups);
                        mark(5);
                        SmokeStats.add(SmokeStats.MARCH, System.nanoTime() - tm);
                        tc = System.nanoTime();
                    }
                    case SmokePlan.COMPOSITE_GLASS -> {
                        GlProgram p = into(compositeGlass, false);
                        bind(p, "FramePost", 0, POST_COLOR.tex);
                        bind(p, "FrameOpaque", 1, OPAQUE_COLOR.tex);
                        bind(p, "SmokeFront", 2, FRONT.tex);
                        bind(p, "SmokeFull", 3, TARGET.tex);
                        bind(p, "Depth0", 4, DEPTH.tex);
                        bind(p, "Depth1", 5, POST_DEPTH.tex);
                        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
                    }
                    case SmokePlan.COMPOSITE -> {
                        bind(into(composite, true), "InSampler", 0, TARGET.tex);
                        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
                    }
                    default -> throw new IllegalStateException("smoke step " + PLAN.after[i]);
                }
            }
            // the glass composite wrote the alpha back as 1
            alphaCleared = false;
            SmokeStats.add(SmokeStats.COMPOSITE, System.nanoTime() - tc);
            mark(6);
            drawnLast = slots.size();
            groupsLast = groups;
            PLAN.drewWell(System.nanoTime());
        } catch (RuntimeException ex) {
            fail("raymarch", ex);
        }
    }

    static int quality() {
        return SmokePlan.quality(Config.smokeQuality);
    }

    // the framebuffer bound now is the world's
    private static void target() {
        Minecraft mc = Minecraft.getMinecraft();
        main = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        mainW = mc.displayWidth;
        mainH = mc.displayHeight;
    }

    // the depth with glass and water, turned round: the frame's when they wrote it, else they are drawn into its copy
    private static void depthWithGlass(float partialTick) {
        // copied from the framebuffer bound for drawing
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, main);
        int depth = WORLD.copy(mainW, mainH);
        if (depth == 0) throw new IllegalStateException("no depth of the world");
        Minecraft mc = Minecraft.getMinecraft();
        if (!glassDepth && mc.renderViewEntity != null) {
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, WORLD.framebuffer());
            GL11.glViewport(0, 0, mainW, mainH);
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthFunc(GL11.GL_LEQUAL);
            GL11.glColorMask(false, false, false, false);
            GL11.glDepthMask(true);
            GL20.glUseProgram(0);
            GL30.glBindVertexArray(0);
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            again = true;
            try {
                mc.getTextureManager().bindTexture(TextureMap.locationBlocksTexture);
                mc.renderGlobal.sortAndRender(mc.renderViewEntity, 1, partialTick);
            } finally {
                again = false;
                GL11.glColorMask(true, true, true, true);
                GL11.glColor4f(1F, 1F, 1F, 1F);
            }
        }
        flipDepth(depth, POST_DEPTH.ensure(depthW, depthH, false));
    }

    // what every pass over the screen wants off: the fixed pipeline's alpha test cuts a program's fragments too
    private static void plain() {
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDepthMask(false);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL30.glBindVertexArray(vao);
    }

    // a march into a target of the smoke's resolution: cleared, the groups' boxes, premultiplied over each other
    private static void march(GlProgram p, Tex into, int sceneDepth, int groups) {
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, into.fbo);
        GL11.glViewport(0, 0, into.w, into.h);
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GL11.glColorMask(true, true, true, true);
        GL11.glClearColor(0F, 0F, 0F, 0F);
        GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
        GL11.glEnable(GL11.GL_BLEND);
        OpenGlHelper.glBlendFunc(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        use(p);
        // the atlas filtered (the port made it linear, clamped), the depths read texel by texel
        bind(p, "SmokeAtlas", 0, SmokeAtlas.view());
        bind(p, "SceneDepth", 1, sceneDepth);
        if (p == marchFront) bind(p, "OpaqueDepth", 2, DEPTH.tex);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 36 * groups);
    }

    // a pass over the frame in the part of the screen: the composite's blend (premultiplied, the colour only) or none
    private static GlProgram into(GlProgram p, boolean blend) {
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, main);
        GL11.glViewport(0, 0, mainW, mainH);
        scissor();
        if (blend) {
            GL11.glEnable(GL11.GL_BLEND);
            OpenGlHelper.glBlendFunc(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        } else GL11.glDisable(GL11.GL_BLEND);
        GL11.glColorMask(true, true, true, !blend);
        use(p);
        return p;
    }

    private static void scissor() {
        if (rect == null) {
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            return;
        }
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(rect[0], rect[1], rect[2], rect[3]);
    }

    // the frame's alpha alone set in the part of the screen (the root's ALPHA_ZERO and ALPHA_ONE)
    private static void clearAlpha(float a) {
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, main);
        GL11.glViewport(0, 0, mainW, mainH);
        scissor();
        GL11.glColorMask(false, false, false, true);
        GL11.glClearColor(0F, 0F, 0F, a);
        GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
        GL11.glColorMask(true, true, true, true);
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
    }

    // the frame's colour into a texture of the same size: from the bottom left corner up to the far corner of rect
    private static void blit(Tex to) {
        int[] c = SmokeMarch.copyCorner(rect, mainW, mainH, CORNER);
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, to.fbo);
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GL30.glBlitFramebuffer(0, 0, c[0], c[1], 0, 0, c[0], c[1], GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
    }

    // a depth texture turned round into a float one (1 - depth), up to the far corner of rect
    private static void flipDepth(int depthTexture, Tex to) {
        programs();
        int[] c = SmokeMarch.copyCorner(rect, to.w, to.h, CORNER);
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, to.fbo);
        GL11.glViewport(0, 0, to.w, to.h);
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(0, 0, c[0], c[1]);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glColorMask(true, true, true, true);
        plain();
        use(flip);
        bind(flip, "In", 0, depthTexture);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
    }

    // ---- the programs

    private static GlProgram march, marchFront, compositeGlass, composite, flip;
    private static int vao;

    // all of them, or none (a failure throws: the slices stand in, see fail)
    private static void programs() {
        if (vao != 0) return;
        try {
            march = new GlProgram("smoke_march", "core/smoke_march.vsh", "core/smoke_march.fsh", null);
            marchFront = new GlProgram("smoke_march_front", "core/smoke_march.vsh", "core/smoke_march.fsh", "FRONT");
            compositeGlass = new GlProgram("smoke_composite_glass", "core/smoke_screen.vsh", "core/smoke_composite.fsh", null);
            composite = new GlProgram("smoke_composite", "core/smoke_screen.vsh", "core/smoke_blit.fsh", null);
            flip = new GlProgram("smoke_depth_flip", "core/smoke_screen.vsh", "core/smoke_depth_flip.fsh", null);
            march.block("SmokeInfo", BINDING);
            marchFront.block("SmokeInfo", BINDING);
            compositeGlass.block("SmokeInfo", BINDING);
            vao = GL30.glGenVertexArrays();
        } catch (IOException ex) {
            closePrograms();
            throw new IllegalStateException(ex);
        } catch (RuntimeException ex) {
            closePrograms();
            throw ex;
        }
    }

    private static void use(GlProgram p) {
        GL20.glUseProgram(p.id);
        int proj = p.uniform("ProjMat");
        if (proj < 0) return;
        MAT.clear();
        PROJ.get(MAT);
        GL20.glUniformMatrix4(proj, false, MAT);
    }

    // a texture on a unit for the program's sampler of that name (the program in use)
    private static void bind(GlProgram p, String sampler, int unit, int texture) {
        GL13.glActiveTexture(GL13.GL_TEXTURE0 + unit);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        int at = p.uniform(sampler);
        if (at >= 0) GL20.glUniform1i(at, unit);
    }

    private static GlProgram closed(GlProgram p) {
        if (p != null) p.delete();
        return null;
    }

    private static void closePrograms() {
        march = closed(march);
        marchFront = closed(marchFront);
        compositeGlass = closed(compositeGlass);
        composite = closed(composite);
        flip = closed(flip);
        if (vao != 0) GL30.glDeleteVertexArrays(vao);
        vao = 0;
    }

    // ---- the GL state the smoke changes, put back

    private static final int[] SWITCHES = {GL11.GL_BLEND, GL11.GL_DEPTH_TEST, GL11.GL_CULL_FACE, GL11.GL_ALPHA_TEST, GL11.GL_SCISSOR_TEST};
    private static final boolean[] ON = new boolean[SWITCHES.length];
    private static final int UNITS = 6;
    private static final int[] TEXTURES = new int[UNITS], BLEND = new int[4], VIEWPORT = new int[4], SCISSOR = new int[4];
    private static final float[] CLEAR = new float[4];
    private static final IntBuffer INTS = BufferUtils.createIntBuffer(16);
    private static final FloatBuffer FLOATS = BufferUtils.createFloatBuffer(16);
    private static int program, readFbo, drawFbo, vertexArray, uniforms, depthFunc, activeTexture;
    private static boolean depthMask;

    private static void ints(int what, int[] out) {
        INTS.clear();
        GL11.glGetInteger(what, INTS);
        INTS.get(out);
    }

    private static void save() {
        program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        readFbo = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        drawFbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        vertexArray = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        uniforms = GL11.glGetInteger(GL31.GL_UNIFORM_BUFFER_BINDING);
        ints(GL11.GL_VIEWPORT, VIEWPORT);
        ints(GL11.GL_SCISSOR_BOX, SCISSOR);
        for (int i = 0; i < SWITCHES.length; i++) ON[i] = GL11.glIsEnabled(SWITCHES[i]);
        BLEND[0] = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB);
        BLEND[1] = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
        BLEND[2] = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA);
        BLEND[3] = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
        depthFunc = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
        depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        FLOATS.clear();
        GL11.glGetFloat(GL11.GL_COLOR_CLEAR_VALUE, FLOATS);
        FLOATS.get(CLEAR);
        activeTexture = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        for (int i = 0; i < UNITS; i++) {
            GL13.glActiveTexture(GL13.GL_TEXTURE0 + i);
            TEXTURES[i] = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        }
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
    }

    private static void restore() {
        for (int i = UNITS - 1; i >= 0; i--) {
            GL13.glActiveTexture(GL13.GL_TEXTURE0 + i);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, TEXTURES[i]);
        }
        GL13.glActiveTexture(activeTexture);
        GL30.glBindBufferBase(GL31.GL_UNIFORM_BUFFER, BINDING, 0);
        GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, uniforms);
        GL30.glBindVertexArray(vertexArray);
        GL20.glUseProgram(program);
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readFbo);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawFbo);
        GL11.glViewport(VIEWPORT[0], VIEWPORT[1], VIEWPORT[2], VIEWPORT[3]);
        GL11.glScissor(SCISSOR[0], SCISSOR[1], SCISSOR[2], SCISSOR[3]);
        // nothing the game draws in the world without the anaglyph masks a colour
        GL11.glColorMask(true, true, true, true);
        GL11.glClearColor(CLEAR[0], CLEAR[1], CLEAR[2], CLEAR[3]);
        OpenGlHelper.glBlendFunc(BLEND[0], BLEND[1], BLEND[2], BLEND[3]);
        GL11.glDepthFunc(depthFunc);
        GL11.glDepthMask(depthMask);
        for (int i = 0; i < SWITCHES.length; i++) {
            if (ON[i]) GL11.glEnable(SWITCHES[i]);
            else GL11.glDisable(SWITCHES[i]);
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
                for (int i = 0; i < timer.length; i++) timer[i] = GL15.glGenQueries();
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
            GunFeel.LOGGER.debug("Smoke: no timestamps on this card ({}), its own time is not measured", ex.toString());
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
            GunFeel.LOGGER.debug("Smoke: no timestamps on this card ({}), its own time is not measured", ex.toString());
            TIMER.off();
        }
    }

    // ---- failures and the GPU side let go

    // A pass that threw: for ten seconds the slices and the screen layer stand in, then the volume is tried again with
    // fresh targets; after the third failure it stays off until the next world. Logged once, then at debug.
    private static void fail(String what, RuntimeException ex) {
        int how = PLAN.fail(System.nanoTime());
        if (how == SmokePlan.FIRST) GunFeel.LOGGER.error("Smoke {} failed; the volume is off for a few seconds and tried again (3 times at most)", what, ex);
        else if (how == SmokePlan.OFF) GunFeel.LOGGER.warn("Smoke {} failed again; smoke is drawn as slices and fog only until the next world", what);
        else GunFeel.LOGGER.debug("Smoke {} failed again", what, ex);
        release(false);
    }

    /**
     * Closes what the volume draws with: the copies, the targets, the programs, the params buffer and the timestamps
     * (made again when a cloud is drawn). {@code world}: the player left the world, so the failures are forgotten too.
     */
    public static void release(boolean world) {
        WORLD.release();
        DEPTH.close();
        TARGET.close();
        FRONT.close();
        OPAQUE_COLOR.close();
        POST_COLOR.close();
        POST_DEPTH.close();
        depthW = depthH = 0;
        closePrograms();
        if (params != RenderPort.NONE) RenderFrame1710.PORT.free(params);
        if (timer != null) for (int q : timer) GL15.glDeleteQueries(q);
        timer = null;
        TIMER.reset();
        copied = false;
        drawnLast = 0;
        if (world) {
            PLAN.forget();
            noDepth = false;
        }
    }

    /** Once a frame, after the level: the stats. */
    @Hook(HookPoint.SMOKE_DRAW)
    public static void frame() {
        SmokeClouds all = SmokeClient.current();
        SmokeStats.frame(all == null ? 0 : all.clouds().size(), Math.max(drawnLast, SmokeSlices.drawnLast()), SmokeFog.atCamera());
    }
}
