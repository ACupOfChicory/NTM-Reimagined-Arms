package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

// The hitbox of worn armour needs the texture a piece is drawn with: without it the empty cubes (a helmet's hat, a
// sleeve's lower half) are taken as well. The consumer does not tell it when Iris gives out buffers of its own or a trim
// wraps the game's, so the layer tells it: every draw of vanilla's armour layer goes through MixinWornArmourDraws.
class WornArmourDrawsTest {
    private static final String LAYER = "net/minecraft/client/renderer/entity/layers/HumanoidArmorLayer",
            MIXIN = "acup/gunfeel/mixin/mc/MixinWornArmourDraws";

    private static ClassNode node(String name) throws IOException {
        try (InputStream in = WornArmourDrawsTest.class.getClassLoader().getResourceAsStream(name + ".class")) {
            if (in == null) throw new IOException("no class " + name);
            ClassNode n = new ClassNode();
            new ClassReader(in).accept(n, ClassReader.SKIP_FRAMES);
            return n;
        }
    }

    private static boolean calls(MethodNode m, String name) {
        for (var i : m.instructions) if (i instanceof MethodInsnNode call && call.name.equals(name)) return true;
        return false;
    }

    @Test
    void everyDrawOfTheArmourLayerIsNamedByTheLayer() throws IOException {
        Set<String> draws = new TreeSet<>(), wrapped = new TreeSet<>();
        for (MethodNode m : node(LAYER).methods) if (calls(m, "getBuffer")) draws.add(m.name + m.desc);
        for (MethodNode m : node(MIXIN).methods) {
            if (m.visibleAnnotations == null) continue;
            for (var a : m.visibleAnnotations) if (a.desc.endsWith("/WrapMethod;")) {
                Object method = a.values.get(a.values.indexOf("method") + 1);
                for (Object one : (java.util.List<?>) method) wrapped.add((String) one);
                assertTrue(calls(m, "armor"), m.name + " tells NtmMeshHits nothing");
                // the wrapped method's arguments, then its Operation
                Type[] of = Type.getArgumentTypes(((String) ((java.util.List<?>) method).getFirst()).replaceFirst("^[^(]*", "")), has = Type.getArgumentTypes(m.desc);
                assertEquals(of.length + 1, has.length, m.name);
                for (int i = 0; i < of.length; i++) assertEquals(of[i], has[i], m.name + " argument " + i);
            }
        }
        assertEquals(3, draws.size(), draws.toString());
        assertEquals(draws, wrapped);
    }

    @Test
    void theMixinIsOnAndItsTextureIsUsed() throws IOException {
        String config = Files.readString(Path.of(System.getProperty("ntmgunfeel.root")).resolve("versions/1.21.1-de/src/main/resources/ntmgunfeel-de-delta.mixins.json"));
        assertTrue(config.contains("\"mc.MixinWornArmourDraws\""), "not in the config");
        assertTrue(ClientClasses.calls("acup/gunfeel/NtmMeshHits").stream().anyMatch(c -> c.startsWith("LayerParts.texture(")));
    }

    @Test
    void aPieceOnAForeignBufferHasTheLayersTexture() {
        assertEquals("iron", LayerParts.texture(null, false, "iron", null));
        assertEquals("iron", LayerParts.texture(null, false, "iron", "around"));
        assertEquals("type", LayerParts.texture("type", false, "iron", "around"));
        // as it was for all the rest
        assertEquals("skin", LayerParts.texture(null, true, "skin", "around"));
        assertNull(LayerParts.texture(null, true, null, "around"));
        assertEquals("around", LayerParts.texture(null, false, null, "around"));
    }
}
