package acup.ntmarms.mixin.mc;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import acup.ntmarms.ai.client.BotAnimator;
import acup.ntmarms.ai.client.BotPoseCache;
import acup.ntmarms.ai.client.BotRenderData;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;

// Carries an AI mob's animation frame from extractRenderState to setupAnim.
@Mixin(HumanoidRenderState.class)
public abstract class MixinBotRenderData implements BotRenderData {
    @Unique private BotAnimator.@Nullable Frame ntmarms$bot;
    @Unique private @Nullable BotPoseCache ntmarms$pose;

    @Override
    public @Nullable BotPoseCache ntmarms$pose() {
        return ntmarms$pose;
    }

    @Override
    public void ntmarms$setPose(@Nullable BotPoseCache pose) {
        ntmarms$pose = pose;
    }

    @Override
    public BotAnimator.@Nullable Frame ntmarms$bot() {
        return ntmarms$bot;
    }

    @Override
    public void ntmarms$setBot(BotAnimator.@Nullable Frame frame) {
        ntmarms$bot = frame;
    }
}
