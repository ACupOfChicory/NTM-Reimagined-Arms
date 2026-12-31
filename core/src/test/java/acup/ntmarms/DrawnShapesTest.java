package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.function.IntBinaryOperator;

import org.junit.jupiter.api.Test;

/** A block nobody listed is met as its model shows it (ShapeFill.drawn): gaps, panes, and what stays with its hitbox. */
class DrawnShapesTest {
    private static final int HOLE = 0, SHOWN = 1, PANE = 2;

    /** a 16x16 sprite over 0..1, each pixel a hole, shown or a pane */
    private record Paint(IntBinaryOperator pixel, boolean window) {
    }

    private static final ShapeFill.Drawn PIXELS = new ShapeFill.Drawn() {
        private int at(Object sprite, double u, double v) {
            return ((Paint) sprite).pixel().applyAsInt(Math.clamp((int) (u * 16), 0, 15), Math.clamp((int) (v * 16), 0, 15));
        }

        @Override
        public boolean opaque(Object sprite, float u, float v) {
            return at(sprite, u, v) == SHOWN;
        }

        @Override
        public boolean clear(Object sprite, float[] u, float[] v) {
            for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) if (((Paint) sprite).pixel().applyAsInt(x, y) != SHOWN) return true;
            return false;
        }

        @Override
        public boolean window(Object sprite) {
            return ((Paint) sprite).window();
        }

