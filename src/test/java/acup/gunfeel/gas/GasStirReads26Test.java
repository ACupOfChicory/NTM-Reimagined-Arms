package acup.gunfeel.gas;

import static acup.gunfeel.gas.GasPoisonReads26Test.accesses;
import static acup.gunfeel.gas.GasPoisonReads26Test.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.management.ManagementFactory;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodNode;

import acup.gunfeel.smoke.SmokeClouds;

// G4 on 26.2: GasStir and GasGrenades keep their callers' methods, read the game as before (javap of main b9e37b6),
// and GasPoison.Reads.stir is the old call of the smoke
class GasStirReads26Test {
    static MethodNode method(ClassNode n, String name, String desc) {
        return n.methods.stream().filter(m -> m.name.equals(name) && m.desc.equals(desc)).findFirst().orElseThrow(() -> new AssertionError(name + desc));
    }

    static final String SL = "Lnet/minecraft/server/level/ServerLevel;", V = "Lnet/minecraft/world/phys/Vec3;";

    // MixinBulletServer, MixinExplosionContext, GasSetup, Gl54Grenade, GasStand
    @Test
    void theCallersKeepTheirMethods() throws Exception {
        ClassNode stir = node(GasStir.class), grenades = node(GasGrenades.class);
        for (String m : List.of("bullet(" + SL + V + V + ")V", "blast(" + SL + V + "F)V")) {
            MethodNode x = method(stir, m.substring(0, m.indexOf('(')), m.substring(m.indexOf('(')));
            assertTrue((x.access & Opcodes.ACC_PUBLIC) != 0 && (x.access & Opcodes.ACC_STATIC) != 0, m);
        }
        for (String m : List.of("burst(" + SL + "Lcom/hbm/entity/projectile/EntityBulletBaseMK4;Lnet/minecraft/world/phys/HitResult;)Z",
                "spawn(" + SL + "Lacup/gunfeel/smoke/SmokeKind;" + V + V + ")I")) {
            MethodNode x = method(grenades, m.substring(0, m.indexOf('(')), m.substring(m.indexOf('(')));
            assertTrue((x.access & Opcodes.ACC_PUBLIC) != 0 && (x.access & Opcodes.ACC_STATIC) != 0, m);
        }
        assertEquals("acup/gunfeel/gas/GasStirBase", stir.superName);
        assertEquals("acup/gunfeel/gas/GasGrenadesBase", grenades.superName);
        // cloudOf, enabled and the numbers: the base's, reached through the old names (javac resolves them there)
        assertEquals(GasStirBase.KEY, GasStir.KEY);
        assertEquals(0.80F, GasStir.LINE_KEEP);
        assertEquals(16F, GasStir.BLAST_REACH_MAX);
    }

    // the old blast: Math.min(FF)F of 16f and reach * 2f, the float handed to the Stir as a double (f2d)
    @Test
    void theBlastsReachIsTheOldFloat() throws Exception {
        MethodNode m = method(node(GasStirBase.class), "blast", "(Ljava/lang/Object;DDDFLjava/util/function/BooleanSupplier;Lacup/gunfeel/host/GasGround;)V");
        assertEquals(List.of("java/util/function/BooleanSupplier.getAsBoolean()Z",
                "acup/gunfeel/host/GasGround.clouds(Ljava/lang/Object;)Lacup/gunfeel/smoke/SmokeCloudSet;", "java/lang/Math.min(FF)F",
                "acup/gunfeel/host/GasGround.stir(Ljava/lang/Object;ZDDDDDDFF)I"), accesses(m));
        boolean f2d = false;
        for (AbstractInsnNode i : m.instructions) if (i.getOpcode() == Opcodes.F2D) f2d = true;
        assertTrue(f2d);
        assertEquals(List.of("java/util/function/BooleanSupplier.getAsBoolean()Z",
                "acup/gunfeel/host/GasGround.clouds(Ljava/lang/Object;)Lacup/gunfeel/smoke/SmokeCloudSet;",
                "acup/gunfeel/host/GasGround.stir(Ljava/lang/Object;ZDDDDDDFF)I"),
                accesses(method(node(GasStirBase.class), "bullet", "(Ljava/lang/Object;DDDDDDLjava/util/function/BooleanSupplier;Lacup/gunfeel/host/GasGround;)V")));
    }

    // GasKind::gas captures nothing: the call site hands out one Predicate (the old GasStir::gas did the same)
    @Test
    void theStirsPredicateCapturesNothing() throws Exception {
        MethodNode m = method(node(GasPoison.Reads.class), "stir", "(Ljava/lang/Object;ZDDDDDDFF)I");
        InvokeDynamicInsnNode indy = null;
        for (AbstractInsnNode i : m.instructions) if (i instanceof InvokeDynamicInsnNode d) indy = d;
        assertEquals("()Ljava/util/function/Predicate;", indy.desc);
        Handle h = (Handle) indy.bsmArgs[1];
        assertEquals("acup/gunfeel/gas/GasKind.gas(Lacup/gunfeel/smoke/SmokeKind;)Z", h.getOwner() + "." + h.getName() + h.getDesc());
        assertEquals(Opcodes.H_INVOKESTATIC, h.getTag());
    }

