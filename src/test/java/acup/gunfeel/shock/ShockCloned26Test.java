package acup.gunfeel.shock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

// A respawn's event gives ShockServer the dead player's old body and that it died (ShockForgetTest: why by the old one)
class ShockCloned26Test {
    private static List<List<String>> methods(Class<?> type) throws Exception {
        ClassNode n = new ClassNode();
        try (var in = type.getResourceAsStream(type.getSimpleName() + ".class")) {
            new ClassReader(in).accept(n, 0);
        }
        List<List<String>> out = new ArrayList<>();
        for (var m : n.methods) {
            List<String> calls = new ArrayList<>(List.of(m.name));
            for (AbstractInsnNode i : m.instructions) if (i instanceof MethodInsnNode x) calls.add(x.owner.substring(x.owner.lastIndexOf('/') + 1) + "." + x.name);
            out.add(calls);
        }
        return out;
    }

    @Test
    void theOldBodyIsForgotten() throws Exception {
        List<String> listener = methods(ShockAmmo.class).stream().filter(c -> c.contains("ShockServer.cloned")).findFirst().orElseThrow();
        assertEquals(List.of("PlayerEvent$Clone.getEntity", "PlayerEvent$Clone.getOriginal", "PlayerEvent$Clone.isWasDeath", "ShockServer.cloned"), listener.subList(1, 5));
        List<String> cloned = methods(ShockServer.class).stream().filter(c -> c.getFirst().equals("cloned")).findFirst().orElseThrow();
        assertTrue(cloned.contains("ShockStates.forget"), cloned::toString);
    }
}
