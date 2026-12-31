package acup.ntmarms.gl54;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

// The window of a GL-54 magazine (a right click with it in hand): a row of 8 cells, the leftmost the magazine's mouth, the
// grenades pressed to the right with no gaps (MagWindow). The magazine stays in its own inventory slot (MagSession): that
// slot is locked while the window is open (no move, swap, drop, number key or offhand swap) and every grenade that moves is
// written to the stack at once, so closing has nothing to give back. A stack of several magazines gives one to a free slot
// and edits that one. A shift-click moves exactly one grenade each way and is the ordinary quick-move click, so mods that
// repeat it work on top. The game's own clicks (a plain one, a number key, Q, a drag) change the cells themselves: the cells
// tell the menu (Cells), and it writes them when the click is done. If the stack in the slot is changed from outside the
// window closes (stillValid) and writes nothing.
public final class MagMenu extends AbstractContainerMenu {
    public static final int LABEL_INVENTORY_Y = 41;
    private final SimpleContainer cells = new Cells();
    private final MagSession<ItemStack> session;
    // the locked inventory slot + 1 (0 none), told to the client so it does not offer a move the server refuses
    private final DataSlot locked = DataSlot.standalone();
    // the cells are being laid out by the menu itself; a click is being done; it changed the cells
    private boolean fixing, clicking, changed;
    private final MagClicks.Window window = new MagClicks.Window() {
        @Override public Object slot(int index) { return slots.get(index); }
        @Override public int containerSlot(Object slot) { return ((Slot) slot).getContainerSlot(); }
        @Override public int locked() { return locked.get(); }
        @Override public boolean hasItem(Object slot) { return ((Slot) slot).hasItem(); }
        @Override public Object item(Object slot) { return ((Slot) slot).getItem(); }
        @Override public Object one(Object slot) { return ((Slot) slot).getItem().copyWithCount(1); }
        @Override public void moveOut(Object one) { moveItemStackTo((ItemStack) one, MagWindow.CELLS, slots.size(), true); }
        @Override public boolean isEmpty(Object stack) { return ((ItemStack) stack).isEmpty(); }
        @Override public void shrink(Object stack) { ((ItemStack) stack).shrink(1); }
        @Override public void changed(Object slot) { ((Slot) slot).setChanged(); }
        @Override public String key(Object stack) { return MagMenu.key((ItemStack) stack); }
        @Override public List<String> remaining() { return MagMenu.this.remaining(); }
        @Override public void setCells(List<String> remaining) { MagMenu.this.setCells(remaining); }
    };

    // the client's: the server sends what the cells hold
    public MagMenu(int id, Inventory inventory) {
        this(id, inventory, null);
    }

    public MagMenu(int id, Inventory inventory, MagSession<ItemStack> session) {
        super(Gl54Items.MAG_MENU.get(), id);
        this.session = session;
        List<String> cellKeys = MagWindow.cells(session == null ? List.of() : session.rounds());
        fixing = true;
        for (int i = 0; i < MagWindow.CELLS; i++) {
            if (!cellKeys.get(i).isEmpty()) cells.setItem(i, grenade(cellKeys.get(i)));
            addSlot(new Cell(cells, i, 17 + 18 * i, 18));
        }
        fixing = false;
        for (int y = 0; y < 3; y++) for (int x = 0; x < 9; x++) addSlot(new Held(inventory, x + (y + 1) * 9, 8 + x * 18, 54 + y * 18));
        for (int x = 0; x < 9; x++) addSlot(new Held(inventory, x, 8 + x * 18, 54 + 58));
        addDataSlot(locked);
        if (session != null) locked.set(session.edited() + 1);
    }

    static ItemStack grenade(String key) {
        var h = Gl54Items.GRENADES.get(key);
        return h == null ? ItemStack.EMPTY : new ItemStack(h.get());
    }

    static String key(ItemStack s) {
        return s.getItem() instanceof GrenadeItem g ? g.kind : "";
    }

    // the grenades now in the cells, as the magazine's remaining list
    public List<String> remaining() {
        List<String> cellKeys = new ArrayList<>();
        for (int i = 0; i < MagWindow.CELLS; i++) cellKeys.add(key(cells.getItem(i)));
        return MagWindow.compact(cellKeys);
    }

    private void setCells(List<String> remaining) {
        changed = false;
        fixing = true;
        List<String> cellKeys = MagWindow.cells(remaining);
        for (int i = 0; i < MagWindow.CELLS; i++) cells.setItem(i, cellKeys.get(i).isEmpty() ? ItemStack.EMPTY : grenade(cellKeys.get(i)));
        fixing = false;
        if (session != null) {
            session.write(remaining);
            broadcastChanges();
        }
    }

    // a grenade put in any empty cell slides to the stack (and so is the first to fire), after the click: a drag lays its
    // grenades cell by cell, and one sliding under it would take the next one's place. Out of a click the client leaves its
    // cells alone: they come from the server one by one
    @Override
    public void slotsChanged(Container container) {
        if (container != cells) super.slotsChanged(container);
        else if (fixing) return;
        else if (clicking) changed = true;
        else if (session != null) setCells(remaining());
    }

    // a shift-click: one grenade, never the stack. Always returns empty, so the game does not repeat it for the rest.
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        MagClicks.quickMove(window, index);
        return ItemStack.EMPTY;
    }

    // the server closes the window when the magazine's slot no longer holds what the window wrote
    @Override
    public boolean stillValid(Player player) {
        return session == null || session.valid();
    }

    // no number key or offhand swap may reach the locked slot either (it is not the clicked slot then)
    @Override
    public void clicked(int slotIndex, int buttonNum, ContainerInput input, Player player) {
        if (MagClicks.refused(input == ContainerInput.SWAP, input == ContainerInput.SWAP && locked.get() > 0 ? locked.get() : 0, buttonNum)) return;
        clicking = true;
        try {
            super.clicked(slotIndex, buttonNum, input, player);
        } finally {
            clicking = false;
            if (changed) setCells(remaining());
        }
    }

    // closing: the grenades are in the magazine already; it joins its stack again when they are identical
    @Override
    public void removed(Player player) {
        super.removed(player);
        if (session != null) session.close();
    }

    // the cells, telling the menu of every change: the game's container tells nobody
    private final class Cells extends SimpleContainer {
        Cells() {
            super(MagWindow.CELLS);
        }

        @Override
        public void setChanged() {
            super.setChanged();
            slotsChanged(this);
        }
    }

    // an inventory slot, locked while it holds the magazine of the window
    private final class Held extends Slot {
        Held(Container c, int i, int x, int y) {
            super(c, i, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack s) {
            return MagClicks.open(getContainerSlot(), locked.get()) && super.mayPlace(s);
        }

        @Override
        public boolean mayPickup(Player player) {
            return MagClicks.open(getContainerSlot(), locked.get()) && super.mayPickup(player);
        }
    }

    // a cell takes a grenade only while it is empty (the stack then slides), and gives only the leftmost one
    private final class Cell extends Slot {
        Cell(Container c, int i, int x, int y) {
            super(c, i, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack s) {
            boolean occupied = hasItem();
            return MagClicks.cellPlace(occupied, !occupied && s.getItem() instanceof GrenadeItem);
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }

        @Override
        public boolean mayPickup(Player player) {
            return MagClicks.cellPickup(getContainerSlot(), remaining());
        }
    }
}
