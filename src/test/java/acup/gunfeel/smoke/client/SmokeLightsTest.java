package acup.gunfeel.smoke.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.renderer.RenderPipelines;

/** NTM's lights drawn once more over the smoke: the same lights, and only what the smoke behind them took. */
class SmokeLightsTest {
    private static String text(String path) throws IOException {
        try (var in = SmokeLightsTest.class.getResourceAsStream("/assets/ntmgunfeel/shaders/" + path)) {
            return new String(Objects.requireNonNull(in, path).readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static List<String> calls(String cls, String method) throws IOException {
        ClassNode n = new ClassNode();
        try (var in = SmokeLightsTest.class.getResourceAsStream("/" + cls + ".class")) {
            new ClassReader(Objects.requireNonNull(in, cls)).accept(n, 0);
        }
        List<String> out = new ArrayList<>();
        for (var m : n.methods) if (method == null || m.name.equals(method)) for (var i : m.instructions)
            if (i instanceof MethodInsnNode c) out.add(c.owner.substring(c.owner.lastIndexOf('/') + 1) + "." + c.name);
        return out;
    }

    /** How NTM makes a pipeline, read from its code: its classes of render types cannot be loaded without the game. */
    private static final class Made {
        final List<String> says = new ArrayList<>(); // its strings and the constants it takes, in order
        Boolean cull, depth;

        boolean has(String what) {
            return says.contains(what);
        }
    }

    private static Map<String, Made> ntm() throws IOException {
        Map<String, Made> out = new HashMap<>();
        for (String cls : List.of("BeamRenderTypes", "ParticleRenderTypes", "WeaponRenderTypes")) {
            ClassNode n = new ClassNode();
            try (var in = SmokeLightsTest.class.getResourceAsStream("/com/hbm/client/render/" + cls + ".class")) {
                new ClassReader(Objects.requireNonNull(in, cls)).accept(n, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            }
            Made made = new Made();
            for (var i : code(n, "<clinit>")) {
                read(n, i, made, null);
                if (i.getOpcode() != Opcodes.PUTSTATIC) continue;
                for (String s : made.says) if (s.startsWith("pipeline/")) out.put("minecraft:" + s, made);
                made = new Made();
            }
        }
        return out;
    }

    private static Iterable<AbstractInsnNode> code(ClassNode n, String method) {
        return n.methods.stream().filter(m -> m.name.equals(method)).findFirst().orElseThrow().instructions;
    }

    // param: the flag the method being read was given; null in the static block
    private static void read(ClassNode n, AbstractInsnNode i, Made made, Boolean param) {
        if (i instanceof LdcInsnNode l && l.cst instanceof String s) made.says.add(s);
        else if (i instanceof FieldInsnNode f && f.getOpcode() == Opcodes.GETSTATIC) made.says.add(f.name);
        else if (i instanceof MethodInsnNode c) {
            if (c.name.equals("withCull")) made.cull = flag(i.getPrevious(), param);
            else if (c.name.equals("<init>") && c.owner.endsWith("/DepthStencilState")) made.depth = flag(i.getPrevious(), param);
            else if (c.owner.equals(n.name) && c.desc.equals("(Ljava/lang/String;Z)Lcom/mojang/blaze3d/pipeline/RenderPipeline;")) {
                Boolean given = flag(i.getPrevious(), param);
                for (var j : code(n, c.name)) read(n, j, made, given);
            }
        }
    }

    private static Boolean flag(AbstractInsnNode i, Boolean param) {
        return i.getOpcode() == Opcodes.ILOAD ? param : i.getOpcode() == Opcodes.ICONST_1 ? Boolean.TRUE : i.getOpcode() == Opcodes.ICONST_0 ? Boolean.FALSE : null;
    }

    // Iris with a shader pack: the game's vertices with more after each
    @Test
    void longerVerticesAreCutToOurs() {
        VertexFormat ours = DefaultVertexFormat.ENTITY;
        var b = VertexFormat.builder(0);
        for (var e : ours.getElements()) b.addAttribute(e.name(), e.format());
        VertexFormat longer = b.addAttribute("at_tangent", ours.getElement("Normal").format()).addAttribute("mc_midTexCoord", ours.getElement("UV0").format()).build();
        int from = longer.getVertexSize(), to = ours.getVertexSize(), n = 8;
        assertTrue(from > to);
        for (int start : new int[] {0, 16}) {
            var data = java.nio.ByteBuffer.allocateDirect(start + n * from);
            for (int i = 0; i < n; i++) for (int k = 0; k < from; k++) data.put(start + i * from + k, (byte) (k < to ? i * 31 + k : -1));
            data.position(start);
            var cut = SmokeLights.rows(data, longer, ours);
            assertEquals(n * to, cut.remaining());
            for (int i = 0; i < n; i++) for (int k = 0; k < to; k++) assertEquals((byte) (i * 31 + k), cut.get(cut.position() + i * to + k), "vertex " + i + ", byte " + k);
        }
        var same = java.nio.ByteBuffer.allocateDirect(2 * to);
        assertEquals(2 * to, SmokeLights.rows(same, ours, ours).remaining());
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class, () -> SmokeLights.rows(same, DefaultVertexFormat.BLOCK, ours), "another order of things is not ours to read");
    }

    // each thing a pipeline is made with is a bit of its own: two on one bit, and a light is drawn as another kind of it
    @Test
    void noTwoShareABit() throws IllegalAccessException {
        int all = 0, n = 0;
        for (var f : SmokeLights.class.getDeclaredFields()) {
            if (f.getType() != int.class || !java.lang.reflect.Modifier.isFinal(f.getModifiers()) || !java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
            int bit = f.getInt(null);
            assertEquals(1, Integer.bitCount(bit), f.getName() + " is " + bit);
            assertEquals(0, all & bit, f.getName() + " has the bit of another: " + bit);
            all |= bit;
            n++;
        }
        assertTrue(n >= 9, "found only " + n);
    }

    @Test
    void eachIsNtmsOwnLightInAnotherShader() throws IOException {
        var theirs = ntm();
        for (var e : SmokeLights.AGAIN.entrySet()) {
            Made was = theirs.get(e.getKey());
            assertNotNull(was, e.getKey() + " is not among NTM's pipelines");
            assertSameLight(e.getKey(), was, e.getValue());
        }
        Made depth = theirs.get("minecraft:pipeline/ntm_weapon_flash_lit_depth");
        assertEquals(Boolean.TRUE, depth.depth, "the one left out has a depth of its own");
        assertNull(SmokeLights.again(RenderPipelines.LIGHTNING), "the game's own lightning");
    }

    private static void assertSameLight(String name, Made was, RenderPipeline now) {
        String said = name + ": " + was.says;
        boolean entity = was.has("ENTITY");
        assertTrue(entity || was.has("POSITION_COLOR"), said);
        assertTrue(was.has("QUADS"), said);
        assertEquals(PrimitiveTopology.QUADS, now.getPrimitiveTopology(), name);
        assertEquals(entity ? DefaultVertexFormat.ENTITY : DefaultVertexFormat.POSITION_COLOR, now.getVertexFormatBinding(0), name);
        assertEquals(was.cull, now.isCull(), said);
        // added to the frame, and no depth: else this pass is wrong for it
        assertTrue(was.has("LIGHTNING"), said);
        assertEquals(Boolean.FALSE, was.depth, said);
        assertEquals(BlendFunction.LIGHTNING, now.getColorTargetState().blendFunction().orElseThrow(), name);
        assertEquals(ColorTargetState.WRITE_COLOR, now.getColorTargetState().writeMask(), name);
        assertNull(now.getDepthStencilState(), name);
        // what its shader does to the light
        var ours = now.getShaderDefines().flags();
        assertEquals(entity, ours.contains("TEXTURED"), said);
        assertEquals(entity && !was.has("EMISSIVE"), ours.contains("LIGHTMAP"), said);
        assertEquals(entity && !was.has("NO_CARDINAL_LIGHTING"), ours.contains("SIDED"), said);
        assertEquals(!was.has("MATRICES_NO_FOG_SNIPPET"), ours.contains("FOG"), said);
        // one shader of these: where there is fog, the light fades in it and does not turn to its colour
        assertTrue(was.has(entity ? ours.contains("FOG") ? "ENTITY_FADE" : "ENTITY_NO_FOG" : ours.contains("FOG") ? "core/rendertype_lightning" : "LIGHTNING_NO_FOG"), said);
        if (entity) assertTrue(was.has("NO_OVERLAY"), said);
        for (String other : List.of("PER_FACE_LIGHTING", "DISSOLVE", "ALPHA_CUTOUT", "APPLY_TEXTURE_MATRIX")) assertFalse(was.has(other), said);
    }

    // Flywheel's shader turns the normal of a face seen from behind (RenderPassShaders' diffuse factor), the game's does not
    @Test
    void whatFlywheelDrawsIsLitAsFlywheelLightsIt() throws IOException {
        var game = SmokeLights.FLASH;
        var gpu = SmokeLights.onGpu(ntmFlash());
        assertEquals(SmokeLights.GPU_FLASH, gpu);
        var flags = new java.util.HashSet<>(gpu.getShaderDefines().flags());
        assertTrue(flags.remove("TURNED"), flags.toString());
        assertEquals(new java.util.HashSet<>(game.getShaderDefines().flags()), flags, "the rest is the same flash");
        assertEquals(game.getVertexFormatBinding(0), gpu.getVertexFormatBinding(0));
        assertEquals(game.getColorTargetState(), gpu.getColorTargetState());
        assertEquals(game.isCull(), gpu.isCull());
        assertNull(SmokeLights.onGpu(RenderPipelines.LIGHTNING), "what is no light of NTM's stays none");
        assertTrue(text("core/light_over_smoke.vsh").contains("vBack = minecraft_mix_light(Light0_Direction, Light1_Direction, -Normal, Color);"));
        assertTrue(text("core/light_over_smoke.fsh").contains("(gl_FrontFacing ? vColor : vBack)"));
    }

    // a pipeline of the name NTM's flash has: again() goes by the name alone
    private static RenderPipeline ntmFlash() {
        return RenderPipeline.builder().withLocation("pipeline/ntm_weapon_flash_lit").withVertexShader("core/entity").withFragmentShader("core/entity")
                .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(PrimitiveTopology.QUADS).build();
    }

    // what is under the light and what lies over it come from the same smoke the composite laid
    @Test
    void theSmokeIsTheOneThatWasLaid() throws IOException {
        String light = text("core/light_over_smoke.fsh"), composite = text("core/smoke_composite.fsh"), march = text("core/smoke_march.fsh");
        for (String part : List.of("smoke_laid.glsl", "smoke_info.glsl")) {
            assertTrue(light.contains("#moj_import <ntmgunfeel:" + part + ">"), part);
            assertTrue(composite.contains("#moj_import <ntmgunfeel:" + part + ">"), part);
        }
        assertTrue(light.contains("#moj_import <ntmgunfeel:smoke_density.glsl>") && march.contains("#moj_import <ntmgunfeel:smoke_density.glsl>"));
        // the same extinction, word for word
        for (String line : List.of("if (!bricked(g, Clouds[at + 4])) continue;", " <= 0.004) continue;",
                "(p - Anchor.xyz) * 0.9 + vec3(0.0, Screen.z * 0.12, -Screen.z * 0.05)", " * (0.45 + 1.1 * noise) - 0.04)")) {
            assertTrue(march.contains(line), "smoke_march.fsh: " + line);
            assertTrue(light.contains(line), "light_over_smoke.fsh: " + line);
        }
    }

    // dimmed by all the smoke, and given back this share of it, a light is left with what the smoke before it lets through
    @Test
    void theShareLeavesTheSmokeBeforeIt() throws IOException {
        assertTrue(text("core/light_over_smoke.fsh").contains("return exp(-before) * (1.0 - exp(-after)) / all;"));
        for (double before : new double[] {0, 0.01, 0.5, 3, 20}) for (double after : new double[] {0, 0.01, 0.5, 3, 20}) {
            double laid = 1 - Math.exp(-before - after);
            if (laid < 1e-4) continue;
            double share = Math.exp(-before) * (1 - Math.exp(-after)) / laid;
            assertTrue(share >= 0 && share <= 1);
            assertEquals(Math.exp(-before), 1 - laid + laid * share, 1e-12);
        }
    }

    // over a shader pack's picture: the same light with a define more, the hand's by its own projection, the ribbons blended
    @Test
    void overAShaderPack() throws IOException {
        for (RenderPipeline p : SmokeLights.AGAIN.values()) for (boolean held : new boolean[] {false, true}) {
            RenderPipeline over = (held ? SmokeLights.IN_HAND : SmokeLights.OVER_PACK).get(p);
            assertNotNull(over, p.getLocation().toString());
            var flags = new java.util.HashSet<>(p.getShaderDefines().flags());
            flags.add("PACK");
            if (held) flags.add("HELD");
            assertEquals(flags, new java.util.HashSet<>(over.getShaderDefines().flags()));
            assertEquals(p.getColorTargetState(), over.getColorTargetState());
            assertEquals(p.getVertexFormatBinding(0), over.getVertexFormatBinding(0));
            assertEquals(p.isCull(), over.isCull());
        }
        assertEquals(java.util.Set.of("PACK", "SOLID"), new java.util.HashSet<>(SmokeLights.RIBBONS.getShaderDefines().flags()));
        assertEquals(BlendFunction.TRANSLUCENT, SmokeLights.RIBBONS.getColorTargetState().blendFunction().orElseThrow());
        assertEquals(DefaultVertexFormat.POSITION_COLOR, SmokeLights.RIBBONS.getVertexFormatBinding(0));
        // where the hand is no smoke is laid, and no light is given back: one bound in both
        String hand = "const float HAND = 0.43;";
        assertTrue(text("core/light_over_smoke.fsh").contains(hand) && text("core/smoke_composite.fsh").contains(hand));
        assertTrue(calls("acup/gunfeel/RibbonPasses26", null).contains("SmokeLights.ribbons"));
    }

    // a ribbon is in the frame under all the smoke; blended again it is as if laid between the smoke before it and behind it
    @Test
    void aRibbonLiesOverTheSmokeBehindIt() throws IOException {
        assertTrue(text("core/light_over_smoke.fsh").contains("light.a * laid * share / ((1.0 - laid) * (1.0 - light.a) + laid)"));
        double ribbon = 0.9, world = 0.2, cloud = 0.5;
        for (double cover : new double[] {0.1, 0.5, 1}) for (double front : new double[] {0, 0.4}) for (double back : new double[] {0.1, 0.3, 0.7, 1}) {
            double laid = 1 - (1 - front) * (1 - back), share = (1 - front) * back / laid;
            double frame = (ribbon * cover + world * (1 - cover)) * (1 - laid) + cloud * laid;
            double over = cover * laid * share / ((1 - laid) * (1 - cover) + laid);
            double got = frame * (1 - over) + ribbon * over;
            double behind = world * (1 - back) + cloud * back;
            double right = (ribbon * cover + behind * (1 - cover)) * (1 - front) + cloud * front;
            String at = cover + " " + front + " " + back;
            // exact for an opaque ribbon and before a dense cloud
            assertEquals(right, got, cover == 1 || front == 0 && back == 1 ? 1e-12 : 0.05, at);
            assertTrue(Math.abs(right - got) <= Math.abs(right - frame) + 1e-12, "nearer than without it: " + at);
        }
    }

    @Test
    void theyComeRightAfterTheSmoke() throws IOException {
        var lay = calls("acup/gunfeel/smoke/client/SmokeRender", "marchAndLay");
        int lights = lay.indexOf("SmokeLights.lay");
        assertTrue(lights >= 0 && lights < lay.indexOf("RenderPort26.rotate"), "before the frame's smoke info is let go");
        assertTrue(calls("acup/gunfeel/smoke/client/SmokeRender", "lay").contains("SmokeLights.drop"), "a frame's lights are not kept past it");
        for (String at : new String[] {"afterWeather", "afterLevel"})
            assertTrue(calls("acup/gunfeel/smoke/client/SmokeRender", at).contains("SmokeRender.lay"), at);
        var submit = calls("acup/gunfeel/mixin/mc/MixinSubmitNodeCollection", "gunfeel$mesh");
        assertTrue(submit.indexOf("NtmMeshHits.wrap") < submit.indexOf("SmokeLights.wrap"));
        assertTrue(calls("acup/gunfeel/GunFeelMod", null).contains("SmokeLights.register"));
    }

    // a pack's shadow map draws the lights too, by the sun's view, and a frame may end with no smoke laid
    @Test
    void whatWasNotLaidIsNotDrawnWithTheNextLights() {
        var kept = new SmokeLights.Kept(null, SmokeLights.AGAIN.values().stream().filter(p -> p.getVertexFormatBinding(0) == DefaultVertexFormat.POSITION_COLOR).findFirst().orElseThrow());
        try (var bytes = kept.bytes) {
            for (int frame = 0; frame < 3; frame++) {
                for (int i = 0; i < 4 * (3 - frame); i++) kept.written().addVertex(-7F, i, 0F).setColor(1, 2, 3, 4);
                kept.drop();
            }
            // broken off within a vertex
            kept.written().addVertex(-8F, 0F, 0F);
            kept.drop();
            for (int i = 0; i < 4; i++) kept.written().addVertex(5F, i, 0F).setColor(1, 2, 3, 4);
            try (var mesh = Objects.requireNonNull(kept.written().build())) {
                var data = mesh.vertexBuffer();
                assertEquals(4, mesh.drawState().vertexCount());
                assertEquals(4 * DefaultVertexFormat.POSITION_COLOR.getVertexSize(), data.remaining(), "of this frame alone");
                assertEquals(5F, data.getFloat(data.position()));
            }
        }
    }
}
