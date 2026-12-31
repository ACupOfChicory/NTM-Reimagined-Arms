package acup.ntmarms.ai.client;

import org.jspecify.annotations.Nullable;

/** A HumanoidModel's parts as BotPoser takes them, worked out once (MixinBotPose). */
public interface BotPoseModel {
    BotPoseCache.@Nullable Model ntmarms$botParts();

    void ntmarms$setBotParts(BotPoseCache.Model parts);
}
