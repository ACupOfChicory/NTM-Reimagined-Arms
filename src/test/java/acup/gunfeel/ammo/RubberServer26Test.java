package acup.gunfeel.ammo;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import acup.gunfeel.host.RubberActors;
import acup.gunfeel.CoreServices;
import acup.gunfeel.Wiring;
import com.hbm.entity.projectile.BulletBaseMK4Entity;
import net.minecraft.world.entity.LivingEntity;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.*;

public class RubberServer26Test {
    @Test void wiringRegistersTheReads() {
        var wiring = assertInstanceOf(Wiring.class, CoreServices.root());
        assertTrue(wiring.port(RubberActors.class) instanceof RubberServer.Reads);
    }

    @Test void realReadsReachBaseThroughTestRoot() {
        assertInstanceOf(RubberServer.Reads.class, CoreServices.load(RubberActors.class, RubberActors.MISSING));
        RubberServer.clear();
        RubberServer.tick();
        assertFalse(RubberServer.afraid((LivingEntity) null));
        assertArrayEquals(new float[] {0F, 0F}, RubberServer.drift((LivingEntity) null));
        assertThrows(NullPointerException.class, () -> RubberServer.hit(null, null));
        assertThrows(NullPointerException.class, () -> RubberServer.undead((LivingEntity) null));
    }
    static ClassNode node(Class<?> type) throws Exception {
        ClassNode n = new ClassNode();
        try (var in = type.getResourceAsStream("/" + type.getName().replace('.', '/') + ".class")) {
            assertNotNull(in); new ClassReader(in).accept(n, 0);
        }
        return n;
    }

    static MethodNode method(Class<?> type, String name) throws Exception {
        return node(type).methods.stream().filter(m -> m.name.equals(name)).findFirst().orElseThrow();
    }

    static List<String> calls(MethodNode m) {
        List<String> out = new ArrayList<>();
        for (var i : m.instructions) if (i instanceof MethodInsnNode c) out.add(c.owner + "." + c.name + c.desc);
        return out;
    }

    static List<String> fields(MethodNode m) {
        List<String> out = new ArrayList<>();
        for (var i : m.instructions) if (i instanceof FieldInsnNode f) out.add(f.owner + "." + f.name + ":" + f.desc);
        return out;
    }

    @Test void typedFacadesBelongToSubclassAndNeverTakeItsMonitor() throws Exception {
        assertEquals(RubberServerBase.class, RubberServer.class.getSuperclass());
        assertTrue(Modifier.isFinal(RubberServer.class.getModifiers()));
        RubberServer.class.getDeclaredMethod("hit", BulletBaseMK4Entity.class, LivingEntity.class);
        assertEquals(float[].class, RubberServer.class.getDeclaredMethod("drift", LivingEntity.class).getReturnType());
        assertEquals(boolean.class, RubberServer.class.getDeclaredMethod("afraid", LivingEntity.class).getReturnType());
        assertEquals(boolean.class, RubberServer.class.getDeclaredMethod("undead", LivingEntity.class).getReturnType());
        RubberServer.class.getDeclaredMethod("register");
        for (String name : List.of("hit", "drift", "afraid", "tick", "clear", "undead")) {
            for (var m : RubberServer.class.getDeclaredMethods()) if (m.getName().equals(name)) {
                assertTrue(Modifier.isStatic(m.getModifiers()));
                assertFalse(Modifier.isSynchronized(m.getModifiers()), m.toString());
            }
            MethodNode m = method(RubberServer.class, name);
            assertEquals(0, m.access & Opcodes.ACC_SYNCHRONIZED, name);
            assertEquals(1, calls(m).size());
            assertTrue(calls(m).getFirst().startsWith("acup/gunfeel/ammo/RubberServerBase." + name + "("));
            for (var i : m.instructions) assertNotEquals(Opcodes.MONITORENTER, i.getOpcode());
        }
        for (String name : List.of("tick", "clear")) RubberServer.class.getDeclaredMethod(name);
        assertFalse(Arrays.stream(RubberServer.class.getDeclaredFields()).anyMatch(f -> java.util.Map.class.isAssignableFrom(f.getType())));
    }

