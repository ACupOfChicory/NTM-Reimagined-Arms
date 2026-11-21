package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import acup.gunfeel.host.render.GuiCanvas;
import acup.gunfeel.mixin.mc.GuiGraphicsAccess;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fStack;
import org.junit.jupiter.api.Test;

class RadialCanvasPoolTest {
    @Test
    void threeFramesReuseBaseThenOverAndSubmitBothInOrder() throws Exception {
        initializeSharedConstants();
        Class<?> type = Class.forName("acup.gunfeel.RadialMenu$Canvas");
        Constructor<?> constructor = type.getDeclaredConstructor();
        constructor.setAccessible(true);
        GuiCanvas canvas = (GuiCanvas) constructor.newInstance();
        GuiRenderState state = new GuiRenderState();
        ShapeMesh base = null, over = null;

        for (int frame = 0; frame < 3; frame++) {
            String at = "frame " + frame;
            GuiGraphicsExtractor g = extractor(state);
            field(type, "g").set(canvas, g);
            g.pose().translate(17 * frame, -13 * frame).rotate(.23F * frame).scale(1 + .2F * frame);
            Matrix3x2f before = new Matrix3x2f(g.pose());
            assertTrue(elements(state).isEmpty(), at);

            canvas.begin(100 + 11 * frame, 80 - 7 * frame, .75F + .25F * frame, true);
            try {
                ShapeMesh first = canvas.mesh();
                assertReset(first, g, at + " base");
                geometry(first, 0);
                first.feather = 3 + frame;

                ShapeMesh second = canvas.mesh();
                assertNotSame(first, second, at + ": two different meshes");
                assertReset(second, g, at + " over");
                geometry(second, 2);
                second.feather = 7 + frame;

                if (frame == 0) {
                    base = first;
                    over = second;
                }
                assertSame(base, first, at + ": the first is always the same base");
                assertSame(over, second, at + ": the second is always the same over");
                assertSame(field(type, "base").get(canvas), first, at);
                assertSame(field(type, "over").get(canvas), second, at);
                assertEquals(4, first.n, at + ": taking over kept the base geometry");

                canvas.shapes(first);
                canvas.shapes(second);
            } finally {
                canvas.end();
            }

            assertEquals(before, new Matrix3x2f(g.pose()), at + ": end restored the pose");
            List<GuiElementRenderState> submitted = elements(state);
            assertEquals(2, submitted.size(), at + ": exactly two meshes in GuiRenderState");
            assertSame(base, submitted.get(0), at + ": base before over");
            assertSame(over, submitted.get(1), at);
            // As GuiRenderer: the frame state is consumed before the pool is used again.
            state.reset();
        }
    }

    private static void assertReset(ShapeMesh mesh, GuiGraphicsExtractor g, String at) throws Exception {
        assertEquals(0, mesh.n, at + ": vertices reset");
        assertEquals(.5F, mesh.feather, at + ": feather reset");
        assertEquals(new Matrix3x2f(g.pose()), field(GuiShapes.class, "pose").get(mesh), at + ": current pose");
    }

    private static void geometry(ShapeMesh mesh, float offset) {
        mesh.quad(offset, offset, -1, offset + 10, offset, -1,
                offset + 10, offset + 10, -1, offset, offset + 10, -1);
    }

    private static List<GuiElementRenderState> elements(GuiRenderState state) {
        List<GuiElementRenderState> elements = new ArrayList<>();
        state.forEachElement(elements::add, GuiRenderState.TraverseRange.ALL);
        return elements;
    }

    private static Field field(Class<?> type, String name) throws NoSuchFieldException {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    // As in BulletBlocks26Test: SharedConstants reads production; the game itself is not started.
    private static void initializeSharedConstants() throws Exception {
        sun.misc.Unsafe unsafe = (sun.misc.Unsafe) field(sun.misc.Unsafe.class, "theUnsafe").get(null);
        Class<?> type = Class.forName("net.neoforged.fml.loading.FMLLoader");
        @SuppressWarnings("unchecked")
        AtomicReference<Object> current = (AtomicReference<Object>) field(type, "current").get(null);
        Object previous = current.get();
        Object loader = unsafe.allocateInstance(type);
        field(type, "production").setBoolean(loader, true);
        current.set(loader);
        try {
            Class.forName("net.minecraft.SharedConstants");
        } finally {
            current.set(previous);
        }
    }

    // As in RadialAllocTest: the constructor needs Minecraft and atlases, so only the needed fields are set.
    private static GuiGraphicsExtractor extractor(GuiRenderState state) throws Exception {
        sun.misc.Unsafe unsafe = (sun.misc.Unsafe) field(sun.misc.Unsafe.class, "theUnsafe").get(null);
        GuiGraphicsExtractor g = (GuiGraphicsExtractor) unsafe.allocateInstance(Extractor.class);
        field(GuiGraphicsExtractor.class, "pose").set(g, new Matrix3x2fStack(8));
        field(GuiGraphicsExtractor.class, "guiRenderState").set(g, state);
        return g;
    }

    // JUnit runs no Mixin: only the accessor to the real field is reproduced.
    // begin/nextStratum/blur/shapes and GuiRenderState itself run production code.
    private static final class Extractor extends GuiGraphicsExtractor implements GuiGraphicsAccess {
        private Extractor() { super(null, null, 0, 0); }

        @Override
        public GuiRenderState gunfeel$state() {
            try {
                return (GuiRenderState) field(GuiGraphicsExtractor.class, "guiRenderState").get(this);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }
    }
}
