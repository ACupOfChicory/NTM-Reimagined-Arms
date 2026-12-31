package acup.ntmarms.mixin;

import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.render.item.weapon.sedna.MuzzleFlash;
import com.mojang.blaze3d.vertex.PoseStack;

import acup.ntmarms.water.WaterFx;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.phys.Vec3;

// No muzzle flash under water: the shot makes a gas bubble there instead (WaterFx.fired).
@Mixin(value = MuzzleFlash.class, remap = false)
public abstract class MixinMuzzleFlash {
    // 1.21.1: DE's collector is its own backport of 26.2's (the names in the descriptors are not renamed)
    //? if >=26 {
    private static final String SUBMIT = "submit(Lnet/minecraft/client/renderer/SubmitNodeCollector;Lcom/mojang/blaze3d/vertex/PoseStack;JIDI)V";
    //?} else {
    /*private static final String SUBMIT = "submit(Lcom/hbm/backport/client/core/SubmitNodeCollector;Lcom/mojang/blaze3d/vertex/PoseStack;JIDI)V";
    *///?}

    @Inject(method = SUBMIT, at = @At("HEAD"),
            cancellable = true)
    private void ntmarms$underWater(SubmitNodeCollector collector, PoseStack pose, long time, int a, double b, int c, CallbackInfo ci) {
        acup.ntmarms.Wiring.checks().flashDrawn(pose);
        if (!WaterFx.on()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        //? if >=26 {
        Camera camera = mc.gameRenderer.mainCamera();
        //?} else {
        /*Camera camera = mc.gameRenderer.getMainCamera();
        *///?}
        if (acup.ntmarms.Arms.aside()) return;
        Vector3f p;
        if (acup.ntmarms.NtmArms.current != null) {
            // the gun in this player's hands (first person): the same point Tracers.muzzle takes, in world axes
            p = camera.rotation().transform(acup.ntmarms.Tracers.view(pose));
        } else {
            // a gun in the world (another player, third person): the pose is the camera's offset in world axes
            p = pose.last().pose().transformPosition(0F, 0F, 0F, new Vector3f());
        }
        //? if >=26 {
        Vec3 at = camera.position().add(p.x, p.y, p.z);
        //?} else {
        /*Vec3 at = camera.getPosition().add(p.x, p.y, p.z);
        *///?}
        if (WaterFx.wetAt(mc.level, at)) {
            WaterFx.flashHidden++;
            ci.cancel();
        }
    }
}
