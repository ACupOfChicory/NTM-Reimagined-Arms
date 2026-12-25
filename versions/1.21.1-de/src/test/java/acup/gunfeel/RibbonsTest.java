package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;

// The tracers', the laser's and the fragments' ribbons on 1.21.1: no depth of theirs in the frame, drawn before the fire.
class RibbonsTest {
    private static ClassNode node(String name) throws IOException {
        ClassNode n = new ClassNode();
        try (InputStream in = RibbonsTest.class.getClassLoader().getResourceAsStream(name + ".class")) {
            new ClassReader(in).accept(n, 0);
        }
        return n;
    }

    private static List<String> uses(String cls, String method) throws IOException {
        List<String> out = new ArrayList<>();
        for (var m : node(cls).methods) if (m.name.equals(method)) for (var i : m.instructions) {
            if (i instanceof FieldInsnNode f) out.add(f.name);
            if (i instanceof MethodInsnNode c) out.add(c.name);
        }
        return out;
    }

    @Test
    void theyWriteColourOnly() throws IOException {
        List<String> state = uses("acup/gunfeel/HoleRender$Shards", "ribbon");
        assertTrue(state.contains("COLOR_WRITE"), state.toString());
        // otherwise as the game's own
        List<String> game = new ArrayList<>(uses("net/minecraft/client/renderer/RenderType", "<clinit>"));
        for (String shard : List.of("POSITION_COLOR_SHADER", "TRANSLUCENT_TRANSPARENCY", "NO_CULL")) {
            assertTrue(state.contains(shard) && game.contains(shard), shard);
        }
    }

    // the game's own, which writes depth, only for the frames of one pass
    @Test
    void theGamesOwnIsForOnePassOnly() throws IOException {
        assertTrue(uses("acup/gunfeel/RenderPort1211", "renderType").contains("ribbons"));
        for (var m : node("acup/gunfeel/RenderPort1211").methods)
            assertEquals(m.name.equals("drawQueued"), uses("acup/gunfeel/RenderPort1211", m.name).contains("debugQuads"), m.name);
        List<String> on = uses("acup/gunfeel/RibbonPasses", "on");
        assertTrue(on.containsAll(List.of("shader", "depth", "broken", "on")), on.toString());
        List<String> depths = uses("acup/gunfeel/CoverDepths", "on");
        assertTrue(depths.containsAll(List.of("chain", "irisPack")), depths.toString());
    }

    @Test
    void theSecondPassGoesByCoresRule() throws IOException {
        try (InputStream in = RibbonsTest.class.getClassLoader().getResourceAsStream("assets/ntmgunfeel/shaders/core/ribbons_over.fsh")) {
            String text = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            assertTrue(text.contains(CoverOrder.GLSL), "CoverOrder.GLSL word for word");
            assertTrue(text.contains("drawnAgain(gl_FragCoord.z, texelFetch(Before, at, 0).r, texelFetch(Now, at, 0).r, texelFetch(Cloud, at, 0).r)"));
        }
        List<String> state = uses("acup/gunfeel/HoleRender$Shards", "ribbonOver");
        assertTrue(state.containsAll(List.of("NO_DEPTH_TEST", "COLOR_WRITE", "TRANSLUCENT_TRANSPARENCY", "NO_CULL")), state.toString());
        List<String> over = uses("acup/gunfeel/RibbonPasses", "over");
        assertEquals(3, over.stream().filter("setSampler"::equals).count());
    }

