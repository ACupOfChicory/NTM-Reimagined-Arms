package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.client.TorexClientFX;
import com.hbm.entity.effect.NukeTorexEntity;

import acup.ntmarms.nuke.MiniNukeCloud;

// Client: a small nuclear blast's cloud (MiniNukeCloud) without a bomb's screen flash, its sound (NTM's nuclear
// explosion at volume 10000; the small blast plays its own) and its shake. The sky's flash stays. Not applied: a
// bomb's flash, sound and shake with each small blast.
@Mixin(value = TorexClientFX.class, remap = false)
public abstract class MixinMiniNukeFx {
    @Inject(method = "hudFlash(Lcom/hbm/entity/effect/NukeTorexEntity;)V", at = @At("HEAD"), cancellable = true)
    private static void ntmarms$flash(NukeTorexEntity torex, CallbackInfo ci) {
        if (MiniNukeCloud.mini(torex)) ci.cancel();
    }

    @Inject(method = "shockwaveArrival(Lcom/hbm/entity/effect/NukeTorexEntity;)V", at = @At("HEAD"), cancellable = true)
    private static void ntmarms$arrival(NukeTorexEntity torex, CallbackInfo ci) {
        if (MiniNukeCloud.mini(torex)) ci.cancel();
    }
}
