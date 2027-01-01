package acup.ntmarms.gl54;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import java.io.InputStream;
import java.util.ArrayList;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.util.Printer;

/** A class of the mod as it is compiled, for the tests that hold what an adapter of 26.2 calls in the game. */
final class CompiledCalls {
    private CompiledCalls() {
    }

    // as AmmoShelfReads26Test: the class read, a method's code without the loads of its arguments
    static ClassNode node(Class<?> type) throws Exception {
        try (InputStream in = type.getResourceAsStream("/" + type.getName().replace('.', '/') + ".class")) {
            assertNotNull(in);
            ClassNode n = new ClassNode();
            new ClassReader(in.readAllBytes()).accept(n, 0);
            return n;
        }
    }

    static List<String> code(MethodNode m) {
        List<String> out = new ArrayList<>();
        for (AbstractInsnNode i : m.instructions) {
            if (i instanceof MethodInsnNode x) out.add(x.owner + "." + x.name + x.desc);
            else if (i instanceof FieldInsnNode x) out.add(x.owner + "." + x.name + ":" + x.desc);
            else if (i instanceof LdcInsnNode x) out.add("ldc " + x.cst);
            else if (i instanceof InvokeDynamicInsnNode x) out.add("indy " + x.name + " " + java.util.Arrays.toString(x.bsmArgs));
            else if (i instanceof JumpInsnNode) out.add(Printer.OPCODES[i.getOpcode()]);
            else if (i instanceof TypeInsnNode x) out.add(Printer.OPCODES[i.getOpcode()] + " " + x.desc);
            else if (i instanceof InsnNode || i instanceof IntInsnNode) out.add(Printer.OPCODES[i.getOpcode()]);
        }
        return out;
    }

    static MethodNode own(ClassNode n, String name) {
        return n.methods.stream().filter(m -> m.name.equals(name) && (m.access & Opcodes.ACC_SYNTHETIC) == 0
                && (m.access & Opcodes.ACC_BRIDGE) == 0).findFirst().orElseThrow();
    }

    static MethodNode desc(ClassNode n, String name, String desc) {
        return n.methods.stream().filter(m -> m.name.equals(name) && m.desc.equals(desc)).findFirst().orElseThrow(() -> new AssertionError(name + desc + " gone"));
    }
}
