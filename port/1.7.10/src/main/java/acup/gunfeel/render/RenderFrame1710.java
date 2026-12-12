package acup.gunfeel.render;

import java.nio.FloatBuffer;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import acup.gunfeel.GunClock;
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
    private static double camX, camY, camZ;
    private static float partial;

    /** the port: one, the client's */
    public static final RenderPort1710 PORT = new RenderPort1710(new GlGpu(() -> PROJECTION));

    private RenderFrame1710() {
    }

    /** the world is about to be drawn */
    public static void start(float partialTick) {
        partial = partialTick;
        PORT.beginFrame(ShaderPacks.inUse());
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
        PORT.opaque(camX, camY, camZ, GunClock.nanos(), VIEW);
        // fire (K4): its cubes with programs and buffers of their own
        VoxelFire.frame(camX, camY, camZ, partial, VIEW, PROJECTION);
    }

    /** water, glass and clouds are drawn; a shader pack has not ended its frame yet */
    public static void last() {
        if (camera()) PORT.last(camX, camY, camZ, VIEW);
    }

    /** from a renderer of the game's in the world: queued for {@code intent}; nothing in a pack's shadow map */
    public static void submitAt(int intent, Drawer drawer) {
        if (!ShaderPacks.shadowPass() && camera()) PORT.submitAt(camX, camY, camZ, GunClock.nanos(), intent, drawer);
    }
}
