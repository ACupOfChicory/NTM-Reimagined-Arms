package acup.gunfeel.ai.client;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;

import acup.gunfeel.ModelPoseCapture;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;

/** Real biped trees, with vanilla's pose followed by arbitrary pivots and turns from a reproducible seed. */
final class BotPoseInputs {
    private BotPoseInputs() {
    }

    private static final ModelPoseCapture.Parts ACCESS = new ModelPoseCapture.Parts() {
        @SuppressWarnings("unchecked")
        private <T> T field(ModelPart p, String name) {
            try {
                Field f = ModelPart.class.getDeclaredField(name);
                f.setAccessible(true);
                return (T) f.get(p);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }

        public List<ModelPart.Cube> cubes(ModelPart p) {
            return field(p, "cubes");
        }

        public Map<String, ModelPart> children(ModelPart p) {
            return field(p, "children");
        }
    };

    static final class Tree {
        final HumanoidModel<HumanoidRenderState> model;
        final BotPoser.Parts parts;
        final ModelPart[] all;

        Tree(boolean split, boolean alias) {
            this(split, alias, 0);
        }

        Tree(boolean split, boolean alias, int defaults) {
            ModelPart root = LayerDefinition.create(HumanoidModel.createMesh(CubeDeformation.NONE, 0F), 64, 32).bakeRoot();
            model = new HumanoidModel<>(split ? BotModel.split(root, ACCESS) : root);
            ModelPart h = model.head, b = alias ? h : model.body;
            ModelPart r = model.rightArm, l = alias ? r : model.leftArm;
            ModelPart rl = model.rightLeg, ll = alias ? rl : model.leftLeg;
            if (defaults != 0) {
                ModelPart[] bones = { h, b, r, l, rl, ll, BotModel.lower(r), BotModel.lower(l), BotModel.lower(rl), BotModel.lower(ll) };
                for (int i = 0; i < bones.length; i++) {
                    if (bones[i] == null) continue;
                    PartPose d = bones[i].getInitialPose();
                    bones[i].setInitialPose(new PartPose(d.x() + i * 0.13F * defaults, d.y() - i * 0.17F * defaults,
                            d.z() + i * 0.19F * defaults, i * 0.02F, -i * 0.03F, i * 0.04F,
                            0.9F + i * 0.05F, 1.1F + i * 0.06F, 0.8F + i * 0.07F));
                }
            }
            parts = new BotPoser.Parts(h, b, r, l, rl, ll);
            all = BotPoserTest.all(parts);
        }

        void setup(SplittableRandom r) {
            HumanoidRenderState s = new HumanoidRenderState();
            s.walkAnimationPos = r.nextFloat() * 100F;
            s.walkAnimationSpeed = r.nextFloat();
            s.ageInTicks = r.nextFloat() * 10000F;
            s.xRot = r.nextFloat() * 180F - 90F;
            s.yRot = r.nextFloat() * 360F - 180F;
            s.swimAmount = r.nextFloat();
            s.isCrouching = r.nextBoolean();
            model.setupAnim(s);
            for (ModelPart part : all) {
                if (part == null) continue;
                part.x += r.nextFloat() * 4F - 2F;
                part.y += r.nextFloat() * 4F - 2F;
                part.z += r.nextFloat() * 4F - 2F;
                part.xRot += r.nextFloat() * 8F - 4F;
                part.yRot += r.nextFloat() * 8F - 4F;
                part.zRot += r.nextFloat() * 8F - 4F;
            }
        }

        void copy(Tree to) {
            for (int i = 0; i < all.length; i++) {
                if (all[i] == null) continue;
                ModelPart a = all[i], b = to.all[i];
                b.x = a.x;
                b.y = a.y;
                b.z = a.z;
                b.xRot = a.xRot;
                b.yRot = a.yRot;
                b.zRot = a.zRot;
            }
        }
    }
}
