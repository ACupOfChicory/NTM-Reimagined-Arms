package acup.ntmarms;

import com.hbm.items.CreativeContents;
import com.hbm.registration.Registrar;
import com.hbm.registration.RegistryHandle;

import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;

/**
 * The universal ammo bag, for creative: while it lies in the inventory a gun finds every round it takes there, without
 * end, and nothing has to be put into it (AmmoLock's and GrenadeMagazine's shelves ask {@link #in}; the rules are
 * core's, AmmoLockBase and MagReload). It opens nothing. Looks as NTM's infinite ammo bag, with the enchantment glint;
 * no recipe and no loot.
 */
public final class UniversalBag {
    private static RegistryHandle<Item> item;

    private UniversalBag() {
    }

    public static void register(IEventBus modBus) {
        ModRegistrar.subscribe(modBus);
        item = Registrar.registerItem(ModRegistrar.NAMESPACE + ":universal_ammo_bag", Item::new,
                () -> new Item.Properties().stacksTo(1).component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true));
        // after NTM's ammo bags
        CreativeContents.insertAfter(CreativeContents.Tab.CONSUMABLES, Identifier.fromNamespaceAndPath("hbm", "ammo_bag_infinite"), () -> new ItemStack(item.get()));
    }

    /** one lies in that inventory itself (one in a bag in it does not count) */
    public static boolean in(Container inv) {
        if (item == null) return false;
        Item bag = item.get();
        for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).getItem() == bag) return true;
        return false;
    }
}
