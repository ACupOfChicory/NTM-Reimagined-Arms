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

    // the depth mask is what debugQuads has and must not be asked for by anything of the port's
    @Test
    void thePortNeverTakesTheGamesOwn() throws IOException {
        assertEquals(List.of(), ClientClasses.calls("acup/gunfeel/RenderPort1211").stream().filter(c -> c.contains("debugQuads")).toList());
        assertTrue(uses("acup/gunfeel/RenderPort1211", "renderType").contains("ribbons"));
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
        int queue = stage.indexOf("beforeFire"), fire = stage.indexOf("afterFeatures"), clouds = stage.indexOf("draw");
        assertTrue(queue >= 0 && queue < fire && fire < clouds, stage.toString());
        assertEquals(1, node("acup/gunfeel/RenderPort1211").methods.stream().filter(m -> m.name.equals("beforeFire")).count());
        assertTrue(!uses("acup/gunfeel/RenderPort1211$Stages", "stage").contains("AFTER_BLOCK_ENTITIES"), "drawn there no more");
    }
}
