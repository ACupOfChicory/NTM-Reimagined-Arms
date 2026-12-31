package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodNode;

// NTM's receiver has its base damage in two places, its own field and the world's data. MixinReceiver goes into both, or
// a gun line's dmg= does nothing and nothing says so.
class ReceiverDamage26Test {
    private static final String RECEIVER = "com/hbm/items/weapon/sedna/Receiver";

    private static ClassNode read(String name) throws IOException {
        ClassNode n = new ClassNode();
        try (var in = ReceiverDamage26Test.class.getClassLoader().getResourceAsStream(name + ".class")) {
            new ClassReader(in).accept(n, 0);
        }
        return n;
    }

    private static Set<String> readers(ClassNode in, String owner, String field) {
        Set<String> out = new TreeSet<>();
        for (MethodNode m : in.methods) for (AbstractInsnNode i : m.instructions)
            if (!m.name.equals("<init>") && i.getOpcode() == Opcodes.GETFIELD && i instanceof FieldInsnNode f && f.owner.equals(owner) && f.name.equals(field)) out.add(m.name);
        return out;
    }

    private static void methods(AnnotationNode a, Set<String> out) {
        for (int i = 0; i + 1 < a.values.size(); i += 2)
            if (a.values.get(i).equals("method")) ((List<?>) a.values.get(i + 1)).forEach(m -> out.add(m.toString()));
    }

    @Test
    void everyPlaceOfTheBaseDamageIsTheBalances() throws IOException {
        ClassNode receiver = read(RECEIVER);
        assertEquals(Set.of("getBaseDamage"), readers(receiver, RECEIVER, "configuredDamage"));
        Set<String> damage = new TreeSet<>();
        for (MethodNode m : read("acup/ntmarms/mixin/MixinReceiver").methods) {
            if (!m.desc.equals("(F)F")) continue;
            for (List<AnnotationNode> l : java.util.Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) if (l != null)
                for (AnnotationNode a : l) if (a.values != null) methods(a, damage);
        }
        assertTrue(damage.containsAll(Set.of("getBaseDamage", "resolve")), damage.toString());
    }
}
