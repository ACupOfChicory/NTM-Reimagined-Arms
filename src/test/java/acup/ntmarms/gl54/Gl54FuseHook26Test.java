package acup.ntmarms.gl54;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

// NTM's impact of a bullet asks the grenade's range fuse before anything counts the hit (what it answers: core's Gl54FuseStepTest)
class Gl54FuseHook26Test {
    @Test
    void theFuseIsAskedBeforeTheImpact() throws Exception {
        ClassNode mixin = new ClassNode();
        try (var in = Gl54Grenade.class.getResourceAsStream("/acup/ntmarms/mixin/MixinWaterImpact.class")) {
            new ClassReader(in).accept(mixin, 0);
        }
        List<String> calls = new ArrayList<>();
        for (var m : mixin.methods) if (m.name.equals("ntmarms$water")) for (var i : m.instructions)
            if (i instanceof MethodInsnNode c) calls.add(c.owner.substring(c.owner.lastIndexOf('/') + 1) + "." + c.name);
        assertEquals(List.of("Gl54Grenade.burstBefore", "WaterImpact.impact"), calls);
    }
}
