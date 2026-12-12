package acup.gunfeel.render;

import java.nio.FloatBuffer;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import acup.gunfeel.GunClock;
import acup.gunfeel.Tracers;
import acup.gunfeel.compat.Feature;
import acup.gunfeel.fire.VoxelFire;
import acup.gunfeel.host.render.Drawer;
import acup.gunfeel.mixins.early.ActiveRenderInfoAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.EntityLivingBase;

/**
 * The places of 1.7.10's frame where the mod draws ({@link RenderPort1710} says which intent goes where), called by
 * the mixins into EntityRenderer and RenderGlobal.
 * <p>
 * The game's matrix is laid from the viewer's own position, the camera being off it (bobbing, third person). Core wants
 * the camera: here it is the point the matrix puts at 0, and the view is the matrix without its offset.
 */
public final class RenderFrame1710 {
    private static final Matrix4f VIEW = new Matrix4f(), PROJECTION = new Matrix4f(), INVERSE = new Matrix4f();
    private static final Vector3f EYE = new Vector3f();
    private static final FloatBuffer POINT = BufferUtils.createFloatBuffer(16);
    private static double camX, camY, camZ;
    private static float partial;

    /** the port: one, the client's */
    public static final RenderPort1710 PORT = new RenderPort1710(new GlGpu(() -> PROJECTION));

    private RenderFrame1710() {
    }

    // ---- the smoke: passes of its own over raw OpenGL, after the port's drawing at the same place
    /** a pass at a place of the frame: the level's view (the camera at 0) and projection, the camera, the partial tick */
    public interface Pass {
        void draw(Matrix4fc view, Matrix4fc projection, double x, double y, double z, float partial);
    }

    private static final Pass NONE = (view, projection, x, y, z, part) -> {
    };
    private static Pass opaquePass = NONE, lastPass = NONE;

    /** the version's own passes after {@link #opaque} and {@link #last}; not in a pack's shadow map */
    public static void pass(Pass opaque, Pass last) {
        opaquePass = opaque;
        lastPass = last;
    }

    private static void run(Pass pass) {
        if (!ShaderPacks.shadowPass()) pass.draw(VIEW, PROJECTION, camX, camY, camZ, partial);
    }

    /** the camera of the last frame */
    public static double camX() {
        return camX;
    }

    public static double camY() {
        return camY;
    }

    public static double camZ() {
        return camZ;
    }
    // ----

    /** the world is about to be drawn */
    public static void start(float partialTick) {
        partial = partialTick;
        PORT.beginFrame(ShaderPacks.inUse());
    }

    /** how far the frame is between two ticks */
    public static float partial() {
        return partial;
    }

    // the camera of the matrices the game kept as it set them (ActiveRenderInfo, each frame, each eye of an anaglyph)
    private static boolean camera() {
        EntityLivingBase viewer = Minecraft.getMinecraft().renderViewEntity;
        if (viewer == null) return false;
        FloatBuffer view = ActiveRenderInfoAccess.gunfeel$modelview(), projection = ActiveRenderInfoAccess.gunfeel$projection();
        VIEW.set(0, view);
        PROJECTION.set(0, projection);
        RenderPort1710.camera(VIEW, EYE, INVERSE);
        camX = viewer.lastTickPosX + (viewer.posX - viewer.lastTickPosX) * partial + EYE.x;
        camY = viewer.lastTickPosY + (viewer.posY - viewer.lastTickPosY) * partial + EYE.y;
        camZ = viewer.lastTickPosZ + (viewer.posZ - viewer.lastTickPosZ) * partial + EYE.z;
        return true;
    }

    /** the solid world and the mobs are drawn, the cracks of blocks, particles, rain and water are not */
    public static void opaque() {
        if (!camera()) return;
        // the bullets (K3): flown a frame on, their streaks and holes queued before the port draws
        if (Feature.TRACERS.on() && !ShaderPacks.shadowPass()) Tracers.submit(camX, camY, camZ);
        PORT.opaque(camX, camY, camZ, GunClock.nanos(), VIEW);
        // fire (K4): its cubes with programs and buffers of their own; before the smoke, which hides them by their depth
        VoxelFire.frame(camX, camY, camZ, partial, VIEW, PROJECTION);
        run(opaquePass);
    }

    /** water, glass and clouds are drawn; a shader pack has not ended its frame yet */
    public static void last() {
        if (!camera()) return;
        PORT.last(camX, camY, camZ, VIEW);
        run(lastPass);
    }

    /** where the matrix's own origin is in the world, while the game draws something in it; null: no telling */
    public static @Nullable Vector3d point() {
        if (ShaderPacks.shadowPass() || !camera()) return null;
        POINT.clear();
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, POINT);
        // the view is the kept matrix without its offset, the camera where that matrix has its 0
        Vector3f p = new Matrix4f().set(0, POINT).transformPosition(new Vector3f());
        new Matrix4f(VIEW).invert().transformPosition(p);
        return new Vector3d(camX + p.x, camY + p.y, camZ + p.z);
    }

    /** from a renderer of the game's in the world: queued for {@code intent}; nothing in a pack's shadow map */
    public static void submitAt(int intent, Drawer drawer) {
        if (!ShaderPacks.shadowPass() && camera()) PORT.submitAt(camX, camY, camZ, GunClock.nanos(), intent, drawer);
    }
}
