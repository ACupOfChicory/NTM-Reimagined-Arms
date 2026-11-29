package acup.gunfeel.gl54;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.CoreServices;
import acup.gunfeel.host.MagShelf;

// One pass of the press, in slot order: read every input and output, decide, then consume and make the magazine.
public final class PressWork {
    private static final class Ports {
        static final MagShelf SHELF = CoreServices.load(MagShelf.class, MagShelf.MISSING);
    }

    private PressWork() {
    }

    public static @Nullable List<String> perform(int selectedRecipe, @Nullable List<String> layout, Object c) {
        return perform(selectedRecipe, layout, c, Ports.SHELF);
    }

    static @Nullable List<String> perform(int selectedRecipe, @Nullable List<String> layout, Object c, MagShelf p) {
        if (layout == null && !PressRules.ours(selectedRecipe)) return null;
        List<String> slots = new ArrayList<>();
        for (int i = 0; i < PressRules.GRENADES; i++) {
            Object s = p.getItem(c, i);
            String kind = p.isEmpty(s) ? "" : p.kind(s);
            slots.add(kind == null ? PressRules.FOREIGN : kind);
        }
        Object mag = p.getItem(c, PressRules.SLOT_MAG);
        boolean empty = !p.isEmpty(mag) && p.emptyMagazine(mag);
        boolean free = p.isEmpty(p.getItem(c, PressRules.SLOT_OUT));
        List<String> made = layout == null ? PressRules.contents(selectedRecipe, slots, empty, free)
                : PressRules.contentsLayout(layout, slots, empty, free);
        if (made == null) return null;
        for (int i = 0; i < PressRules.GRENADES; i++) if (!slots.get(i).isEmpty()) p.removeItem(c, i, 1);
        p.removeItem(c, PressRules.SLOT_MAG, 1);
        p.setItem(c, PressRules.SLOT_OUT, p.magazine(made));
        return made;
    }
}
