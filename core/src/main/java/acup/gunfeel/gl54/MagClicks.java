package acup.gunfeel.gl54;

import java.util.List;

// The magazine window's clicks and slot permissions; the window performs the game's calls and keeps its session.
public final class MagClicks {
    public interface Window {
        Object slot(int index);
        int containerSlot(Object slot);
        int locked();
        boolean hasItem(Object slot);
        Object item(Object slot);
        Object one(Object slot);
        void moveOut(Object one);
        boolean isEmpty(Object stack);
        void shrink(Object stack);
        void changed(Object slot);
        String key(Object stack);
        List<String> remaining();
        void setCells(List<String> remaining);
    }

    private MagClicks() {
    }

    // One grenade each way; the facade always returns the game's EMPTY, so it never repeats a move for the rest.
    public static void quickMove(Window w, int index) {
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
    }

    public static boolean open(int containerSlot, int locked) {
        return containerSlot != locked - 1;
    }

    public static boolean refused(boolean swap, int locked, int button) {
        return swap && locked > 0 && button == locked - 1;
    }

    public static boolean cellPlace(boolean hasItem, boolean grenade) {
        return !hasItem && grenade;
    }

    public static boolean cellPickup(int containerSlot, List<String> remaining) {
        return containerSlot == MagWindow.takeCell(remaining);
    }
}
