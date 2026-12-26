package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;

// The cubes stand in for NTM's fire and for no other: a body burns with them by NTM's flames alone, and the game's own
// fire on an entity is neither asked about nor hidden
class NtmFireOnlyTest {
    private static ClassNode read(String name) throws IOException {
        ClassNode n = new ClassNode();
        try (InputStream in = NtmFireOnlyTest.class.getClassLoader().getResourceAsStream("acup/gunfeel/fire/" + name + ".class")) {
            new ClassReader(in).accept(n, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        return n;
    }

    @Test
    void aBodyBurnsWithCubesByNtmsFlamesAlone() throws IOException {
        Set<String> lit = new TreeSet<>();
        for (var m : read("VoxelFire").methods) {
            boolean burning = false;
            for (var i : m.instructions) {
                if (i instanceof FieldInsnNode f && f.getOpcode() == Opcodes.GETSTATIC) burning = f.name.equals("BURNING");
                if (burning && i instanceof MethodInsnNode c && c.name.equals("put")) lit.add(m.name);
            }
        }
        assertEquals(Set.of("serverFlame"), lit);
    }

    @Test
    void theGamesOwnFireIsNotAskedAbout() throws IOException {
        Set<String> asked = new TreeSet<>();
        for (String c : new String[] {"VoxelFire", "VoxelFire$Burn", "FireStream", "FireStreamClient", "FireBlockLight", "FireFlywheelLight", "FireLdl", "FireLdlBehavior"})
            for (var m : read(c).methods) for (var i : m.instructions)
                if (i instanceof MethodInsnNode k && Set.of("isOnFire", "displayFireAnimation", "getRemainingFireTicks").contains(k.name)) asked.add(c + "." + m.name);
        assertEquals(Set.of(), asked);
    }

    @Test
    void noMixinHidesIt() throws IOException {
        for (String config : new String[] {"ntmgunfeel.mixins.json", "ntmgunfeel-de-alpha.mixins.json"})
            try (InputStream in = NtmFireOnlyTest.class.getClassLoader().getResourceAsStream(config)) {
                if (in != null) assertFalse(new String(in.readAllBytes(), StandardCharsets.UTF_8).contains("EntityFireLook"), config);
            }
    }
}
