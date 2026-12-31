package acup.ntmarms.gl54;

import acup.ntmarms.Arms;
import acup.ntmarms.GunClock;
import acup.ntmarms.NtmClient;
import acup.ntmarms.Tracers;
import com.mojang.blaze3d.vertex.PoseStack;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
//? if >=26 {
import net.minecraft.world.entity.player.PlayerModelType;
//?}

/**
 * The GL-54's spent case comes out of the gun's ejection port as the gun is drawn on this screen: in first person out of
 * the last frame's gun, with its place at the hip or aimed, the player's settings and the field of view in it; seen
 * from the side out of the gun in the shooter's hand (Gl54Held).
 */
public final class Gl54CaseClient {
    // the port of the gun in this player's hands, in the world's view space (Tracers.view), as last drawn
    private static final Vector3f PORT = new Vector3f();
    private static long drawnAt;

    private Gl54CaseClient() {
    }

    /** ItemRenderGl54: the pose is the model's in the hands. */
    static void drawn(PoseStack pose) {
        // the gun only run through its renderer to be measured is drawn nowhere
        if (Arms.aside()) return;
        Vector3f p = Gl54Casing.get().port(new Matrix4f());
        pose.pushPose();
        pose.translate(p.x, p.y, p.z);
        PORT.set(Tracers.view(pose));
        pose.popPose();
        drawnAt = GunClock.nanos();
    }

    public static void receive(Gl54CasePayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.level.getEntity(p.shooter()) instanceof LivingEntity shooter)) return;
        Vec3 at = shooter == mc.player ? inHands(mc) : null;
        if (at == null) at = held(shooter, partial(mc));
        if (at == null) return;
        NtmClient.casing(at, p.go(), p.yaw(), p.pitch(), p.turnPitch(), p.turnYaw(), p.casing(), 60, 0.5, 20);
        acup.ntmarms.Wiring.checks().gl54Case(at);
    }

    // the port of the gun drawn in first person in the last half second, null when it is not
    private static @Nullable Vec3 inHands(Minecraft mc) {
        if (GunClock.nanos() - drawnAt >= 500_000_000L || !mc.options.getCameraType().isFirstPerson()) return null;
        Vec3 at = Tracers.inWorld(PORT), eye = mc.player.getEyePosition(partial(mc));
        // the hands are drawn over the world, so the port may be past a wall or, lying, under the floor: the case comes out this
        // side of it on the same line from the eye, which is the same place of the screen
        HitResult wall = mc.level.clip(new ClipContext(eye, at, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
        return wall.getType() == HitResult.Type.MISS ? at : wall.getLocation().lerp(eye, 0.1);
    }

    /** The port of the gun in this one's hand as the world shows it. */
    public static @Nullable Vec3 held(LivingEntity e, float partial) {
        Matrix4f gun = gun(e, partial);
        if (gun == null) return null;
        Vector3f p = Gl54Casing.get().port(gun);
        return e.getPosition(partial).add(p.x, p.y, p.z);
    }

    /** The gun's model in this one's hand to the world's axes from their feet, null without the item model. */
    public static @Nullable Matrix4f gun(LivingEntity e, float partial) {
        float body = Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot), pitch = e.getViewXRot(partial);
        return Gl54Held.gun(new Gl54Held.Stance(body, Mth.wrapDegrees(Mth.rotLerp(partial, e.yHeadRotO, e.yHeadRot) - body), pitch,
                e.getMainArm() == HumanoidArm.LEFT, slim(e), e.isCrouching(), e.getSwimAmount(partial), e.isInWater() ? -90F - pitch : -90F,
                e.isVisuallySwimming(), e.walkAnimation.position(partial), e.tickCount + partial, e.getScale()));
    }

    // the world's (NtmClient.partial() is the hands': seen from the side they are not drawn)
    private static float partial(Minecraft mc) {
        //? if >=26 {
        return mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        //?} else {
        /*return mc.getTimer().getGameTimeDeltaPartialTick(true);
        *///?}
    }

    private static boolean slim(LivingEntity e) {
        //? if >=26 {
        return e instanceof AbstractClientPlayer p && p.getSkin().model() == PlayerModelType.SLIM;
        //?} else {
        /*return e instanceof AbstractClientPlayer p && p.getSkin().model() == net.minecraft.client.resources.PlayerSkin.Model.SLIM;
        *///?}
    }
}
