package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import acup.gunfeel.FlamerScheme;
import acup.gunfeel.GunHit;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;

// A flamer pair's burning is dealt twice a second as NTM's fire, whose type throws back (NTM's own burning is vanilla's
// on_fire, which does not), and past the target's hurt cooldown.
class FlamerBurnTest {
    @Test
    void theBurningDoesNotThrowBack() throws Exception {
        sun.misc.Unsafe unsafe = unsafe();
        bootstrap(unsafe);
        LivingEntity body = (LivingEntity) unsafe.allocateInstance(ArmorStand.class);
        assertFalse(GunHit.still(body, null), "any other hurt of it does");
        assertTrue(FlamerScheme.burnNow(body, () -> GunHit.still(body, null)));
    }

    private static sun.misc.Unsafe unsafe() throws Exception {
        Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        return (sun.misc.Unsafe) f.get(null);
    }

    // the game's registries without a game: a loader in production with no mods (as BulletBlocks26Test)
    private static void bootstrap(sun.misc.Unsafe unsafe) throws Exception {
        Class<?> type = Class.forName("net.neoforged.fml.loading.FMLLoader");
        Field f = type.getDeclaredField("current"), production = type.getDeclaredField("production"), mods = type.getDeclaredField("loadingModList");
        for (Field x : new Field[] {f, production, mods}) x.setAccessible(true);
        @SuppressWarnings("unchecked") AtomicReference<Object> current = (AtomicReference<Object>) f.get(null);
        Object was = current.get(), loader = unsafe.allocateInstance(type);
        production.setBoolean(loader, true);
        mods.set(loader, net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), List.of(), Map.of()));
        current.set(loader);
        try {
            SharedConstants.tryDetectVersion();
            Bootstrap.bootStrap();
        } finally {
            current.set(was);
        }
    }

    @Test
    void theCooldownIsPutBackWithTheHurtItIsOf() throws IOException {
        List<String> calls = new ArrayList<>();
        try (InputStream in = FlamerHits.class.getResourceAsStream("FlamerHits.class")) {
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                    if (!name.equals("burn")) return null;
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitMethodInsn(int opcode, String owner, String called, String of, boolean itf) {
                            calls.add(called + of);
                        }
                    };
                }
            }, 0);
        }
        assertTrue(calls.contains("gunfeel$lastHurt()F"), calls::toString);
        assertTrue(calls.contains("gunfeel$lastHurt(F)V"), calls::toString);
    }
}
