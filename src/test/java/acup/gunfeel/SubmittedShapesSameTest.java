package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;
import com.mojang.blaze3d.PrimitiveTopology;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.model.animal.chicken.AdultChickenModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

/** SubmittedModelGeometry.capture through core SubmittedShapes against its old code (OldSubmittedCapture): the same boxes to the bit */
class SubmittedShapesSameTest {
    private static final Identifier SKIN = Identifier.withDefaultNamespace("textures/entity/sheep/sheep.png");

    private static void same(List<ModelBox> old, List<ModelBox> now, String what) {
        assertEquals(old.size(), now.size(), what);
        for (int i = 0; i < old.size(); i++) {
            var a = old.get(i); var b = now.get(i);
            assertEquals(a.part(), b.part(), what);
            assertEquals(a.mesh(), b.mesh(), what);
            double[] x = a.numbers(), y = b.numbers();
            assertEquals(x.length, y.length, what);
            for (int k = 0; k < x.length; k++)
                assertEquals(Double.doubleToRawLongBits(x[k]), Double.doubleToRawLongBits(y[k]), what + " " + a.part() + " #" + k);
        }
    }

    private static void add(List<Float> data, Matrix4f transform, float x, float y, float z, float u, float v) {
        var p = transform.transformPosition(x, y, z, new org.joml.Vector3f());
        data.add(p.x); data.add(p.y); data.add(p.z); data.add(u); data.add(v);
    }

    private static void cube(List<Float> data, ModelPart.Cube cube, Matrix4f transform) {
        for (var face : cube.polygons) for (var vertex : face.vertices())
            add(data, transform, vertex.x() / 16, vertex.y() / 16, vertex.z() / 16, vertex.u(), vertex.v());
    }

    private static float[] array(List<Float> data) {
        float[] out = new float[data.size()];
        for (int i = 0; i < out.length; i++) out[i] = data.get(i);
        return out;
    }

    /** a stream of quads: cubes (some flattened, some sheared), loose quads (some degenerate, some near-flat noise) */
    private static float[] quads(Random random, List<ModelPart.Cube> cubes) {
        var data = new ArrayList<Float>();
        int pieces = 1 + random.nextInt(6);
        for (int n = 0; n < pieces; n++) {
            var transform = new Matrix4f().translation(random.nextFloat() * 4 - 2, random.nextFloat() * 3, random.nextFloat() * 4 - 2)
                    .rotateY(random.nextFloat() * 6.3F).rotateX(random.nextFloat() - .5F)
                    .scale(.3F + random.nextFloat() * 2, .3F + random.nextFloat() * 2, .3F + random.nextFloat() * 2);
            switch (random.nextInt(6)) {
                case 0, 1 -> cube(data, cubes.get(random.nextInt(cubes.size())), transform);
                case 2 -> { // a flattened cube: zero thickness on x
                    int at = data.size();
                    cube(data, cubes.get(random.nextInt(cubes.size())), transform.scale(0, 1, 1));
                    if (data.size() == at) add(data, transform, 0, 0, 0, 0, 0);
                }
                case 3 -> { // a loose quad, its corners a little off the plane
                    float e = random.nextBoolean() ? 0 : random.nextFloat() * .002F;
                    add(data, transform, 0, 0, 0, 0, 0); add(data, transform, 1, 0, e, 1, 0);
                    add(data, transform, 1, 1, 0, 1, 1); add(data, transform, 0, 1, -e, 0, 1);
                }
                case 4 -> { // a degenerate quad: all on a line
                    for (int v = 0; v < 4; v++) add(data, transform, v, 0, 0, v, 0);
                }
                default -> { // a sheared cube: its faces still parallelograms
                    var sheared = new Matrix4f(transform).m10(transform.m10() + random.nextFloat());
                    cube(data, cubes.get(random.nextInt(cubes.size())), sheared);
                }
            }
        }
        // whole quads only (a flattened cube's padding)
        while (data.size() / 5 % 4 != 0) add(data, new Matrix4f(), random.nextFloat(), random.nextFloat(), 0, 0, 0);
        return array(data);
    }

