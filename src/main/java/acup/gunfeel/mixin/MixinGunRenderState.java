package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.render.anim.AnimationPlayback;
import com.hbm.render.item.weapon.sedna.GunAnimationChannels;
import com.hbm.render.item.weapon.sedna.GunRenderState;

import acup.gunfeel.Arms;
import acup.gunfeel.Config;
import acup.gunfeel.GunFeel;
import acup.gunfeel.Prone;
import net.minecraft.client.Minecraft;

/** What the gun is drawn by: NTM's own "RECOIL" bus toned down, and the first moment of an animation for the hands. */
@Mixin(value = GunRenderState.class, remap = false)
public abstract class MixinGunRenderState {
    @Shadow
    @Final
    private long now;

    // Arms.starting: the gun at the first moment of what plays
    @Inject(method = "playback", at = @At("RETURN"), cancellable = true)
    private void gunfeel$first(int config, CallbackInfoReturnable<AnimationPlayback> cir) {
        AnimationPlayback p = cir.getReturnValue();
        if (Arms.starting && p != null) cir.setReturnValue(new AnimationPlayback(p.item(), now, p.clip(), true, p.timeScale(), p.channels()));
    }

    // Tones down NTM's own "RECOIL" animation bus in first person; the spring kick replaces most of it.
    // (the channel is a sealed class: only through Object may it be cast to the accessor)
    // every gun reads its RECOIL as a move, through here; "apply" is for the parts of the models drawn by name
    @Inject(method = "value", at = @At("RETURN"), cancellable = true)
    private void gunfeel$recoilBus(int config, GunAnimationChannels.Channel channel, int dimension, CallbackInfoReturnable<Double> cir) {
        if (dimension > 2 || !Config.enabled || GunFeel.current == null || !"RECOIL".equals(((GunChannelAccess) (Object) channel).gunfeel$bus())) return;
        var player = Minecraft.getInstance().player;
        boolean aiming = player != null && GunBaseNTItem.getIsAiming(player.getMainHandItem());
        float strength = Config.ntmRecoilAnim * (aiming ? Config.adsRecoil : 1F) * Prone.recoil(player)
                * (1F - acup.gunfeel.NtmClient.eased.looking());
        if (strength != 1F) cir.setReturnValue(cir.getReturnValueD() * strength);
    }
}
