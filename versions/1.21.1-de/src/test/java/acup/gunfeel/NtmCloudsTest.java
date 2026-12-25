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
        NtmClouds.beforeWater(false);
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
        NtmClouds.beforeWater(false);
        NtmClouds.beforeWater(false);
        assertEquals(List.of("a without depth"), drawn);
        assertFalse(NtmClouds.drawing());
        assertFalse(NtmClouds.waits(a), "nobody would draw it after that");
    }

    // without its program (none in a test) they are drawn before the water, and nothing is left for later
    @Test
    void withoutTheProgramTheyAreNotLaidLate() {
        NtmClouds.open(true);
        NtmClouds.waits(() -> drawn.add("late: " + NtmClouds.late() + ", depth " + NtmClouds.depth(7)));
        NtmClouds.beforeWater(false);
        NtmClouds.afterWater();
        assertEquals(List.of("late: false, depth 7"), drawn);
        assertFalse(NtmClouds.laid());
    }

    // the glass behind a cloud under it, the glass before it over it; once more only over what came from behind since
    @Test
    void theirProgramGoesByCoresRule() throws IOException {
        String text, json;
        try (InputStream in = NtmCloudsTest.class.getResourceAsStream("/assets/ntmgunfeel/shaders/core/clouds_over.fsh")) {
            text = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
        try (InputStream in = NtmCloudsTest.class.getResourceAsStream("/assets/ntmgunfeel/shaders/core/clouds_over.json")) {
            json = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
        assertTrue(text.contains(CoverOrder.GLSL), "CoverOrder.GLSL word for word");
        assertTrue(text.contains(CoverOrder.LEADS_GLSL), "CoverOrder.LEADS_GLSL word for word");
        assertTrue(text.contains(CoverOrder.SHARE_GLSL), "CoverOrder.SHARE_GLSL word for word");
        List<String> set = new ArrayList<>();
        ClassNode n = new ClassNode();
        try (InputStream in = NtmCloudsTest.class.getResourceAsStream("CloudsOver.class")) {
            new ClassReader(in).accept(n, 0);
        }
        for (var m : n.methods) if (m.name.equals("pass")) for (var i : m.instructions)
            if (i instanceof org.objectweb.asm.tree.LdcInsnNode c && c.cst instanceof String s) set.add(s);
        var samplers = java.util.regex.Pattern.compile("uniform (?:sampler2D|float) (\\w+);").matcher(text).results().map(r -> r.group(1)).toList();
        assertEquals(8, samplers.size());
        for (String s : samplers) {
            assertTrue(json.contains("\"" + s + "\""), s + " in clouds_over.json");
            assertTrue(set.contains(s), s + " given by CloudsOver");
        }
    }

    // a cloud behind a pane as if it had been drawn before it: it hides the world, not the pane's own colour
    @Test
    void behindAPaneItIsAsDrawnBeforeIt() throws IOException {
        for (float pane : new float[] {0F, 0.5F, 0.9F}) for (float tint : new float[] {0F, 1F}) for (float world : new float[] {0.1F, 0.8F})
            for (float cloud : new float[] {0.3F, 1F}) {
                float light = 0.6F * cloud, frame = world * (1F - pane) + tint * pane;
                float first = (world * (1F - cloud) + light) * (1F - pane) + tint * pane;
                float seen = CoverOrder.share(0.6F, 0.5F, 2F, pane, 0F);
                assertEquals(first, frame + seen * (light - cloud * world), 1e-5F, pane + " " + tint + " " + world + " " + cloud);
            }
        try (InputStream in = NtmCloudsTest.class.getResourceAsStream("/assets/ntmgunfeel/shaders/core/clouds_over.fsh")) {
            String text = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            assertTrue(text.contains("frame.rgb + seen * (cloud.rgb - cloud.a * hidden), 1.0 - (1.0 - frame.a) * (1.0 - cloud.a)"));
            assertTrue(text.contains("mine < now ? frame.rgb : world.rgb"));
        }
        // the world without the pane is the frame before the translucent terrain, with smoke in the frame or without
        assertEquals(1, ClientClasses.calls("acup/gunfeel/NtmClouds").stream().filter(c -> c.contains("FrameCover.share(")).count());
    }

    @Test
    void aFrameThatNeverGotThereLeavesNothing() {
        NtmClouds.open(true);
        NtmClouds.waits(layer("a"));
        NtmClouds.open(true);
        NtmClouds.beforeWater(false);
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
        assertTrue(calls.indexOf("afterFeatures") >= 0 && calls.indexOf("afterFeatures") < calls.indexOf("beforeWater"), calls.toString());
        assertFalse(calls.contains("late"), "the fire does not wait");
        // drawn while the alpha is still being added up, given back last
        List<String> late = List.of("afterWater", "finish");
        assertEquals(late, calls.stream().filter(late::contains).toList(), calls.toString());
        // in both of the game's ways after the translucent terrain and before the particles
        List<String> marks = new ArrayList<>();
        for (var m : n.methods) if (m.visibleAnnotations != null) for (var an : m.visibleAnnotations) marks.add(m.name + " " + flat(an));
        assertTrue(marks.stream().anyMatch(m -> m.startsWith("gunfeel$cloudsLate") && m.contains("ldc=particles")), marks.toString());
    }

    private static String flat(Object o) {
        if (o instanceof org.objectweb.asm.tree.AnnotationNode an) return flat(an.values);
        if (o instanceof List<?> l) return l.stream().map(NtmCloudsTest::flat).toList().toString();
        return String.valueOf(o);
    }

    // with fire in the frame Flywheel draws them in their own place, with their depth
    @Test
    void inAFrameWithFireNothingWaits() {
        NtmClouds.begin(true);
        assertFalse(NtmClouds.waits(layer("a")));
        NtmClouds.beforeWater(true);
        assertEquals(List.of(), drawn);
    }
}