    // the grenade read as before: its config, the kind's cloud, then (a cloud) where it hit, the face, how fast; the
    // face read once (it was three times, a pure read) and the motion before the face's steps
    @Test
    void theBurstIsReadAsBefore() throws Exception {
        assertEquals(List.of("com/hbm/entity/projectile/EntityBulletBaseMK4.config:Lcom/hbm/items/weapon/sedna/BulletConfig;",
                "acup/gunfeel/gl54/GrenadeType.grenade()Lacup/gunfeel/gl54/GrenadeKind;",
                "acup/gunfeel/gas/GasGrenades.cloudOf(Lacup/gunfeel/gl54/GrenadeKind;)Lacup/gunfeel/smoke/SmokeKind;",
                "net/minecraft/world/phys/HitResult.getLocation()" + V, "net/minecraft/world/phys/BlockHitResult.getDirection()Lnet/minecraft/core/Direction;",
                "com/hbm/entity/projectile/EntityBulletBaseMK4.getDeltaMovement()" + V,
                "net/minecraft/world/phys/Vec3.x:D", "net/minecraft/world/phys/Vec3.y:D", "net/minecraft/world/phys/Vec3.z:D",
                "net/minecraft/core/Direction.getStepX()I", "net/minecraft/core/Direction.getStepY()I", "net/minecraft/core/Direction.getStepZ()I",
                "net/minecraft/world/phys/Vec3.x:D", "net/minecraft/world/phys/Vec3.y:D", "net/minecraft/world/phys/Vec3.z:D",
                "acup/gunfeel/gas/GasGrenades.burst(Ljava/lang/Object;Lacup/gunfeel/smoke/SmokeKind;DDDZIIIDDD)V",
                "net/minecraft/world/phys/Vec3.x:D", "net/minecraft/world/phys/Vec3.y:D", "net/minecraft/world/phys/Vec3.z:D",
                "net/minecraft/world/phys/Vec3.x:D", "net/minecraft/world/phys/Vec3.y:D", "net/minecraft/world/phys/Vec3.z:D",
                "acup/gunfeel/gas/GasGrenades.burst(Ljava/lang/Object;Lacup/gunfeel/smoke/SmokeKind;DDDZIIIDDD)V"),
                accesses(method(node(GasGrenades.class), "burst", "(" + SL + "Lcom/hbm/entity/projectile/EntityBulletBaseMK4;Lnet/minecraft/world/phys/HitResult;)Z")));
    }

    // the facades hand core the point as it is: x, y, z in that order (and the bullet's from before its to)
    @Test
    void theStirFacadesReadAsBefore() throws Exception {
        String X = "net/minecraft/world/phys/Vec3.x:D", Y = "net/minecraft/world/phys/Vec3.y:D", Z = "net/minecraft/world/phys/Vec3.z:D";
        ClassNode n = node(GasStir.class);
        assertEquals(List.of(X, Y, Z, "acup/gunfeel/gas/GasStir.blast(Ljava/lang/Object;DDDF)V"), accesses(method(n, "blast", "(" + SL + V + "F)V")));
        assertEquals(List.of(X, Y, Z, X, Y, Z, "acup/gunfeel/gas/GasStir.bullet(Ljava/lang/Object;DDDDDD)V"), accesses(method(n, "bullet", "(" + SL + V + V + ")V")));
        // the facade's burst: true and the face's steps for a block hit, false and 0, 0, 0 (no step) for any other; with
        // return true and return false that is iconst_1 twice and iconst_0 five times
        MethodNode b = method(node(GasGrenades.class), "burst", "(" + SL + "Lcom/hbm/entity/projectile/EntityBulletBaseMK4;Lnet/minecraft/world/phys/HitResult;)Z");
        int zeros = 0, ones = 0;
        for (AbstractInsnNode i : b.instructions) {
            if (i.getOpcode() == Opcodes.ICONST_0) zeros++;
            if (i.getOpcode() == Opcodes.ICONST_1) ones++;
        }
        assertEquals(5, zeros, "iconst_0");
        assertEquals(2, ones, "iconst_1");
    }

    static long allocated() {
        return ((com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean()).getCurrentThreadAllocatedBytes();
    }

    // the bytes of a bullet or a blast on 26.2: the one Stir the Reads makes (the old GasStir made the same one)
    @Test
    void aStirIsOneRecord() {
        SmokeClouds.Stir[] keep = new SmokeClouds.Stir[4000];
        long least = Long.MAX_VALUE;
        for (int round = 0; round < 5; round++) {
            long before = allocated();
            for (int i = 0; i < keep.length; i++) keep[i] = new SmokeClouds.Stir(0, i % 2 == 0, i, 2, 3, 4, 5, 6, 0.8F, 0.94F);
            least = Math.min(least, (allocated() - before) / keep.length);
        }
        System.out.println("bytes a Stir: " + least);
        assertTrue(least >= 16 && least <= 96, "bytes a Stir " + least);
    }
}
