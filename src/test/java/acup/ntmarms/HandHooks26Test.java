package acup.ntmarms;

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
        try (var in = NtmArms.class.getResourceAsStream("/acup/ntmarms/" + type + ".class")) {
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
        List<String> end = calls("mixin/MixinItemRenderWeaponBase", "ntmarms$end");
        int placed = end.indexOf("PistolHold.placed");
        assertTrue(placed >= 0 && placed < end.indexOf("return"), end.toString());
    }

    // a new shot's time is noticed as the frame begins, in first person or not
    @Test
    void theShotsAreWatchedEveryFrame() throws Exception {
        ClassNode n = new ClassNode();
        try (var in = NtmArms.class.getResourceAsStream("/acup/ntmarms/NtmArms.class")) {
            new ClassReader(in).accept(n, 0);
        }
        List<String> frame = new ArrayList<>();
        for (MethodNode m : n.methods) {
            List<String> of = calls("NtmArms", m.name);
            if (of.contains("Config.poll")) frame.addAll(of);
        }
        assertTrue(frame.contains("ShotWatch.frame"), frame.toString());
        List<String> drawn = calls("NtmArms", "checkShot");
        int age = drawn.indexOf("ShotWatch.age");
        assertTrue(age >= 0 && age < drawn.indexOf("ModelRecoil.shot"), drawn.toString());
    }

    // before the new gun's shot is asked for, or its first kick would be lost
    @Test
    void theLastGunsKicksGoBeforeTheNewOnesShot() throws Exception {
        List<String> drawn = calls("NtmArms", "checkShot");
        int gun = drawn.indexOf("ModelRecoil.gun");
        assertTrue(gun >= 0 && gun < drawn.indexOf("ShotWatch.age"), drawn.toString());
    }

    // NTM's collector of the left hand says the frame is mirrored
    @Test
    void theSwayKnowsTheHand() throws Exception {
        assertTrue(calls("WeaponSway", "apply").contains("WeaponSwayMath$Turn.forHand"));
    }
}