    // without a depth of theirs in the frame the smoke lies over them wherever they are
    @Test
    void theSmokeGetsTheirDepth() throws IOException {
        List<String> state = uses("acup/gunfeel/HoleRender$Shards", "ribbonDepth");
        assertTrue(state.contains("DEPTH_WRITE") && !state.contains("COLOR_WRITE") && !state.contains("NO_DEPTH_TEST"), state.toString());
        List<String> last = uses("acup/gunfeel/RibbonPasses", "beforeSmoke");
        assertTrue(last.indexOf("on") >= 0 && last.indexOf("on") < last.indexOf("ribbonsDepth"), "only for a smoke: " + last);
        assertEquals(3, last.stream().filter("setSampler"::equals).count());
        // the frame's cover is read there, so its colour is not bound; nor is the depth read that is written
        assertTrue(!uses("acup/gunfeel/CoverDepths", "bindDepthAlone").contains("getColorTextureId") && last.contains("afterTexture"), last.toString());
        try (InputStream in = RibbonsTest.class.getClassLoader().getResourceAsStream("assets/ntmgunfeel/shaders/core/ribbons_depth.fsh")) {
            assertTrue(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).contains(CoverOrder.LEADS_GLSL), "CoverOrder.LEADS_GLSL word for word");
        }
        List<String> clouds = uses("acup/gunfeel/NtmClouds", "beforeSmoke");
        assertTrue(clouds.indexOf("on") >= 0 && clouds.indexOf("on") < clouds.indexOf("depth"), clouds.toString());
    }

    // after the holes on glass; the smoke, laid at the same stage, has its listener later (GunFeelMod)
    @Test
    void theSecondPassComesBeforeTheSmoke() throws IOException {
        List<String> listeners = new ArrayList<>();
        for (var m : node("acup/gunfeel/GunFeel").methods) {
            List<String> of = uses("acup/gunfeel/GunFeel", m.name);
            if (of.contains("over")) listeners.addAll(of);
        }
        assertTrue(listeners.contains("AFTER_WEATHER") && listeners.indexOf("afterWeather") < listeners.indexOf("over"), listeners.toString());
        // NTM's clouds leave their depth for the smoke, not for the ribbons, whose tail is seen through a thin cloud
        assertTrue(listeners.indexOf("over") < listeners.indexOf("beforeSmoke"), listeners.toString());
        assertEquals(2, listeners.stream().filter("beforeSmoke"::equals).count(), "the clouds' and the ribbons'");
        List<String> mod = new ArrayList<>();
        for (var m : node("acup/gunfeel/GunFeelMod").methods) for (var i : m.instructions)
            if (i instanceof MethodInsnNode c && c.name.equals("init")) mod.add(c.owner.substring(c.owner.lastIndexOf('/') + 1));
        assertTrue(mod.indexOf("GunFeel") >= 0 && mod.indexOf("GunFeel") < mod.indexOf("SmokeClientSetup"), mod.toString());
    }

    // drawn at once they stood in the depth the smoke copies, and cut the smoke out
    @Test
    void theFragmentsAndTheRoundsInWaterQueueTheirs() throws IOException {
        for (String cls : List.of("acup/gunfeel/gl54/frag/FragFx", "acup/gunfeel/water/SunkBullets")) {
            var calls = ClientClasses.calls(cls);
            assertTrue(calls.stream().noneMatch(c -> c.contains("debugQuads")), cls);
            assertTrue(calls.stream().anyMatch(c -> c.startsWith("RenderPort1211.submitAt(")), cls);
            assertTrue(uses(cls + "$Queued", "<clinit>").contains("MATERIAL"), cls);
        }
    }

    @Test
    void theyAreDrawnBeforeTheFire() throws IOException {
        List<String> stage = uses("acup/gunfeel/mixin/mc/MixinFireStage", "gunfeel$fire");
        int queue = stage.indexOf("beforeFire"), fire = stage.indexOf("afterFeatures"), clouds = stage.indexOf("beforeWater");
        assertTrue(queue >= 0 && queue < fire && fire < clouds, stage.toString());
        assertEquals(1, node("acup/gunfeel/RenderPort1211").methods.stream().filter(m -> m.name.equals("beforeFire")).count());
        assertTrue(!uses("acup/gunfeel/RenderPort1211$Stages", "stage").contains("AFTER_BLOCK_ENTITIES"), "drawn there no more");
    }
}
