package acup.gunfeel.ai.client;

import org.jspecify.annotations.Nullable;

/** The game's side of the shared pose cache (26.2: BotPoseCache): the model's parts copied in and out. */
public final class BotPoseCache extends BotPoseCacheBase {
    private BotPoseCache(BotAnimatorBase.Frame frame, float[] signature, float swim, float walkSpeed, float walkPos, float[] in,
            float[] out, BotPoserCore.@Nullable Carry carry) {
        super(frame, signature, swim, walkSpeed, walkPos, in, out, carry);
    }

    private static final Factory<BotPoseCache> FACTORY = new Factory<>() {
        @Override
        public BotPoserCore.Carry carry() {
            return new BotPoserCore.Carry();
        }

        @Override
        public BotPoseCache make(BotAnimatorBase.Frame frame, float[] signature, float swim, float walkSpeed, float walkPos, float[] in,
                float[] out, BotPoserCore.@Nullable Carry carry) {
            return new BotPoseCache(frame, signature, swim, walkSpeed, walkPos, in, out, carry);
        }
    };

    /** One model's parts and their rest, kept on the model (MixinBotPose). */
    public record Model(BotPoser.Parts parts, BotPoseCacheBase.Model core) {
        public static Model of(BotPoser.Parts parts) {
            return new Model(parts, BotPoseCacheBase.Model.of(parts.bones()));
        }
    }

    /** Poses the model: copied from {@code cache} when worked out from the same inputs, else worked out. */
    static BotPoseCache pose(@Nullable BotPoseCache cache, Model m, BotAnimatorBase.Frame f, float swim, float walkSpeed, float walkPos) {
        BotPoser.read(m.parts());
        BotPoseCache result = BotPoseCacheBase.pose(cache, m.core(), f, swim, walkSpeed, walkPos, FACTORY);
        BotPoser.write(m.parts());
        return result;
    }
}
