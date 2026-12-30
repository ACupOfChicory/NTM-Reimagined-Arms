package acup.gunfeel;

import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import com.hbm.items.weapon.sedna.GunConfig;
import com.hbm.items.weapon.sedna.Receiver;
import com.hbm.items.weapon.sedna.mags.MagazineSingleReload;
import com.hbm.items.weapon.sedna.mods.IWeaponMod;
import com.hbm.items.weapon.sedna.mods.WeaponModBase;
import com.hbm.items.weapon.sedna.mods.XWeaponModManager;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class RowParts {
    private static final int FIRST_ID = 74000;
    private static final float FOR_EVER = 1E9F;

    private static final Set<String> KNOWN = new HashSet<>();
    private static final Map<Object, MagazineSingleReload> MAGAZINES = Collections.synchronizedMap(new IdentityHashMap<>());

    private RowParts() {
    }

    private static final class Part extends WeaponModBase {
        final String row;
        final int level;

        Part(int id, String row, int level) {
            super(id, "GUNFEEL_ROW");
            this.row = row;
            this.level = level;
        }

        @Override
        public <T> T eval(T base, ItemStack gun, String key, Object parent) {
            return base;
        }

        @Override
        public void onInstall(ItemStack gun, ItemStack mod, int index) {
            if (fits(this, gun)) StackRows.setLevel(gun, level);
        }

        @Override
        public void onUninstall(ItemStack gun, ItemStack mod, int index) {
            if (fits(this, gun)) StackRows.setLevel(gun, 0);
        }
    }

    public static synchronized void register() {
        int id = FIRST_ID;
        for (RowFile.Row row : StackRows.all().values()) {
            if (!KNOWN.add(row.id())) continue;
            Item gun = BuiltInRegistries.ITEM.get(ResourceLocation.parse(row.gun()));
            for (RowFile.Level level : row.levels()) {
                int own = id++;
                if (level.item() == null) continue;
                Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(level.item()));
                if (!(gun instanceof ItemGunBaseNT) || item == net.minecraft.world.item.Items.AIR) {
                    GunFeel.LOGGER.warn("No {} here", level.item());
                    continue;
                }
                XWeaponModManager.WeaponModDefinition known = XWeaponModManager.stackToMod.get(item);
                if (known == null) known = new XWeaponModManager.WeaponModDefinition(() -> new ItemStack(item), item);
                Part part = new Part(own, row.id(), level.number());
                known.modByGun.put(gun, part);
                XWeaponModManager.modToStack.put(part, () -> new ItemStack(item));
            }
        }
    }

    public static boolean fits(@Nullable IWeaponMod mod, ItemStack gun) {
        if (!(mod instanceof Part part)) return true;
        RowFile.Row row = StackRows.of(gun);
        return row != null && row.id().equals(part.row);
    }

    public static Object number(Object value, ItemStack stack, String key) {
        RowFile.Row row = StackRows.of(stack);
        if (row == null) return value;
        RowFile.Level level = StackRows.level(stack);
        return switch (key) {
            case Receiver.I_DELAYAFTERFIRE -> level.delay();
            case Receiver.F_BASEDAMAGE -> (Float) value * level.damage();
            case Receiver.F_SPREADAMMO -> (Float) value * level.spread();
            case GunConfig.F_DURABILITY -> level.lasting() ? (Object) FOR_EVER : value;
            case Receiver.O_MAGAZINE -> value instanceof MagazineSingleReload mag && mag.capacity != row.rounds() ? magazine(mag, row.rounds()) : value;
            default -> value;
        };
    }

    private static MagazineSingleReload magazine(MagazineSingleReload ntm, int rounds) {
        return MAGAZINES.computeIfAbsent(ntm, k -> {
            MagazineSingleReload own = new MagazineSingleReload(ntm.index, rounds);
            own.acceptedBullets = ntm.acceptedBullets;
            return own;
        });
    }
}
