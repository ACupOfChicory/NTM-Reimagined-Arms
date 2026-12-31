package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.hbm.items.weapon.sedna.DamageSourceSedna;
import com.hbm.lib.ModifiedDamageSource;

import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;

/** A gun's hit tilts the player's view by default, from where the shot came; a server that has it off keeps it off. */
class GunHitTilt26Test {
    private static sun.misc.Unsafe unsafe;

    @BeforeAll
    static void registries() throws Exception {
        Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        unsafe = (sun.misc.Unsafe) f.get(null);
        // the game's registries without a game: a loader in production with no mods (as NtmHurt26Test)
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

    @AfterEach
    void ownFile() throws Exception {
        settings(null);
    }

    // the server's file; set past useRemote, which would read the bullet shapes again from a game's folder
    private static void settings(ServerSettings.Snapshot s) throws Exception {
        Field remote = ServerSettings.class.getDeclaredField("remote");
        remote.setAccessible(true);
        remote.set(null, s);
    }

    private static void file(Map<String, String> keys) throws Exception {
        settings(new ServerSettings.Snapshot("", keys, Map.of(), ""));
    }

    @Test
    void theTiltIsOnAndTheThrowOff() throws Exception {
        // no key in the file: the mod's own
        file(Map.of());
        assertTrue(GunHit.tilt());
        assertFalse(GunHit.knockback());
    }

    @Test
    void aServerThatHasItOffKeepsItOff() throws Exception {
        file(Map.of("gunHitTilt", "false"));
        assertFalse(GunHit.tilt());
        file(Map.of("gunHitTilt", "true"));
        assertTrue(GunHit.tilt());
        assertFalse(GunHit.knockback(), "the throw is a key of its own");
    }

    // ---- where from

    private static LivingEntity body(double mx, double mz) throws Exception {
        LivingEntity e = (LivingEntity) unsafe.allocateInstance(ArmorStand.class);
        Field motion = net.minecraft.world.entity.Entity.class.getDeclaredField("deltaMovement");
        motion.setAccessible(true);
        motion.set(e, new Vec3(mx, 0, mz));
        return e;
    }

    private static DamageSource nobodys() {
        return new DamageSourceSedna(Holder.direct(new DamageType("physical", 0F)));
    }

    private static double[] told(LivingEntity target, DamageSource source, double x, double z) {
        double[][] out = new double[1][];
        GunHit.indicate(target, source, x, z, (a, b) -> out[0] = new double[] {a, b});
        return out[0];
    }

    @Test
    void aTurretsBulletComesFromWhereItFlew() throws Exception {
        LivingEntity player = body(0, 0);
        DamageSource made = nobodys();
        // flying to -x: it came from +x
        GunHit.shotBy(body(-3, 0.5), made);
        assertArrayEquals(new double[] {3, -0.5}, told(player, made, 0, 0));
        // the hurt is by the source NTM makes of it
        DamageSource hurt = ModifiedDamageSource.of(made, true, 0, 0F, 0F);
        GunHit.sourceMade(made, hurt);
        assertArrayEquals(new double[] {3, -0.5}, told(player, hurt, 0, 0));
        // another's stays the game's
        assertArrayEquals(new double[] {1, 2}, told(player, nobodys(), 1, 2));
    }

    @Test
    void aBurningTurnsTheTiltNowhere() throws Exception {
        LivingEntity player = body(0, 0);
        DamageSource fire = nobodys();
        assertNull(FlamerScheme.burnNow(player, () -> told(player, fire, 0, 0)));
        assertEquals(2, told(player, fire, 0, 0).length);
    }
}
