package acup.gunfeel.ai.client;

import org.jspecify.annotations.Nullable;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;

/** The game's model signature and copies into and out of the shared pose cache. */
public final class BotPoseCache extends BotPoseCacheBase {
    private BotPoseCache(BotAnimator.Frame frame, float[] signature, float swim, float walkSpeed, float walkPos,
            float[] in, float[] out, BotPoserCore.@Nullable Carry carry) {
        super(frame, signature, swim, walkSpeed, walkPos, in, out, carry);
    }

    @Override
    public BotPoser.@Nullable Carry carry() {
        return (BotPoser.Carry) super.carry();
    }

    private static final Factory<BotPoseCache> FACTORY = new Factory<>() {
        public BotPoser.Carry carry() {
            return new BotPoser.Carry();
        }

        public BotPoseCache make(BotAnimator.Frame frame, float[] signature, float swim, float walkSpeed, float walkPos,
                float[] in, float[] out, BotPoserCore.@Nullable Carry carry) {
            return new BotPoseCache(frame, signature, swim, walkSpeed, walkPos, in, out, carry);
        }
    };

    /** One model's parts and their default poses, kept on the model (MixinBotPose). */
    public record Model(BotPoser.Parts parts, float[] signature, BotPoseCacheBase.Model core) {
        public Model(BotPoser.Parts parts, float[] signature) {
            this(parts, signature, new BotPoseCacheBase.Model(parts.bones(), signature));
        }

        public static Model of(BotPoser.Parts parts) {
            float[] s = new float[PARTS * 10];
            for (int i = 0; i < PARTS; i++) {
                ModelPart part = part(parts, i);
                int k = i * 10;
                if (part == null) {
                    s[k] = Float.NaN;
                    continue;
                }
                PartPose d = part.getInitialPose();
                s[k] = 1F;
                //? if >=26 {
                s[k + 1] = d.x();
                s[k + 2] = d.y();
                s[k + 3] = d.z();
                s[k + 4] = d.xRot();
                s[k + 5] = d.yRot();
                s[k + 6] = d.zRot();
                s[k + 7] = d.xScale();
                s[k + 8] = d.yScale();
                s[k + 9] = d.zScale();
                //?} else {
                /*s[k + 1] = d.x;
                s[k + 2] = d.y;
                s[k + 3] = d.z;
                s[k + 4] = d.xRot;
                s[k + 5] = d.yRot;
                s[k + 6] = d.zRot;
                // 1.21.1's PartPose has no scale
                s[k + 7] = 1F;
                s[k + 8] = 1F;
                s[k + 9] = 1F;
                *///?}
            }
            return new Model(parts, s);
        }
    }

    static BotPoseCache pose(@Nullable BotPoseCache cache, Model m, BotAnimator.Frame f, float swim, float walkSpeed,
            float walkPos) {
        BotPoser.read(m.parts());
        BotPoseCache result = BotPoseCacheBase.pose(cache, m.core(), f, swim, walkSpeed, walkPos, FACTORY);
        BotPoser.write(m.parts());
        return result;
    }

    /** the pose worked out for this frame on the model's parts again, whatever moved them since; none for it: left as they are */
    static void again(@Nullable BotPoseCache cache, Model m, BotAnimator.Frame f) {
        if (fits(cache, m.core(), f)) write(m.parts(), cache.out);
    }

    static @Nullable ModelPart part(BotPoser.Parts p, int i) {
        return switch (i) {
            case 0 -> p.head();
            case 1 -> p.body();
            case 2 -> p.rightArm();
            case 3 -> p.leftArm();
            case 4 -> p.rightLeg();
            case 5 -> p.leftLeg();
            case 6 -> p.rightForearm();
            case 7 -> p.leftForearm();
            case 8 -> p.rightShin();
            default -> p.leftShin();
        };
    }

    static float[] read(BotPoser.Parts p) {
        BotPoser.read(p);
        return BotPoseCacheBase.read(p.bones());
    }

    static boolean same(BotPoser.Parts p, float[] v) {
        BotPoser.read(p);
        return BotPoseCacheBase.same(p.bones(), v);
    }

    static void write(BotPoser.Parts p, float[] v) {
        BotPoseCacheBase.write(p.bones(), v);
        BotPoser.write(p);
    }
}
