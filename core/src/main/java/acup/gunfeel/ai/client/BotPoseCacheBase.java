package acup.gunfeel.ai.client;

import java.util.Arrays;

import org.jspecify.annotations.Nullable;

/**
 * A bot's pose worked out once a frame. The same render state is posed by several models in a frame: the body, each
 * armour layer, the held item's host on Flywheel's workers. {@link BotPoserCore#apply} gives them all the same pose from
 * the same inputs, so the first one's result is kept on the state and copied to the rest.
 *
 * <p>A copy is taken only when everything apply reads is the same: the frame, the swim and walk numbers, each part's
 * place and turns as vanilla's setupAnim left them, and the parts' default poses (the model's {@link #signature}).
 * Apply writes nothing but those parts' places and turns, so a copy is the same pose to the bit.
 */
public class BotPoseCacheBase {
    /** off only for the stand's before/after (FireStand alt=pose-/pose+) */
    public static volatile boolean on = true;
    /** stand only: on a copy, works the pose out as well and counts copies that differ from it by a bit */
    public static volatile boolean verify;
    public static final java.util.concurrent.atomic.AtomicLong COPIES = new java.util.concurrent.atomic.AtomicLong(),
            WORKED = new java.util.concurrent.atomic.AtomicLong(), DIFFER = new java.util.concurrent.atomic.AtomicLong();
    /** per part: x, y, z, xRot, yRot, zRot */
    static final int PER = 6, PARTS = 10;

    final BotAnimatorBase.Frame frame;
    final float[] signature;
    final float swim, walkSpeed, walkPos;
    final float[] in, out;
    /** the rifle through a throw recorded from a person (BotPoser.Carry); none with no such throw */
    final BotPoserCore.@Nullable Carry carry;

    protected BotPoseCacheBase(BotAnimatorBase.Frame frame, float[] signature, float swim, float walkSpeed, float walkPos, float[] in,
            float[] out, BotPoserCore.@Nullable Carry carry) {
        this.frame = frame;
        this.signature = signature;
        this.swim = swim;
        this.walkSpeed = walkSpeed;
        this.walkPos = walkPos;
        this.in = in;
        this.out = out;
        this.carry = carry;
    }

    public BotPoserCore.@Nullable Carry carry() {
        return carry;
    }

    /** One model's parts and their default poses, kept on the model (MixinBotPose). */
    public record Model(BotBones.Parts parts, float[] signature) {
        public static Model of(BotBones.Parts parts) {
            float[] s = new float[PARTS * 10];
            for (int i = 0; i < PARTS; i++) {
                BotBones part = part(parts, i);
                int k = i * 10;
                if (part == null) {
                    s[k] = Float.NaN;
                    continue;
                }
                s[k] = 1F;
                s[k + 1] = part.x0;
                s[k + 2] = part.y0;
                s[k + 3] = part.z0;
                s[k + 4] = part.xRot0;
                s[k + 5] = part.yRot0;
                s[k + 6] = part.zRot0;
                s[k + 7] = part.xScale0;
                s[k + 8] = part.yScale0;
                s[k + 9] = part.zScale0;
            }
            return new Model(parts, s);
        }
    }

    /**
     * Poses {@code m}'s parts: copied from {@code cache} when it was worked out from the same inputs, else by
     * {@link BotPoserCore#apply}. Returns the cache to keep on the state (the same one on a copy).
     */
    static <C extends BotPoseCacheBase> C pose(@Nullable C cache, Model m, BotAnimatorBase.Frame f, float swim, float walkSpeed,
            float walkPos, Factory<C> factory) {
        BotBones.Parts p = m.parts();
        if (on && cache != null && cache.frame == f && eq(cache.swim, swim) && eq(cache.walkSpeed, walkSpeed)
                && eq(cache.walkPos, walkPos) && (cache.signature == m.signature() || Arrays.equals(cache.signature, m.signature()))
                && same(p, cache.in)) {
            if (verify) {
                COPIES.incrementAndGet();
                apply(p, f, swim, walkSpeed, walkPos, null);
                if (!Arrays.equals(read(p), cache.out)) DIFFER.incrementAndGet();
            }
            write(p, cache.out);
            return cache;
        }
        if (verify) WORKED.incrementAndGet();
        float[] in = read(p);
        BotPoserCore.Carry carry = BotPoserCore.throwing(f) ? factory.carry() : null;
        apply(p, f, swim, walkSpeed, walkPos, carry);
        return factory.make(f, m.signature(), swim, walkSpeed, walkPos, in, read(p), carry != null && carry.w > 0F ? carry : null);
    }

    /** the pose on a model with elbows and knees, or on one with straight limbs (BotStraight) */
    static void apply(BotBones.Parts p, BotAnimatorBase.Frame f, float swim, float walkSpeed, float walkPos,
            BotPoserCore.@Nullable Carry carry) {
        if (!BotStraight.whole(p)) {
            BotPoserCore.apply(p, f, swim, walkSpeed, walkPos, carry);
            return;
        }
        BotBones.Parts bent = BotStraight.bent(p);
        BotPoserCore.apply(bent, f, swim, walkSpeed, walkPos, carry);
        BotStraight.straighten(bent, f, swim, carry);
    }

    /**
     * Whether {@code cache} is {@code f}'s pose for a model like {@code m}: then it can be written again over what a
     * mob's own model did to its parts after the biped's (a zombie's arms).
     */
    public static boolean fits(@Nullable BotPoseCacheBase cache, Model m, BotAnimatorBase.Frame f) {
        return cache != null && cache.frame == f && (cache.signature == m.signature() || Arrays.equals(cache.signature, m.signature()));
    }

    interface Factory<C extends BotPoseCacheBase> {
        BotPoserCore.Carry carry();

        C make(BotAnimatorBase.Frame frame, float[] signature, float swim, float walkSpeed, float walkPos,
                float[] in, float[] out, BotPoserCore.@Nullable Carry carry);
    }

    static @Nullable BotBones part(BotBones.Parts p, int i) {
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

    static float[] read(BotBones.Parts p) {
        float[] v = new float[PARTS * PER];
        for (int i = 0; i < PARTS; i++) {
            BotBones part = part(p, i);
            if (part == null) continue;
            int k = i * PER;
            v[k] = part.x;
            v[k + 1] = part.y;
            v[k + 2] = part.z;
            v[k + 3] = part.xRot;
            v[k + 4] = part.yRot;
            v[k + 5] = part.zRot;
        }
        return v;
    }

    /** the parts as the cache's inputs, to the bit (as Arrays.equals takes floats) */
    static boolean same(BotBones.Parts p, float[] v) {
        for (int i = 0; i < PARTS; i++) {
            BotBones part = part(p, i);
            if (part == null) continue;
            int k = i * PER;
            if (!eq(part.x, v[k]) || !eq(part.y, v[k + 1]) || !eq(part.z, v[k + 2]) || !eq(part.xRot, v[k + 3])
                    || !eq(part.yRot, v[k + 4]) || !eq(part.zRot, v[k + 5])) return false;
        }
        return true;
    }

    private static boolean eq(float a, float b) {
        return Float.floatToIntBits(a) == Float.floatToIntBits(b);
    }

    static void write(BotBones.Parts p, float[] v) {
        for (int i = 0; i < PARTS; i++) {
            BotBones part = part(p, i);
            if (part == null) continue;
            int k = i * PER;
            part.x = v[k];
            part.y = v[k + 1];
            part.z = v[k + 2];
            part.xRot = v[k + 3];
            part.yRot = v[k + 4];
            part.zRot = v[k + 5];
        }
    }
}
