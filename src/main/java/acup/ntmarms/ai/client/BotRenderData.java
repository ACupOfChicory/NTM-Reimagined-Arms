package acup.ntmarms.ai.client;

import org.jspecify.annotations.Nullable;

/** An AI mob's frame on its HumanoidRenderState (MixinBotRenderData), null for every other mob. */
public interface BotRenderData {
    BotAnimator.@Nullable Frame ntmarms$bot();

    void ntmarms$setBot(BotAnimator.@Nullable Frame frame);

    /** its pose this frame, for the next model posed from the state (BotPoseCache) */
    @Nullable BotPoseCache ntmarms$pose();

    void ntmarms$setPose(@Nullable BotPoseCache pose);
}
