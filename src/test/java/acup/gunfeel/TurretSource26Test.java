package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm.items.weapon.sedna.DamageSourceSedna;

import acup.gunfeel.host.FinalShots;
import acup.gunfeel.mixin.MixinBalanceTurretSource;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.entity.decoration.ArmorStand;

// Since 1.1.0 NTM makes a weapon blast's damage source where it makes a bullet's. A turret's bullet is known by its source
// (MixinBalanceTurretSource), and a blast's must not be taken for one.
class TurretSource26Test {
    private static final String CONFIG = "com/hbm/items/weapon/sedna/BulletConfig";
    private static final String BLAST = "com/hbm/explosion/vanillant/standard/WeaponExplosionEntityProcessor";

    private static ClassNode read(String name) throws IOException {
        ClassNode n = new ClassNode();
        try (var in = TurretSource26Test.class.getClassLoader().getResourceAsStream(name + ".class")) {
            new ClassReader(in).accept(n, 0);
        }
        return n;
    }

    /** the one method the mixin goes into, name and descriptor */
    private static String target() throws IOException {
        for (MethodNode m : read("acup/gunfeel/mixin/MixinBalanceTurretSource").methods)
            for (List<AnnotationNode> l : java.util.Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) if (l != null)
                for (AnnotationNode a : l) for (int i = 0; a.values != null && i + 1 < a.values.size(); i += 2)
                    if (a.values.get(i).equals("method")) return ((List<?>) a.values.get(i + 1)).get(0).toString();
        throw new AssertionError("no injection");
    }

    @Test
    void theMixinGoesIntoTheBulletsSourceAlone() throws IOException {
        String target = target();
        assertEquals(1, read(CONFIG).methods.stream().filter(m -> (m.name + m.desc).equals(target)).count(), target);
    }

    @Test
    void ntmsBlastNamesNoProjectile() throws IOException {
        String target = target();
        int calls = 0;
        for (MethodNode m : read(BLAST).methods) for (AbstractInsnNode i : m.instructions)
            if (i instanceof MethodInsnNode c && c.owner.equals(CONFIG) && (c.name + c.desc).equals(target)) {
                calls++;
                // level, null, shooter, type: the null is the second argument, right after the level's call
                AbstractInsnNode at = c;
                while (at != null && at.getOpcode() != Opcodes.ACONST_NULL) at = at.getPrevious();
                assertTrue(at != null && at.getPrevious() instanceof MethodInsnNode level && level.name.equals("level"), "the blast names a projectile");
            }
        assertEquals(1, calls);
    }

    @Test
    @SuppressWarnings("unchecked")
    void onlyATurretsBulletIsKept() throws Exception {
        Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        var unsafe = (sun.misc.Unsafe) f.get(null);
        registries(unsafe);
        Entity bullet = (Entity) unsafe.allocateInstance(Marker.class);
        bullet.setId(1);
        Field motion = Entity.class.getDeclaredField("deltaMovement");
        motion.setAccessible(true);
        motion.set(bullet, new net.minecraft.world.phys.Vec3(-3, 0, 0.5));
        LivingEntity shooter = (LivingEntity) unsafe.allocateInstance(ArmorStand.class);
        var reads = (FinalShots) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {FinalShots.class}, (p, m, a) -> 0F);
        BalanceFinalBase.turretFired(bullet, TurretRule.SENTRY, "p9_fmj", reads);
        Field hits = BalanceFinalBase.class.getDeclaredField("TURRET_HITS");
        hits.setAccessible(true);
        var kept = (Map<Object, Object>) hits.get(null);
        Method made = null;
        for (Method m : MixinBalanceTurretSource.class.getDeclaredMethods()) if (m.getName().equals("gunfeel$source")) made = m;
        made.setAccessible(true);
        DamageSource turrets = source(), blast = source(), guns = source();
        made.invoke(null, null, bullet, null, null, new CallbackInfoReturnable<>("getDamage", false, turrets));
        made.invoke(null, null, null, null, null, new CallbackInfoReturnable<>("getDamage", false, blast));
        made.invoke(null, null, bullet, shooter, null, new CallbackInfoReturnable<>("getDamage", false, guns));
        assertTrue(kept.containsKey(turrets), "a turret's bullet");
        assertTrue(!kept.containsKey(blast), "a blast");
        assertTrue(!kept.containsKey(guns), "a gun's bullet");
        // the hit's side (GunHit): a turret's bullet comes from where it flew, a gun's from where the game finds
        assertArrayEquals(new double[] {3, -0.5}, side(shooter, turrets));
        assertArrayEquals(new double[] {1, 2}, side(shooter, guns));
    }

    private static double[] side(LivingEntity target, DamageSource source) {
        double[][] out = new double[1][];
        GunHit.indicate(target, source, 1, 2, (x, z) -> out[0] = new double[] {x, z});
        return out[0];
    }

    // the game's registries without a game: a loader in production with no mods (as NtmHurt26Test)
    private static void registries(sun.misc.Unsafe unsafe) throws Exception {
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

    private static DamageSource source() {
        return new DamageSourceSedna(Holder.direct(new DamageType("bullet", 0F)));
    }
}
