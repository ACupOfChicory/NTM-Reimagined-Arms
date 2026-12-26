package acup.gunfeel.smoke.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;

/** NTM DE's lights drawn once more over the smoke on 1.21.1: the same lights, by the root's shader. */
class SmokeLightsTest {
    private static ClassNode node(String cls) throws IOException {
        ClassNode n = new ClassNode();
        try (var in = SmokeLightsTest.class.getResourceAsStream("/" + cls + ".class")) {
            new ClassReader(Objects.requireNonNull(in, cls)).accept(n, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        return n;
    }

    private static String text(String path) throws IOException {
        try (var in = SmokeLightsTest.class.getResourceAsStream("/assets/ntmgunfeel/shaders/" + path)) {
            return new String(Objects.requireNonNull(in, path).readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static List<String> calls(String cls, String method) throws IOException {
        List<String> out = new ArrayList<>();
        for (var m : node(cls).methods) if (m.name.equals(method)) for (var i : m.instructions)
            if (i instanceof MethodInsnNode c) out.add(c.owner.substring(c.owner.lastIndexOf('/') + 1) + "." + c.name);
        return out;
    }

    // how NTM DE makes a pipeline, read from its code: its strings and the constants it takes
    private static final class Made {
        final List<String> says = new ArrayList<>();
        Boolean cull, depth;
    }

    private static Map<String, Made> ntm() throws IOException {
        Map<String, Made> out = new HashMap<>();
        for (String cls : List.of("BeamRenderTypes", "ParticleRenderTypes", "WeaponRenderTypes")) {
            ClassNode n = node("com/hbm/client/render/" + cls);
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
            else if (c.owner.equals(n.name) && c.desc.equals("(Ljava/lang/String;Z)Lcom/hbm/backport/client/rendertype/RenderPipeline;")) {
                Boolean given = flag(i.getPrevious(), param);
                for (var j : code(n, c.name)) read(n, j, made, given);
            }
        }
    }

    private static Boolean flag(AbstractInsnNode i, Boolean param) {
        return i.getOpcode() == Opcodes.ILOAD ? param : i.getOpcode() == Opcodes.ICONST_1 ? Boolean.TRUE : i.getOpcode() == Opcodes.ICONST_0 ? Boolean.FALSE : null;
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
        assertTrue(n >= 8, "found only " + n);
    }

    @Test
    void eachIsNtmsOwnLight() throws IOException {
        var theirs = ntm();
        for (var e : SmokeLights.AGAIN.entrySet()) {
            Made was = theirs.get(e.getKey());
            assertNotNull(was, e.getKey() + " is not among NTM DE's pipelines");
            String said = e.getKey() + ": " + was.says;
            int how = e.getValue();
            boolean entity = was.says.contains("NEW_ENTITY");
            assertTrue(entity || was.says.contains("POSITION_COLOR"), said);
            // added to the frame, and no depth: else this pass is wrong for it
            assertTrue(was.says.contains("QUADS") && was.says.contains("LIGHTNING"), said);
            assertEquals(Boolean.FALSE, was.depth, said);
            assertEquals(was.cull, (how & SmokeLights.CULL) != 0, said);
            assertEquals(entity, (how & SmokeLights.TEXTURED) != 0, said);
            assertEquals(entity && !was.says.contains("EMISSIVE"), (how & SmokeLights.LIGHTMAP) != 0, said);
            assertEquals(entity && !was.says.contains("NO_CARDINAL_LIGHTING"), (how & SmokeLights.SIDED) != 0, said);
            assertEquals(!was.says.contains("MATRICES_NO_FOG_SNIPPET"), (how & SmokeLights.FOG) != 0, said);
            if (entity) assertTrue(was.says.contains("NO_OVERLAY"), said);
            for (String other : List.of("ALPHA_CUTOUT", "APPLY_TEXTURE_MATRIX", "DISCARD_ZERO_ALPHA")) assertFalse(was.says.contains(other), said);
        }
    }

    // every file of 26.2's the shader asks for is put in, and what it calls from it is there
    @Test
    void theShadersImportsArePutIn() throws IOException {
        StringBuilder in = new StringBuilder();
        for (String path : List.of("core/light_over_smoke.vsh", "core/light_over_smoke.fsh")) {
            var m = Pattern.compile("#moj_import <(minecraft:[^>]+)>").matcher(text(path));
            while (m.find()) if (!m.group(1).equals("minecraft:projection.glsl")) {
                assertTrue(SmokeLights.IMPORTS.containsKey(m.group(1)), path + ": " + m.group(1));
                in.append(SmokeLights.IMPORTS.get(m.group(1)));
            }
        }
        for (String name : List.of("ModelViewMat", "ColorModulator", "fog_spherical_distance(", "fog_cylindrical_distance(", "total_fog_value(",
                "minecraft_mix_light(", "Light0_Direction", "sample_lightmap(")) assertTrue(in.indexOf(name) >= 0, name);
        assertEquals("TEXTURED LIGHTMAP FOG SIDED", SmokeLights.defines(SmokeLights.AGAIN.get("minecraft:pipeline/ntm_weapon_flash_lit")));
        assertEquals("FOG", SmokeLights.defines(SmokeLights.FOG | SmokeLights.CULL));
        assertEquals(null, SmokeLights.defines(0));
        // over a shader pack's picture
        assertEquals("FOG PACK HELD", SmokeLights.defines(SmokeLights.FOG | SmokeLights.CULL | SmokeLights.PACK | SmokeLights.HELD));
        assertEquals("PACK SOLID", SmokeLights.defines(SmokeLights.PACK | SmokeLights.SOLID));
        assertTrue(calls("acup/gunfeel/RenderPort1211", "drawQueued").contains("SmokeLights.ribbons"));
    }

    @Test
    void theyComeRightAfterTheSmoke() throws IOException {
        var lay = calls("acup/gunfeel/smoke/client/SmokeRender", "marchAndLay");
        int lights = lay.indexOf("SmokeLights.lay");
        assertTrue(lights >= 0 && lights < lay.indexOf("RenderPort1211.rotate"), "before the frame's smoke info is let go");
        assertTrue(calls("acup/gunfeel/smoke/client/SmokeRender", "lay").contains("SmokeLights.drop"), "a frame's lights are not kept past it");
        for (String at : new String[] {"afterWeather", "afterLevel"})
            assertTrue(calls("acup/gunfeel/smoke/client/SmokeRender", at).contains("SmokeRender.lay"), at);
        var submit = calls("acup/gunfeel/mixin/MixinBackportGeometryHits", "gunfeel$geometry");
        assertTrue(submit.indexOf("NtmMeshHits.wrap") >= 0 && submit.indexOf("NtmMeshHits.wrap") < submit.indexOf("SmokeLights.wrap"));
        assertTrue(calls("acup/gunfeel/GunFeelMod", "<init>").contains("SmokeLights.register"));
    }

    // a pack's shadow map draws the lights too, by the sun's view, and a frame may end with no smoke laid
    @Test
    void whatWasNotLaidIsNotDrawnWithTheNextLights() {
        var kept = new SmokeLights.Kept(null, 0);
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
