package acup.gunfeel.mixin;

import acup.gunfeel.Arms;
import acup.gunfeel.scope.ScopeGlass;
import com.hbm.backport.client.core.SubmitNodeCollector;
import com.hbm.client.render.OtherHandCollector;
import com.hbm.render.item.weapon.sedna.ItemRenderWeaponBase;
import com.hbm.render.loader.HFRWavefrontObject;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// ScopeGlass: the gun in hand and the arms go through it while a scope is looked through.
@Mixin(value = ItemRenderWeaponBase.class, remap = false)
public abstract class MixinScopeGlass {
    @WrapMethod(method = "setupTransformsAndSubmit")
    private void gunfeel$glass(ItemStack stack, LocalPlayer player, PoseStack pose, SubmitNodeCollector collector, int light, Operation<Void> original) {
        SubmitNodeCollector held = Arms.measuring || Arms.aside() || collector == Arms.NOWHERE || collector instanceof OtherHandCollector ? null : ScopeGlass.begin(stack);
        original.call(stack, player, pose, held == null ? collector : held, light);
        if (held != null) ScopeGlass.end(collector, light);
    }

    @Inject(method = "submitPart(Lcom/hbm/backport/client/core/SubmitNodeCollector;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/RenderType;Lcom/hbm/render/loader/HFRWavefrontObject;III)V",
            at = @At("HEAD"))
    private static void gunfeel$scope(SubmitNodeCollector collector, PoseStack pose, RenderType type, HFRWavefrontObject model, int part, int light, int color, CallbackInfo ci) {
        ScopeGlass.part(pose, model, part);
    }
}
