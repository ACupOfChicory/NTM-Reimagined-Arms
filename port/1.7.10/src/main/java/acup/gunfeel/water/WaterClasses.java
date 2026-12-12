package acup.gunfeel.water;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.jspecify.annotations.Nullable;

import com.hbm.items.ItemAmmoEnums;
import com.hbm.items.ModItems;
import com.hbm.items.weapon.grenade.ItemGrenadeFilling;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.factory.GunFactory;

import acup.gunfeel.ammo.NewAmmoBase;
import acup.gunfeel.water.WaterClass.Expansion;
import acup.gunfeel.water.WaterClass.Fuze;
import net.minecraft.item.Item;

// What NTM's bullet config says of a bullet in water: its WaterClass, its expansion, its fuze and whether it sets
// alight, read off the config (its ammo item's name, its numbers, NTM's own configs). The classes themselves, by name
// and numbers, are core's (WaterClass).
public final class WaterClasses {
    private WaterClasses() {
    }

    // the class of a bullet NTM fires
    public static WaterClass of(@Nullable BulletConfig c) {
        if (c == null) return WaterClass.PISTOL;
        // a grenade's fragments and bomblets: no ammo of their own, they slow like buckshot
        if (c.ammo == null && (c == ItemGrenadeFilling.fragmentation || c == ItemGrenadeFilling.pellets || c == ItemGrenadeFilling.pellets_heavy))
            return WaterClass.SHOT;
        return WaterClass.of(ammoName(c), c.pType == BulletConfig.ProjectileType.BEAM, c.projectilesMax, c.armorThresholdNegation,
                c.armorPiercingPercent, c.velocity, c.onImpact != null);
    }

    // how the bullet expands in water (WaterClass.Expansion), null: it does not
    public static @Nullable Expansion expansion(@Nullable BulletConfig c) {
        return Expansion.of(ammoName(c));
    }

    private static final Map<BulletConfig, Fuze> CACHE = new ConcurrentHashMap<>();

    // how the bullet goes off (WaterClass.Fuze); asked every tick of a bullet: kept per config
    public static Fuze fuze(@Nullable BulletConfig c) {
        if (c == null) return Fuze.NONE;
        return CACHE.computeIfAbsent(c, WaterClasses::find);
    }

    private static Fuze find(BulletConfig c) {
        // a cluster grenade's bomblets blow up where they land (ItemGrenadeFilling.pellets)
        if (c.ammo == null && (c == ItemGrenadeFilling.pellets || c == ItemGrenadeFilling.pellets_heavy)) return Fuze.IMPACT;
        if (fuzeField(c) != null) return Fuze.IMPACT;
        return Fuze.of(ammoName(c));
    }

    // NTM 1.7.10 keeps a pile's debris elsewhere (26.2: XFactoryPile.debris)
    private static final String[] PILE = {"com.hbm.tileentity.machine.pile.TileEntityPileCore", "pile_debris"};
    private static volatile @Nullable Map<BulletConfig, String> fields;

    // the WaterClass.Fuze.IMPACT_FIELDS name of this config, or null
    public static @Nullable String fuzeField(BulletConfig c) {
        Map<BulletConfig, String> f = fields;
        if (f == null) {
            f = NtmFields.map();
            NtmFields.configs(f, Fuze.IMPACT_FIELDS);
            NtmFields.configs(f, PILE);
            // none found: asked before NTM made its configs, try again later
            if (!f.isEmpty()) fields = f;
        }
        return f.get(c);
    }

    // sets a target alight where it hits (phosphorus, fire): under water it does not
    public static boolean incendiary(@Nullable BulletConfig c) {
        return c != null && (WaterClass.incendiary(ammoName(c)) || c.onImpact != null && c.onImpact == NtmFields.R556_INCENDIARY.get());
    }

    // The ammo item's path as 26.2 has it (hbm:<path>), "" when it has none: NTM 1.7.10's ammo is one item with
    // metadata, by GunFactory.EnumAmmo (ammo_standard), EnumAmmoSecret, the turret's Ammo240Shell, the fire
    // extinguisher's 0 water, 1 foam, 2 sand; other items by their registry name without "item."
    static String ammoName(@Nullable BulletConfig c) {
        if (c == null) return "";
        // a round of the mod's: as the NTM round it is made after (a Duplex round its SP, the rubber slug the slug)
        c = (BulletConfig) NewAmmoBase.waterLike(c);
        if (c.ammo == null || c.ammo.item == null) return "";
        Item item = c.ammo.item;
        int meta = c.ammo.meta;
        if (item == ModItems.ammo_standard) return name("ammo_standard_", GunFactory.EnumAmmo.values(), meta);
        if (item == ModItems.ammo_secret) return name("ammo_secret_", GunFactory.EnumAmmoSecret.values(), meta);
        if (item == ModItems.ammo_shell) return meta == 0 ? "ammo_shell" : name("ammo_shell_", ItemAmmoEnums.Ammo240Shell.values(), meta);
        if (item == ModItems.ammo_fireext) return meta == 1 ? "ammo_fireext_foam" : meta == 2 ? "ammo_fireext_sand" : "ammo_fireext";
        String n = Item.itemRegistry.getNameForObject(item);
        if (n == null || !n.startsWith("hbm:")) return "";
        n = n.substring(4);
        return n.startsWith("item.") ? n.substring(5) : n;
    }

    private static String name(String kind, Enum<?>[] all, int meta) {
        return meta >= 0 && meta < all.length ? kind + all[meta].name().toLowerCase(Locale.ROOT) : "";
    }
}
