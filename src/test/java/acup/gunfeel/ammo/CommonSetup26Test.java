package acup.gunfeel.ammo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.hbm.items.ModDataComponents;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.items.weapon.sedna.GunConfig;
import com.hbm.items.weapon.sedna.GunStateData;
import com.hbm.items.weapon.sedna.Receiver;
import com.hbm.items.weapon.sedna.factory.XFactory12ga;
import com.hbm.items.weapon.sedna.factory.XFactory50;
import com.hbm.items.weapon.sedna.factory.XFactory556mm;
import com.hbm.items.weapon.sedna.factory.XFactory762mm;
import com.hbm.items.weapon.sedna.factory.XFactoryFlamer;
import com.hbm.items.weapon.sedna.mags.Magazine;
import com.hbm.items.weapon.sedna.mags.MagazineBelt;
import com.hbm.items.weapon.sedna.mags.MagazineFullReload;
import com.hbm.registration.RegistryHandle;

import acup.gunfeel.AmmoLock;
import acup.gunfeel.NtmApi;
import acup.gunfeel.shock.ShockAmmo;
import net.minecraft.SharedConstants;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

// What the mod does at the common setup, with guns of NTM's in the registry and no stack of them possible yet: an error
// there stops the game on its loading screen, and neither the mixin check nor a test of one round sees it.
class CommonSetup26Test {
    private static final Map<String, GunBaseNTItem> GUNS = new TreeMap<>();

    @BeforeAll
    static void guns() throws Exception {
        Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        // the game's registries without a game: a loader in production with no mods (as Gl54GunTest)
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
            if (ModDataComponents.GUN_STATE == null) ModDataComponents.GUN_STATE = RegistryHandle.bound(Identifier.fromNamespaceAndPath("hbm", "gun_state"),
                    DataComponentType.<GunStateData>builder().persistent(GunStateData.CODEC).build());
            // the rounds NTM makes with its items (they need its blocks, and those a Minecraft its access transformer has opened)
            if (XFactory12ga.g12 == null) XFactory12ga.g12 = new BulletConfig();
            if (XFactory556mm.r556_sp == null) XFactory556mm.r556_sp = new BulletConfig();
            if (XFactory762mm.r762_sp == null) XFactory762mm.r762_sp = new BulletConfig();
            if (XFactory50.bmg50_sp == null) XFactory50.bmg50_sp = new BulletConfig();
            for (Field flame : XFactoryFlamer.class.getFields())
                if (flame.getType() == BulletConfig.class && flame.get(null) == null) flame.set(null, new BulletConfig());
            ((MappedRegistry<Item>) BuiltInRegistries.ITEM).unfreeze(false);
            // a pair as the akimbo guns are, a belt as the miniguns'
            gun("gun_maresleg_akimbo", new MagazineFullReload(0, 6).addConfigs(XFactory12ga.g12), new MagazineFullReload(1, 6).addConfigs(XFactory12ga.g12));
            gun("gun_g3", new MagazineFullReload(0, 30).addConfigs(XFactory556mm.r556_sp));
            gun("gun_minigun", new MagazineBelt().addConfigs(XFactory762mm.r762_sp));
            gun("gun_amat", new MagazineFullReload(0, 7).addConfigs(XFactory50.bmg50_sp));
            gun("gun_m2", new MagazineBelt().addConfigs(XFactory50.bmg50_sp));
        } finally {
            current.set(was);
        }
    }

    // a gun of NTM's class with a config a magazine
    private static void gun(String name, Magazine<?>... magazines) {
        Identifier id = Identifier.fromNamespaceAndPath("hbm", name);
        GunConfig.Builder[] configs = Stream.of(magazines).map(m -> GunConfig.builder().rec(Receiver.builder().mag(m))).toArray(GunConfig.Builder[]::new);
        GUNS.put(name, Registry.register(BuiltInRegistries.ITEM, id, new GunBaseNTItem(GunBaseNTItem.WeaponQuality.A_SIDE,
                new Item.Properties().setId(ResourceKey.create(Registries.ITEM, id)), configs)));
    }

    // the classes whose setup() the mod puts into the common setup, found in the sources: a new one is run here as well
    private static List<Class<?>> setups() throws IOException, ClassNotFoundException {
        List<Class<?>> out = new ArrayList<>();
        Path root = Path.of("src/main/java");
        Pattern call = Pattern.compile("FMLCommonSetupEvent\\.class,\\s*\\w+ -> \\w+\\.enqueueWork\\((\\w+)::setup\\)");
        List<Path> files;
        try (Stream<Path> s = Files.walk(root)) {
            files = s.filter(p -> p.toString().endsWith(".java")).sorted().toList();
        }
        for (Path p : files) {
            Matcher m = call.matcher(Files.readString(p));
            while (m.find()) out.add(Class.forName(root.relativize(p.resolveSibling(m.group(1))).toString().replace('/', '.')));
        }
        return out;
    }

    private static int magazines(String name, BulletConfig round) {
        GunBaseNTItem gun = GUNS.get(name);
        int n = 0;
        ItemStack none = ItemStack.EMPTY;
        for (int c = 0; c < gun.getConfigCount(); c++)
            for (Receiver r : NtmApi.receivers(gun.getConfig(none, c), none))
                if (AmmoLock.accepted(r.getMagazine(none)).contains(round)) n++;
        return n;
    }

    @Test
    void everySetupRunsAndTheRoundsAreInTheGuns() throws Exception {
        List<Class<?>> setups = setups();
        assertTrue(setups.containsAll(List.of(ShockAmmo.class, RubberSlug.class, Duplex.class, NuclearBmg.class, FlamerGravity.class)), setups.toString());
        for (int time = 0; time < 2; time++) {
            for (Class<?> c : setups) {
                Method setup = c.getDeclaredMethod("setup");
                setup.setAccessible(true);
                setup.invoke(null);
            }
        }
        assertEquals(2, magazines("gun_maresleg_akimbo", ShockAmmo.config()));
        assertEquals(2, magazines("gun_maresleg_akimbo", RubberSlug.config()));
        assertEquals(1, magazines("gun_g3", Duplex.r556()));
        assertEquals(1, magazines("gun_minigun", Duplex.r762()));
        assertEquals(1, magazines("gun_amat", NuclearBmg.config()));
        assertEquals(0, magazines("gun_m2", NuclearBmg.config()), "only the AMAT rifles take it");
        assertEquals(0, magazines("gun_g3", ShockAmmo.config()));
    }
}
