package acup.ntmarms.mixins.early;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import acup.ntmarms.ai.AiMob;
import acup.ntmarms.ai.AiPose;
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
    private boolean ntmarms$ai;
    @Unique
    private @Nullable AiPose ntmarms$pose;

    @Override
    public void ntmarms$setAi(boolean on) {
        ntmarms$ai = on;
    }

    @Override
    public boolean ntmarms$ai() {
        return ntmarms$ai;
    }

    @Override
    public void ntmarms$setMoveHelper(EntityMoveHelper legs) {
        moveHelper = legs;
    }

    @Override
    public void ntmarms$setJumpHelper(EntityJumpHelper jump) {
        jumpHelper = jump;
    }

    @Override
    public void ntmarms$setNavigator(PathNavigate n) {
        navigator = n;
    }

    @Override
    public @Nullable AiPose ntmarms$pose() {
        return ntmarms$pose;
    }

    @Override
    public void ntmarms$setPose(AiPose p) {
        ntmarms$pose = p;
    }

    @Inject(method = "isAIEnabled", at = @At("HEAD"), cancellable = true)
    private void ntmarms$aiOn(CallbackInfoReturnable<Boolean> cir) {
        if (ntmarms$ai) cir.setReturnValue(true);
    }
}
