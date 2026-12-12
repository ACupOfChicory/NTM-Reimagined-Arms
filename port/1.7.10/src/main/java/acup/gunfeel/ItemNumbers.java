package acup.gunfeel;

import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * The mod's own number of an item (Body.held), by the Item object; 0 is the empty hand (1.7.10 has no air item, a null
 * stack). Not the game's id: Forge renumbers items when a client joins a server.
 */
final class ItemNumbers {
    private static final ConcurrentHashMap<Item, Integer> NUMBERS = new ConcurrentHashMap<>();
    /** the items by number (ItemNames), written under add's lock */
    private static final ConcurrentHashMap<Integer, Item> ITEMS = new ConcurrentHashMap<>();
    private static int next = 1;

    private ItemNumbers() {
    }

    static int number(ItemStack stack) {
        return stack == null || stack.getItem() == null || stack.stackSize <= 0 ? 0 : number(stack.getItem());
    }

    static int number(Item item) {
        Integer n = NUMBERS.get(item);
        return n != null ? n : add(item);
    }

    private static synchronized int add(Item item) {
        Integer n = NUMBERS.get(item);
        if (n != null) return n;
        int m = next++;
        ITEMS.put(m, item);
        NUMBERS.put(item, m);
        return m;
    }

    /** the item with this number, null for a number none has (and for 0, the empty hand's) */
    static Item item(int number) {
        return ITEMS.get(number);
    }
}
