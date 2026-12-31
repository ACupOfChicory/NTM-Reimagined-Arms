package acup.ntmarms;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import acup.ntmarms.host.AmmoShelf;

/**
 * The rules of ammo on a gun (what it is and why: 26.2's {@code AmmoLock}): which round an empty magazine loads, how
 * a reload takes rounds (the inventory, then ammo bags, then infinite bags), what a belt may feed on a locked gun and
 * where an unload puts them back. With the universal ammo bag in the inventory every round is there without end, and a
 * reload takes nothing from the player.
 * The guns, rounds and shelves are the version's, reached through {@link AmmoShelf}; the lock and the menu's choice are
 * the gun's own state there. All on the thread the game reloads on.
 */
public final class AmmoLockBase {
    /** {@link #count}: an infinite bag holds that ammo, or the universal bag is there. */
    public static final int INFINITE = -1;

    private static final class Ports {
        static final AmmoShelf SHELF = CoreServices.load(AmmoShelf.class, AmmoShelf.MISSING);
    }

    private AmmoLockBase() {
    }

    /** The menu selection's game reads and writes, each at the old select call site. */
    public interface Selection {
        Object mainHand(Object player);
        Object gun(Object stack);
        int roundCount();
        int configCount(Object gun);
        boolean idle(Object stack, int config);
        Object primary(Object stack);
        Object round(int id);
        List<?> accepted(Object mag);
        int count(Object target, Object player);
        void next(Object stack, int id);
        boolean grenades(Object mag);
        boolean belt(Object mag);
        void beltType(Object stack, int id);
        Object single(Object mag);
        Object type(Object single, Object stack);
        int amount(Object single, Object stack);
        int capacity(Object single, Object stack);
        boolean fromBag(Object stack, Object single);
        void unload(Object player, Object current, int rounds, boolean fromBag);
        void amount(Object single, Object stack, int rounds);
        void type(Object single, Object stack, Object target);
        void reload(Object gun, Object player, Object stack, boolean down);
    }

    /** the lock key's reads and writes over select's (AmmoLock.toggle's game calls) */
    public interface Toggle extends Selection {
        /** a gun with a magazine whose lock is on (AmmoLock.locked) */
        boolean locked(Object stack);
        /** the magazines of the gun's config, receiver by receiver, those there (none without receivers) */
        List<?> magazines(Object stack, int config);
        /** a belt's type asked with the player's inventory, so it keeps what it feeds now */
        void beltType(Object mag, Object stack, Object player);
        /** the magazine's icon for the HUD (may be null or empty) */
        Object icon(Object mag, Object stack, Object player);
        /** the gun's lock on or off */
        void lock(Object stack, boolean on);
        /** the player told the lock is on (with the icon's name, "?" for none) or off */
        void tell(Object player, boolean on, Object icon);
    }

    /**
     * The server: the held gun's lock on or off. Locked, it keeps its type (a belt the one it feeds now); either way the
     * menu's choice goes, unlocked back to NTM's own.
     */
    public static void toggle(Object player, Toggle p) {
        Object stack = p.mainHand(player);
        Object gun = p.gun(stack);
        if (gun == null || p.primary(stack) == null) return;
        boolean on = !p.locked(stack);
        Object icon = null;
        if (on) {
            for (int c = 0; c < p.configCount(gun); c++) {
                for (Object mag : p.magazines(stack, c)) {
                    if (p.belt(mag)) p.beltType(mag, stack, player);
                    if (icon == null) icon = p.icon(mag, stack, player);
                }
            }
        }
        p.lock(stack, on);
        p.next(stack, 0);
        p.tell(player, on, icon);
    }

    // the server: the radial menu chose `id` for the held gun: unload the magazine, reload with it (a locked gun stays
    // locked, now on that type)
    public static void select(Object player, int id, Selection p) {
        Object stack = p.mainHand(player);
        Object gun = p.gun(stack);
        if (gun == null || id < 0 || id >= p.roundCount()) return;
        for (int c = 0; c < p.configCount(gun); c++) if (!p.idle(stack, c)) return;
        Object mag = p.primary(stack);
        Object target = p.round(id);
        if (mag == null || !p.accepted(mag).contains(target) || p.count(target, player) == 0) return;
        p.next(stack, id + 1);
        // the GL-54's wheel sends magazines' contents (Gl54SelectPayload), not a config
        if (p.grenades(mag)) return;
        if (p.belt(mag)) {
            p.beltType(stack, id);
            return;
        }
        Object single = p.single(mag);
        if (single == null) return;
        Object current = p.type(single, stack);
        int rounds = p.amount(single, stack);
        if (current == target && rounds >= p.capacity(single, stack)) return;
        if (current != target && rounds > 0) {
            p.unload(player, current, rounds, p.fromBag(stack, single));
            p.amount(single, stack, 0);
        }
        p.type(single, stack, target);
        p.reload(gun, player, stack, true);
        p.reload(gun, player, stack, false);
    }

