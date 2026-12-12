package acup.gunfeel;

import java.util.Locale;

import org.jspecify.annotations.Nullable;

import com.hbm.inventory.RecipesCommon.ComparableStack;
import com.hbm.items.ItemAmmoEnums.Ammo240Shell;
import com.hbm.items.ModItems;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.factory.GunFactory.EnumAmmo;
import com.hbm.items.weapon.sedna.factory.GunFactory.EnumAmmoSecret;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * An ammunition item's id as 26.2 has it, the key of the mod's settings and of core's rules. There each round is an item of
 * its own (hbm:ammo_standard_g40_he); on 1.7.10 they are one item, the round its damage value (an enum's ordinal).
 */
public final class AmmoNames {
    private AmmoNames() {
    }

    private static final String[] STANDARD = names("ammo_standard", EnumAmmo.values()), SECRET = names("ammo_secret", EnumAmmoSecret.values()),
            SHELL = names("ammo_shell", Ammo240Shell.values());

    private static String[] names(String item, Enum<?>[] rounds) {
        String[] out = new String[rounds.length];
        for (int i = 0; i < out.length; i++) out[i] = "hbm:" + item + "_" + rounds[i].name().toLowerCase(Locale.ROOT);
        return out;
    }

    static {
        // 26.2's plain 240 mm shell has no word after the item's name
        SHELL[Ammo240Shell.STOCK.ordinal()] = "hbm:ammo_shell";
    }

    /** the id of the item a round is loaded from; null: none */
    public static @Nullable String of(@Nullable BulletConfig round) {
        ComparableStack ammo = round == null ? null : round.ammo;
        return ammo == null || ammo.item == null ? null : of(ammo.item, ammo.meta);
    }

    public static @Nullable String of(@Nullable ItemStack stack) {
        return stack == null || stack.getItem() == null ? null : of(stack.getItem(), stack.getItemDamage());
    }

    public static String of(Item item, int meta) {
        String[] rounds = item == ModItems.ammo_standard ? STANDARD : item == ModItems.ammo_secret ? SECRET : item == ModItems.ammo_shell ? SHELL : null;
        return rounds != null && meta >= 0 && meta < rounds.length ? rounds[meta] : ItemNames.of(item);
    }

    /** {@link #of} in NTM's namespace without it; null for another mod's item or none */
    static @Nullable String path(@Nullable BulletConfig round) {
        String id = of(round);
        return id != null && id.startsWith("hbm:") ? id.substring(4) : null;
    }
}
