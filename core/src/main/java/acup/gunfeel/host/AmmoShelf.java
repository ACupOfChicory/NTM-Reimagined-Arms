package acup.gunfeel.host;

import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * NTM's guns, magazines, rounds and the shelves rounds are on (a player's inventory, an ammo bag), as
 * {@code AmmoLockBase} asks for them. Each method is one call the 26.2 {@code AmmoLock} made in the game itself, named
 * after it, with the same arguments and effect; the order and number of calls and every decision (which round, how
 * many, from where) are core's. Opaque: a gun and a stack are the version's item stacks, a magazine its magazine, a
 * round its bullet config (equals as the version's object has it), a container a player's inventory or an ammo bag.
 */
public interface AmmoShelf {
    /** {@link #ownCount}: the round is not one the version counts its own way. */
    int NOT_OWN = Integer.MIN_VALUE;

    // ---- the gun's own state (its tags)

    /** The gun's lock is on, and it has a magazine (26.2: AmmoLock.locked). */
    boolean locked(@Nullable Object gun);

    /** The round the radial menu chose for the gun, null for none (26.2: AmmoLock.chosen). */
    @Nullable Object chosen(Object gun);

    /** The menu's choice dropped (26.2: setValueInt(gun, NEXT, 0)). */
    void unchoose(Object gun);

    /** Some of the magazine's rounds came from a bag (26.2: getValueInt(gun, FROM_BAG + mag.index) != 0). */
    boolean fromBag(Object gun, Object mag);

    /** That noted (26.2: setValueInt(gun, FROM_BAG + mag.index, on ? 1 : 0)). */
    void setFromBag(Object gun, Object mag, boolean on);

    /** The round a belt fed last, null for none or an id no round has (26.2: MagazineBelt.getMagType, configs.get). */
    @Nullable Object beltType(Object gun);

    // ---- a magazine

    /** The rounds it takes, in its order (26.2: the acceptedBullets field). */
    List<?> accepted(Object mag);

    /** Its rounds in the gun (26.2: getAmount(gun, null)). */
    int getAmount(Object mag, Object gun);

    /** (26.2: setAmount(gun, n)) */
    void setAmount(Object mag, Object gun, int n);

    /** Its round in the gun, null for none (26.2: getType(gun, null)). */
    @Nullable Object getType(Object mag, Object gun);

    /** (26.2: setType(gun, round)) */
    void setType(Object mag, Object gun, Object round);

    /** (26.2: getCapacity(gun)) */
    int getCapacity(Object mag, Object gun);

    /** (26.2: the capacity field) */
    int capacity(Object mag);

    // ---- a round

    /** Rounds one item of it loads (26.2: the ammoReloadCount field). */
    int ammoReloadCount(Object round);

    /** The stack is that round's ammo (26.2: matchesAmmo(stack)). */
    boolean matchesAmmo(Object round, Object stack);

    /**
     * The round's count on the inventory where the version counts it its own way (26.2: the GL-54's grenades,
     * GrenadeType.count), else {@link #NOT_OWN}.
     */
    int ownCount(Object round, Object inv);

    // ---- containers and stacks

    /** (26.2: getContainerSize()) */
    int getContainerSize(Object container);

    /** (26.2: getItem(i)) */
    Object getItem(Object container, int i);

    /** (26.2: removeItem(i, n); what it returns is not used) */
    void removeItem(Object container, int i, int n);

    /** (26.2: isEmpty()) */
    boolean isEmpty(Object stack);

    /** (26.2: getCount()) */
    int getCount(Object stack);

    /** The ammo bag the stack is, a container, null for none (26.2: IMagazine.ammoBag). */
    @Nullable Object ammoBag(Object stack);

    /** (26.2: IMagazine.isInfiniteBag) */
    boolean isInfiniteBag(Object stack);

    /** The universal ammo bag lies in that inventory: every round is there without end. A version without the item has none. */
    default boolean universal(Object inv) {
        return false;
    }

    /** The round has an item to be its ammo; one without is never offered from the universal bag. */
    default boolean hasItem(Object round) {
        return true;
    }

    // ---- unload (AmmoLockBase.unload): rounds back as items

    /** One item of the round's ammo, null or empty for none (26.2: ammoStack()). */
    @Nullable Object ammoStack(Object round);

    /** A new stack of the same item, n of it (26.2: copyWithCount(n)). */
    Object copyWithCount(Object stack, int n);

    /** n fewer in the stack itself (26.2: shrink(n)). */
    void shrink(Object stack, int n);

    /** (26.2: ItemStack.isSameItemSameComponents(a, b)) */
    boolean isSameItemSameComponents(Object a, Object b);

    /** What one slot of the container takes of that stack (26.2: the bag's getMaxStackSize(stack)). */
    int getMaxStackSize(Object container, Object stack);

    /** (26.2: setItem(j, stack)) */
    void setItem(Object container, int j, Object stack);

    /**
     * Into the player's inventory, the stack passed itself shrinking by what was taken (26.2: Inventory.add; what it
     * returns is not used). In creative the game empties it and takes all (hasInfiniteMaterials).
     */
    void add(Object inv, Object stack);

    /** Dropped in the world at the player (26.2: player.drop(stack, false)). */
    void drop(Object player, Object stack);

    /** The player's inventory (26.2: getInventory()). */
    Object inventory(Object player);

    AmmoShelf MISSING = new AmmoShelf() {
        private UnsupportedOperationException none() {
            return new UnsupportedOperationException("no AmmoShelf here");
        }

        @Override public boolean locked(@Nullable Object gun) { throw none(); }
        @Override public @Nullable Object chosen(Object gun) { throw none(); }
        @Override public void unchoose(Object gun) { throw none(); }
        @Override public boolean fromBag(Object gun, Object mag) { throw none(); }
        @Override public void setFromBag(Object gun, Object mag, boolean on) { throw none(); }
        @Override public @Nullable Object beltType(Object gun) { throw none(); }
        @Override public List<?> accepted(Object mag) { throw none(); }
        @Override public int getAmount(Object mag, Object gun) { throw none(); }
        @Override public void setAmount(Object mag, Object gun, int n) { throw none(); }
        @Override public @Nullable Object getType(Object mag, Object gun) { throw none(); }
        @Override public void setType(Object mag, Object gun, Object round) { throw none(); }
        @Override public int getCapacity(Object mag, Object gun) { throw none(); }
        @Override public int capacity(Object mag) { throw none(); }
        @Override public int ammoReloadCount(Object round) { throw none(); }
        @Override public boolean matchesAmmo(Object round, Object stack) { throw none(); }
        @Override public int ownCount(Object round, Object inv) { throw none(); }
        @Override public int getContainerSize(Object container) { throw none(); }
        @Override public Object getItem(Object container, int i) { throw none(); }
        @Override public void removeItem(Object container, int i, int n) { throw none(); }
        @Override public boolean isEmpty(Object stack) { throw none(); }
        @Override public int getCount(Object stack) { throw none(); }
        @Override public @Nullable Object ammoBag(Object stack) { throw none(); }
        @Override public boolean isInfiniteBag(Object stack) { throw none(); }
        @Override public boolean universal(Object inv) { throw none(); }
        @Override public boolean hasItem(Object round) { throw none(); }
        @Override public @Nullable Object ammoStack(Object round) { throw none(); }
        @Override public Object copyWithCount(Object stack, int n) { throw none(); }
        @Override public void shrink(Object stack, int n) { throw none(); }
        @Override public boolean isSameItemSameComponents(Object a, Object b) { throw none(); }
        @Override public int getMaxStackSize(Object container, Object stack) { throw none(); }
        @Override public void setItem(Object container, int j, Object stack) { throw none(); }
        @Override public void add(Object inv, Object stack) { throw none(); }
        @Override public void drop(Object player, Object stack) { throw none(); }
        @Override public Object inventory(Object player) { throw none(); }
    };
}
