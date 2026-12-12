package acup.gunfeel;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.jspecify.annotations.Nullable;

import com.hbm.inventory.RecipesCommon.ComparableStack;
import com.hbm.items.ModItems;
import com.hbm.items.ItemAmmoEnums.Ammo240Shell;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.factory.GunFactory.EnumAmmo;

import net.minecraft.item.Item;

/**
 * The path of a round's ammo item as 26.2 has it ("ammo_standard_g40_he", "ammo_shell_explosive"), "" for none: 1.7.10
 * has one item for all the rounds of a kind, the round its damage value.
 */
public final class AmmoPath {
    private static final Map<BulletConfig, String> PATHS = new ConcurrentHashMap<>();

    private AmmoPath() {
    }

    public static String of(@Nullable BulletConfig config) {
        if (config == null || config.ammo == null || config.ammo.item == null) return "";
        return PATHS.computeIfAbsent(config, c -> path(c.ammo));
    }

    private static String path(ComparableStack ammo) {
        if (ammo.item == ModItems.ammo_standard) return standard(ammo.meta);
        if (ammo.item == ModItems.ammo_shell) return shell(ammo.meta);
        String raw = Item.itemRegistry.getNameForObject(ammo.item);
        if (raw == null) return "";
        String id = ItemNames.canonical(raw);
        return id.startsWith("hbm:") ? id.substring(4) : "";
    }

    private static String standard(int meta) {
        EnumAmmo[] all = EnumAmmo.values();
        return named("ammo_standard", meta < 0 || meta >= all.length ? null : all[meta].name());
    }

    // the plain shell is 26.2's item without a round in its name
    private static String shell(int meta) {
        Ammo240Shell[] all = Ammo240Shell.values();
        return named("ammo_shell", meta <= 0 || meta >= all.length ? null : all[meta].name());
    }

    /** 26.2's path of a round: 1.7.10's item and the constant its damage value stands for */
    static String named(String item, @Nullable String round) {
        return round == null ? item : item + "_" + round.toLowerCase(Locale.ROOT);
    }
}
