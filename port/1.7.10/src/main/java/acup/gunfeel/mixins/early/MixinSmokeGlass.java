package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import acup.gunfeel.smoke.client.SmokeRender;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.entity.EntityLivingBase;

// Client: while a cloud is in the view, water and glass leave their cover in the frame's alpha (SmokeRender tells the
// smoke behind them by it). Not applied: smoke behind a pane is laid over it.
@Mixin(RenderGlobal.class)
public abstract class MixinSmokeGlass {
    @Inject(method = "sortAndRender", at = @At("HEAD"))
    private void gunfeel$glass(EntityLivingBase viewer, int pass, double partial, CallbackInfoReturnable<Integer> cir) {
        if (pass == 1) SmokeRender.glassBegin();
    }

    @Inject(method = "sortAndRender", at = @At("RETURN"))
    private void gunfeel$glassDrawn(EntityLivingBase viewer, int pass, double partial, CallbackInfoReturnable<Integer> cir) {
        if (pass == 1) SmokeRender.glassEnd();
    }
}
