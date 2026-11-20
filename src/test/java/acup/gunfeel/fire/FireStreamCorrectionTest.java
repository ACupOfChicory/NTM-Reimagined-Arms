package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The real Shot's bytecode runs; only its calls into the world and its entity search are swapped for probes.
 * Even allocateInstance(ClientLevel) needs a running FML Loader (AttachmentHolder.<clinit>).
 */
public class FireStreamCorrectionTest {
    private static final sun.misc.Unsafe U;
    static {
        try {
            Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            f.setAccessible(true);
            U = (sun.misc.Unsafe) f.get(null);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    public static Vec3 nextHit;
    public static long time(Object level) { return 4; }
    public static BlockHitResult clip(Object level, ClipContext context) {
        return new BlockHitResult(context.getTo(), Direction.WEST, BlockPos.containing(context.getTo()), false);
    }
    public static BlockHitResult clip(Object level, Vec3 from, Vec3 to) {
        return new BlockHitResult(to, Direction.WEST, BlockPos.containing(to), false);
    }
    public static Vec3 meet(Object level, Vec3 a, Vec3 b, boolean first, int owner, Object shot) {
        return nextHit;
    }
    public static boolean removed(Object entity) { return false; }
    public static net.minecraft.world.level.Level level(Object entity) { return null; }
    public static double freeAhead(Object level, double x, double y, double z, double vx, double vy, double vz, double most, Object entity) {
        return most;
    }
    public static void spots(Object level, float dt) { }
    public static void candidate(double x, double y, double z, double strength, int ramp) { }

    private static Class<?> probeClass() throws Exception {
        return new ClassLoader(FireStreamCorrectionTest.class.getClassLoader()) {
            @Override protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                if (!name.equals("acup.gunfeel.fire.FireStream") && !name.startsWith("acup.gunfeel.fire.FireStream$"))
                    return super.loadClass(name, resolve);
                Class<?> c = findLoadedClass(name);
                if (c == null) {
                    try {
                        byte[] bytes = instrument(name);
                        c = defineClass(name, bytes, 0, bytes.length);
                    } catch (java.io.IOException e) {
                        throw new ClassNotFoundException(name, e);
                    }
                }
                if (resolve) resolveClass(c);
                return c;
            }
        }.loadClass("acup.gunfeel.fire.FireStream$Shot");
    }

    private static byte[] instrument(String name) throws java.io.IOException {
        ClassNode node = new ClassNode();
        try (var in = FireStreamCorrectionTest.class.getResourceAsStream("/" + name.replace('.', '/') + ".class")) {
            new ClassReader(in).accept(node, 0);
        }
        String probe = FireStreamCorrectionTest.class.getName().replace('.', '/');
        for (var method : node.methods) for (var insn : method.instructions) {
            if (!(insn instanceof MethodInsnNode call)) continue;
            if (call.owner.equals("net/minecraft/world/level/ClipContext") && call.name.equals("<init>")
                    && call.desc.endsWith("Lnet/minecraft/world/entity/Entity;)V")) {
                // the probe has no bullet entity: the same COLLIDER/NONE, with an empty collision context
                method.instructions.insertBefore(call, new InsnNode(Opcodes.POP));
                method.instructions.insertBefore(call, new MethodInsnNode(Opcodes.INVOKESTATIC,
                        "net/minecraft/world/phys/shapes/CollisionContext", "empty",
                        "()Lnet/minecraft/world/phys/shapes/CollisionContext;", true));
                call.desc = call.desc.replace("Lnet/minecraft/world/entity/Entity;", "Lnet/minecraft/world/phys/shapes/CollisionContext;");
            } else if (call.owner.equals("net/minecraft/client/multiplayer/ClientLevel") && call.name.equals("getGameTime")) {
                call.setOpcode(Opcodes.INVOKESTATIC);
                call.owner = probe;
                call.name = "time";
                call.desc = "(Ljava/lang/Object;)J";
            } else if (call.owner.equals("net/minecraft/client/multiplayer/ClientLevel") && call.name.equals("clip")) {
                call.setOpcode(Opcodes.INVOKESTATIC);
                call.owner = probe;
                call.desc = "(Ljava/lang/Object;Lnet/minecraft/world/level/ClipContext;)Lnet/minecraft/world/phys/BlockHitResult;";
            } else if (call.owner.equals("acup/gunfeel/fire/FireStream") && call.name.equals("meet")) {
                call.owner = probe;
                call.desc = "(Ljava/lang/Object;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;ZILjava/lang/Object;)Lnet/minecraft/world/phys/Vec3;";
            } else if (call.owner.equals("acup/gunfeel/PassableClip") && call.name.equals("clip")) {
                call.owner = probe;
                call.desc = "(Ljava/lang/Object;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/BlockHitResult;";
            } else if (call.owner.equals("com/hbm/entity/projectile/EntityBulletBaseMK4") && call.name.equals("isRemoved")) {
                call.setOpcode(Opcodes.INVOKESTATIC);
                call.owner = probe;
                call.name = "removed";
                call.desc = "(Ljava/lang/Object;)Z";
            } else if (call.owner.equals("com/hbm/entity/projectile/EntityBulletBaseMK4") && call.name.equals("level")) {
                call.setOpcode(Opcodes.INVOKESTATIC);
                call.owner = probe;
                call.desc = "(Ljava/lang/Object;)Lnet/minecraft/world/level/Level;";
            } else if (call.owner.equals("acup/gunfeel/fire/FireStream") && (call.name.equals("freeAhead") || call.name.equals("spots"))) {
                call.owner = probe;
                call.desc = call.desc.replace("Lnet/minecraft/client/multiplayer/ClientLevel;", "Ljava/lang/Object;")
                        .replace("Lnet/minecraft/world/entity/Entity;", "Ljava/lang/Object;");
            } else if (call.owner.equals("acup/gunfeel/fire/FireLight") && call.name.equals("candidate")) {
                call.owner = probe;
            }
        }
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static void put(Object target, String name, Object value) throws ReflectiveOperationException {
        Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        f.set(target, value);
    }

    private static Object get(Object target, String name) throws ReflectiveOperationException {
        Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(target);
    }

    private static Object shot(int points) throws Exception {
        return shot(probeClass(), points);
    }

    private static Object shot(Class<?> type, int points) throws Exception {
        Object s = U.allocateInstance(type);
        put(s, "path", new double[3 * points]);
        put(s, "mult", 1.0);
        put(s, "mx", 1.0);
        put(s, "over", true);
        put(s, "owner", -1);
        put(s, "mob", -1);
        put(s, "qSteps", -1);
        put(s, "qEnd", Float.MAX_VALUE);
        nextHit = null;
        return s;
    }

    private static void call(Object s, String name, Object argument) throws Throwable {
        var method = java.util.Arrays.stream(s.getClass().getDeclaredMethods()).filter(m -> m.getName().equals(name)).findFirst().orElseThrow();
        method.setAccessible(true);
        try {
            method.invoke(s, null, argument);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }

    @Test
    void correctionToLastGasPointEndsWithoutWritingPastPath() throws Throwable {
        Object s = shot(5); // expires = 4, path.length = 15
        call(s, "seen", new Vec3(4, 0.1, 0));
        assertEquals(4, get(s, "steps"));
        assertDoesNotThrow(() -> call(s, "at", 4F));
        assertTrue((boolean) get(s, "over"));
        assertEquals(4.0, get(s, "px"));
        assertEquals(0.1, get(s, "py"));
    }

    @Test
    void correctionInvalidatesCachedAimCollision() throws Throwable {
        Object s = shot(10);
        put(s, "aimed", true);
        put(s, "qSteps", 3);
        put(s, "qEnd", 3.25F);
        call(s, "seen", new Vec3(2, 0.1, 0));
        assertEquals(-1, get(s, "qSteps"), "После коррекции блоки прицельной линии проверяются заново");
        assertEquals(Float.MAX_VALUE, get(s, "qEnd"));
    }

    @Test
    void recheckedMovingTargetUpdatesBothEndpoints() throws Throwable {
        Object s = shot(5);
        put(s, "steps", 1);
        put(s, "mobAt", new Vec3(1, 0, 0));
        double[] path = (double[]) get(s, "path");
        path[3] = 1;
        nextHit = new Vec3(1.2, 0.1, -0.1);
        call(s, "at", 1F);
        assertEquals(nextHit, get(s, "mobAt"));
        assertEquals(1.2, path[3]);
        assertEquals(0.1, path[4]);
        assertEquals(-0.1, path[5]);
        assertEquals(1.2, get(s, "px"));
        assertEquals(0.1, get(s, "py"));
        assertEquals(-0.1, get(s, "pz"));
    }

    @Test
    void correctionBeforeLastPointStillFliesOn() throws Throwable {
        Object s = shot(5);
        call(s, "seen", new Vec3(3, 0.1, 0));
        assertEquals(3, get(s, "steps"));
        assertEquals(false, get(s, "over"));
        call(s, "at", 4F);
        assertEquals(4, get(s, "steps"));
        assertEquals(4.0, get(s, "px"));
    }

    private static Object[] frame(int firstOwner, int secondOwner) throws Exception {
        Class<?> type = probeClass();
        Object older = shot(type, 5), younger = shot(type, 5);
        put(older, "owner", firstOwner);
        put(younger, "owner", secondOwner);
        put(older, "born", 4L);
        put(younger, "born", 5L);
        put(older, "steps", 4);
        put(younger, "steps", 4);
        double[] a = (double[]) get(older, "path"), b = (double[]) get(younger, "path");
        for (int i = 0; i < 5; i++) {
            a[3 * i] = 2 + i;
            b[3 * i] = 1 + i;
        }
        Class<?> stream = type.getClassLoader().loadClass("acup.gunfeel.fire.FireStream");
        Field field = stream.getDeclaredField("SHOTS");
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        var shots = (Int2ObjectOpenHashMap<Object>) field.get(null);
        shots.put(1, older);
        shots.put(2, younger);
        var frame = java.util.Arrays.stream(stream.getDeclaredMethods()).filter(m -> m.getName().equals("frame")).findFirst().orElseThrow();
        frame.setAccessible(true);
        frame.invoke(null, null, 0F, 0F, true);
        return new Object[] {older, younger};
    }

    @Test
    void crossingStreamsOfTwoShootersStaySeparate() throws Exception {
        Object[] shots = frame(10, 20);
        assertNull(get(shots[0], "younger"), "Близкие пули разных стрелков не образуют перемычку");
        assertTrue((boolean) get(shots[1], "front"));
    }

    @Test
    void consecutiveShotsOfOneShooterStillJoin() throws Exception {
        Object[] shots = frame(10, 10);
        assertSame(shots[1], get(shots[0], "younger"));
    }

    @Test
    void unknownShootersDoNotJoin() throws Exception {
        Object[] shots = frame(-1, -1);
        assertNull(get(shots[0], "younger"));
    }
}
