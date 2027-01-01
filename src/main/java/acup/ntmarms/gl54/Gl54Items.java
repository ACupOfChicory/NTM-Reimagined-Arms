package acup.ntmarms.gl54;

import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.registration.Registrar;
import com.hbm.registration.RegistryHandle;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;

// The mod's items of its own: the GL-54 grenade launcher and its 20 mm grenades, and the data components of them. They are
// registered the way NTM registers its own (Registrar), in the mod's namespace, in the mod's constructor.
public final class Gl54Items {
    public static final String NAMESPACE = "ntmarms";
    public static RegistryHandle<GunBaseNTItem> GUN;
    // the magazines of old, with grenades and empty (OldMagazine)
    public static RegistryHandle<Item> MAG, MAG_EMPTY;
    // the grenades, one item per kind (stack 64), by the kind's key
    public static final java.util.Map<String, RegistryHandle<Item>> GRENADES = new java.util.LinkedHashMap<>();
    // the grenades of a magazine of old
    public static RegistryHandle<DataComponentType<MagContents>> MAG_CONTENTS;
    // the horizontal range the rangefinder last measured, blocks (on the gun; without the swap animation)
    public static RegistryHandle<DataComponentType<Float>> RANGE;
    // the burst's shift from it, blocks (-3..3)
    public static RegistryHandle<DataComponentType<Integer>> OFFSET;
    // the point the rangefinder last found, in the world (the range is its distance, kept for the digits where this is missing)
    public static RegistryHandle<DataComponentType<net.minecraft.world.phys.Vec3>> TARGET;

    // true: the rangefinder is switched off (Gl54Range.smart)
    public static RegistryHandle<DataComponentType<Boolean>> OFF;

    private Gl54Items() {
    }

    public static void register(IEventBus modBus) {
        acup.ntmarms.ModRegistrar.subscribe(modBus);
        MAG_CONTENTS = Registrar.registerDataComponent(NAMESPACE + ":" + Gl54Components.MAG, Gl54Components.mag());
        Registrar.registerDataComponent(NAMESPACE + ":" + Gl54Components.GUN, Gl54Components.gun());
        RANGE = Registrar.registerDataComponent(NAMESPACE + ":" + Gl54Components.RANGE, Gl54Components.range());
        OFFSET = Registrar.registerDataComponent(NAMESPACE + ":" + Gl54Components.OFFSET, Gl54Components.offset());
        TARGET = Registrar.registerDataComponent(NAMESPACE + ":" + Gl54Components.TARGET, Gl54Components.target());
        OFF = Registrar.registerDataComponent(NAMESPACE + ":" + Gl54Components.OFF, Gl54Components.off());
        MAG = Registrar.registerItem(NAMESPACE + ":gl54_mag", OldMagazine::new, () -> new Item.Properties().stacksTo(4));
        MAG_EMPTY = Registrar.registerItem(NAMESPACE + ":gl54_mag_empty", OldMagazine::new, () -> new Item.Properties().stacksTo(4));
        for (GrenadeKind k : GrenadeKind.values()) {
            GRENADES.put(k.key, Registrar.registerItem(NAMESPACE + ":gl54_grenade_" + k.key,
                    props -> new GrenadeItem(props, k.key), () -> new Item.Properties().stacksTo(64)));
        }
        GUN = Registrar.registerItem(NAMESPACE + ":gun_gl54",
                props -> new GunBaseNTItem(GunBaseNTItem.WeaponQuality.A_SIDE, props, Gl54Gun.config()), Item.Properties::new);
        // the gun and its grenades in NTM's weapons tab
        ResourceKey<CreativeModeTab> weapons = ResourceKey.create(Registries.CREATIVE_MODE_TAB, Identifier.fromNamespaceAndPath("hbm", "weapons"));
        modBus.addListener(BuildCreativeModeTabContentsEvent.class, e -> {
            if (!e.getTabKey().equals(weapons)) return;
            e.accept(GUN.get());
            for (var g : GRENADES.values()) e.accept(new ItemStack(g.get()));
        });
    }
}
