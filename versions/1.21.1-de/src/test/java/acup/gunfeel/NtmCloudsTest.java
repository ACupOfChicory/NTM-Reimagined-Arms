package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

// NTM's clouds wait for the fire only inside a drawn level, are drawn once, and only then keep their depth to themselves.
class NtmCloudsTest {
    private final List<String> drawn = new ArrayList<>();

    private NtmClouds.Layer layer(String name) {
        return () -> drawn.add(name + (NtmClouds.drawing() ? " without depth" : " with depth"));
    }

    @AfterEach
    void shut() {
        NtmClouds.open(false);
    }

    @Test
    void outsideALevelNothingWaits() {
        assertFalse(NtmClouds.waits(layer("a")));
        NtmClouds.draw();
        assertEquals(List.of(), drawn);
    }

    @Test
    void theyAreDrawnOnceAfterTheFire() {
        NtmClouds.open(true);
        NtmClouds.Layer a = layer("a");
        // asked once a group of its instances
        assertTrue(NtmClouds.waits(a));
        assertTrue(NtmClouds.waits(a));
        assertFalse(NtmClouds.waits(layer("b")), "one layer waits, another is drawn in its place");
        assertEquals(List.of(), drawn);
        NtmClouds.draw();
        NtmClouds.draw();
        assertEquals(List.of("a without depth"), drawn);
        assertFalse(NtmClouds.drawing());
        assertFalse(NtmClouds.waits(a), "nobody would draw it after that");
    }

    @Test
    void aFrameThatNeverGotThereLeavesNothing() {
        NtmClouds.open(true);
        NtmClouds.waits(layer("a"));
        NtmClouds.open(true);
        NtmClouds.draw();
        assertEquals(List.of(), drawn);
    }

    @Test
    void theFireIsBeforeThem() throws IOException {
        ClassNode n = new ClassNode();
        try (InputStream in = NtmCloudsTest.class.getResourceAsStream("mixin/mc/MixinFireStage.class")) {
            new ClassReader(in).accept(n, 0);
        }
        List<String> calls = new ArrayList<>();
        for (var m : n.methods) for (var i : m.instructions) if (i instanceof MethodInsnNode c && c.owner.startsWith("acup/")) calls.add(c.name);
        assertTrue(calls.contains("begin"), calls.toString());
        assertTrue(calls.indexOf("afterFeatures") >= 0 && calls.indexOf("afterFeatures") < calls.indexOf("draw"), calls.toString());
    }
}
