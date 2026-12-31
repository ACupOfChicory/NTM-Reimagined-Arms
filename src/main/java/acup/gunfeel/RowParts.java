package acup.gunfeel;

//? if >=26
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
//? if >=26
import java.util.List;
import java.util.Map;
import java.util.Set;
//? if >=26 {
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
//?}

import org.jspecify.annotations.Nullable;

import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.items.weapon.sedna.GunConfig;
import com.hbm.items.weapon.sedna.Receiver;
import com.hbm.items.weapon.sedna.mags.MagazineSingleReload;
//? if >=26 {
import com.hbm.items.weapon.sedna.mods.InstalledWeaponMods;
//?} else {
/*import com.hbm.items.weapon.sedna.mods.IWeaponMod;
*///?}
import com.hbm.items.weapon.sedna.mods.WeaponModBase;
import com.hbm.items.weapon.sedna.mods.XWeaponModManager;
//? if >=26
import com.hbm.registration.RegistryHandle;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
//? if >=26
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class RowParts {
    private static final float FOR_EVER = 1E9F;

    private static final Set<String> KNOWN = new HashSet<>();
    private static final Map<Object, MagazineSingleReload> MAGAZINES = Collections.synchronizedMap(new IdentityHashMap<>());

    private RowParts() {
    }

    //? if >=26 {
    // both saved with a gun or read off it: never change them
    private static final String PARTS = "row/", NUMBERS = "row_numbers/";
    private static final Map<String, Identifier> READY = new ConcurrentHashMap<>();

    private static final class Part extends WeaponModBase {
        final String row;
        final int level;

        // none of a shotgun's own parts goes in that slot
        Part(String row, int level) {
            super(PRIORITY_SET, Slot.DRILL);
            this.row = row;
            this.level = level;
        }

        @Override
        protected void operations(Operations ops) {
        }

        @Override
        protected void onInstall(ServerLevel world, ItemStack gun) {
            if (fits(this, gun)) StackRows.setLevel(gun, level);
        }

        @Override
        protected void onUninstall(ServerLevel world, ItemStack gun) {
            if (fits(this, gun)) StackRows.setLevel(gun, 0);
        }
    }

    /** what a row's level makes of the gun's numbers: read after its real parts, in nobody's list (MixinRowNumbers) */
    private static final class Numbers extends WeaponModBase {
        final RowFile.Row row;
        final RowFile.Level level;

        Numbers(RowFile.Row row, RowFile.Level level) {
            super(PRIORITY_MULT_FINAL);
            this.row = row;
            this.level = level;
        }

        @Override
        protected void operations(Operations ops) {
            ops.set(Receiver.DELAY_AFTER_FIRE, level.delay()).scale(Receiver.BASE_DAMAGE, level.damage()).scale(Receiver.SPREAD_AMMO, level.spread());
            if (level.lasting()) ops.set(GunConfig.DURABILITY, FOR_EVER);
            ops.map(Receiver.MAGAZINE, ntm -> ntm instanceof MagazineSingleReload mag && mag.capacity != row.rounds() ? magazine(mag, row.rounds()) : ntm);
        }
    }

    public static synchronized void register() {
        int id = 0;
        for (RowFile.Row row : StackRows.all().values()) {
            if (!KNOWN.add(row.id())) continue;
            Item gun = item(row.gun());
            for (RowFile.Level level : row.levels()) {
                int own = id++;
                if (!(gun instanceof GunBaseNTItem)) {
                    DebugLog.LOGGER.warn("No {} here", row.gun());
                    continue;
                }
                Identifier numbers = named(NUMBERS + own);
                NtmTable.declare(NtmTable.holder(row.gun(), gun), numbers, new Numbers(row, level));
                READY.put(row.line(level.number()), numbers);
                if (level.item() == null) continue;
                Item item = item(level.item());
                if (item == net.minecraft.world.item.Items.AIR) DebugLog.LOGGER.warn("No {} here", level.item());
                else NtmTable.accept(level.item(), item, gun, named(PARTS + own), new Part(row.id(), level.number()));
            }
        }
    }

    private static Identifier named(String path) {
        return Identifier.fromNamespaceAndPath("ntmgunfeel", path);
    }

    private static Item item(String id) {
        return McApi.value(BuiltInRegistries.ITEM, Identifier.parse(id));
    }

    /** NTM's table of parts, which takes none of another mod's by itself (as GunParts) */
    private static final class NtmTable {
        private static final Class<?> ITEM = type();

        private static Class<?> type() {
            try {
                return Class.forName(XWeaponModManager.class.getName() + "$ModItem");
            } catch (ClassNotFoundException e) {
                throw closed(e);
            }
        }

        private static IllegalStateException closed(ReflectiveOperationException e) {
            return new IllegalStateException("NTM's weapon table takes no part of another mod", e);
        }

        static Object holder(String id, Item item) {
            try {
                var make = ITEM.getDeclaredConstructor(RegistryHandle.class, Supplier.class);
                make.setAccessible(true);
                return make.newInstance(RegistryHandle.of(Identifier.parse(id), () -> item), (Supplier<ItemStack>) () -> new ItemStack(item));
            } catch (ReflectiveOperationException e) {
                throw closed(e);
            }
        }

        static XWeaponModManager.Declaration declare(Object holder, Identifier id, WeaponModBase part) {
            try {
                var declare = ITEM.getDeclaredMethod("declare", Identifier.class, WeaponModBase.class);
                declare.setAccessible(true);
                return (XWeaponModManager.Declaration) declare.invoke(holder, id, part);
            } catch (ReflectiveOperationException e) {
                throw closed(e);
            }
        }

        // past ModItem.bind: the gun's tooltip lists what is bound
        @SuppressWarnings("unchecked")
        static void accept(String name, Item item, Item gun, Identifier id, WeaponModBase part) {
            try {
                var all = XWeaponModManager.class.getDeclaredField("BY_ITEM");
                var guns = ITEM.getDeclaredField("guns");
                all.setAccessible(true);
                guns.setAccessible(true);
                Object holder = ((Map<Item, Object>) all.get(null)).computeIfAbsent(item, i -> holder(name, i));
                ((Map<Item, XWeaponModManager.Declaration>) guns.get(holder)).put(gun, declare(holder, id, part));
            } catch (ReflectiveOperationException e) {
                throw closed(e);
            }
        }
    }

    public static boolean fits(@Nullable WeaponModBase mod, ItemStack gun) {
        if (!(mod instanceof Part part)) return true;
        RowFile.Row row = StackRows.of(gun);
        return row != null && row.id().equals(part.row);
    }

    /** a gun's parts with its row's numbers among them */
    public static InstalledWeaponMods numbers(InstalledWeaponMods ntm, ItemStack stack) {
        RowFile.Row row = READY.isEmpty() ? null : StackRows.of(stack);
        Identifier own = row == null ? null : READY.get(row.line(StackRows.level(stack).number()));
        if (own == null) return ntm;
        List<Identifier> all = new ArrayList<>(ntm.ids());
        all.add(own);
        return InstalledWeaponMods.of(stack.getItem(), all);
    }

    /** the parts alone */
    public static List<Identifier> parts(List<Identifier> ids) {
        return READY.isEmpty() || ids.isEmpty() || !READY.containsValue(ids.getLast()) ? ids : List.copyOf(ids.subList(0, ids.size() - 1));
    }
    //?} else {
    /*private static final int FIRST_ID = 74000;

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
            Item gun = BuiltInRegistries.ITEM.get(Identifier.parse(row.gun()));
            for (RowFile.Level level : row.levels()) {
                int own = id++;
                if (level.item() == null) continue;
                Item item = BuiltInRegistries.ITEM.get(Identifier.parse(level.item()));
                if (!(gun instanceof GunBaseNTItem) || item == net.minecraft.world.item.Items.AIR) {
                    DebugLog.LOGGER.warn("No {} here", level.item());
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
    *///?}

    private static MagazineSingleReload magazine(MagazineSingleReload ntm, int rounds) {
        return MAGAZINES.computeIfAbsent(ntm, k -> {
            MagazineSingleReload own = new MagazineSingleReload(ntm.index, rounds);
            own.acceptedBullets = ntm.acceptedBullets;
            return own;
        });
    }
}
