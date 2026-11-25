package acup.gunfeel.gas;

import static acup.gunfeel.gas.GasPoisonReads26Test.accesses;
import static acup.gunfeel.gas.GasPoisonReads26Test.node;
import static acup.gunfeel.gas.GasStirReads26Test.SL;
import static acup.gunfeel.gas.GasStirReads26Test.V;
import static acup.gunfeel.gas.GasStirReads26Test.method;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.management.ManagementFactory;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.MethodNode;

import acup.gunfeel.smoke.SmokeHole;
import acup.gunfeel.smoke.SmokeHoleBase;
import acup.gunfeel.smoke.SmokeSight;
import acup.gunfeel.smoke.SmokeSightBase;
import net.minecraft.world.phys.Vec3;

// 26.2's SmokeHole and SmokeSight: facades of core's with the old descriptors (MixinExplosionContext, GasSetup and
// MixinSmokeSight call them), reading the game as before and making nothing
class SmokeHoleSightReads26Test {
    static final String X = "net/minecraft/world/phys/Vec3.x:D", Y = "net/minecraft/world/phys/Vec3.y:D", Z = "net/minecraft/world/phys/Vec3.z:D";

    @Test
    void theFacadesKeepTheirDescriptors() throws Exception {
        assertTrue(SmokeHoleBase.class.isAssignableFrom(SmokeHole.class));
        assertTrue(SmokeSightBase.class.isAssignableFrom(SmokeSight.class));
        MethodNode blast = method(node(SmokeHole.class), "blast", "(" + SL + V + "F)V");
        assertEquals(List.of(X, Y, Z, "acup/gunfeel/smoke/SmokeHole.blast(Ljava/lang/Object;DDDF)V"), accesses(blast));
        MethodNode hides = method(node(SmokeSight.class), "hides", "(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/Entity;D)Z");
        boolean hook = false;
        for (AnnotationNode a : hides.visibleAnnotations == null ? List.<AnnotationNode>of() : hides.visibleAnnotations) hook |= a.desc.equals("Lacup/gunfeel/host/Hook;");
        for (AnnotationNode a : hides.invisibleAnnotations == null ? List.<AnnotationNode>of() : hides.invisibleAnnotations) hook |= a.desc.equals("Lacup/gunfeel/host/Hook;");
        assertTrue(hook, "@Hook(SMOKE_SIGHT) on hides");
        System.out.println("sight reads: " + accesses(hides));
        assertEquals(List.of("net/minecraft/world/entity/LivingEntity.level()Lnet/minecraft/world/level/Level;",
                "net/minecraft/world/entity/LivingEntity.getX()D", "net/minecraft/world/entity/LivingEntity.getEyeY()D",
                "net/minecraft/world/entity/LivingEntity.getZ()D", "net/minecraft/world/entity/Entity.getX()D",
                "net/minecraft/world/entity/Entity.getZ()D",
                "acup/gunfeel/smoke/SmokeSight.hides(Ljava/lang/Object;DDDDDD)Z"), accesses(hides));
        // only a mob in a server level: instanceof Mob, then ServerLevel, as the old hides
        List<String> types = new java.util.ArrayList<>();
        for (AbstractInsnNode i : hides.instructions) if (i.getOpcode() == Opcodes.INSTANCEOF) types.add(((org.objectweb.asm.tree.TypeInsnNode) i).desc);
        assertEquals(List.of("net/minecraft/world/entity/Mob", "net/minecraft/server/level/ServerLevel"), types);
        // the target's eye height (the third argument) is the y of its eyes: dload 2 between getX and getZ of the target
        int dload = 0;
        for (AbstractInsnNode i : hides.instructions) if (i.getOpcode() == Opcodes.DLOAD && ((org.objectweb.asm.tree.VarInsnNode) i).var == 2) dload++;
        assertEquals(1, dload, "eyeHeight read once");
        // neither facade makes anything (the old hides made two Vec3 past the switch)
        for (MethodNode m : new MethodNode[]{blast, hides}) for (AbstractInsnNode i : m.instructions) assertTrue(i.getOpcode() != Opcodes.NEW, m.name + " news");
    }

    static long allocated() {
        return ((com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean()).getCurrentThreadAllocatedBytes();
    }

    // what the old hides made per call past the switch: two Vec3
    @Test
    void theOldSightsTwoVec3() {
        Vec3[] keep = new Vec3[8000];
        long least = Long.MAX_VALUE;
        for (int round = 0; round < 5; round++) {
            long before = allocated();
            for (int i = 0; i < keep.length; i += 2) {
                keep[i] = new Vec3(i, 2, 3);
                keep[i + 1] = new Vec3(4, i, 6);
            }
            least = Math.min(least, (allocated() - before) / (keep.length / 2));
        }
        System.out.println("bytes two Vec3: " + least);
        assertTrue(least >= 32 && least <= 96, "bytes two Vec3 " + least);
    }
}