        @Override
        public ModelSurfaceBase.Face surface(double[] p, float[] u, float[] v, Object sprite, boolean glass) {
            long[] alpha = new long[4];
            for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++)
                if (((Paint) sprite).pixel().applyAsInt(x, y) == (glass ? PANE : SHOWN)) alpha[(x + 16 * y) >> 6] |= 1L << (x + 16 * y & 63);
            return new ModelSurfaceBase.Face(p, new double[] {u[0] * 16, v[0] * 16, u[1] * 16, v[1] * 16, u[2] * 16, v[2] * 16}, 16, 16, alpha, glass);
        }
    };

    // the face of a full block towards -z at z, seen from there; its sprite's rows from the top
    private static ShapeFill.Quad north(double z, Paint paint) {
        float f = (float) z;
        return new ShapeFill.Quad(new float[] {1, 1, f, 1, 0, f, 0, 0, f, 0, 1, f}, new float[] {0, 0, 1, 1}, new float[] {0, 1, 1, 0}, paint);
    }

    private static ModelSurfaceBase.Hit shoot(long[] shape, double x, double y) {
        return ModelSurfaceBase.hit(shape, x, y, -1, 0, 0, 3, false, false, 0);
    }

    private static final List<double[]> BLOCK = List.of(new double[] {0, 0, 0, 1, 1, 1});
    private static final Paint BARS = new Paint((x, y) -> x % 4 == 0 ? SHOWN : HOLE, false), WHOLE = new Paint((x, y) -> SHOWN, false);

    @Test
    void aBulletFliesThroughTheGapsAndMeetsWhatStandsBehind() {
        // NTM's caged pipe: a mesh on the block's sides, the pipe inside, one block's collision box round both
        var pipe = new ShapeFill.Quad(new float[] {0.75F, 1, 0.25F, 0.75F, 0, 0.25F, 0.25F, 0, 0.25F, 0.25F, 1, 0.25F},
                new float[] {0, 0, 1, 1}, new float[] {0, 1, 1, 0}, WHOLE);
        long[] shape = ShapeFill.drawn(List.of(north(0, BARS), pipe), BLOCK, PIXELS);
        assertNotNull(shape);
        // x = 1 is the sprite's first column
        assertEquals(1 / 3.0, shoot(shape, 1 - 0.5 / 16, 0.5).best(), 1e-6, "a bar of the mesh");
        assertNull(shoot(shape, 1 - 1.5 / 16, 0.5), "a gap beside the pipe");
        assertEquals(1.25 / 3, shoot(shape, 0.5 + 0.5 / 16, 0.5).best(), 1e-6, "a gap before the pipe");
    }

    @Test
    void aPaneOnAModelIsGlassAndTheHoleBesideItIsNot() {
        var window = new Paint((x, y) -> y < 4 ? SHOWN : y < 8 ? PANE : y < 12 ? HOLE : SHOWN, true);
        long[] shape = ShapeFill.drawn(List.of(north(0, window)), BLOCK, PIXELS);
        assertFalse(shoot(shape, 0.5, 1 - 2 / 16.0).metGlass());
        assertTrue(shoot(shape, 0.5, 1 - 6 / 16.0).metGlass());
        assertNull(shoot(shape, 0.5, 1 - 10 / 16.0));
        // the same pixels under a name that says nothing of glass
        shape = ShapeFill.drawn(List.of(north(0, new Paint(window.pixel(), false))), BLOCK, PIXELS);
        assertNull(shoot(shape, 0.5, 1 - 6 / 16.0));
    }

    @Test
    void aClosedBlockKeepsItsHitbox() {
        var sides = new java.util.ArrayList<ShapeFill.Quad>();
        for (int axis = 0; axis < 3; axis++) for (int side = 0; side < 2; side++) {
            float[] p = new float[12];
            for (int i = 0; i < 4; i++) {
                p[i * 3 + axis] = side;
                p[i * 3 + (axis + 1) % 3] = i == 1 || i == 2 ? 1 : 0;
                p[i * 3 + (axis + 2) % 3] = i > 1 ? 1 : 0;
            }
            sides.add(new ShapeFill.Quad(p, new float[] {0, 0, 1, 1}, new float[] {0, 1, 1, 0}, WHOLE));
        }
        assertNull(ShapeFill.drawn(sides, BLOCK, PIXELS));
        assertNull(ShapeFill.drawn(List.of(), BLOCK, PIXELS), "a model with no faces (it takes them from elsewhere)");
        assertNull(ShapeFill.drawn(List.of(north(2, WHOLE)), BLOCK, PIXELS), "a model that lies outside its block");
        assertNotNull(ShapeFill.drawn(sides, List.of(new double[] {0, 0, 0, 1, 0.5, 1}), PIXELS), "a model twice as high as its box");
        sides.set(4, north(0, BARS));
        assertNotNull(ShapeFill.drawn(sides, BLOCK, PIXELS));
    }

    @Test
    void aServerReadsWhatTheGameWroteDown(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        var file = dir.resolve("config").resolve(ModelShapesFile.FILE);
        assertNull(ModelShapesFile.read(file));
        long[] bars = ShapeFill.drawn(List.of(north(0, BARS)), BLOCK, PIXELS), far = ShapeFill.drawn(List.of(north(0.5, BARS)), BLOCK, PIXELS);
        var maker = new ModelShapesFile.Maker();
        maker.add("mod:bars[lit=false]", bars);
        maker.add("mod:bars[lit=true]", bars.clone());
        maker.add("mod:far", far);
        maker.write(file, "mod 1, NTM 2");
        var read = ModelShapesFile.read(file);
        assertEquals("mod 1, NTM 2", read.madeWith);
        assertEquals(3, read.states());
        assertArrayEquals(bars, read.shape("mod:bars[lit=true]"));
        assertArrayEquals(bars, read.shape("mod:bars[lit=false]"));
        assertArrayEquals(far, read.shape("mod:far"));
        assertNull(read.shape("mod:other"));
        byte[] whole = java.nio.file.Files.readAllBytes(file);
        java.nio.file.Files.write(file, java.util.Arrays.copyOf(whole, whole.length / 2));
        assertThrows(java.io.IOException.class, () -> ModelShapesFile.read(file));
    }

    @Test
    void theNameOfATextureTellsAPane() {
        for (String s : List.of("block/glass", "block/oak_window_top", "palettes/tuff/round_pane_window_connected", "glass/ctm/oak_woven", "block/windowed_trapdoor"))
            assertTrue(WindowTextures.named(s), s);
        for (String s : List.of("block/pipe_mesh", "block/iron_bars", "palettes/metal_bars/industrial_iron_bars", "block/hourglass", "item/spyglass", "block/glazed_terracotta"))
            assertFalse(WindowTextures.named(s), s);
    }

    @Test
    void whatIsDrawnMoreBesideNeighboursJoinsThem() {
        var post = north(0.375, WHOLE);
        var hidden = north(0, WHOLE);
        assertFalse(ShapeFill.joins(List.of(post, hidden), List.of(post, hidden)));
        assertFalse(ShapeFill.joins(List.of(post, hidden), List.of(post)), "a face the neighbour hides");
        assertTrue(ShapeFill.joins(List.of(post), List.of(post, north(0.25, WHOLE))), "a rail to the neighbour");
        var turned = new ShapeFill.Quad(post.p(), new float[] {1, 1, 0, 0}, post.v(), WHOLE);
        assertTrue(ShapeFill.joins(List.of(post), List.of(turned)), "another part of the sprite");
        var minus = new ShapeFill.Quad(new float[] {1, 1, -0F, 1, -0F, -0F, -0F, -0F, -0F, -0F, 1, -0F}, hidden.u(), hidden.v(), WHOLE);
        assertFalse(ShapeFill.joins(List.of(hidden), List.of(minus)));
    }
}
