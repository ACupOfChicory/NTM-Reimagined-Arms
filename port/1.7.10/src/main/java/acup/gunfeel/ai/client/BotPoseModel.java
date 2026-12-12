package acup.gunfeel.ai.client;

import org.jspecify.annotations.Nullable;

/** A biped model's bot parts, kept on it once it is split (MixinBotPose on ModelBiped; 26.2: BotPoseModel). */
public interface BotPoseModel {
    BotPoseCache.@Nullable Model gunfeel$botParts();

    void gunfeel$setBotParts(BotPoseCache.Model parts);
}
