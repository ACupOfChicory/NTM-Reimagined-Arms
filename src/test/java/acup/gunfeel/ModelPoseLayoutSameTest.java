package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.client.model.animal.sheep.SheepFurModel;
import net.minecraft.client.model.animal.sheep.SheepModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.monster.breeze.BreezeModel;
import net.minecraft.client.model.monster.skeleton.SkeletonModel;
import net.minecraft.client.model.monster.slime.SlimeModel;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

/** ModelPoseLayout over core's ModelPoseLayoutBase against the old class (OldModelPoseLayout): the same boxes, bit for bit. */
class ModelPoseLayoutSameTest {
    private static final Identifier SKIN = Identifier.withDefaultNamespace("textures/entity/sheep/sheep.png");
    private static final Identifier FUR = Identifier.withDefaultNamespace("textures/entity/sheep/sheep_wool.png");

    private record Flat(String[] names, int[] parents, List<List<ModelPart.Cube>> cubes) {}

    private static Flat flat(ModelPart root) {
        var parts = new ArrayList<ModelPart>(); var names = new ArrayList<String>(); var parents = new ArrayList<Integer>();
        flatten(root, "", -1, parts, names, parents);
        return new Flat(names.toArray(String[]::new), parents.stream().mapToInt(i -> i).toArray(),
                parts.stream().map(ModelPoseCaptureTest.PARTS::cubes).toList());
    }

    private static void flatten(ModelPart part, String name, int parent, List<ModelPart> parts, List<String> names, List<Integer> parents) {
        int index = parts.size(); parts.add(part); names.add(name); parents.add(parent);
        ModelPoseCaptureTest.PARTS.children(part).forEach((key, child) ->
                flatten(child, name.isEmpty() ? key : name + "/" + key, index, parts, names, parents));
    }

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

    private static float pick(Random random, float low, float high) {
        return switch (random.nextInt(12)) {
            case 0 -> 0f;
            case 1 -> -0f;
            default -> low + random.nextFloat() * (high - low);
        };
    }

    /** Frames of random part transforms, draws, roots and textures through both layouts, kept for the visible cache. */
    private static void frames(Flat flat, Map<String, List<ModelPart.Cube>> extra, Identifier extraTexture, String suffix, long seed) {
        var old = new OldModelPoseLayout(flat.names(), flat.parents(), flat.cubes());
        var now = new ModelPoseLayout(flat.names(), flat.parents(), flat.cubes());
        if (extra != null) {
            if (suffix == null) { old.supplement(extra, extraTexture); now.supplement(extra, extraTexture); }
            else { old.supplement(extra, extraTexture, suffix); now.supplement(extra, extraTexture, suffix); }
        }
        var random = new Random(seed);
        int n = flat.names().length;
        long boxes = 0, layered = 0;
        for (int frame = 0; frame < 60; frame++) {
            float[] transforms = new float[n * 9];
            boolean[] draw = new boolean[n];
            for (int i = 0; i < n; i++) {
                for (int a = 0; a < 3; a++) transforms[i * 9 + a] = pick(random, -20, 20);
                for (int a = 3; a < 6; a++) transforms[i * 9 + a] = pick(random, (float) -Math.PI, (float) Math.PI);
                for (int a = 6; a < 9; a++) transforms[i * 9 + a] = random.nextInt(8) == 0 ? 1f : pick(random, .3f, 2.5f);
                draw[i] = random.nextInt(6) != 0;
            }
            var root = new Matrix4f().translate(pick(random, -5, 5), pick(random, -5, 5), pick(random, -5, 5))
                    .rotateY(pick(random, -3, 3)).scale(random.nextBoolean() ? -1 : 1, -1, 1);
            Identifier texture = switch (frame % 3) { case 0 -> null; case 1 -> SKIN; default -> FUR; };
            if (frame == 30) ModelTextureMask.clear();
            var before = old.boxes(new Matrix4f(root), transforms, draw, texture);
            same(before, now.boxes(new Matrix4f(root), transforms, draw, texture), "frame " + frame + " texture " + texture);
            boxes += before.size();
            if (suffix != null) layered += before.stream().filter(b -> b.part().endsWith(suffix)).count();
        }
        assertTrue(boxes > 60, "boxes compared: " + boxes);
        if (suffix != null && !suffix.isEmpty()) assertTrue(layered > 0, "the layer's boxes compared: " + layered);
    }

