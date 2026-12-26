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

import com.mojang.blaze3d.vertex.VertexConsumer;

import acup.gunfeel.host.render.Part;
import acup.gunfeel.host.render.RenderPort;
import acup.gunfeel.host.render.RenderSink;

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

    // what a consumer is given
    private static final class Written implements VertexConsumer {
        final List<String> places = new ArrayList<>(), rest = new ArrayList<>();

        @Override public VertexConsumer addVertex(float x, float y, float z) { places.add(x + " " + y + " " + z); return this; }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { rest.add("colour " + r + " " + g + " " + b + " " + a); return this; }
        @Override public VertexConsumer setUv(float u, float v) { rest.add("uv"); return this; }
        @Override public VertexConsumer setUv1(int u, int v) { return this; }
        @Override public VertexConsumer setUv2(int u, int v) { return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { return this; }
    }

    // a tracer gives its vertices once: with a shader pack and smoke they go into the level and over the smoke
    @Test
    void aTracerIsWrittenOnceForTheLevelAndTheSmoke() {
        var port = RenderPort1211.INSTANCE;
        int[] last = {-1};
        // the port's own parts, and a queue that draws nothing: the test writes the part itself
        Object parts = java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {RenderPort.class, RenderSink.class},
                (self, m, args) -> switch (m.getName()) {
                    case "part" -> last[0] = port.part((Part) args[0]);
                    case "material" -> 0;
                    case "queue" -> null;
                    default -> throw new UnsupportedOperationException(m.getName());
                });
        List<String> wrong = new ArrayList<>();
        var ribbons = new TracerRibbons((RenderPort) parts, new TracerRibbons.Host() {
            @Override public float width() { return 0.03F; }
            @Override public long start() { return 0; }
            @Override public void drawn(int count, long started) { }
            @Override public void overflow() { wrong.add("overflow"); }
            @Override public void failed(RuntimeException x) { wrong.add(x.toString()); }
        });
        // (all its parts are made at once, the first slot's first)
        int first = last[0] - TracerRibbons.SLOTS + 1;
        for (boolean pack : new boolean[] {false, true}) for (boolean smoke : new boolean[] {false, true}) {
            Written level = new Written(), over = smoke ? new Written() : null;
            var tracer = ribbons.begin();
            tracer.add(1, 2, 3, 3, 1, 4, 0, 0, 0, 0xFFFFFF, 0xC08020, .001F);
            tracer.draw((RenderSink) parts);
            port.writeRibbons(first, level, pack, over);
            assertEquals(List.of(), wrong, "pack " + pack + ", smoke " + smoke);
            if (smoke) assertEquals(8, over.places.size(), "over the smoke");
            // the pack's: cut into pieces of one colour each, with the picture's places for colours
            if (pack) assertTrue(level.places.size() > 8 && level.places.size() % 4 == 0 && level.rest.stream().allMatch("uv"::equals), level.rest.toString());
            else assertEquals(8, level.places.size());
        }
    }

    // Iris draws with a pack only what goes through programs it knows
    @Test
    void theHolesAndTheRibbonsAreKnownToIris() throws IOException {
        assertTrue(uses("acup/gunfeel/HoleRender", "program").containsAll(List.of("irisPack", "getRendertypeEntityTranslucentShader")));
        assertTrue(node("acup/gunfeel/Tracers").innerClasses.stream()
                .anyMatch(c -> {
                    try {
                        return c.name.startsWith("acup/gunfeel/Tracers$") && uses(c.name, "batches").contains("irisPack");
                    } catch (IOException e) {
                        throw new java.io.UncheckedIOException(e);
                    }
                }), "the kept batches have an offset no pack knows");
        List<String> state = uses("acup/gunfeel/PackRibbons$Shards", "ribbons");
        assertTrue(state.containsAll(List.of("POSITION_TEX", "TRANSLUCENT_TRANSPARENCY", "NO_CULL")) && !state.contains("COLOR_WRITE"), state.toString());
        assertTrue(uses("acup/gunfeel/RenderPort1211", "drawQueued").containsAll(List.of("irisPack", "writeRibbons")));
    }
}
