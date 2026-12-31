package acup.ntmarms.host;

import java.util.List;

import org.jspecify.annotations.Nullable;

import acup.ntmarms.gl54.GunMag;

/**
 * The GL-54's gun, its magazines and the inventory they lie in, as {@code gl54.MagReload} asks for them. Each method is
 * one call the 26.2 {@code GrenadeMagazine} and {@code GrenadeType} made in the game itself, named after it, with the
 * same arguments and effect; the order and number of calls and every decision (which magazine, where the old one goes)
 * are core's. Opaque: a gun and a stack are the version's item stacks, a magazine the gun's GrenadeMagazine, a container
 * a player's inventory, another container, or none.
 */
public interface MagShelf {
    // ---- the gun

    /** What the gun holds, NONE for no gun or none set (26.2: GrenadeMagazine.gun, the GUN_MAG component). */
    GunMag gunMag(@Nullable Object gun);

    /** (26.2: GrenadeMagazine.set, stack.set(GUN_MAG, g)) */
    void setGunMag(Object gun, GunMag g);

    /** The gun's lock is on (26.2: AmmoLock.locked). */
    boolean locked(Object gun);

    /** (26.2: the magazine's getCapacity(gun)) */
    int getCapacity(Object mag, Object gun);

    // ---- the inventory and its stacks

    /** (26.2: Container.getContainerSize) */
    int getContainerSize(Object inv);

    /** (26.2: Container.getItem) */
    Object getItem(Object inv, int i);

    /** A magazine's grenades, null when the stack is not a magazine with grenades (26.2: getItem() == MAG ? get(MAG_CONTENTS) : null, its rounds). */
    @Nullable List<String> contents(Object stack);

    /** (26.2: MagItem.contents(stack).rounds()) */
    List<String> rounds(Object stack);

    /** A new grenade of this kind, null for an unknown kind. */
    @Nullable Object grenade(String kind);

    /** The grenade's kind, null for another item. */
    @Nullable String kind(Object stack);

    /** (26.2: stack.getItem() == Gl54Items.MAG_EMPTY.get()) */
    boolean emptyMagazine(Object stack);

    /** (26.2: Container.setItem) */
    void setItem(Object inv, int slot, Object stack);

    /** (26.2: ItemStack.getCount) */
    int getCount(Object stack);

    /** (26.2: Container.removeItem(slot, n), its answer dropped) */
    void removeItem(Object inv, int slot, int n);

    /** (26.2: ItemStack.shrink) */
    void shrink(Object stack, int n);

    /** The magazine's grenades set (26.2: stack.set(MAG_CONTENTS, new MagContents(rounds))). */
    void setContents(Object stack, List<String> rounds);

    /** A new magazine with those grenades, the empty magazine for none (26.2: Gl54Items.magazine(new MagContents(rounds))). */
    Object magazine(List<String> rounds);

    /** (26.2: ItemStack.isEmpty) */
    boolean isEmpty(Object stack);

    /** The universal ammo bag lies there: a full magazine of every kind without end. A version without the item has none. */
    default boolean universal(Object inv) {
        return false;
    }

    // ---- giving a magazine back

    /** (26.2: inv instanceof Inventory) */
    boolean isPlayerInventory(Object inv);

    /** Into the player's inventory; the stack is cut by what went in, to nothing in creative (26.2: Inventory.add, its answer dropped). */
    void add(Object inv, Object stack);

    /** To the floor by the inventory's player (26.2: inv.player.drop(stack, false), its answer dropped). */
    void drop(Object inv, Object stack);

    /** (26.2: inv instanceof SimpleContainer) */
    boolean isSimpleContainer(Object inv);

    /** (26.2: SimpleContainer.addItem, its answer dropped) */
    void addItem(Object inv, Object stack);

    /** No version: every call throws. */
    MagShelf MISSING = new MagShelf() {
        private UnsupportedOperationException none() {
            return new UnsupportedOperationException("no MagShelf here");
        }

        @Override public GunMag gunMag(@Nullable Object gun) { throw none(); }
        @Override public void setGunMag(Object gun, GunMag g) { throw none(); }
        @Override public boolean locked(Object gun) { throw none(); }
        @Override public int getCapacity(Object mag, Object gun) { throw none(); }
        @Override public int getContainerSize(Object inv) { throw none(); }
        @Override public Object getItem(Object inv, int i) { throw none(); }
        @Override public @Nullable List<String> contents(Object stack) { throw none(); }
        @Override public List<String> rounds(Object stack) { throw none(); }
        @Override public @Nullable Object grenade(String kind) { throw none(); }
        @Override public @Nullable String kind(Object stack) { throw none(); }
        @Override public boolean emptyMagazine(Object stack) { throw none(); }
        @Override public void setItem(Object inv, int slot, Object stack) { throw none(); }
        @Override public int getCount(Object stack) { throw none(); }
        @Override public void removeItem(Object inv, int slot, int n) { throw none(); }
        @Override public void shrink(Object stack, int n) { throw none(); }
        @Override public void setContents(Object stack, List<String> rounds) { throw none(); }
        @Override public Object magazine(List<String> rounds) { throw none(); }
        @Override public boolean isEmpty(Object stack) { throw none(); }
        @Override public boolean universal(Object inv) { throw none(); }
        @Override public boolean isPlayerInventory(Object inv) { throw none(); }
        @Override public void add(Object inv, Object stack) { throw none(); }
        @Override public void drop(Object inv, Object stack) { throw none(); }
        @Override public boolean isSimpleContainer(Object inv) { throw none(); }
        @Override public void addItem(Object inv, Object stack) { throw none(); }
    };
}