    @Test
    void skeleton() {
        frames(flat(SkeletonModel.createBodyLayer().bakeRoot()), null, null, null, 1);
    }

    @Test
    void sheepWithWool() {
        var flat = flat(SheepModel.createBodyLayer().bakeRoot());
        frames(flat, ModelBodyGeometry.wool(false, ModelPoseCaptureTest.PARTS), FUR, ModelWool.SUFFIX, 2);
        frames(flat, ModelBodyGeometry.wool(true, ModelPoseCaptureTest.PARTS), null, ModelWool.SUFFIX, 3);
    }

    @Test
    void slimeShellAndBreezeWind() {
        frames(flat(SlimeModel.createInnerBodyLayer().bakeRoot()), ModelBodyGeometry.slime(ModelPoseCaptureTest.PARTS),
                Identifier.withDefaultNamespace("textures/entity/slime/slime.png"), ModelBodyGeometry.SHELL_SUFFIX, 4);
        frames(flat(BreezeModel.createBodyLayer().bakeRoot()), ModelBodyGeometry.wind(ModelPoseCaptureTest.PARTS),
                Identifier.withDefaultNamespace("textures/entity/breeze/breeze_wind.png"), null, 5);
    }

    @Test
    void refusals() {
        var flat = flat(SkeletonModel.createBodyLayer().bakeRoot());
        int n = flat.names().length;
        var old = new OldModelPoseLayout(flat.names(), flat.parents(), flat.cubes());
        var now = new ModelPoseLayout(flat.names(), flat.parents(), flat.cubes());
        float[] ones = new float[n * 9];
        for (int i = 0; i < n; i++) { ones[i * 9 + 6] = 1; ones[i * 9 + 7] = 1; ones[i * 9 + 8] = 1; }
        boolean[] all = new boolean[n]; java.util.Arrays.fill(all, true);
        same(old.boxes(new Matrix4f(), ones, all, null), now.boxes(new Matrix4f(), ones, all, null), "plain");
        assertFalse(now.boxes(new Matrix4f(), ones, all, null).isEmpty());
        same(old.boxes(new Matrix4f(), new float[n * 9 - 1], all, null), now.boxes(new Matrix4f(), new float[n * 9 - 1], all, null), "short");
        same(old.boxes(new Matrix4f(), ones, new boolean[n + 1], null), now.boxes(new Matrix4f(), ones, new boolean[n + 1], null), "draw");

        // a parent after its child, a name past ModelBox.MAX_PART_NAME, more than ModelPosePayload.MAX_BOXES boxes
        int[] backwards = flat.parents().clone(); backwards[2] = 5;
        same(new OldModelPoseLayout(flat.names(), backwards, flat.cubes()).boxes(new Matrix4f(), ones, all, null),
                new ModelPoseLayout(flat.names(), backwards, flat.cubes()).boxes(new Matrix4f(), ones, all, null), "backwards");
        String[] longNames = flat.names().clone(); longNames[3] = "x".repeat(ModelBox.MAX_PART_NAME);
        same(new OldModelPoseLayout(longNames, flat.parents(), flat.cubes()).boxes(new Matrix4f(), ones, all, null),
                new ModelPoseLayout(longNames, flat.parents(), flat.cubes()).boxes(new Matrix4f(), ones, all, null), "long name");
        var head = flat.cubes().stream().filter(c -> !c.isEmpty()).findFirst().orElseThrow();
        for (int count : new int[]{40, ModelPosePayload.MAX_BOXES + 1}) {
            String[] names = new String[count]; int[] parents = new int[count]; var cubes = new ArrayList<List<ModelPart.Cube>>();
            for (int i = 0; i < count; i++) { names[i] = "p" + i; parents[i] = i - 1; cubes.add(List.of(head.getFirst())); }
            float[] t = new float[count * 9];
            for (int i = 0; i < count; i++) { t[i * 9 + 6] = 1; t[i * 9 + 7] = 1; t[i * 9 + 8] = 1; }
            boolean[] d = new boolean[count]; java.util.Arrays.fill(d, true);
            var a = new OldModelPoseLayout(names, parents, cubes).boxes(new Matrix4f(), t, d, null);
            same(a, new ModelPoseLayout(names, parents, cubes).boxes(new Matrix4f(), t, d, null), "count " + count);
            assertEquals(count > ModelPosePayload.MAX_BOXES, a.isEmpty(), "count " + count + ": " + a.size());
        }
    }
}
