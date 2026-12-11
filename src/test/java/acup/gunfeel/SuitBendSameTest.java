package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import com.hbm.interfaces.injected.IBufferBuilderExtension;
import com.hbm.render.loader.GroupObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import acup.gunfeel.ai.client.BotModel;
import acup.gunfeel.ai.client.SuitBend;

// A bent suit limb drawn by SuitBend (T51, 12-11: on objects kept between frames; two rigid halves, the band across the
// cut gone, the owner's) against the old one (test's ai.client.old.SuitBend, 3de06a8: its matrices, stacks and band's
// rings new each frame): the same joint to the bit, and the halves' vertices into the buffer the old's with its band off,
// each number to the bit, in the same order, through NTM's own block and without it; the old's band was there to drop.
class SuitBendSameTest {
    /** what a buffer got, each float as its bits: the calls in order */
    static class Tape implements VertexConsumer {
        final List<Integer> out = new ArrayList<>();

        void f(float... v) {
            for (float x : v) out.add(Float.floatToRawIntBits(x));
        }

        void i(int... v) {
            for (int x : v) out.add(x);
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            i(1);
            f(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            i(2, r, g, b, a);
            return this;
        }

        @Override
        public VertexConsumer setColor(int c) {
            i(3, c);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            i(4);
            f(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            i(5, u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            i(6, u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            i(7);
            f(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setLineWidth(float w) {
            i(8);
            f(w);
            return this;
        }
    }

    /** NTM's buffer (its BufferBuilder's extension): a part taken whole with its pose, a block of vertices */
    static class BlockTape extends Tape implements IBufferBuilderExtension {
        int blocks;

        @Override
        public void hbm$ribbon(float a, float b, float c, float d, float e, float f, int g, int h, float k, float l, int m) {
            i(20);
        }

        @Override
        public boolean hbm$positionColor(float x, float y, float z, int c) {
            i(21);
            return false;
        }

        @Override
        public boolean hbm$putPart(float[] quads, int a, int b, PoseStack.Pose pose, int c, int d, int e, float u, float v, float w, float x) {
            i(22, System.identityHashCode(quads), a, b, c, d, e);
            f(u, v, w, x);
            float[] m = new float[16 + 9];
            pose.pose().get(m, 0);
            pose.normal().get(m, 16);
            f(m);
            return true;
        }

        @Override
        public boolean hbm$beginBlock(int n) {
            blocks++;
            i(23, n);
            return true;
        }

        @Override
        public void hbm$blockVertex(float x, float y, float z, int c, float u, float v, int o, int l, float nx, float ny, float nz) {
            i(24);
            f(x, y, z);
            i(c);
            f(u, v);
            i(o, l);
            f(nx, ny, nz);
        }

        @Override
        public boolean hbm$beginColorBlock(int n) {
            i(25, n);
            return false;
        }

        @Override
        public void hbm$colorVertex(float x, float y, float z, int c) {
            i(26);
        }

        @Override
        public void hbm$endBlock() {
            i(27);
        }
    }

    static float[] bits(Matrix4f m) {
        return m.get(new float[16]);
    }

    @Test
    void theCoresFaceIsNtms() {
        // SuitBendBase reads NTM's GroupObject quads by its own constants
        assertEquals(com.hbm.render.loader.GroupObject.STRIDE, acup.gunfeel.ai.SuitBendBase.STRIDE);
        assertEquals(com.hbm.render.loader.GroupObject.QUAD, acup.gunfeel.ai.SuitBendBase.QUAD);
    }

    @Test
    void bentLimbsDrawTheSame() throws Exception {
        var limbs = SuitBendTest.limbs();
        var bot = BotModel.split(BotModelTest.vanilla(), ModelPoseCaptureTest.PARTS);
        String[] parts = { "left_leg", "right_leg", "left_arm", "right_arm" };
        Random r = new Random(1211);
        int drawn = 0, bands = 0, none = 0;
        for (int n = 0; n < 600; n++) {
            var limb = bot.getChild(parts[r.nextInt(parts.length)]);
            var lower = BotModel.lower(limb);
            limb.xRot = (r.nextFloat() - 0.5F) * 3F;
            limb.yRot = (r.nextFloat() - 0.5F) * 0.6F;
            limb.zRot = (r.nextFloat() - 0.5F) * 0.6F;
            // now and then straight; now and then turned on its own line (a shin turned aside)
            lower.xRot = r.nextInt(6) == 0 ? 0F : (r.nextFloat() - 0.5F) * 4F;
            lower.yRot = r.nextInt(3) == 0 ? (r.nextFloat() - 0.5F) * 1F : 0F;
            var parent = new Matrix4f().translation(r.nextFloat() * 4 - 2, r.nextFloat() * 2, r.nextFloat() * 4 - 2).rotateY(r.nextFloat() * 6.3F)
                    .rotateX((r.nextFloat() - 0.5F) * 0.4F);
            var pose = new PoseStack();
            pose.last().pose().set(parent);
            limb.translateAndRotate(pose);
            // NTM's fit: a move, a scale, and (one in five) a mesh not along the limb
            pose.translate(r.nextFloat() - 0.5F, r.nextFloat() - 0.5F, r.nextFloat() - 0.5F);
            pose.scale(1 / 16F, 1 / 16F, 1 / 16F);
            if (r.nextInt(5) == 0) pose.mulPose(new org.joml.Quaternionf().rotationX(0.3F));
            pose.translate(-r.nextFloat() * 6, -r.nextFloat() * 18, 0);
            Matrix4f mesh = pose.last().pose();

            var was = acup.gunfeel.ai.client.old.SuitBend.bent(new Matrix4f(parent), limb, mesh);
            var bent = SuitBend.bent(new Matrix4f(parent), limb, mesh);
            // and the kept objects' way, into a matrix and a vector that held another limb's joint
            Matrix4f turn = new Matrix4f().rotateZ(r.nextFloat()).translate(3, 4, 5);
            Vector3f pivot = new Vector3f(9, 9, 9);
            boolean is = SuitBend.bent(new Matrix4f(parent), limb, mesh, turn, pivot);
            assertEquals(was != null, bent != null, "joint " + n);
            assertEquals(was != null, is, "joint into " + n);
            if (was == null) {
                none++;
                continue;
            }
            assertEquals(Float.floatToRawIntBits(was.plane()), Float.floatToRawIntBits(bent.plane()), "plane " + n);
            assertArrayEquals(bits(was.turn()), bits(bent.turn()), "turn " + n);
            assertArrayEquals(bits(was.turn()), bits(turn), "turn into " + n);
            assertEquals(was.turn().properties(), turn.properties(), "turn's properties " + n);
            assertArrayEquals(new float[] { was.pivot().x, was.pivot().y, was.pivot().z }, new float[] { pivot.x, pivot.y, pivot.z }, "pivot " + n);

            var l = limbs.get(r.nextInt(limbs.size()));
            GroupObject g = l.group();
            boolean smoothing = r.nextBoolean();
            float plane = was.plane();
            var oldCut = acup.gunfeel.ai.client.old.SuitBend.cut(g, smoothing, plane);
            var cut = SuitBend.cut(g, smoothing, plane);
            // the cut is built the same and kept: the same one the next time
            assertTrue(cut == SuitBend.cut(g, smoothing, plane), "kept cut " + n);
            assertArrayEquals(oldCut.seam(), cut.seam(), "seam " + n);
            int light = r.nextInt(), color = r.nextInt();
            for (boolean block : new boolean[] { false, true }) {
                Tape a = block ? new BlockTape() : new Tape(), b = block ? new BlockTape() : new Tape();
                var at = new PoseStack();
                at.last().set(pose.last());
                // the old draws on the old cut, the new on its own: their halves are other objects, so NTM's block
                // path is compared by the part's contents, not its array
                Tape withBand = block ? new BlockTape() : new Tape();
                acup.gunfeel.ai.client.old.SuitBend.draw(oldCut, at.last(), withBand, light, color, smoothing, was.turn(), was.pivot());
                acup.gunfeel.ai.client.old.SuitBend.band = false;
                try {
                    acup.gunfeel.ai.client.old.SuitBend.draw(oldCut, at.last(), a, light, color, smoothing, was.turn(), was.pivot());
                } finally {
                    acup.gunfeel.ai.client.old.SuitBend.band = true;
                }
                SuitBend.draw(cut, at.last(), b, light, color, smoothing, turn);
                if (block) {
                    strip(a.out);
                    strip(b.out);
                    assertEquals(0, ((BlockTape) b).blocks, "no band " + n);
                }
                assertEquals(a.out, b.out, (block ? "block " : "") + "vertices " + n + " " + l.suit() + " " + g.name);
                if (block && ((BlockTape) withBand).blocks > 0) bands++;
            }
            drawn++;
        }
        assertTrue(drawn > 300 && none > 20 && bands > 100, drawn + " drawn, " + none + " not bent, " + bands + " bands");
    }

    /** the part arrays' identities out (22, id: the old and the new cut's halves are other arrays of the same floats) */
    static void strip(List<Integer> tape) {
        for (int k = 0; k + 1 < tape.size(); k++) if (tape.get(k) == 22) tape.set(k + 1, 0);
    }

    @Test
    void aDrawingDrawsAndIsKeptForTheNext() throws Exception {
        var limbs = SuitBendTest.limbs();
        var bot = BotModel.split(BotModelTest.vanilla(), ModelPoseCaptureTest.PARTS);
        var limb = bot.getChild("left_leg");
        limb.xRot = 0.4F;
        BotModel.lower(limb).xRot = 1.1F;
        var parent = new Matrix4f().translation(0.5F, 1.2F, -0.3F);
        var pose = new PoseStack();
        pose.last().pose().set(parent);
        limb.translateAndRotate(pose);
        pose.scale(1 / 16F, 1 / 16F, 1 / 16F);
        pose.translate(-1.9F, -18F, 0);
        GroupObject g = limbs.getFirst().group();
        var was = acup.gunfeel.ai.client.old.SuitBend.bent(parent, limb, pose.last().pose());
        assertNotNull(was);

        var d = SuitBend.Drawing.take();
        assertTrue(SuitBend.bent(parent, limb, pose.last().pose(), d.turn, d.pivot));
        d.of(SuitBend.cut(g, true, d.pivot.y), g, "leftLeg", 0xF000F0, -1, true);
        Tape a = new Tape(), b = new Tape();
        acup.gunfeel.ai.client.old.SuitBend.band = false;
        try {
            acup.gunfeel.ai.client.old.SuitBend.draw(acup.gunfeel.ai.client.old.SuitBend.cut(g, true, was.plane()), pose.last(), a, 0xF000F0, -1, true,
                    was.turn(), was.pivot());
        } finally {
            acup.gunfeel.ai.client.old.SuitBend.band = true;
        }
        d.render(pose.last(), b);
        assertEquals(a.out, b.out);
        // drawn, it is the next one taken; drawn again (it should not be) it draws nothing
        assertTrue(d == SuitBend.Drawing.take());
        Tape c = new Tape();
        d.render(pose.last(), c);
        assertTrue(c.out.isEmpty());
        d.free();
        d.free();
        var e = SuitBend.Drawing.take();
        assertTrue(e == d);
        assertTrue(SuitBend.Drawing.take() != d, "freed twice, it is not handed out twice");
    }
}
