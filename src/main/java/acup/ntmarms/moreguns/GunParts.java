package acup.ntmarms.moreguns;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
//? if >=26
import java.util.function.Supplier;

//? if >=26
import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.items.weapon.sedna.GunConfig;
import com.hbm.items.weapon.sedna.Receiver;
import com.hbm.items.weapon.sedna.factory.XFactory44;
import com.hbm.items.weapon.sedna.factory.XFactory556mm;
import com.hbm.items.weapon.sedna.mods.WeaponModBase;
import com.hbm.items.weapon.sedna.mods.XWeaponModManager;
//? if >=26 {
import com.hbm.registration.RegistryHandle;

import acup.ntmarms.ModRegistrar;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.component.TooltipDisplay;
//?}

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** What the weapon table puts on the Mandrake and the Self-Charger: each an item of its own, for its gun alone. */
public final class GunParts {
    private GunParts() {
    }

    public static boolean on(ItemStack gun, String part) {
        //? if >=26 {
        return XWeaponModManager.installed(gun, 0).contains(id(part));
        //?} else {
        /*return XWeaponModManager.hasUpgrade(gun, 0, OwnGunParts.id(part));
        *///?}
    }

    /** the item: it says what it changes */
    static final class PartItem extends Item {
        private final String name;

        PartItem(String name, Properties props) {
            super(props);
            this.name = name;
        }

        @Override
        @SuppressWarnings("deprecation")
        //? if >=26 {
        public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> out, TooltipFlag flag) {
        //?} else {
        /*public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            Consumer<Component> out = lines::add;
        *///?}
            for (String line : Component.translatable("ntmarms.part." + name).getString().split("\n")) out.accept(Component.literal(line).withStyle(ChatFormatting.GRAY));
        }
    }

    //? if >=26 {
    private static Identifier id(String part) {
        return Identifier.fromNamespaceAndPath(ModRegistrar.NAMESPACE, part);
    }

    private static final class Part extends WeaponModBase {
        private final String name;

        Part(String name) {
            super(PRIORITY_MULTIPLICATIVE, switch (name) {
                case OwnGunParts.LASER -> Slot.UNDERBARREL;
                case OwnGunParts.GRAVITY -> Slot.RECEIVER;
                case OwnGunParts.SHOCKER -> Slot.BAYONET;
                case OwnGunParts.COMPRESSOR -> Slot.ENGINE;
                default -> Slot.SCOPE;
            });
            this.name = name;
        }

        @Override
        protected void operations(Operations ops) {
            switch (name) {
                case OwnGunParts.LASER -> ops.scale(Receiver.SPREAD_INNATE, OwnGunParts.LASER_SPREAD).scale(Receiver.SPREAD_HIPFIRE, OwnGunParts.LASER_SPREAD);
                case OwnGunParts.COMPRESSOR -> ops.scale(Receiver.BASE_DAMAGE, OwnGunParts.COMPRESSOR_DAMAGE);
                case OwnGunParts.SCOPE_2X -> ops.set(GunConfig.SCOPE_TEXTURE, XFactory44.scope_lilmac);
                case OwnGunParts.SCOPE_4X -> ops.set(GunConfig.SCOPE_TEXTURE, XFactory556mm.scope);
                default -> {
                }
            }
        }
    }

    /**
     * NTM lets another mod vary a part of its own for a gun (XWeaponModManager.variant), not bring a part. It asks for the
     * part to vary once its own are all there, and is given a new one then.
     */
    static void register() {
        for (String name : OwnGunParts.NAMES) XWeaponModManager.variant(RegistryHandle.of(id(name), () -> declare(name)), gun(name), ops -> {
        });
    }

    private static RegistryHandle<GunBaseNTItem> gun(String part) {
        return OwnGuns.GUNS.get(OwnGunParts.gun(part));
    }

    @SuppressWarnings("unchecked")
    private static XWeaponModManager.Declaration declare(String name) {
        RegistryHandle<Item> item = OwnGuns.PARTS.get(name);
        try {
            Class<?> fits = Class.forName(XWeaponModManager.class.getName() + "$ModItem");
            var make = fits.getDeclaredConstructor(RegistryHandle.class, Supplier.class);
            var guns = fits.getDeclaredMethod("guns", WeaponModBase.class, List.class);
            var all = XWeaponModManager.class.getDeclaredField("BY_ITEM");
            make.setAccessible(true);
            guns.setAccessible(true);
            all.setAccessible(true);
            Object part = make.newInstance(item, (Supplier<ItemStack>) () -> new ItemStack(item.get()));
            ((Map<Item, Object>) all.get(null)).put(item.get(), part);
            return (XWeaponModManager.Declaration) guns.invoke(part, new Part(name), List.of(gun(name)));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("NTM's weapon table takes no part of another mod: " + name, e);
        }
    }
    //?} else {
    /*private static final class Part extends WeaponModBase {
        private final String name;

        Part(String name) {
            super(OwnGunParts.id(name), OwnGunParts.place(name));
            this.name = name;
        }

        @Override
        public <T> T eval(T base, ItemStack gun, String key, Object parent) {
            if (name.equals(OwnGunParts.LASER) && (key.equals(Receiver.F_SPREADINNATE) || key.equals(Receiver.F_SPREADHIPFIRE))) return cast((Float) base * OwnGunParts.LASER_SPREAD, base);
            if (name.equals(OwnGunParts.COMPRESSOR) && key.equals(Receiver.F_BASEDAMAGE)) return cast((Float) base * OwnGunParts.COMPRESSOR_DAMAGE, base);
            if (name.equals(OwnGunParts.SCOPE_2X) && key.equals(GunConfig.O_SCOPETEXTURE)) return cast(XFactory44.scope_lilmac, base);
            if (name.equals(OwnGunParts.SCOPE_4X) && key.equals(GunConfig.O_SCOPETEXTURE)) return cast(XFactory556mm.scope, base);
            return base;
        }
    }

    static void register() {
        // NTM's own first: it makes none once any is there
        XWeaponModManager.init();
        for (String name : OwnGunParts.NAMES) {
            Item item = OwnGuns.PARTS.get(name).get(), gun = OwnGuns.GUNS.get(OwnGunParts.gun(name)).get();
            new XWeaponModManager.WeaponModDefinition(() -> new ItemStack(item), item).addMod(gun, new Part(name));
        }
    }
    *///?}
}