    private static float[] triangles(Random random) {
        var data = new ArrayList<Float>();
        int count = 1 + random.nextInt(8);
        for (int t = 0; t < count * 3; t++) {
            float x = random.nextFloat() * 4, y = random.nextFloat() * 4, z = random.nextInt(4) == 0 ? 0 : random.nextFloat();
            data.add(x); data.add(y); data.add(z); data.add(random.nextFloat()); data.add(random.nextFloat());
        }
        if (random.nextInt(4) == 0) { // a degenerate triangle: three times one point
            for (int c = 0; c < 15; c++) data.set(c, data.get(c % 5));
        }
        return array(data);
    }

    private static int compared;

    private static void both(float[] raw, PrimitiveTopology topology, Identifier texture, boolean blended, boolean ntm,
            double x, double y, double z, String what) {
        var old = OldSubmittedCapture.capture(raw.clone(), topology, texture, blended, ntm, x, y, z);
        var now = SubmittedModelGeometry.capture(raw.clone(), topology, texture, blended, ntm, x, y, z);
        same(old, now, what);
        compared += old.size();
    }

    @Test
    void streamsGiveTheOldBoxes() {
        var root = AdultChickenModel.createBodyLayer().bakeRoot();
        var cubes = new ArrayList<ModelPart.Cube>();
        root.getAllParts().forEach(part -> cubes.addAll(ModelPoseCaptureTest.PARTS.cubes(part)));
        assertFalse(cubes.isEmpty());
        var random = new Random(0x5ab3);
        compared = 0;
        for (int i = 0; i < 300; i++) {
            Identifier texture = i % 3 == 0 ? SKIN : null;
            boolean blended = i % 4 == 1, ntm = i % 5 == 2;
            double x = random.nextGaussian() * 3, y = random.nextGaussian(), z = random.nextGaussian() * 3;
            both(quads(random, cubes), PrimitiveTopology.QUADS, texture, blended, ntm, x, y, z, "quads " + i);
            both(triangles(random), PrimitiveTopology.TRIANGLES, texture, blended, ntm, x, y, z, "triangles " + i);
            if (i == 150) ModelTextureMask.clear();
        }
        assertTrue(compared > 1000, "boxes compared: " + compared);
    }

    @Test
    void otherTopologiesAndBadStreamsAsBefore() {
        float[] quad = { 0,0,0,0,0, 1,0,0,1,0, 1,1,0,1,1, 0,1,0,0,1 };
        // twelve vertices: three quads or four triangles
        float[] twelve = new float[60];
        for (int c = 0; c < 3; c++) for (int k = 0; k < 20; k++) twelve[c * 20 + k] = quad[k] + (k % 5 == 2 ? c : 0);
        for (var topology : PrimitiveTopology.values()) {
            both(twelve, topology, null, false, false, 0, 0, 0, topology.name());
            if (topology != PrimitiveTopology.QUADS && topology != PrimitiveTopology.TRIANGLES)
                assertTrue(SubmittedModelGeometry.capture(twelve, topology, null, false, false, 0, 0, 0).isEmpty());
        }
        float[] nan = quad.clone(); nan[7] = Float.NaN;
        float[] farUv = quad.clone(); farUv[3] = 2000000;
        float[] farPlace = quad.clone(); farPlace[0] = 2000000;
        float[][] streams = { new float[7], new float[15], nan, farUv, farPlace, new float[(SubmittedShapes.MAX_VERTICES + 4) * 5] };
        for (var raw : streams) for (var topology : new PrimitiveTopology[] { PrimitiveTopology.QUADS, PrimitiveTopology.TRIANGLES, PrimitiveTopology.LINES }) {
            String old = message(() -> OldSubmittedCapture.capture(raw, topology, null, false, false, 0, 0, 0));
            String now = message(() -> SubmittedModelGeometry.capture(raw, topology, null, false, false, 0, 0, 0));
            assertEquals(old, now, raw.length + " " + topology);
        }
    }

    private static String message(Runnable run) {
        try { run.run(); return "none"; }
        catch (IllegalArgumentException ex) { return ex.getMessage(); }
    }
}
