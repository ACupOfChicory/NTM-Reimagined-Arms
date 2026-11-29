package acup.gunfeel.ai.client;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/** Copies the game's model parts into the shared poser and writes every pivot and turn back. */
public final class BotPoser extends BotPoserCore {
    static {
        BotAnimator.initialize();
    }

    private BotPoser() {
    }

    public record Parts(ModelPart head, ModelPart body, ModelPart rightArm, ModelPart leftArm, ModelPart rightLeg,
            ModelPart leftLeg, @Nullable ModelPart rightForearm,
            @Nullable ModelPart leftForearm, @Nullable ModelPart rightShin,
            @Nullable ModelPart leftShin, BotBones.Parts bones) {
        public Parts(ModelPart head, ModelPart body, ModelPart rightArm, ModelPart leftArm, ModelPart rightLeg,
                ModelPart leftLeg, @Nullable ModelPart rightForearm, @Nullable ModelPart leftForearm,
                @Nullable ModelPart rightShin, @Nullable ModelPart leftShin) {
            this(head, body, rightArm, leftArm, rightLeg, leftLeg, rightForearm, leftForearm, rightShin, leftShin,
                    bonesOf(head, body, rightArm, leftArm, rightLeg, leftLeg, rightForearm, leftForearm, rightShin, leftShin));
        }

        public Parts(ModelPart head, ModelPart body, ModelPart rightArm, ModelPart leftArm, ModelPart rightLeg,
                ModelPart leftLeg) {
            this(head, body, rightArm, leftArm, rightLeg, leftLeg, BotModel.lower(rightArm), BotModel.lower(leftArm),
                    BotModel.lower(rightLeg), BotModel.lower(leftLeg));
        }

        @Nullable ModelPart get(String bone) {
            return switch (bone) {
                case "head" -> head;
                case "body" -> body;
                case "right_arm" -> rightArm;
                case "left_arm" -> leftArm;
                case "right_leg" -> rightLeg;
                case "left_leg" -> leftLeg;
                case "right_forearm" -> rightForearm;
                case "left_forearm" -> leftForearm;
                case "right_shin" -> rightShin;
                case "left_shin" -> leftShin;
                default -> null;
            };
        }
    }

    private static BotBones.Parts bonesOf(ModelPart head, ModelPart body, ModelPart rightArm, ModelPart leftArm,
            ModelPart rightLeg, ModelPart leftLeg, @Nullable ModelPart rightForearm, @Nullable ModelPart leftForearm,
            @Nullable ModelPart rightShin, @Nullable ModelPart leftShin) {
        var seen = new java.util.IdentityHashMap<ModelPart, BotBones>();
        return new BotBones.Parts(bone(head, seen), bone(body, seen), bone(rightArm, seen), bone(leftArm, seen),
                bone(rightLeg, seen), bone(leftLeg, seen), bone(rightForearm, seen), bone(leftForearm, seen),
                bone(rightShin, seen), bone(leftShin, seen));
    }

    private static @Nullable BotBones bone(@Nullable ModelPart part, java.util.IdentityHashMap<ModelPart, BotBones> seen) {
        return part == null ? null : seen.computeIfAbsent(part, BotPoser::bone);
    }

    private static BotBones bone(ModelPart part) {
        PartPose d = part.getInitialPose();
        return new BotBones(d.x(), d.y(), d.z(), d.xRot(), d.yRot(), d.zRot(), d.xScale(), d.yScale(), d.zScale());
    }

    static void read(Parts p) {
        read(p.head(), p.bones().head());
        read(p.body(), p.bones().body());
        read(p.rightArm(), p.bones().rightArm());
        read(p.leftArm(), p.bones().leftArm());
        read(p.rightLeg(), p.bones().rightLeg());
        read(p.leftLeg(), p.bones().leftLeg());
        read(p.rightForearm(), p.bones().rightForearm());
        read(p.leftForearm(), p.bones().leftForearm());
        read(p.rightShin(), p.bones().rightShin());
        read(p.leftShin(), p.bones().leftShin());
    }

    static void write(Parts p) {
        write(p.head(), p.bones().head());
        write(p.body(), p.bones().body());
        write(p.rightArm(), p.bones().rightArm());
        write(p.leftArm(), p.bones().leftArm());
        write(p.rightLeg(), p.bones().rightLeg());
        write(p.leftLeg(), p.bones().leftLeg());
        write(p.rightForearm(), p.bones().rightForearm());
        write(p.leftForearm(), p.bones().leftForearm());
        write(p.rightShin(), p.bones().rightShin());
        write(p.leftShin(), p.bones().leftShin());
    }

    private static void read(@Nullable ModelPart part, @Nullable BotBones bone) {
        if (part == null) return;
        bone.x = part.x;
        bone.y = part.y;
        bone.z = part.z;
        bone.xRot = part.xRot;
        bone.yRot = part.yRot;
        bone.zRot = part.zRot;
    }