    @Test void clinitKeepsIdentifierInVersionAndOnlyWeakMapInBase() throws Exception {
        assertEquals(List.of("net/minecraft/resources/Identifier.fromNamespaceAndPath(Ljava/lang/String;Ljava/lang/String;)Lnet/minecraft/resources/Identifier;"),
                calls(method(RubberServer.class, "<clinit>")));
        assertEquals(List.of("acup/gunfeel/ammo/RubberServer.SLOW_ID:Lnet/minecraft/resources/Identifier;"), fields(method(RubberServer.class, "<clinit>")));
        assertEquals(List.of("java/util/WeakHashMap.<init>()V"), calls(method(RubberServerBase.class, "<clinit>")));
        assertEquals(List.of("acup/gunfeel/ammo/RubberServerBase.STATE:Ljava/util/Map;"), fields(method(RubberServerBase.class, "<clinit>")));
    }

    @Test void readsAreRealAndRandomAndPositionAreReadExactlyOnce() throws Exception {
        RubberActors reads = new RubberServer.Reads();
        assertFalse(reads.player(null)); assertFalse(reads.serverPlayer(null)); assertFalse(reads.mob(null));
        assertFalse(reads.serverLevel(new Object()));
        assertEquals(List.of("net/minecraft/server/level/ServerLevel.getRandom()Lnet/minecraft/util/RandomSource;",
                "net/minecraft/util/RandomSource.nextFloat()F"), calls(method(RubberServer.Reads.class, "nextFloat")));
        assertEquals(List.of("net/minecraft/world/entity/LivingEntity.position()Lnet/minecraft/world/phys/Vec3;"), calls(method(RubberServer.Reads.class, "position")));
        assertEquals(List.of("net/minecraft/world/entity/player/Player.canHarmPlayer(Lnet/minecraft/world/entity/player/Player;)Z"), calls(method(RubberServer.Reads.class, "mayHarm")));
        assertEquals(List.of("acup/gunfeel/ai/AiBots.get(Lnet/minecraft/world/entity/Entity;)Lacup/gunfeel/ai/AiBot;"), calls(method(RubberServer.Reads.class, "bot")));
    }

    @Test void pushKeepsOldReadsCallsBranchesAndConstants() throws Exception {
        MethodNode m = method(RubberServer.Reads.class, "push");
        assertEquals(List.of(
                "com/hbm/entity/projectile/BulletBaseMK4Entity.getDeltaMovement()Lnet/minecraft/world/phys/Vec3;",
                "net/minecraft/world/phys/Vec3.horizontalDistanceSqr()D",
                "net/minecraft/world/entity/LivingEntity.distanceTo(Lnet/minecraft/world/entity/Entity;)F",
                "net/minecraft/world/entity/LivingEntity.getDeltaMovement()Lnet/minecraft/world/phys/Vec3;",
                "acup/gunfeel/ammo/RubberRule.knock(D)F",
                "net/minecraft/world/entity/LivingEntity.damageSources()Lnet/minecraft/world/damagesource/DamageSources;",
                "net/minecraft/world/damagesource/DamageSources.generic()Lnet/minecraft/world/damagesource/DamageSource;",
                "net/minecraft/world/entity/LivingEntity.knockback(DDDLnet/minecraft/world/damagesource/DamageSource;F)V",
                // the push sent to a player, if there was one
                "net/minecraft/world/entity/LivingEntity.getDeltaMovement()Lnet/minecraft/world/phys/Vec3;",
                "net/minecraft/world/phys/Vec3.equals(Ljava/lang/Object;)Z"), calls(m));
        assertEquals(List.of("net/minecraft/world/phys/Vec3.x:D", "net/minecraft/world/phys/Vec3.z:D",
                "net/minecraft/world/entity/LivingEntity.hurtMarked:Z"), fields(m));
        var c = calls(m);
        var f = fields(m);
        assertEquals(List.of(c.get(0), c.get(1), c.get(2), c.get(3), c.get(4), f.get(0), f.get(1), c.get(5), c.get(6), c.get(7), c.get(8), c.get(9), f.get(2)), accesses(m));
        assertEquals(List.of(Opcodes.IFGE, Opcodes.IFNONNULL, Opcodes.GOTO, Opcodes.IFNE), jumps(m));
        assertEquals(List.of(1e-8), constants(m));
        assertEquals(2, count(m, Opcodes.DNEG));
        assertEquals(1, count(m, Opcodes.FCONST_0));
        assertEquals(1, count(m, Opcodes.DCONST_0));
    }

