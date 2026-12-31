package acup.ntmarms.gas;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.jspecify.annotations.Nullable;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** The armour of the sets NTM protects as a whole, as it registers them (MixinArmorSets): the acid does not get under it. */
public final class ArmorSets {
    private static final Set<Item> ITEMS = ConcurrentHashMap.newKeySet();

    private ArmorSets() {
    }

    /** {@code pieces}: null or air where the set has none */
    public static void add(@Nullable Item... pieces) {
        for (Item piece : pieces) if (piece != null && piece != Items.AIR) ITEMS.add(piece);
    }

    public static void clear() {
        ITEMS.clear();
    }

    public static boolean has(Item item) {
        return ITEMS.contains(item);
    }
}
