package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import com.hbm.backport.client.core.ImmediateSubmitNodeCollector;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.Direction;

// The hand with a gun is drawn in the gun's scale through DE's own collector: its normals reach the buffer of length 1 and
// the way they pointed, as the game's own drawing gives them.
class UnitNormalsTest {
    private static final class Normals implements VertexConsumer {
        final List<Vector3f> got = new ArrayList<>();

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            got.add(new Vector3f(x, y, z));
            return this;
        }
    }

    private static ModelPart box() {
        return new ModelPart(List.of(new ModelPart.Cube(0, 0, 0F, 0F, 0F, 4F, 12F, 4F, 0F, 0F, 0F, false, 64F, 64F, Set.of(Direction.values()))), Map.of());
    }

    private static List<Vector3f> drawn(Matrix4f m, boolean fixed) {
        var pose = new PoseStack();
        pose.mulPose(m);
        if (fixed) UnitNormals.of(pose.last());
        var to = new Normals();
        new ImmediateSubmitNodeCollector(type -> to).submitModelPart(box(), pose, null, 0, 0);
        return to.got;
    }

    @Test
    void theHandsNormalsAreOfLengthOne() {
        for (float scale : new float[] {0.25F, 1F, 1.36F, 3.5F, 16.7F}) {
            Matrix4f m = new Matrix4f().translate(1F, 2F, 3F).rotateXYZ(0.4F, -1.1F, 2.3F).scale(scale);
            var game = new Normals();
            var pose = new PoseStack();
            pose.mulPose(m);
            box().render(pose, game, 0, 0);
            List<Vector3f> hand = drawn(m, true);
            assertEquals(24, hand.size());
            for (int i = 0; i < hand.size(); i++) {
                assertEquals(1F, hand.get(i).length(), 1e-4F, "scale " + scale);
                assertTrue(hand.get(i).distance(game.got.get(i)) < 1e-4F, "scale " + scale + ": " + hand.get(i) + " for the game's " + game.got.get(i));
            }
        }
    }

    @Test
    void theArmsAreDrawnByIt() throws java.io.IOException {
        assertTrue(ClientClasses.calls("acup/ntmarms/Arms").stream().anyMatch(c -> c.startsWith("UnitNormals.of(")));
    }

    // (when this fails, DE keeps the mark and UnitNormals can go)
    @Test
    void theCollectorAloneLeavesThemShort() {
        for (Vector3f n : drawn(new Matrix4f().scale(3.5F), false)) assertEquals(1F / 3.5F, n.length(), 1e-4F);
    }
}
