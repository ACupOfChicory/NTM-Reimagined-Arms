package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;

import net.minecraft.resources.ResourceLocation;

// 1.21.1's only (26.2 has NTM's hbm:gun item model for every namespace): DE reads items/*.json and draws them through its
// 26.2 item models only for NTM's namespaces (Reg.isNtmNamespace). The guns of ours have such models (hbm:gun), so
// DE takes those files (here) and draws those items (MixinDeGunDraw); the rest of ours stays the game's
// (no Reg.in: our sounds and tooltips stay ours). Client only.
@Mixin(targets = "com.hbm.backport.client.itemmodel.ClientItems")
public abstract class MixinDeGunItems {
    // the definitions it loads
    @ModifyExpressionValue(method = "onRegisterAdditional",
            at = @At(value = "INVOKE", target = "Lcom/hbm/registration/Reg;isNtmNamespace(Ljava/lang/String;)Z"))
    private static boolean gunfeel$loadGun(boolean ntm, @Local ResourceLocation id) {
        return ntm || acup.gunfeel.moreguns.GunMoves.drawnAsGun(id.toString());
    }
}
