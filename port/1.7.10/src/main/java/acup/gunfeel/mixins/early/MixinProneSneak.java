package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.ProneRender;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.RenderPlayer;

// Client: a lying player is not drawn sneaking: no bent model, no .125 lower, no sneaking cape (26.2: a crawling
// player does not crouch)
@Mixin(RenderPlayer.class)
public abstract class MixinProneSneak {
    @WrapOperation(method = {"doRender(Lnet/minecraft/client/entity/AbstractClientPlayer;DDDFF)V", "renderEquippedItems(Lnet/minecraft/client/entity/AbstractClientPlayer;F)V"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/entity/AbstractClientPlayer;isSneaking()Z"), require = 3)
    private boolean gunfeel$notSneaking(AbstractClientPlayer p, Operation<Boolean> original) {
        return original.call(p) && !ProneRender.lying(p);
    }
}
