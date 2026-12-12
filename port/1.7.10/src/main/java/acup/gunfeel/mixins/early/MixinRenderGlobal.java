package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import acup.gunfeel.render.RenderFrame1710;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.entity.EntityLivingBase;

@Mixin(RenderGlobal.class)
public abstract class MixinRenderGlobal {
    // Called each frame whether a block is cracked or not. Under Angelica's shader packs the call is the pack's phase
    // for marks on blocks. The overload is Forge's: it has no SRG name (remap = false).
    @Inject(method = "drawBlockDamageTexture(Lnet/minecraft/client/renderer/Tessellator;Lnet/minecraft/entity/EntityLivingBase;F)V", remap = false,
            at = @At("HEAD"))
    private void gunfeel$opaque(Tessellator tessellator, EntityLivingBase viewer, float partial, CallbackInfo ci) {
        RenderFrame1710.opaque();
    }
}
