package acup.ntmarms.compat;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

// Flywheel's muzzle flashes over the smoke (GPU_FLASHES) off, with NTM's classes for them perhaps not there: the smoke's
// lights and the water ask nothing of GpuFlashes, whose code names those classes.
class GpuFlashesSwitchTest {
    private static final String FLASHES = "acup/ntmarms/smoke/client/GpuFlashes";

    @Test
    void noOneCallsItWithTheSystemOff() {
        int calls = 0;
        for (String c : List.of("smoke/client/SmokeLights", "smoke/client/SmokeRender", "water/WaterFx", "water/WaterSurface")) {
            ClassNode node = HbmMixinPlugin.read(getClass().getClassLoader(), "acup/ntmarms/" + c);
            assertNotNull(node, c);
            for (MethodNode m : node.methods) {
                boolean asked = false;
                for (AbstractInsnNode i : m.instructions) {
                    if (i instanceof FieldInsnNode f && f.name.equals("GPU_FLASHES")) asked = true;
                    if (!(i instanceof MethodInsnNode call) || !call.owner.equals(FLASHES)) continue;
                    calls++;
                    assertTrue(asked, c + "." + m.name + " calls GpuFlashes." + call.name + " before the switch");
                }
            }
        }
        assertEquals(2, calls);
    }

    @Test
    void itGoesOffAlone() {
        assertEquals(List.of(Feature.GPU_FLASHES), java.util.Arrays.stream(Feature.values())
                .filter(f -> f.mixins.contains("MixinGpuFlash") || f.mixins.contains("MixinItemVisualFlash") || f.classes.contains("GpuFlashes")).toList());
        Feature.GPU_FLASHES.set(false);
        try {
            assertFalse(Feature.GPU_FLASHES.on());
            assertTrue(Feature.CORE.on() && Feature.TRACERS.on());
        } finally {
            Feature.GPU_FLASHES.set(true);
        }
    }
}