    @Test void runKeepsPathfinderNullGuardsAndNavigationOrder() throws Exception {
        MethodNode m = method(RubberServer.Reads.class, "run");
        assertEquals(List.of(
                "net/minecraft/world/entity/ai/util/LandRandomPos.getPosAway(Lnet/minecraft/world/entity/PathfinderMob;IILnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;",
                "net/minecraft/world/entity/PathfinderMob.getBrain()Lnet/minecraft/world/entity/ai/Brain;",
                "net/minecraft/world/entity/ai/Brain.eraseMemory(Lnet/minecraft/world/entity/ai/memory/MemoryModuleType;)V",
                "net/minecraft/world/entity/PathfinderMob.getNavigation()Lnet/minecraft/world/entity/ai/navigation/PathNavigation;",
                "net/minecraft/world/entity/ai/navigation/PathNavigation.moveTo(DDDD)Z"), calls(m));
        assertEquals(List.of("net/minecraft/world/entity/ai/memory/MemoryModuleType.WALK_TARGET:Lnet/minecraft/world/entity/ai/memory/MemoryModuleType;",
                "net/minecraft/world/phys/Vec3.x:D", "net/minecraft/world/phys/Vec3.y:D", "net/minecraft/world/phys/Vec3.z:D"), fields(m));
        var c = calls(m);
        var f = fields(m);
        assertEquals(List.of(c.get(0), c.get(1), f.get(0), c.get(2), c.get(3), f.get(1), f.get(2), f.get(3), c.get(4)), accesses(m));
        assertEquals(List.of(Opcodes.IFEQ, Opcodes.IFNONNULL, Opcodes.IFNULL), jumps(m));
        assertEquals(List.of(1.3), constants(m));
        List<Integer> ints = new ArrayList<>();
        for (var i : m.instructions) if (i instanceof IntInsnNode n) ints.add(n.operand);
        assertEquals(List.of(RubberRule.FEAR_RANGE, 7), ints);
        List<String> types = new ArrayList<>();
        for (var i : m.instructions) if (i instanceof TypeInsnNode t) types.add(t.getOpcode() + ":" + t.desc);
        assertEquals(List.of("193:net/minecraft/world/entity/PathfinderMob", "192:net/minecraft/world/entity/PathfinderMob", "192:net/minecraft/world/phys/Vec3"), types);
    }

    static List<Integer> jumps(MethodNode m) {
        List<Integer> out = new ArrayList<>();
        for (var i : m.instructions) if (i instanceof JumpInsnNode) out.add(i.getOpcode());
        return out;
    }

    static List<String> accesses(MethodNode m) {
        List<String> out = new ArrayList<>();
        for (var i : m.instructions) {
            if (i instanceof MethodInsnNode c) out.add(c.owner + "." + c.name + c.desc);
            if (i instanceof FieldInsnNode f) out.add(f.owner + "." + f.name + ":" + f.desc);
        }
        return out;
    }

    static List<Object> constants(MethodNode m) {
        List<Object> out = new ArrayList<>();
        for (var i : m.instructions) if (i instanceof LdcInsnNode n) out.add(n.cst);
        return out;
    }

    static int count(MethodNode m, int opcode) {
        int n = 0;
        for (var i : m.instructions) if (i.getOpcode() == opcode) n++;
        return n;
    }
}
