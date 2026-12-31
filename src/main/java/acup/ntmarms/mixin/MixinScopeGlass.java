package acup.ntmarms.mixin;

import acup.ntmarms.Arms;
import acup.ntmarms.scope.ScopeGlass;
import net.minecraft.client.renderer.SubmitNodeCollector;
import com.hbm.client.render.OtherHandCollector;
import com.hbm.render.item.weapon.sedna.WeaponItemRenderer;
import com.hbm.render.loader.HFRWavefrontObject;
//? if >=26 {
import com.hbm.render.item.weapon.sedna.GunRenderState;
//?}
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// ScopeGlass: the gun in hand and the arms go through it while a scope is looked through.
@Mixin(value = WeaponItemRenderer.class, remap = false)
public abstract class MixinScopeGlass {
    //? if >=26 {
    private static final String PART = "submitPart(Lnet/minecraft/client/renderer/SubmitNodeCollector;Lcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lnet/minecraft/client/renderer/rendertype/RenderType;Lcom/hbm/render/loader/HFRWavefrontObject;III)V";
    //?} else {
    /*private static final String PART = "submitPart(Lcom/hbm/backport/client/core/SubmitNodeCollector;Lcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lnet/minecraft/client/renderer/RenderType;Lcom/hbm/render/loader/HFRWavefrontObject;III)V";
    *///?}

    @WrapMethod(method = "setupTransformsAndSubmit")
    //? if >=26 {
    private void ntmarms$glass(GunRenderState frame, LocalPlayer player, PoseStack pose, SubmitNodeCollector collector, int light, Operation<Void> original) {
        ItemStack stack = frame.getItemStack();
    //?} else {
    /*private void ntmarms$glass(ItemStack frame, LocalPlayer player, PoseStack pose, SubmitNodeCollector collector, int light, Operation<Void> original) {
        ItemStack stack = frame;
    *///?}
        SubmitNodeCollector held = Arms.measuring || Arms.aside() || collector == Arms.NOWHERE || collector instanceof OtherHandCollector ? null : ScopeGlass.begin(stack, collector);
        original.call(frame, player, pose, held == null ? collector : held, light);
        if (held != null) ScopeGlass.end(collector, light);
    }

    @Inject(method = PART, at = @At("HEAD"))
    private static void ntmarms$scope(SubmitNodeCollector collector, PoseStack pose, RenderType type, HFRWavefrontObject model, int part, int light, int color, CallbackInfo ci) {
        ScopeGlass.part(pose, model, part);
    }
}
