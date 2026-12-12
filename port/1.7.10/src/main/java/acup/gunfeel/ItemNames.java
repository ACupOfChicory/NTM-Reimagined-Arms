package acup.gunfeel;

import acup.gunfeel.host.ItemTable;
import net.minecraft.item.Item;

/**
 * 1.7.10's ItemTable: an item's registry id by its number (ItemNumbers) as 26.2 writes it: NTM's "hbm:item.gun_g3" is
 * "hbm:gun_g3". Worked out once a number.
 */
public final class ItemNames implements ItemTable {
    /** by number; grown under the lock, read without it (an array once filled in is never changed) */
    private volatile String[] names = {"minecraft:air"};

    @Override
    public String name(int number) {
        String[] a = names;
        if (number >= 0 && number < a.length && a[number] != null) return a[number];
        return fill(number);
    }

    private synchronized String fill(int number) {
        String[] a = names;
        if (number >= 0 && number < a.length && a[number] != null) return a[number];
        Item item = ItemNumbers.item(number);
        if (item == null) throw new IllegalArgumentException("no item has number " + number);
        String raw = Item.itemRegistry.getNameForObject(item);
        if (raw == null) throw new IllegalArgumentException("item " + number + " is not in the game's registry: " + item);
        String n = canonical(raw);
        String[] b = java.util.Arrays.copyOf(a, Math.max(a.length, Math.max(64, Integer.highestOneBit(number) << 1)));
        b[number] = n;
        names = b;
        return n;
    }

    /** the item's id in the mod's form, the key of its settings */
    public static String of(Item item) {
        return Held.TABLE.name(ItemNumbers.number(item));
    }

    // core's one table, not a second with numbers worked out again
    private static final class Held {
        static final ItemTable TABLE = CoreServices.load(ItemTable.class, ItemTable.MISSING);
    }

    /** the registry's name with a namespace and without the "item."/"tile." some mods (NTM) register with */
    static String canonical(String raw) {
        int c = raw.indexOf(':');
        String ns = c < 0 ? "minecraft" : raw.substring(0, c), path = raw.substring(c + 1);
        if (path.startsWith("item.") || path.startsWith("tile.")) path = path.substring(5);
        return ns + ":" + path;
    }
}
