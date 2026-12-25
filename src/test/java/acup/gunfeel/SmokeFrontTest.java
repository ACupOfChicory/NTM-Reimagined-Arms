package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;

// The ribbons and the holes on glass give the smoke their depth on 26.2: the smoke behind them does not lie over them.
class SmokeFrontTest {
    private static String text(String path) throws IOException {
        try (var in = SmokeFrontTest.class.getResourceAsStream(path)) {
            return new String(Objects.requireNonNull(in, path).readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    // what a class's method calls, in order: "Owner.name"
    private static List<String> calls(String cls, String method) throws IOException {
        ClassNode n = new ClassNode();
        try (var in = SmokeFrontTest.class.getResourceAsStream("/" + cls + ".class")) {
            new ClassReader(Objects.requireNonNull(in, cls)).accept(n, 0);
        }
        List<String> out = new ArrayList<>();
        for (var m : n.methods) if (method == null || m.name.equals(method)) for (var i : m.instructions)
            if (i instanceof MethodInsnNode c) out.add(c.owner.substring(c.owner.lastIndexOf('/') + 1) + "." + c.name);
        return out;
    }

    @Test
    void theShaderGoesByCoresRule() throws IOException {
        String fsh = text("/assets/ntmgunfeel/shaders/core/smoke_front.fsh");
        assertTrue(fsh.contains(CoverOrder.LEADS_GLSL), "CoverOrder.LEADS_GLSL word for word");
        // near is 1 here: what came later is nearer where its depth is greater
        assertTrue(fsh.contains("texelFetch(Now, at, 0).r > texelFetch(Opaque, at, 0).r"));
        for (String sampler : List.of("Opaque", "Now", "Frame", "Sampler0")) assertTrue(fsh.contains("uniform sampler2D " + sampler + ";"), sampler);
    }

    // a hole's depth is where the game's shader draws the hole: the same cut, the same alpha
    @Test
    void aHoleIsCutAsItIsDrawn() throws IOException {
        String game = text("/assets/minecraft/shaders/core/entity.fsh");
        assertTrue(game.contains("vec4 color = texture(Sampler0, texCoord0);") && game.contains("if (color.a < ALPHA_CUTOUT) {"));
        assertTrue(game.contains("gl_FrontFacing ? vertexPerFaceColorFront : vertexPerFaceColorBack") && game.contains("color *= faceVertexColor * ColorModulator;"));
        String fsh = text("/assets/ntmgunfeel/shaders/core/smoke_front.fsh");
        assertTrue(fsh.contains("texture(Sampler0, texCoord0).a") && fsh.contains("mine < ALPHA_CUTOUT"));
        assertTrue(fsh.contains("gl_FrontFacing ? vertexPerFaceColorFront : vertexPerFaceColorBack") && fsh.contains("mine *= ColorModulator.a;"));
    }

    @Test
    void theyAreDrawnAsBeforeButForTheDepthAlone() {
        same(RibbonPasses26.OVER, SmokeFront.RIBBONS);
        same(HoleRender.PIPELINE, SmokeFront.HOLES);
        same(HoleRender.PIPELINE_CULL, SmokeFront.HOLES_CULL);
        for (var p : new RenderPipeline[][] {{HoleRender.PIPELINE, SmokeFront.HOLES}, {HoleRender.PIPELINE_CULL, SmokeFront.HOLES_CULL}}) {
            var was = p[0].getDepthStencilState();
            var now = p[1].getDepthStencilState();
            assertFalse(was.writeDepth());
            assertEquals(was.depthTest(), now.depthTest());
            assertEquals(was.depthBiasScaleFactor(), now.depthBiasScaleFactor());
            assertEquals(was.depthBiasConstant(), now.depthBiasConstant());
        }
    }

    private static void same(RenderPipeline drawn, RenderPipeline depth) {
        assertEquals(drawn.getVertexShader(), depth.getVertexShader());
        assertEquals(drawn.isCull(), depth.isCull());
        assertEquals(drawn.getVertexFormatBinding(0), depth.getVertexFormatBinding(0));
        assertEquals(drawn.getPrimitiveTopology(), depth.getPrimitiveTopology());
        assertTrue(depth.getDepthStencilState().writeDepth());
        assertEquals(ColorTargetState.WRITE_NONE, depth.getColorTargetState().writeMask());
    }

    // all at AfterWeather, in the order they were registered: the holes, the ribbons, their depth, the smoke
    @Test
    void itComesAfterThemAndBeforeTheSmoke() throws IOException {
        List<String> order = calls("acup/gunfeel/GunFeelMod", null);
        int holes = order.indexOf("GunFeel.init"), ribbons = order.indexOf("RibbonPasses26.register"), front = order.indexOf("SmokeFront.register"),
                smoke = order.indexOf("SmokeClientSetup.init");
        assertTrue(holes >= 0 && holes < ribbons && ribbons < front && front < smoke, holes + " " + ribbons + " " + front + " " + smoke);
    }

    @Test
    void bothGiveWhatTheyDrew() throws IOException {
        assertTrue(calls("acup/gunfeel/RibbonPasses26", "draw").contains("SmokeFront.ribbons"));
        for (String way : List.of("drawAt", "queue")) assertTrue(calls("acup/gunfeel/RenderPort26", way).contains("SmokeFront.hole"), way);
    }
}
