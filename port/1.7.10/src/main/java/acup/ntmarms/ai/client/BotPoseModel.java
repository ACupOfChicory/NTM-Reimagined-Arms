package acup.ntmarms.ai.client;

import org.jspecify.annotations.Nullable;

/** A biped model's bot parts, kept on it once it is split (MixinBotPose on ModelBiped; 26.2: BotPoseModel). */
public interface BotPoseModel {
    BotPoseCache.@Nullable Model ntmarms$botParts();

    void ntmarms$setBotParts(BotPoseCache.Model parts);
}
