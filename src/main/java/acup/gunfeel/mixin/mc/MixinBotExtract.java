package acup.gunfeel.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import acup.gunfeel.ai.client.BotAnimation;
//? if >=26 {
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
//?}
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.entity.Mob;

// An AI mob's animation frame, worked out as its render state is filled (after vanilla's humanoid fields).
//? if >=26 {
@Mixin(HumanoidMobRenderer.class)
//?} else {
/*// 1.21.1: NTM's humanoid mobs are DE's VanillaMobRenderer, its state filled before vanilla's render (MixinBotRender1211
// gives the mob's render the state's turns and walk); the state is kept on the mob for it (BotStateHolder)
@Mixin(targets = "com.hbm.backport.client.core.VanillaMobRenderer", remap = false)
*///?}
public abstract class MixinBotExtract {
    //? if >=26 {
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Mob;Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;F)V",
            at = @At("TAIL"))
    private void gunfeel$bot(Mob mob, HumanoidRenderState state, float partial, CallbackInfo ci) {
        BotAnimation.extract(mob, state, partial);
    }
    //?} else {
    /*@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Mob;Lcom/hbm/backport/client/core/LivingEntityRenderState;F)V",
            at = @At("TAIL"))
    private void gunfeel$bot(Mob mob, com.hbm.backport.client.core.LivingEntityRenderState living, float partial, CallbackInfo ci) {
        if (!(living instanceof HumanoidRenderState state)) return;
        BotAnimation.extract(mob, state, partial);
        ((acup.gunfeel.ai.client.BotStateHolder) mob).gunfeel$setBotState(
                ((acup.gunfeel.ai.client.BotRenderData) state).gunfeel$bot() != null ? state : null);
    }
    *///?}
}
