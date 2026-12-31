package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import com.hbm.lib.ModifiedDamageSource;

import acup.ntmarms.mixin.MixinBalanceGunHit;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;

/**
 * A shot's additions to its ammo's piercing are made once a hit: in ModifiedDamageSource.of (MixinBalanceGunHit), which
 * every hit of NTM's and NtmHurt go through, and never of numbers that have them already.
 */
class NtmHurt26Test {
    private static final String SOURCE = "com/hbm/lib/ModifiedDamageSource";
    private static sun.misc.Unsafe unsafe;

    @BeforeAll
    static void registries() throws Exception {
        Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        unsafe = (sun.misc.Unsafe) f.get(null);
        // the game's registries without a game: a loader in production with no mods (as BulletBlocks26Test)
        Class<?> type = Class.forName("net.neoforged.fml.loading.FMLLoader");
        Field now = type.getDeclaredField("current"), production = type.getDeclaredField("production"), mods = type.getDeclaredField("loadingModList");
        for (Field x : new Field[] {now, production, mods}) x.setAccessible(true);
        @SuppressWarnings("unchecked") AtomicReference<Object> current = (AtomicReference<Object>) now.get(null);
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

    // ModifiedDamageSource.of as the mixin leaves it
    private static ModifiedDamageSource of(DamageSource source, float dt, float dr) throws Exception {
        return ModifiedDamageSource.of(source, true, 1, add("ntmarms$neg", dt, source), add("ntmarms$pen", dr, source));
    }

    private static float add(String handler, float value, DamageSource source) throws Exception {
        Method m = MixinBalanceGunHit.class.getDeclaredMethod(handler, float.class, DamageSource.class);
        m.setAccessible(true);
        return (float) m.invoke(null, value, source);
    }

    @Test
    void theAdditionIsMadeOnce() throws Exception {
        Entity shot = (Entity) unsafe.allocateInstance(ArmorStand.class);
        shot.setId(1);
        Field extra = BalanceGunsBase.class.getDeclaredField("EXTRA");
        extra.setAccessible(true);
        @SuppressWarnings("unchecked") Map<Object, float[]> all = (Map<Object, float[]>) extra.get(null);
        all.put(shot, new float[] {2.5F, 0.25F, 1F, 0F, -1F});
        try {
            DamageSource hit = new DamageSource(Holder.direct(new DamageType("test", 0F)), shot, null);
            ModifiedDamageSource made = of(hit, 5F, 0.5F);
            assertEquals(7.5F, made.pierceDT, 0F);
            assertEquals(0.75F, made.pierceDR, 0F);
            // a blast's processor makes its piercing source of the class's, made already, by its own numbers
            made = of(made, 5F, 0.5F);
            assertEquals(7.5F, made.pierceDT, 0F);
            assertEquals(0.75F, made.pierceDR, 0F);
            // a made source past the cooldown keeps its numbers
            made = ModifiedDamageSource.bypassingCooldown(made);
            assertEquals(7.5F, made.pierceDT, 0F);
            assertEquals(0.75F, made.pierceDR, 0F);
        } finally {
            all.remove(shot);
        }
    }

    // bypassingCooldown(a made source) by of would add again: NTM must go on copying it by withModifiers
    @Test
    void aMadeSourceIsCopiedPastOf() throws IOException {
        ClassNode type = new ClassNode();
        try (InputStream in = ModifiedDamageSource.class.getResourceAsStream("ModifiedDamageSource.class")) {
            new ClassReader(in).accept(type, 0);
        }
        MethodNode m = type.methods.stream().filter(x -> x.name.equals("bypassingCooldown")).findFirst().orElseThrow();
        boolean read = false;
        String after = null;
        for (AbstractInsnNode i : m.instructions) {
            if (i instanceof FieldInsnNode f && f.name.equals("pierceDR")) read = true;
            else if (read && after == null && i instanceof MethodInsnNode c) after = c.name;
        }
        assertEquals("withModifiers", after);
    }

    // of(..., made.pierceDT, made.pierceDR) would add a second time
    @Test
    void nobodyHandsOfAMadeSourcesNumbers() throws Exception {
        List<String> callers = new ArrayList<>(), wrong = new ArrayList<>();
        for (Class<?> of : new Class<?>[] {ModifiedDamageSource.class, NtmHurt.class}) {
            Path root = Path.of(of.getProtectionDomain().getCodeSource().getLocation().toURI());
            if (Files.isDirectory(root)) scan(root, callers, wrong);
            else try (FileSystem jar = FileSystems.newFileSystem(root)) {
                scan(jar.getPath("/"), callers, wrong);
            }
        }
        assertTrue(callers.stream().anyMatch(c -> c.startsWith("com/hbm/items/weapon/sedna/BulletConfig.")), callers::toString);
        assertTrue(callers.contains("acup/ntmarms/NtmHurt.attack"), callers::toString);
        assertEquals(List.of(), wrong);
    }

    private static void scan(Path root, List<String> callers, List<String> wrong) throws IOException {
        List<Path> classes;
        try (var files = Files.walk(root)) {
            classes = files.filter(p -> p.toString().endsWith(".class")).toList();
        }
        for (Path p : classes) {
            ClassNode type = new ClassNode();
            new ClassReader(Files.readAllBytes(p)).accept(type, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            if (type.name.equals(SOURCE)) continue;
            for (MethodNode m : type.methods) {
                boolean makes = false, reads = false;
                for (AbstractInsnNode i : m.instructions) {
                    if (i instanceof MethodInsnNode c && c.owner.equals(SOURCE) && c.name.equals("of")) makes = true;
                    if (i instanceof FieldInsnNode f && f.name.startsWith("pierceD") && f.getOpcode() == org.objectweb.asm.Opcodes.GETFIELD) reads = true;
                }
                if (makes) callers.add(type.name + "." + m.name);
                if (makes && reads) wrong.add(type.name + "." + m.name);
            }
        }
    }
}
