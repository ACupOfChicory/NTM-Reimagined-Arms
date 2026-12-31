package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm.render.anim.HbmAnimations;

import acup.ntmarms.Config;
import acup.ntmarms.NtmArms;

@Mixin(value = HbmAnimations.class, remap = false)
public abstract class MixinHbmAnimations {
    // Arms.measuring: the gun as it is with no animation playing
    @Inject(method = "getRelevantAnim(I)Lcom/hbm/render/anim/HbmAnimations$Animation;", at = @At("HEAD"), cancellable = true)
    private static void ntmarms$still(int index, CallbackInfoReturnable<HbmAnimations.Animation> cir) {
        if (acup.ntmarms.Arms.measuring) cir.setReturnValue(null);
        else if (index == 0 && acup.ntmarms.Wiring.checks().armPreview()) cir.setReturnValue((HbmAnimations.Animation) acup.ntmarms.Wiring.checks().armPreviewAnimation());
    }

    // the name of the animation that plays, for the hands (PlayingName); before NTM puts it in, if the gun has it
    @Inject(method = "startGunAnimation", at = @At("HEAD"))
    private static void ntmarms$started(net.minecraft.world.entity.player.Player player, com.hbm.render.anim.AnimationEnums.GunAnimation type, int index,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (index == 0) acup.ntmarms.NtmAnimState.started(type);
    }

    @Inject(method = "getGunAnimation", at = @At("HEAD"), cancellable = true)
    private static void ntmarms$previewCue(int index, CallbackInfoReturnable<com.hbm.render.anim.AnimationEnums.GunAnimation> cir) {
        if (index == 0 && acup.ntmarms.Wiring.checks().armPreview()) cir.setReturnValue((com.hbm.render.anim.AnimationEnums.GunAnimation) acup.ntmarms.Wiring.checks().armPreviewType());
    }

    @Inject(method = "getGunAnimationTimer", at = @At("HEAD"), cancellable = true)
    private static void ntmarms$previewTimer(int index, CallbackInfoReturnable<Integer> cir) {
        if (index == 0 && acup.ntmarms.Wiring.checks().armPreview()) cir.setReturnValue(acup.ntmarms.Wiring.checks().armPreviewMillis()/50);
    }

    @Inject(method = "getRelevantTransformation(Ljava/lang/String;I)[D", at = @At("HEAD"), cancellable = true)
    private static void ntmarms$previewBus(String bus, int index, CallbackInfoReturnable<double[]> cir) {
        if (!acup.ntmarms.Arms.measuring && index == 0 && acup.ntmarms.Wiring.checks().armPreview()) cir.setReturnValue(acup.ntmarms.Wiring.checks().armPreviewTransform(bus));
    }

    // Tone down NTM's own "RECOIL" animation bus in first person; the spring kick replaces most of it.
    @Inject(method = "getRelevantTransformation(Ljava/lang/String;I)[D", at = @At("RETURN"), cancellable = true)
    private static void ntmarms$recoilBus(String bus, int index, CallbackInfoReturnable<double[]> cir) {
        if (!Config.enabled || NtmArms.current == null || !"RECOIL".equals(bus)) return;
        var player = net.minecraft.client.Minecraft.getInstance().player;
        boolean aiming = player != null && com.hbm.items.weapon.sedna.ItemGunBaseNT.getIsAiming(player.getMainHandItem());
        float strength = Config.ntmRecoilAnim * (aiming ? Config.adsRecoil : 1F) * acup.ntmarms.Prone.recoil(player)
                * (1F - acup.ntmarms.NtmClient.eased.looking());
        if (strength == 1F) return;
        double[] t = cir.getReturnValue();
        if (t == null) return;
        double[] scaled = t.clone();
        for (int i = 0; i < Math.min(3, scaled.length); i++) scaled[i] *= strength;
        cir.setReturnValue(scaled);
    }
}
