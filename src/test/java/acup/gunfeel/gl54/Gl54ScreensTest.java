package acup.gunfeel.gl54;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import acup.gunfeel.host.render.ScreenCanvas;
import net.minecraft.util.ARGB;

// 26.2's side of the GL-54's screens: a frame makes no object (the stacks and tooltips are made by PressSelector's host only
// when it asks), and the canvas's calls are the ones the screens made before.
class Gl54ScreensTest {
    private static ClassNode node(Class<?> c) throws IOException {
        ClassNode node = new ClassNode();
        try (var in = c.getResourceAsStream("/" + c.getName().replace('.', '/') + ".class")) {
            new ClassReader(Objects.requireNonNull(in)).accept(node, ClassReader.SKIP_FRAMES);
        }
        return node;
    }

    private static MethodNode method(ClassNode n, String name, String descStart) {
        return n.methods.stream().filter(m -> m.name.equals(name) && m.desc.startsWith(descStart)).findFirst().orElseThrow(() -> new AssertionError(name));
    }

    private static void makesNothing(MethodNode m, String what) {
        for (AbstractInsnNode i : m.instructions) {
            assertNotEquals(Opcodes.NEW, i.getOpcode(), what + ": an object made per frame");
            assertNotEquals(Opcodes.INVOKEDYNAMIC, i.getOpcode(), what + ": a lambda made per frame");
            assertNotEquals(Opcodes.NEWARRAY, i.getOpcode(), what + ": an array made per frame");
            assertNotEquals(Opcodes.ANEWARRAY, i.getOpcode(), what + ": an array made per frame");
        }
    }

    private static List<String> calls(MethodNode m) {
        List<String> out = new ArrayList<>();
        for (AbstractInsnNode i : m.instructions)
            if (i instanceof MethodInsnNode c) out.add(c.owner.substring(c.owner.lastIndexOf('/') + 1) + "." + c.name + c.desc);
        return out;
    }

    @Test void aFrameMakesNothing() throws IOException {
        ClassNode extras = node(PressScreenExtras.class), screen = node(MagScreen.class), canvas = node(Gl54ScreenCanvas.class);
        makesNothing(method(extras, "draw", "(Lnet/minecraft/client/gui/GuiGraphicsExtractor;"), "PressScreenExtras.draw");
        makesNothing(method(extras, "tooltip", "(Lnet/minecraft/client/gui/GuiGraphicsExtractor;"), "PressScreenExtras.tooltip");
        makesNothing(method(extras, "slotEmpty", "("), "PressScreenExtras.slotEmpty");
        makesNothing(method(screen, "extractBackground", "("), "MagScreen.extractBackground");
        // not checked: the constructors, the radial menu's methods that throw, and tr (I18n.get's empty varargs; these
        // screens translate nothing through the canvas)
        for (MethodNode m : canvas.methods)
            if (!List.of("<clinit>", "<init>", "mesh", "shapes", "icon", "tr").contains(m.name))
                makesNothing(m, "Gl54ScreenCanvas." + m.name);
    }

    // count: the pose pushed, moved, scaled, the decorations at 0, 0, popped, as PressScreenExtras did; blit: the one call
    // with a colour (the game's call without one passes -1 to it)
    @Test void theCanvasCallsAsBefore() throws IOException {
        ClassNode canvas = node(Gl54ScreenCanvas.class);
        List<String> count = calls(method(canvas, "count", "("));
        List<String> names = count.stream().map(s -> s.substring(0, s.indexOf('('))).toList();
        assertEquals(List.of("GuiGraphicsExtractor.pose", "Matrix3x2fStack.pushMatrix", "Matrix3x2fStack.translate", "Matrix3x2fStack.scale",
                "GuiGraphicsExtractor.itemDecorations", "Matrix3x2fStack.popMatrix"), names);
        assertTrue(count.get(4).endsWith("(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V"));
        List<String> blit = calls(method(canvas, "blit", "("));
        assertEquals(List.of("GuiGraphicsExtractor.blit(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIIII)V"), blit);
        boolean textured = false;
        for (AbstractInsnNode i : method(canvas, "blit", "(").instructions)
            if (i instanceof FieldInsnNode f && f.name.equals("GUI_TEXTURED")) textured = true;
        assertTrue(textured);
        assertEquals(List.of("GuiGraphicsExtractor.item(Lnet/minecraft/world/item/ItemStack;II)V"), calls(method(canvas, "item", "(")));
        assertEquals(List.of("GuiGraphicsExtractor.setComponentTooltipForNextFrame(Lnet/minecraft/client/gui/Font;Ljava/util/List;II)V"),
                calls(method(canvas, "tooltip", "(")));
    }

    // another language: the selector's tokens (names in the stacks, the tooltip's text) are made again; every entry point
    // of the screen looks first
    @Test void aLanguageChangeResetsTheTokens() throws IOException {
        ClassNode extras = node(PressScreenExtras.class);
        assertTrue(calls(method(extras, "language", "()")).contains("PressSelector.reset()V"));
        for (String m : List.of("draw", "tooltip", "search"))
            assertTrue(calls(method(extras, m, "(")).contains("PressScreenExtras.language()V"), m);
    }

    @Test void ghostIsHalfWhite() {
        assertEquals(ARGB.white(0.5F), PressSelector.GHOST);
    }

    @Test void theCanvasIsTheCoresPort() {
        assertTrue(ScreenCanvas.class.isAssignableFrom(Gl54ScreenCanvas.class));
        assertEquals(176, MagScreen.W);
        assertEquals(136, MagScreen.H);
    }
}
