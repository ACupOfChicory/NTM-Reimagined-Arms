package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.render.item.weapon.sedna.GunAnimationChannels;
import com.hbm.render.item.weapon.sedna.GunRenderState;

import acup.gunfeel.Config;
import acup.gunfeel.GunFeel;
import acup.gunfeel.Prone;
import net.minecraft.client.Minecraft;

/** Tones down NTM's own "RECOIL" animation bus in first person; the spring kick replaces most of it. */
@Mixin(value = GunRenderState.class, remap = false)
public abstract class MixinGunRenderState {
    // (the channel is a sealed class: only through Object may it be cast to the accessor)
    // every gun reads its RECOIL as a move, through here; "apply" is for the parts of the models drawn by name
    @Inject(method = "value", at = @At("RETURN"), cancellable = true)
    private void gunfeel$recoilBus(int config, GunAnimationChannels.Channel channel, int dimension, CallbackInfoReturnable<Double> cir) {
        if (dimension > 2 || !Config.enabled || GunFeel.current == null || !"RECOIL".equals(((GunChannelAccess) (Object) channel).gunfeel$bus())) return;
        var player = Minecraft.getInstance().player;
        boolean aiming = player != null && GunBaseNTItem.getIsAiming(player.getMainHandItem());
        float strength = Config.ntmRecoilAnim * (aiming ? Config.adsRecoil : 1F) * Prone.recoil(player);
        if (strength != 1F) cir.setReturnValue(cir.getReturnValueD() * strength);
    }
}
