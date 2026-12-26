package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;

// The holes on glass on 1.21.1 give the smoke their depth: without it the smoke behind a window lay over them.
class HoleDepthsTest {
    private static byte[] read(String name) throws IOException {
        try (InputStream in = HoleDepthsTest.class.getClassLoader().getResourceAsStream(name)) {
            return in.readAllBytes();
        }
    }

    private static String shader(String name) throws IOException {
        return new String(read("assets/ntmgunfeel/shaders/core/" + name), StandardCharsets.UTF_8);
    }

    // the fields and methods a method uses, in their order
    private static List<String> uses(String cls, String method) throws IOException {
        ClassNode n = new ClassNode();
        new ClassReader(read("acup/gunfeel/" + cls + ".class")).accept(n, 0);
        List<String> out = new ArrayList<>();
        for (var m : n.methods) if (m.name.equals(method)) for (var i : m.instructions) {
            if (i instanceof FieldInsnNode f) out.add(f.name);
            if (i instanceof MethodInsnNode c) out.add(c.name);
        }
        assertTrue(!out.isEmpty(), cls + "." + method);
        return out;
    }

    @Test
    void theirDepthAloneIsWritten() throws IOException {
        List<String> state = uses("HoleRender$Shards", "holeDepth");
        assertTrue(state.contains("DEPTH_WRITE") && !state.contains("COLOR_WRITE") && !state.contains("NO_DEPTH_TEST"), state.toString());
        // where the holes are: before the face they lie on
        assertTrue(state.contains("POLYGON_OFFSET_LAYERING") && uses("HoleRender$Shards", "hole").contains("POLYGON_OFFSET_LAYERING"), state.toString());
    }

    @Test
    void onlyHolesOnGlassAndOnlyForASmoke() throws IOException {
        List<String> wants = uses("HoleDepths", "wants");
        assertTrue(wants.containsAll(List.of("isLate", "waits")), wants.toString());
        assertTrue(uses("smoke/client/SmokeRender", "waits").containsAll(List.of("copied", "alphaCleared", "wanted")));
        // both ways the holes on glass are drawn: the batches and those written each frame
        assertTrue(uses("RenderPort1211", "drawAt").containsAll(List.of("wants", "hold")));
        assertTrue(uses("RenderPort1211", "queue").containsAll(List.of("wants", "drawAndHold", "draw")));
    }

    // the depth they read is the one before the ribbons wrote theirs, copied once
    @Test
    void afterTheRibbonsByTheSameDepth() throws IOException {
        List<String> give = uses("HoleDepths", "give");
        assertEquals(3, give.stream().filter("setSampler"::equals).count());
        assertTrue(give.contains("afterTexture") && !give.contains("getDepthTextureId"), give.toString());
        assertTrue(give.indexOf("scissor") >= 0 && give.contains("_disableScissorTest") && give.contains("clear"), give.toString());
        ClassNode n = new ClassNode();
        new ClassReader(read("acup/gunfeel/GunFeel.class")).accept(n, 0);
        for (var m : n.methods) {
            List<String> all = new ArrayList<>();
            for (var i : m.instructions) if (i instanceof MethodInsnNode c) all.add(c.owner + "." + c.name);
            int gives = all.indexOf("acup/gunfeel/HoleDepths.give");
            if (gives < 0) continue;
            assertEquals(all.indexOf("acup/gunfeel/RibbonPasses.beforeSmoke"), gives - 1);
            return;
        }
        throw new AssertionError("nobody gives the holes' depth");
    }

    @Test
    void theProgramGoesByCoresRule() throws IOException {
        String text = shader("bullet_hole_depth.fsh");
        assertTrue(text.contains(CoverOrder.LEADS_GLSL), "CoverOrder.LEADS_GLSL word for word");
        // the same holes as are drawn: their cut and their place
        assertTrue(shader("bullet_hole.fsh").contains("color.a < 0.1") && text.contains("mine < 0.1"));
        assertTrue(shader("bullet_hole.vsh").contains("Position + ModelOffset") && shader("bullet_hole_depth.vsh").contains("Position + ModelOffset"));
    }
}
