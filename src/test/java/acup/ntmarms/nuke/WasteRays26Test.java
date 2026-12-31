package acup.ntmarms.nuke;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

// The wasteland pass's rays in the game (WasteRays.select): WasteRaysBase.waste, whose chunks are the ones that are
// there now (ChunkSource.getChunkNow loads none, makes none and waits for none). WasteEdgeTest: what it reads and lays
class WasteRays26Test {
    @Test
    void thePassAsksForTheChunksThatAreThere() throws Exception {
        ClassNode n = new ClassNode();
        try (var in = WasteRays.class.getResourceAsStream("WasteRays.class")) {
            new ClassReader(in).accept(n, 0);
        }
        MethodNode select = n.methods.stream().filter(m -> m.name.equals("select") && m.desc.endsWith("Ljava/util/Set;") && (m.access & Opcodes.ACC_BRIDGE) == 0).findFirst().orElseThrow();
        Set<String> calls = calls(n, select, new HashSet<>());
        assertTrue(calls.contains("WasteRaysBase.waste"), calls::toString);
        assertTrue(calls.contains("ChunkSource.getChunkNow"), calls::toString);
        for (String other : List.of("WasteRaysBase.rays", "ChunkSource.getChunk", "Level.getChunk", "Level.hasChunk")) assertTrue(!calls.contains(other), other);
        assertEquals(1, n.methods.stream().filter(m -> m.name.equals("<init>")).count(), "no pass without its edge");
    }

    // what a method calls, its lambdas with it, "Owner.name"
    private static Set<String> calls(ClassNode n, MethodNode m, Set<String> out) {
        for (AbstractInsnNode i : m.instructions) {
            if (i instanceof MethodInsnNode x) out.add(x.owner.substring(x.owner.lastIndexOf('/') + 1) + "." + x.name);
            if (i instanceof InvokeDynamicInsnNode d) for (Object a : d.bsmArgs)
                if (a instanceof org.objectweb.asm.Handle h && h.getOwner().equals(n.name))
                    calls(n, n.methods.stream().filter(q -> q.name.equals(h.getName()) && q.desc.equals(h.getDesc())).findFirst().orElseThrow(), out);
        }
        return out;
    }
}
