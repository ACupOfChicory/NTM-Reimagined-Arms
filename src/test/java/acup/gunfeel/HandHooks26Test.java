package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

// The order the gun's drawing asks core in, read from the mod's compiled classes: what core answers is tested in core.
class HandHooks26Test {
    // the calls of a method in their order as "Class.method", each return as "return"
    static List<String> calls(String type, String method) throws Exception {
        ClassNode n = new ClassNode();
        try (var in = GunFeel.class.getResourceAsStream("/acup/gunfeel/" + type + ".class")) {
            new ClassReader(in).accept(n, 0);
        }
        List<String> out = new ArrayList<>();
        for (MethodNode m : n.methods) if (m.name.equals(method)) for (var i : m.instructions) {
            if (i instanceof MethodInsnNode c) out.add(c.owner.substring(c.owner.lastIndexOf('/') + 1) + "." + c.name);
            else if (i.getOpcode() == Opcodes.RETURN) out.add("return");
        }
        return out;
    }

    // the pass that only reads the rest pose ends at the first return
    @Test
    void theRestPosesPassMeasuresThePistol() throws Exception {
        List<String> end = calls("mixin/MixinItemRenderWeaponBase", "gunfeel$end");
        int placed = end.indexOf("PistolHold.placed");
        assertTrue(placed >= 0 && placed < end.indexOf("return"), end.toString());
    }
}
