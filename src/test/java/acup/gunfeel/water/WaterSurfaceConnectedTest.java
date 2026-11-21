package acup.gunfeel.water;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.util.Objects;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

// 26.2's connected hands the column reads to the core through one reused Top: no lambda or object made per call.
class WaterSurfaceConnectedTest {
    private static ClassNode node(Class<?> c) throws IOException {
        ClassNode node = new ClassNode();
        try (var in = c.getResourceAsStream("/" + c.getName().replace('.', '/') + ".class")) {
            new ClassReader(Objects.requireNonNull(in)).accept(node, ClassReader.SKIP_FRAMES);
        }
        return node;
    }

    @Test void connectedAllocatesNothingAndCallsTheCore() throws IOException {
        MethodNode connected = node(WaterSurface.class).methods.stream()
                .filter(m -> m.name.equals("connected")).findFirst().orElseThrow();
        boolean core = false;
        for (AbstractInsnNode i : connected.instructions) {
            assertNotEquals(Opcodes.INVOKEDYNAMIC, i.getOpcode(), "a lambda made per call");
            assertNotEquals(Opcodes.NEW, i.getOpcode(), "an object made per call");
            if (i instanceof MethodInsnNode m && m.owner.equals("acup/gunfeel/water/WaterSurfaceBase") && m.name.equals("connected"))
                core = true;
        }
        assertTrue(core, "connected goes through WaterSurfaceBase.connected");
    }

    // The reused Top reads the level it was given for this call only, and lets go of it even when a read throws.
    @Test void theReusedTopForgetsTheLevel() throws ReflectiveOperationException {
        var field = WaterSurface.class.getDeclaredField("COLUMNS");
        field.setAccessible(true);
        Object columns = field.get(null);
        var level = columns.getClass().getDeclaredField("level");
        level.setAccessible(true);
        class Probe extends RuntimeException {}
        Object[] seen = new Object[1];
        var world = (net.minecraft.world.level.BlockGetter) java.lang.reflect.Proxy.newProxyInstance(
                getClass().getClassLoader(), new Class<?>[] {net.minecraft.world.level.BlockGetter.class},
                (proxy, method, args) -> {
                    if (method.getDeclaringClass() == Object.class)
                        return switch (method.getName()) {
                            case "equals" -> proxy == args[0];
                            case "hashCode" -> System.identityHashCode(proxy);
                            default -> "probe world";
                        };
                    seen[0] = level.get(columns); // the level the reused Top holds while it reads
                    throw new Probe();
                });
        assertThrows(Probe.class, () -> WaterSurface.connected(world, 3, -4, 64.5, new double[9][], 1));
        assertSame(world, seen[0], "the column reads go to this call's level");
        assertNull(level.get(columns));
    }
}
