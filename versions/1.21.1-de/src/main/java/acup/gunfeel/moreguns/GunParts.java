package acup.gunfeel.moreguns;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.hbm.items.weapon.sedna.GunConfig;
import com.hbm.items.weapon.sedna.Receiver;
import com.hbm.items.weapon.sedna.factory.XFactory44;
import com.hbm.items.weapon.sedna.factory.XFactory556mm;
import com.hbm.items.weapon.sedna.mods.WeaponModBase;
import com.hbm.items.weapon.sedna.mods.XWeaponModManager;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** What the weapon table puts on the Mandrake and the Self-Charger: each an item of its own, for its gun alone. */
public final class GunParts {
    public static final String SCOPE_2X = "mandrake_scope", LASER = "mandrake_laser", GRAVITY = "mandrake_gravity", SHOCKER = "mandrake_shocker",
            SCOPE_4X = "selfcharger_scope", COMPRESSOR = "selfcharger_compressor";
    public static final List<String> NAMES = List.of(SCOPE_2X, LASER, GRAVITY, SHOCKER, SCOPE_4X, COMPRESSOR);
    /** the part's group in the gun's model */
    public static final Map<String, String> DRAWN = Map.of(SCOPE_2X, "Scope", LASER, "Laser", GRAVITY, "Gravity", SHOCKER, "Shocker", SCOPE_4X, "Scope", COMPRESSOR, "Compressor");

    static final float LASER_SPREAD = 0.27F, GRAVITY_KICK = 0.35F, COMPRESSOR_DAMAGE = 1.25F;
    // saved with the gun: never change one
    private static final int FIRST_ID = 74500;
    private static final Map<String, Integer> IDS = new HashMap<>();

    static {
        for (String name : NAMES) IDS.put(name, FIRST_ID + NAMES.indexOf(name));
    }

    private GunParts() {
    }

    public static boolean on(ItemStack gun, String part) {
        return XWeaponModManager.hasUpgrade(gun, 0, IDS.get(part));
    }

    /** the item: it says what it changes */
    static final class PartItem extends Item {
        private final String name;

        PartItem(String name, Properties props) {
            super(props);
            this.name = name;
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, java.util.List<Component> lines, TooltipFlag flag) {
            for (String line : Component.translatable("ntmgunfeel.part." + name).getString().split("\n")) lines.add(Component.literal(line).withStyle(ChatFormatting.GRAY));
        }
    }

    private static final class Part extends WeaponModBase {
        private final String name;

        Part(String name) {
            super(IDS.get(name), name.endsWith("scope") ? "SCOPE" : name.toUpperCase(java.util.Locale.ROOT));
            this.name = name;
        }

        @Override
        public <T> T eval(T base, ItemStack gun, String key, Object parent) {
            if (name.equals(LASER) && (key.equals(Receiver.F_SPREADINNATE) || key.equals(Receiver.F_SPREADHIPFIRE))) return cast((Float) base * LASER_SPREAD, base);
            if (name.equals(COMPRESSOR) && key.equals(Receiver.F_BASEDAMAGE)) return cast((Float) base * COMPRESSOR_DAMAGE, base);
            if (name.equals(SCOPE_2X) && key.equals(GunConfig.O_SCOPETEXTURE)) return cast(XFactory44.scope_lilmac, base);
            if (name.equals(SCOPE_4X) && key.equals(GunConfig.O_SCOPETEXTURE)) return cast(XFactory556mm.scope, base);
            return base;
        }
    }

    static void register() {
        // NTM's own first: it makes none once any is there
        XWeaponModManager.init();
        for (String name : NAMES) {
            Item item = OwnGuns.PARTS.get(name).get(), gun = OwnGuns.GUNS.get(name.startsWith("mandrake") ? GunMoves.MANDRAKE : GunMoves.SELF_CHARGER).get();
            new XWeaponModManager.WeaponModDefinition(() -> new ItemStack(item), item).addMod(gun, new Part(name));
        }
    }
}
