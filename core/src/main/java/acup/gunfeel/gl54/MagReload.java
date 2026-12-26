package acup.gunfeel.gl54;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.CoreServices;
import acup.gunfeel.host.MagShelf;

/**
 * The GL-54's magazine on the gun and in the inventory (what it is and why: 26.2's {@code GrenadeMagazine}): what R
 * loads, whether a swap would change anything, the swap itself (one magazine off its stack, the old one poured or given
 * back, to the floor when there is no room), the dev stand's and a mob's fill, and the inventory's magazines as lists.
 * The gun, the stacks and the inventory are the version's, reached through {@link MagShelf}; the rules of a swap are
 * {@link MagSwap}'s and {@link MagLogic}'s. With the universal ammo bag in the inventory there is a full magazine of every
 * kind besides those that lie there, all without end: a swap takes none and gives none back. All on the thread the game reloads on.
 */
public final class MagReload {
    private static final class Ports {
        static final MagShelf SHELF = CoreServices.load(MagShelf.class, MagShelf.MISSING);
    }

    private MagReload() {
    }

    /** The gun filled up or cut down to that many (the dev stand, a mob): missing grenades are HE; none empties it. */
    public static void setAmount(Object gun, int amount) {
        setAmount(gun, amount, Ports.SHELF);
    }

    static void setAmount(Object gun, int amount, MagShelf p) {
        GunMag g = p.gunMag(gun);
        if (amount <= 0) {
            p.setGunMag(gun, new GunMag(List.of(), "", g.want(), g.inserted(), false));
            return;
        }
        List<String> all = new ArrayList<>();
        if (g.hasChamber()) all.add(g.chamber());
        all.addAll(g.mag());
        while (all.size() < amount) all.add(GrenadeKind.HE.key);
        while (all.size() > amount) all.remove(all.size() - 1);
        p.setGunMag(gun, new GunMag(all.subList(1, all.size()), all.get(0), g.want(), true, false));
    }

    /**
     * What R would load: exactly the contents the wheel chose or the gun last took, as a list of grenades in fire order;
     * with none of those about, the fullest magazine there is (MagLogic.wantedContents).
     */
    public static List<String> wanted(Object gun, @Nullable Object inv) {
        return wanted(gun, inv, Ports.SHELF);
    }

    static List<String> wanted(Object gun, @Nullable Object inv, MagShelf p) {
        GunMag g = p.gunMag(gun);
        return MagLogic.wantedContents(g.want(), p.locked(gun), magazines(inv, p));
    }

    /** Would a swap change anything; right after one the decider asks once more and must hear no (fresh). */
    public static boolean canReload(Object mag, Object gun, @Nullable Object inv) {
        return canReload(mag, gun, inv, Ports.SHELF);
    }

    static boolean canReload(Object mag, Object gun, @Nullable Object inv, MagShelf p) {
        GunMag g = p.gunMag(gun);
        if (g.fresh()) return false;
        if (inv == null) return g.count() < p.getCapacity(mag, gun) + 1;
        return MagSwap.of(g, magazines(inv, p), wanted(gun, inv, p), p.locked(gun)) != null;
    }

    /** The swap: a mob (no inventory) gets a full magazine of HE; a player the one MagSwap picks. */
    public static void reloadAction(Object mag, Object gun, @Nullable Object inv) {
        reloadAction(mag, gun, inv, Ports.SHELF);
    }

    static void reloadAction(Object mag, Object gun, @Nullable Object inv, MagShelf p) {
        GunMag g = p.gunMag(gun);
        if (inv == null) {
            List<String> full = Collections.nCopies(p.getCapacity(mag, gun), GrenadeKind.HE.key);
            p.setGunMag(gun, g.withMagazine(full, full));
            return;
        }
        List<List<String>> mags = magazines(inv, p);
        MagSwap swap = MagSwap.of(g, mags, wanted(gun, inv, p), p.locked(gun));
        if (swap == null) return;
        if (p.universal(inv)) {
            p.setGunMag(gun, swap.gun());
            return;
        }
        // one magazine off the stack it lay in (magazines stack to 4)
        p.removeItem(inv, swap.taken(), 1);
        p.setGunMag(gun, swap.gun());
        if (swap.pourSlot() >= 0) {
            Object target = p.getItem(inv, swap.pourSlot());
            if (p.getCount(target) > 1) {
                // one of an identical stack is filled up: it leaves the stack, and merges back if another is like it
                p.shrink(target, 1);
                giveBack(inv, swap.pourContents(), p);
            } else {
                p.setContents(target, swap.pourContents());
            }
        }
        // the old magazine back: an item of its own (an empty one, a mixed one, what did not fit a pour)
        if (swap.back() != null) giveBack(inv, swap.back(), p);
    }

    // a magazine with those grenades into the inventory (an identical stack takes it), the floor if there is no room; a
    // container that is neither a player's inventory nor a simple one gets nothing
    static void giveBack(Object inv, List<String> contents, MagShelf p) {
        Object back = p.magazine(contents);
        if (p.isPlayerInventory(inv)) {
            p.add(inv, back);
            if (!p.isEmpty(back)) p.drop(inv, back);
        } else if (p.isSimpleContainer(inv)) {
            p.addItem(inv, back);
        }
    }

    /**
     * The contents of every slot of the container (a list of the same size; null where there is no magazine with grenades);
     * with the universal bag there a full magazine of each kind after them.
     */
    public static List<List<String>> magazines(@Nullable Object inv) {
        return magazines(inv, Ports.SHELF);
    }

    static List<List<String>> magazines(@Nullable Object inv, MagShelf p) {
        List<List<String>> out = new ArrayList<>();
        if (inv == null) return out;
        for (int i = 0; i < p.getContainerSize(inv); i++) out.add(p.contents(p.getItem(inv, i)));
        if (p.universal(inv)) for (GrenadeKind k : GrenadeKind.values()) out.add(Collections.nCopies(MagLogic.CAPACITY, k.key));
        return out;
    }

    /** How many of {@link #magazines} there are (a stack of identical ones); with the universal bag each {@link MagLogic#INFINITE}. */
    public static int[] counts(@Nullable Object inv) {
        return counts(inv, Ports.SHELF);
    }

    static int[] counts(@Nullable Object inv, MagShelf p) {
        if (inv != null && p.universal(inv)) {
            int[] all = new int[p.getContainerSize(inv) + GrenadeKind.values().length];
            java.util.Arrays.fill(all, MagLogic.INFINITE);
            return all;
        }
        int[] out = new int[inv == null ? 0 : p.getContainerSize(inv)];
        for (int i = 0; i < out.length; i++) out[i] = p.getCount(p.getItem(inv, i));
        return out;
    }

    /** The grenades in the inventory's magazines with exactly those contents (stacks counted), {@link MagLogic#INFINITE} for no end; 0 for no contents. */
    public static int count(@Nullable List<String> contents, @Nullable Object inv) {
        return count(contents, inv, Ports.SHELF);
    }

    static int count(@Nullable List<String> contents, @Nullable Object inv, MagShelf p) {
        return contents == null ? 0 : MagLogic.reserve(magazines(inv, p), counts(inv, p), contents);
    }
}
