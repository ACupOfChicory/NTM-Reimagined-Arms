package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.RenderPipelines;

// The tracers', the laser's, the fragments' and the sunk rounds' ribbons on 26.2: over the water, glass and clouds
// behind them, still seen through those before them.
class RibbonPasses26Test {
    private static ClassNode node(String name) throws IOException {
        ClassNode n = new ClassNode();
        try (var in = RibbonPasses26Test.class.getResourceAsStream("/" + name + ".class")) {
            new ClassReader(Objects.requireNonNull(in, name)).accept(n, 0);
        }
        return n;
    }

    // what a class calls and reads, method after method: "Owner.name"
    private static List<String> uses(String cls, String method) throws IOException {
        List<String> out = new ArrayList<>();
        for (var m : node(cls).methods) if (method == null || m.name.equals(method)) for (var i : m.instructions) {
            if (i instanceof MethodInsnNode c) out.add(c.owner.substring(c.owner.lastIndexOf('/') + 1) + "." + c.name);
            if (i instanceof FieldInsnNode f) out.add(f.owner.substring(f.owner.lastIndexOf('/') + 1) + "." + f.name);
        }
        return out;
    }

    @Test
    void theSecondPassGoesByCoresRule() throws IOException {
        try (var in = RibbonPasses26Test.class.getResourceAsStream("/assets/ntmgunfeel/shaders/core/ribbons_over.fsh")) {
            String text = new String(Objects.requireNonNull(in).readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            assertTrue(text.contains(CoverOrder.GLSL), "CoverOrder.GLSL word for word");
            // near is 1 here: every depth negated
            assertTrue(text.contains("float before = -texelFetch(Before, at, 0).r;"));
            assertTrue(text.contains("drawnAgain(-gl_FragCoord.z, before, -texelFetch(Now, at, 0).r, before)"));
            for (String sampler : List.of("Before", "Now")) assertTrue(text.contains("uniform sampler2D " + sampler + ";"), sampler);
        }
    }

    @Test
    void itIsTheGamesOwnButForTheDepth() {
        var game = RenderPipelines.DEBUG_QUADS;
        var over = RibbonPasses26.OVER;
        assertNull(over.getDepthStencilState(), "the frame's depth is read in this pass");
        assertFalse(over.isCull());
        assertEquals(game.getVertexShader(), over.getVertexShader());
        assertEquals(game.getColorTargetState(), over.getColorTargetState());
        assertSame(game.getVertexFormatBinding(0), over.getVertexFormatBinding(0));
        assertEquals(game.getPrimitiveTopology(), over.getPrimitiveTopology());
        // what the first pass leaves in the depth would hide the ribbons from their own second one
        assertFalse(game.getDepthStencilState().writeDepth());
    }

    // what reaches the buffer; the matrix is already in the positions, whichever way they were given
    private static List<Object> written(TracersBitTest.Rec rec) {
        return List.copyOf(rec.log.stream().filter(l -> !l.toString().startsWith("matrix ") && !l.toString().startsWith("pose ")).toList());
    }

    @Test
    void bothPassesHaveTheSameVertices() {
        TracersBitTest.Rec queue = new TracersBitTest.Rec(), kept = new TracersBitTest.Rec(), alone = new TracersBitTest.Rec();
        PoseStack pose = new PoseStack();
        pose.translate(1, 2, 3);
        for (var vc : List.of(new RibbonPasses26.Both(queue, kept), alone)) {
            vc.addVertex(pose.last().pose(), 1, 2, 3).setColor(0x80ABCDEF);
            vc.addVertex(pose.last(), 4, 5, 6).setColor(0x01020304);
        }
        assertEquals(4, written(alone).size(), "two positions, two colours");
        assertEquals(written(alone), written(queue));
        assertEquals(written(alone), written(kept));
    }

    // outside a frame that keeps them the queue gets its own consumer, untouched
    @Test
    void onePassLeavesTheQueueAsItWas() {
        TracersBitTest.Rec queue = new TracersBitTest.Rec();
        Object[] given = new Object[1];
        RibbonPasses26.twice((p, vc) -> given[0] = vc).render(new PoseStack().last(), queue);
        assertSame(queue, given[0]);
        assertTrue(RibbonPasses26.on(false, false));
        assertFalse(RibbonPasses26.on(true, false), "the vanilla chain");
        assertFalse(RibbonPasses26.on(false, true), "a shader pack");
    }

    @Test
    void allFourKindsAreDrawnTwiceAndTheSmokeApart() throws IOException {
        for (String cls : List.of("acup/gunfeel/RenderPort26", "acup/gunfeel/gl54/frag/FragFx", "acup/gunfeel/water/SunkBullets"))
            assertTrue(uses(cls, null).contains("RibbonPasses26.twice"), cls);
        List<String> smoke = uses("acup/gunfeel/smoke/client/SmokeSlices", null);
        assertTrue(smoke.contains("RibbonPasses26.smokeTwice") && !smoke.contains("RibbonPasses26.twice"), "sorted, and no depth of theirs for the other smoke");
        // the tracers and the laser: by the material they share
        assertEquals("debug_quads", TracerRibbons.MATERIAL.name());
        assertEquals("debug_quads", acup.gunfeel.gl54.Gl54LaserRenderer.WORLD.name());
        assertTrue(uses("acup/gunfeel/RenderPort26", "queue").contains("RenderTypes.debugQuads"));
    }

    // the layer for a shader pack: the game's own but for where the colour comes from, and nothing of the way without one
    @Test
    void thePacksLayerIsTheGamesOwnButForThePicture() throws IOException {
        var game = RenderPipelines.DEBUG_QUADS;
        var pack = PackRibbons.PIPELINE;
        assertEquals(game.getDepthStencilState(), pack.getDepthStencilState());
        assertEquals(game.getColorTargetState(), pack.getColorTargetState());
        assertEquals(game.isCull(), pack.isCull());
        assertEquals(game.getPrimitiveTopology(), pack.getPrimitiveTopology());
        // with a colour of its own Iris takes the program that drops what is fainter than a tenth
        assertSame(com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_TEX, pack.getVertexFormatBinding(0));
        assertSame(net.minecraft.client.renderer.rendertype.RenderTypes.debugQuads(), RibbonPasses26.layer());
        for (String cls : List.of("acup/gunfeel/RenderPort26", "acup/gunfeel/gl54/frag/FragFx", "acup/gunfeel/water/SunkBullets"))
            assertTrue(uses(cls, null).contains("RibbonPasses26.layer"), cls);
    }

    // after the holes on glass, before the smoke: all three at AfterWeather, in the order they were registered
    @Test
    void itComesAfterTheHolesAndBeforeTheSmoke() throws IOException {
        List<String> order = new ArrayList<>();
        for (var m : node("acup/gunfeel/GunFeelMod").methods) order.addAll(uses("acup/gunfeel/GunFeelMod", m.name));
        int holes = order.indexOf("GunFeel.init"), ribbons = order.indexOf("RibbonPasses26.register"), smoke = order.indexOf("SmokeClientSetup.init");
        assertTrue(holes >= 0 && holes < ribbons && ribbons < smoke, holes + " " + ribbons + " " + smoke);
        // the first depth before the fire's own listener (EventPriority.HIGH) of the same event
        assertEquals(2, uses("acup/gunfeel/RibbonPasses26", "register").stream().filter("EventPriority.HIGHEST"::equals).count());
        assertTrue(uses("acup/gunfeel/fire/VoxelFire", "init").contains("EventPriority.HIGH"));
    }
}
