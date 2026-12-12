package acup.gunfeel.ai.client;

import java.util.IdentityHashMap;

import org.jspecify.annotations.Nullable;

import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelRenderer;

/** Copies the game's model parts into the shared poser and writes every pivot and turn back (26.2: BotPoser). */
public final class BotPoser extends BotPoserCore {
    static {
        BotAnimator.initialize();
    }

    private BotPoser() {}

    /** a biped's parts, the forearms and shins of a split model (BotModel) with them, and their bones */
    public record Parts(ModelRenderer head, ModelRenderer body, ModelRenderer rightArm, ModelRenderer leftArm, ModelRenderer rightLeg,
            ModelRenderer leftLeg, @Nullable ModelRenderer rightForearm, @Nullable ModelRenderer leftForearm,
            @Nullable ModelRenderer rightShin, @Nullable ModelRenderer leftShin, BotBones.Parts bones) {
        /** the model's parts as they stand now, taken as their rest (the model is split and at rest when first posed) */
        public static Parts of(ModelBiped m) {
            ModelRenderer ra = BotModel.lower(m.bipedRightArm), la = BotModel.lower(m.bipedLeftArm),
                    rl = BotModel.lower(m.bipedRightLeg), ll = BotModel.lower(m.bipedLeftLeg);
            IdentityHashMap<ModelRenderer, BotBones> seen = new IdentityHashMap<>();
            return new Parts(m.bipedHead, m.bipedBody, m.bipedRightArm, m.bipedLeftArm, m.bipedRightLeg, m.bipedLeftLeg, ra, la, rl, ll,
                    new BotBones.Parts(bone(m.bipedHead, seen), bone(m.bipedBody, seen), bone(m.bipedRightArm, seen),
                            bone(m.bipedLeftArm, seen), bone(m.bipedRightLeg, seen), bone(m.bipedLeftLeg, seen), bone(ra, seen),
                            bone(la, seen), bone(rl, seen), bone(ll, seen)));
        }
    }

    // 1.7.10's ModelRenderer keeps no rest pose: the one it stands in when the model is first posed. setRotationAngles
    // puts every pivot back each frame (the legs at z .1), the turns are the game's base the poser adds to
    private static @Nullable BotBones bone(@Nullable ModelRenderer part, IdentityHashMap<ModelRenderer, BotBones> seen) {
        if (part == null) return null;
        return seen.computeIfAbsent(part, p -> new BotBones(p.rotationPointX, p.rotationPointY, p.rotationPointZ, 0F, 0F, 0F, 1F, 1F, 1F));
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

    private static void read(@Nullable ModelRenderer part, @Nullable BotBones bone) {
        if (part == null || bone == null) return;
        bone.x = part.rotationPointX;
        bone.y = part.rotationPointY;
        bone.z = part.rotationPointZ;
        bone.xRot = part.rotateAngleX;
        bone.yRot = part.rotateAngleY;
        bone.zRot = part.rotateAngleZ;
    }

    private static void write(@Nullable ModelRenderer part, @Nullable BotBones bone) {
        if (part == null || bone == null) return;
        part.rotationPointX = bone.x;
        part.rotationPointY = bone.y;
        part.rotationPointZ = bone.z;
        part.rotateAngleX = bone.xRot;
        part.rotateAngleY = bone.yRot;
        part.rotateAngleZ = bone.zRot;
    }

    /** a split model's forearms and shins at rest (straight): a model not posed as a bot this draw */
    static void rest(Parts p) {
        rest(p.rightForearm(), p.bones().rightForearm());
        rest(p.leftForearm(), p.bones().leftForearm());
        rest(p.rightShin(), p.bones().rightShin());
        rest(p.leftShin(), p.bones().leftShin());
    }

    private static void rest(@Nullable ModelRenderer part, @Nullable BotBones bone) {
        if (part == null || bone == null) return;
        part.setRotationPoint(bone.x0, bone.y0, bone.z0);
        part.rotateAngleX = part.rotateAngleY = part.rotateAngleZ = 0F;
    }

    /** the rifle's frame through a throw recorded from a person, from the right arm's (px) */
    static org.joml.Matrix4f carried(Parts p, BotPoserCore.Carry c, org.joml.Matrix4f out) {
        read(p);
        return BotPoserCore.carried(p.bones(), c, out);
    }
}