    /** The universal ammo bag lies in that inventory (not in a bag in it). */
    public static boolean universal(@Nullable Object inv) {
        return inv != null && Ports.SHELF.universal(inv);
    }

    /**
     * What a magazine with rounds in it goes on loading out of the universal bag: its own round, the first it takes
     * where it names none; null = no such bag, the inventory decides.
     */
    public static @Nullable Object topUp(List<?> accepted, @Nullable Object current, @Nullable Object inv) {
        return topUp(accepted, current, inv, Ports.SHELF);
    }

    static @Nullable Object topUp(List<?> accepted, @Nullable Object current, @Nullable Object inv, AmmoShelf p) {
        Object type = current != null ? current : accepted.get(0);
        return inv != null && p.universal(inv) && p.hasItem(type) ? type : null;
    }

    /**
     * Rounds of that ammo (items) in the inventory and its ammo bags; {@link #INFINITE} when an infinite bag holds it or
     * the universal bag is there.
     */
    public static int count(@Nullable Object type, @Nullable Object inv) {
        return count(type, inv, Ports.SHELF);
    }

    static int count(@Nullable Object type, @Nullable Object inv, AmmoShelf p) {
        if (type == null || inv == null) return 0;
        // the GL-54's grenades are counted, in the magazines of the inventory (not in ammo bags: those are not supported)
        int own = p.ownCount(type, inv);
        if (own != AmmoShelf.NOT_OWN) return own;
        if (!p.hasItem(type)) return 0;
        if (p.universal(inv)) return INFINITE;
        int n = 0;
        for (int i = 0; i < p.getContainerSize(inv); i++) {
            Object s = p.getItem(inv, i);
            if (p.isEmpty(s)) continue;
            if (p.matchesAmmo(type, s)) n += p.getCount(s);
            Object bag = p.ammoBag(s);
            if (bag == null) continue;
            boolean infinite = p.isInfiniteBag(s);
            for (int j = 0; j < p.getContainerSize(bag); j++) {
                Object in = p.getItem(bag, j);
                if (p.isEmpty(in) || !p.matchesAmmo(type, in)) continue;
                if (infinite) return INFINITE;
                n += p.getCount(in);
            }
        }
        return n;
    }

    /**
     * The round an empty magazine loads: a locked gun its own (none while there is none: it waits), else the round
     * chosen in the menu while there is any, else the first found as NTM does. Found: in the inventory, then in ammo
     * bags, then in infinite bags, slot by slot, in each the accepted ones in their order; with none of those the
     * universal bag gives the first accepted one; null = none there.
     */
    public static @Nullable Object pick(List<?> accepted, @Nullable Object current, Object gun, Object inv) {
        return pick(accepted, current, gun, inv, Ports.SHELF);
    }

    static @Nullable Object pick(List<?> accepted, @Nullable Object current, Object gun, Object inv, AmmoShelf p) {
        if (p.locked(gun)) return current != null && count(current, inv, p) != 0 ? current : null;
        Object next = p.chosen(gun);
        if (next != null && accepted.contains(next) && count(next, inv, p) != 0) return next;
        for (int pass = 0; pass < 3; pass++) {
            for (int i = 0; i < p.getContainerSize(inv); i++) {
                Object s = p.getItem(inv, i);
                if (p.isEmpty(s)) continue;
                if (pass == 0) {
                    for (Object c : accepted) if (p.matchesAmmo(c, s)) return c;
                    continue;
                }
                Object bag = p.ammoBag(s);
                if (bag == null || p.isInfiniteBag(s) != (pass == 2)) continue;
                for (int j = 0; j < p.getContainerSize(bag); j++) {
                    Object in = p.getItem(bag, j);
                    if (!p.isEmpty(in)) for (Object c : accepted) if (p.matchesAmmo(c, in)) return c;
                }
            }
        }
        if (p.universal(inv)) for (Object c : accepted) if (p.hasItem(c)) return c;
        return null;
    }

    /** What a belt that takes {@code accepted} may feed: on a locked gun only the round it fed, if it takes it. */
    public static List<?> belt(List<?> accepted, @Nullable Object gun) {
        return belt(accepted, gun, Ports.SHELF);
    }

    static List<?> belt(List<?> accepted, @Nullable Object gun, AmmoShelf p) {
        if (gun == null || !p.locked(gun)) return accepted;
        Object c = p.beltType(gun);
        return c != null && accepted.contains(c) ? List.of(c) : accepted;
    }

    /**
     * NTM's standardReload of a single-type magazine in this order (inventory, bags, infinite bags; an infinite bag
     * gives all it is asked for and loses none); with the universal bag there all of it comes from that and nothing else
     * is touched; false = left to NTM (no inventory). The magazine notes whether any of its rounds came from a bag.
     */
    public static boolean reload(Object mag, Object gun, @Nullable Object inv, int loadLimit) {
        return reload(mag, gun, inv, loadLimit, Ports.SHELF);
    }

