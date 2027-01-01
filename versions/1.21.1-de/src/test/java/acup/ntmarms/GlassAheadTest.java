package acup.ntmarms;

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

// Plain glass is solid terrain on 1.21.1: water or coloured glass before it hid the holes on its far side.
class GlassAheadTest {
    private static byte[] read(String name) throws IOException {
        try (InputStream in = GlassAheadTest.class.getClassLoader().getResourceAsStream(name)) {
            return in.readAllBytes();
        }
    }

    private static String shader(String name) throws IOException {
        return new String(read("assets/ntmarms/shaders/core/" + name), StandardCharsets.UTF_8);
    }

    // the fields and methods a method uses, in their order
    private static List<String> uses(String cls, String method) throws IOException {
        ClassNode n = new ClassNode();
        new ClassReader(read("acup/ntmarms/" + cls + ".class")).accept(n, 0);
        List<String> out = new ArrayList<>();
        for (var m : n.methods) if (m.name.equals(method)) for (var i : m.instructions) {
            if (i instanceof FieldInsnNode f) out.add(f.name);
            if (i instanceof MethodInsnNode c) out.add(c.name);
        }
        assertTrue(!out.isEmpty(), cls + "." + method);
        return out;
    }

    // the code alone, without what only the copies under the glass have
    private static String code(String text) {
        return text.replaceAll("//[^\n]*", "").replaceAll("uniform (sampler2D Near|float Stops);", "")
                .replaceAll("if \\((gl_FragCoord\\.z <= texelFetch\\(Near, ivec2\\(gl_FragCoord\\.xy\\), 0\\)\\.r|color\\.a < Stops)\\) \\{\\s*discard;\\s*\\}", "")
                .replaceAll("\\s+", " ").trim();
    }

    // else a hole changes its colour where the water before it ends
    @Test
    void theCopyIsTheHoleCutByTheGlass() throws IOException {
        String under = shader("bullet_hole_under.fsh"), hole = shader("bullet_hole.fsh");
        assertTrue(under.contains("gl_FragCoord.z <= texelFetch(Near") && under.contains("color.a < Stops"), under);
        assertEquals(code(hole), code(under));
        assertTrue(shader("bullet_hole_under.json").contains("\"vertex\": \"ntmarms:bullet_hole\""));
        List<String> state = uses("HoleRender$Shards", "under");
        assertTrue(state.containsAll(List.of("COLOR_WRITE", "DEPTH_WRITE", "TRANSLUCENT_TRANSPARENCY", "POLYGON_OFFSET_LAYERING", "LIGHTMAP", "OVERLAY")), state.toString());
    }

    // the copies' depth hides the ribbons behind them: they come first, after every other early hole
    @Test
    void betweenTheQueueAndTheRibbons() throws IOException {
        List<String> queue = uses("RenderPort1211", "drawQueued");
        int drawn = queue.indexOf("endBatch"), under = queue.lastIndexOf("underGlass"), ribbons = queue.lastIndexOf("draw");
        assertTrue(drawn >= 0 && drawn < under && under < ribbons, queue.toString());
        List<String> pass = uses("RenderPort1211", "underGlass");
        assertTrue(pass.indexOf("on") < pass.indexOf("underInView") && pass.indexOf("underInView") < pass.indexOf("draw"), pass.toString());
    }

    // the frame keeps its own depth; the glass drawn into the copy is no stage of the frame
    @Test
    void theGlassGoesIntoACopy() throws IOException {
        List<String> copy = uses("CoverDepths", "withGlass");
        assertTrue(copy.indexOf("copy") < copy.indexOf("run") && copy.contains("bindWrite"), copy.toString());
        assertTrue(uses("mixin/mc/MixinLayerStage", "ntmarms$depthAlone").containsAll(List.of("drawing", "cancel")));
    }
}
