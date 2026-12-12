package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import acup.gunfeel.ai.AiMob;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.ai.EntityJumpHelper;
import net.minecraft.entity.ai.EntityMoveHelper;
import net.minecraft.pathfinding.PathNavigate;

// A mob the mob AI drives (AiMob): the newer AI on, the mod's legs and jump in (26.2: MobGoalsAccess's setters; there
// every mob has the newer AI)
@Mixin(EntityLiving.class)
public abstract class MixinAiMob implements AiMob {
    @Shadow
    @Mutable
    private EntityMoveHelper moveHelper;
    @Shadow
    @Mutable
    private EntityJumpHelper jumpHelper;
    @Shadow
    @Mutable
    private PathNavigate navigator;
    @Unique
    private boolean gunfeel$ai;

    @Override
    public void gunfeel$setAi(boolean on) {
        gunfeel$ai = on;
    }

    @Override
    public boolean gunfeel$ai() {
        return gunfeel$ai;
    }

    @Override
    public void gunfeel$setMoveHelper(EntityMoveHelper legs) {
        moveHelper = legs;
    }

    @Override
    public void gunfeel$setJumpHelper(EntityJumpHelper jump) {
        jumpHelper = jump;
    }

    @Override
    public void gunfeel$setNavigator(PathNavigate n) {
        navigator = n;
    }

    @Inject(method = "isAIEnabled", at = @At("HEAD"), cancellable = true)
    private void gunfeel$aiOn(CallbackInfoReturnable<Boolean> cir) {
        if (gunfeel$ai) cir.setReturnValue(true);
    }
}