    static boolean reload(Object mag, Object gun, @Nullable Object inv, int loadLimit, AmmoShelf p) {
        if (inv == null) return false;
        int loaded = p.getAmount(mag, gun);
        Object type;
        if (loaded > 0) {
            type = p.getType(mag, gun);
            if (type == null) type = p.accepted(mag).get(0);
        } else {
            // the menu's choice holds while there is any of it; once it has run out the gun takes ammo as NTM does
            // a choice this magazine does not take is none and is not counted: the number is kept on the gun and may name
            // another round after an NTM update, even one without an item, which throws when asked for its ammo
            Object next = p.locked(gun) ? null : p.chosen(gun);
            if (next != null && p.accepted(mag).contains(next) && count(next, inv, p) == 0) p.unchoose(gun);
            type = pick(p.accepted(mag), p.getType(mag, gun), gun, inv, p);
            if (type == null) return true;
        }
        p.setType(mag, gun, type);
        int per = Math.max(1, p.ammoReloadCount(type));
        int want = Math.min((int) Math.ceil((double) (p.getCapacity(mag, gun) - loaded) / per), loadLimit);
        int took = p.universal(inv) && p.hasItem(type) ? want : 0;
        boolean fromBag = false;
        for (int pass = 0; pass < 3 && took < want; pass++) {
            for (int i = 0; i < p.getContainerSize(inv) && took < want; i++) {
                Object s = p.getItem(inv, i);
                if (p.isEmpty(s)) continue;
                if (pass == 0) {
                    if (!p.matchesAmmo(type, s)) continue;
                    int n = Math.min(want - took, p.getCount(s));
                    p.removeItem(inv, i, n);
                    took += n;
                    continue;
                }
                Object bag = p.ammoBag(s);
                boolean infinite = p.isInfiniteBag(s);
                if (bag == null || infinite != (pass == 2)) continue;
                for (int j = 0; j < p.getContainerSize(bag) && took < want; j++) {
                    Object in = p.getItem(bag, j);
                    if (p.isEmpty(in) || !p.matchesAmmo(type, in)) continue;
                    int n = infinite ? want - took : Math.min(want - took, p.getCount(in));
                    if (!infinite) {
                        p.removeItem(bag, j, n);
                        fromBag = true;
                    }
                    took += n;
                }
            }
        }
        if (took == 0) return true;
        p.setAmount(mag, gun, Math.min(loaded + took * per, p.capacity(mag)));
        p.setFromBag(gun, mag, fromBag || (loaded > 0 && p.fromBag(gun, mag)));
        return true;
    }
    /**
     * A magazine's rounds back as items to the player: none while its count is without end (an infinite bag); taken from a bag:
     * onto its stacks in the bags holding it, then into those bags' empty slots, then the inventory; what does not fit
     * drops. Rounds short of a whole item are not given back.
     */
    public static void unload(Object player, @Nullable Object type, int rounds, boolean fromBag) {
        unload(player, type, rounds, fromBag, Ports.SHELF);
    }

    static void unload(Object player, @Nullable Object type, int rounds, boolean fromBag, AmmoShelf p) {
        if (type == null) return;
        int items = rounds / Math.max(1, p.ammoReloadCount(type));
        Object proto = p.ammoStack(type);
        if (items <= 0 || proto == null || p.isEmpty(proto)) return;
        Object inv = p.inventory(player);
        if (count(type, inv, p) == INFINITE) return;
        Object left = p.copyWithCount(proto, items);
        if (fromBag) {
            List<Object> bags = new ArrayList<>();
            for (int i = 0; i < p.getContainerSize(inv); i++) {
                Object s = p.getItem(inv, i);
                Object bag = p.isEmpty(s) || p.isInfiniteBag(s) ? null : p.ammoBag(s);
                if (bag == null) continue;
                for (int j = 0; j < p.getContainerSize(bag); j++) {
                    if (p.matchesAmmo(type, p.getItem(bag, j))) {
                        bags.add(bag);
                        break;
                    }
                }
            }
            // onto its stacks there, then into the empty slots of those bags
            for (int pass = 0; pass < 2 && !p.isEmpty(left); pass++) {
                for (Object bag : bags) {
                    for (int j = 0; j < p.getContainerSize(bag) && !p.isEmpty(left); j++) {
                        Object in = p.getItem(bag, j);
                        if (pass == 0 && !p.isEmpty(in) && p.isSameItemSameComponents(in, left)) {
                            int n = Math.min(p.getCount(left), p.getMaxStackSize(bag, in) - p.getCount(in));
                            if (n <= 0) continue;
                            p.setItem(bag, j, p.copyWithCount(in, p.getCount(in) + n));
                            p.shrink(left, n);
                        } else if (pass == 1 && p.isEmpty(in)) {
                            int n = Math.min(p.getCount(left), p.getMaxStackSize(bag, left));
                            p.setItem(bag, j, p.copyWithCount(left, n));
                            p.shrink(left, n);
                        }
                    }
                }
            }
        }
        if (!p.isEmpty(left)) p.add(inv, left);
        if (!p.isEmpty(left)) p.drop(player, left);
    }
}
