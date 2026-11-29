package acup.gunfeel.gl54;

import java.util.ArrayList;
import java.util.List;

import acup.gunfeel.host.MagShelf;

// Copied from git show 18dedc9: MagItem.use/give, MagMenu.quickMoveStack and PressLoading.perform.
// Only game operations and their opaque types are replaced by the journalled fake world.
// contents/contentsLayout are the unchanged helpers the old PressLoading called too.
final class OldMagWindows {
    private OldMagWindows() {
    }

    static void quickMove(MagClicks.Window w, int index) {
        Object slot = w.slot(index);
        if (index >= MagWindow.CELLS && w.containerSlot(slot) == w.locked() - 1) return;
        if (index < MagWindow.CELLS) {
            List<String> now = w.remaining();
            if (index != MagWindow.takeCell(now) || !w.hasItem(slot)) return;
            Object one = w.one(slot);
            w.moveOut(one);
            if (w.isEmpty(one)) w.setCells(MagWindow.take(now));
            return;
        }
        Object stack = w.item(slot);
        String k = w.key(stack);
        List<String> now = w.remaining();
        if (!MagWindow.canInsert(now, k)) return;
        w.shrink(stack);
        w.changed(slot);
        w.setCells(MagWindow.insert(now, k));
        return;
    }

    static void give(Object inv, Object stack, MagShelf p) {
        if (p.isEmpty(stack)) return;
        p.add(inv, stack);
        if (!p.isEmpty(stack)) p.drop(inv, stack);
    }

    static Object use(Object inv, Object held, MagShelf p) {
        // The game takes the stack back from the hand after use (ItemStack.use hands it over as the "transformed" stack), and
        // an emptied one wipes its slot: a grenade put there would be lost. So a lone magazine is never shrunk: it is
        // replaced in the hand by the empty one.
        List<String> c = p.rounds(held);
        // one magazine unloaded: its grenades to the inventory (what does not fit falls at the feet), the empty one back
        for (String k : c) {
            Object g = p.grenade(k);
            if (g != null) give(inv, g, p);
        }
        Object empty = p.magazine(List.of());
        if (p.getCount(held) == 1) return empty;
        p.shrink(held, 1);
        give(inv, empty, p);
        return null;
    }

    static List<String> perform(int selectedRecipe, List<String> layout, Object c, MagShelf p) {
        if (layout == null && !PressRules.ours(selectedRecipe)) return null;
        List<String> slots = new ArrayList<>();
        for (int i = 0; i < PressRules.GRENADES; i++) {
            Object s = p.getItem(c, i);
            slots.add(p.isEmpty(s) ? "" : kind(s, p));
        }
        Object mag = p.getItem(c, PressRules.SLOT_MAG);
        boolean empty = !p.isEmpty(mag) && p.emptyMagazine(mag);
        boolean free = p.isEmpty(p.getItem(c, PressRules.SLOT_OUT));
        List<String> made = layout == null ? PressRules.contents(selectedRecipe, slots, empty, free) : PressRules.contentsLayout(layout, slots, empty, free);
        if (made == null) return null;
        for (int i = 0; i < PressRules.GRENADES; i++) if (!slots.get(i).isEmpty()) p.removeItem(c, i, 1);
        p.removeItem(c, PressRules.SLOT_MAG, 1);
        p.setItem(c, PressRules.SLOT_OUT, p.magazine(made));
        return made;
    }

    // The old instanceof expression has a single item read; FOREIGN is not the empty key.
    private static String kind(Object s, MagShelf p) {
        String k = p.kind(s);
        return k == null ? PressRules.FOREIGN : k;
    }

    // MixinAmmoPress.gunfeel$place, with the callback represented by PASS/NO/YES.
    static int place(List<String> layout, int selectedRecipe, int slot, String kind, boolean empty) {
        if (layout != null) {
            return PressRules.acceptsLayout(layout, slot, kind == null ? "" : kind, empty) ? 1 : 0;
        } else if (PressRules.accepts(selectedRecipe, slot, kind != null, empty)) {
            return 1;
        }
        return -1;
    }

    static int pages(int recipes, int shown) {
        return Math.max(0, (int) Math.ceil((recipes + shown - 12) / 3.0));
    }
}

