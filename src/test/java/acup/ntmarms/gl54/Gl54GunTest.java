package acup.ntmarms.gl54;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import acup.ntmarms.NtmApi;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.hbm.items.ModDataComponents;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.GunConfig;
import com.hbm.items.weapon.sedna.GunStateData;
import com.hbm.items.weapon.sedna.Receiver;
import com.hbm.items.weapon.sedna.mags.Magazine;
import com.hbm.registration.RegistryHandle;

import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;

// The GL-54's numbers as they stand in design.md: they are read back out of the real GunConfig the item is made with.
class Gl54GunTest {
    // NTM 1.0.5 looks up what is fitted to a gun in the gun's stack: one with nothing on it, so the numbers are the config's
    private static final ItemStack GUN = ItemStack.EMPTY;

    @BeforeAll
    static void registries() throws Exception {
        Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        // the game's registries without a game: a loader in production with no mods (as BulletBlocks26Test)
        Class<?> type = Class.forName("net.neoforged.fml.loading.FMLLoader");
        Field now = type.getDeclaredField("current"), production = type.getDeclaredField("production"), mods = type.getDeclaredField("loadingModList");
        for (Field x : new Field[] {now, production, mods}) x.setAccessible(true);
        @SuppressWarnings("unchecked") AtomicReference<Object> current = (AtomicReference<Object>) now.get(null);
        Object was = current.get(), loader = ((sun.misc.Unsafe) f.get(null)).allocateInstance(type);
        production.setBoolean(loader, true);
        mods.set(loader, net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), List.of(), Map.of()));
        current.set(loader);
        try {
            SharedConstants.tryDetectVersion();
            Bootstrap.bootStrap();
        } finally {
            current.set(was);
        }
        // the component NTM registers with its items
        if (ModDataComponents.GUN_STATE == null) ModDataComponents.GUN_STATE = RegistryHandle.bound(Identifier.fromNamespaceAndPath("hbm", "gun_state"),
                DataComponentType.<GunStateData>builder().persistent(GunStateData.CODEC).build());
    }

    static GunConfig config() {
        return Gl54Gun.config().build(0);
    }

    @Test
    void durabilityDrawAndDelay() {
        GunConfig c = config();
        assertEquals(800F, c.getDurability(GUN));
        assertEquals(7, c.getDrawDuration(GUN));
        Receiver r = NtmApi.receivers(c, GUN)[0];
        assertEquals(8, r.getDelayAfterFire(GUN), "0.4 s");
        assertFalse(r.getRefireOnHold(GUN), "semi-automatic");
        assertEquals(45F, r.getBaseDamage(GUN));
    }

    @Test
    void reloadIsFortyTicksAndFiftyWhenEmpty() {
        Receiver r = NtmApi.receivers(config(), GUN)[0];
        // the swap is where begin ends; then end; an empty gun is cocked after it (post)
        assertEquals(28, r.getReloadBeginDuration(GUN));
        assertEquals(12, r.getReloadEndDuration(GUN));
        assertEquals(0, r.getReloadCockOnEmptyPre(GUN));
        assertEquals(10, r.getReloadCockOnEmptyPost(GUN));
        assertEquals(40, r.getReloadBeginDuration(GUN) + r.getReloadEndDuration(GUN));
        assertEquals(50, r.getReloadBeginDuration(GUN) + r.getReloadEndDuration(GUN) + r.getReloadCockOnEmptyPost(GUN));
    }

    @Test
    void magazineOfTwelveTakingTheGrenade() {
        Receiver r = NtmApi.receivers(config(), GUN)[0];
        Magazine<?> mag = r.getMagazine(GUN);
        assertEquals(12, mag.getCapacity(GUN));
        assertEquals(12, Gl54Ammo.CAPACITY);
        // NTM's own magazine, as its rifles have: every kind of grenade goes into it
        assertEquals(com.hbm.items.weapon.sedna.mags.MagazineFullReload.class, mag.getClass());
        assertEquals(java.util.Arrays.stream(GrenadeKind.values()).map(k -> k.key).toList(),
                ((com.hbm.items.weapon.sedna.mags.MagazineFullReload) mag).acceptedBullets.stream().map(b -> ((GrenadeType) b).kind).toList());
        BulletConfig he = Gl54Ammo.he();
        assertSame(he, Gl54Ammo.he());
        assertEquals(Gl54Grenade.SPEED, he.velocity);
        assertEquals(Gl54Grenade.GRAVITY, he.gravity);
        assertEquals(Gl54Grenade.LIFE, he.expires);
        assertNotNull(he.casing);
        assertNotNull(he.onImpact);
        assertNotNull(he.onUpdate);
    }

    private static void assertSame(Object a, Object b) {
        assertTrue(a == b);
    }

    @Test
    void cameraKickIsHalfOfA40MmLaunchers() {
        assertEquals(2F, Gl54Gun.KICK_UP);
        assertEquals(0.25F, Gl54Gun.KICK_UP_SPREAD);
        assertEquals(0.5F, Gl54Gun.KICK_SIDE_SPREAD);
    }
}