    private static void write(@Nullable ModelPart part, @Nullable BotBones bone) {
        if (part == null) return;
        part.x = bone.x;
        part.y = bone.y;
        part.z = bone.z;
        part.xRot = bone.xRot;
        part.yRot = bone.yRot;
        part.zRot = bone.zRot;
    }

    /** Scratch for the single-part entry points; posing a model uses the bones kept on Parts. */
    private static final ThreadLocal<BotBones[]> SCRATCH = ThreadLocal.withInitial(() -> new BotBones[] { new BotBones(), new BotBones() });

    private static BotBones readOne(ModelPart part, int slot) {
        BotBones bone = SCRATCH.get()[slot];
        read(part, bone);
        return bone;
    }

    public static final class Carry extends BotPoserCore.Carry {
        public Carry hold(Parts p, float w) {
            read(p);
            super.hold(p.bones(), w);
            return this;
        }
    }

    public static void apply(Parts p, BotAnimator.Frame f, float swim, float walkSpeed, float walkPos) {
        read(p);
        BotPoserCore.apply(p.bones(), f, swim, walkSpeed, walkPos);
        write(p);
    }

    public static void apply(Parts p, BotAnimator.Frame f, float swim, float walkSpeed, float walkPos, @Nullable Carry carry) {
        read(p);
        BotPoserCore.apply(p.bones(), f, swim, walkSpeed, walkPos, carry);
        write(p);
    }

    static void kick(Parts p, float @Nullable [] kick, float w) {
        read(p);
        BotPoserCore.kick(p.bones(), kick, w);
        write(p);
    }

    static void lock(Parts p, BotAnimator.@Nullable Feet feet) {
        read(p);
        BotPoserCore.lock(p.bones(), feet);
        write(p);
    }

    static void twistLegs(Parts p, float yaw) {
        read(p);
        BotPoserCore.twistLegs(p.bones(), yaw);
        write(p);
    }

    static Vector3f ankle(ModelPart thigh, ModelPart shin, Vector3f out) {
        BotBones b0 = readOne(thigh, 0);
        BotBones b1 = shin == thigh ? b0 : readOne(shin, 1);
        return BotPoserCore.ankle(b0, b1, out);
    }

    static void action(Parts p, BotAnimator.Act act, float headX, float headY, float[] a, float[] b, @Nullable Carry carry) {
        read(p);
        BotPoserCore.action(p.bones(), act, headX, headY, a, b, carry);
        write(p);
    }

    static org.joml.Matrix4f hand(ModelPart arm, ModelPart forearm, org.joml.Matrix4f m) {
        BotBones b0 = readOne(arm, 0);
        BotBones b1 = forearm == arm ? b0 : readOne(forearm, 1);
        return BotPoserCore.hand(b0, b1, m);
    }

    static org.joml.Matrix4f carried(Parts p, Carry c, org.joml.Matrix4f out) {
        read(p);
        return BotPoserCore.carried(p.bones(), c, out);
    }

    static void gait(Parts p, float speed, float heading, float walkPos, float w, float[] a) {
        read(p);
        BotPoserCore.gait(p.bones(), speed, heading, walkPos, w, a);
        write(p);
    }

    static void gait(Parts p, float speed, float heading, float walkPos, float w, float[] a, @Nullable BotGaitOverride o) {
        read(p);
        BotPoserCore.gait(p.bones(), speed, heading, walkPos, w, a, o);
        write(p);
    }

    static void gait(Parts p, float speed, float gait, float heading, float walkPos, float w, float[] a, @Nullable BotGaitOverride o) {
        read(p);
        BotPoserCore.gait(p.bones(), speed, gait, heading, walkPos, w, a, o);
        write(p);
    }

    static void gait(Parts p, float speed, float gait, float heading, float walkPos, float aim, float w, float[] a, @Nullable BotGaitOverride o) {
        read(p);
        BotPoserCore.gait(p.bones(), speed, gait, heading, walkPos, aim, w, a, o);
        write(p);
    }

    static void add(Parts p, BotClip clip, float t, float w, float[] a, float[] b) {
        read(p);
        BotPoserCore.add(p.bones(), clip, t, w, a, b);
        write(p);
    }

    static void add(Parts p, BotClip clip, float t, float w, float[] a, float[] b, boolean pinned) {
        read(p);
        BotPoserCore.add(p.bones(), clip, t, w, a, b, pinned);
        write(p);
    }

    static void set(Parts p, BotClip clip, float t, float w, String[] bones, float[] a) {
        read(p);
        BotPoserCore.set(p.bones(), clip, t, w, bones, a);
        write(p);
    }
}
