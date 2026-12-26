package acup.gunfeel.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//? if <26 {
/*import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
*///?}

import acup.gunfeel.ai.client.BotAnimation;
//? if >=26 {
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.world.entity.LivingEntity;
//?}
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.entity.Mob;

// An AI mob's animation frame, worked out as its render state is filled (after vanilla's humanoid fields). Taken where
// any renderer fills them, not only a HumanoidMobRenderer: NTM's undead soldier has a renderer of its own.
//? if >=26 {
@Mixin(HumanoidMobRenderer.class)
//?} else {
/*// 1.21.1: NTM's humanoid mobs are DE's VanillaMobRenderer, its state filled before vanilla's render (MixinBotRender1211
// gives the mob's render the state's turns and walk); the state is kept on the mob for it (BotStateHolder)
@Mixin(targets = "com.hbm.backport.client.core.VanillaMobRenderer", remap = false)
*///?}
public abstract class MixinBotExtract {
    //? if >=26 {
    @Inject(method = "extractHumanoidRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;FLnet/minecraft/client/renderer/item/ItemModelResolver;)V",
            at = @At("TAIL"))
    private static void gunfeel$bot(LivingEntity entity, HumanoidRenderState state, float partial, ItemModelResolver items,
            CallbackInfo ci) {
        if (entity instanceof Mob mob) BotAnimation.extract(mob, state, partial);
    }
    //?} else {
    /*// the end of the whole filling: a renderer's own extractRenderState need not call this one's
    @Inject(method = "extract(Lnet/minecraft/world/entity/Mob;FI)Lcom/hbm/backport/client/core/LivingEntityRenderState;", at = @At("RETURN"))
    private void gunfeel$bot(Mob mob, float partial, int light, CallbackInfoReturnable<com.hbm.backport.client.core.LivingEntityRenderState> cir) {
        if (!(cir.getReturnValue() instanceof HumanoidRenderState state)) return;
        BotAnimation.extract(mob, state, partial);
        ((acup.gunfeel.ai.client.BotStateHolder) mob).gunfeel$setBotState(
                ((acup.gunfeel.ai.client.BotRenderData) state).gunfeel$bot() != null ? state : null);
    }
    *///?}
}
