package acup.ntmarms.gl54;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.IntSupplier;

import org.jspecify.annotations.Nullable;

// The rules of loading a 20 mm magazine in NTM's ammo press, and of the layouts a press remembers, on the grenades' keys
// only (the 26.2 PressLoading and PressLayouts read the press's slots and save the layouts, and ask these).
// Loading: while NO recipe is selected the press takes our grenades in slots 0..7 and one empty magazine in slot 8, and
// when slot 9 (the output) is empty it makes a magazine with those grenades, read left to right, top to bottom, empty
// slots skipped: the top left fires first. 1 to 8 grenades, a part-filled magazine is fine. A stored layout selected works
// like a preset: each slot takes only its grenade.
// Layouts: up to MAX per press, each a list of 1 to 8 grenade keys in fire order, newest last. They are listed in the
// press's recipe selector after NTM's own recipes: the selection index of the stored layout k is size of NTM's list plus k.
public final class PressRules {
    public static final int SLOT_MAG = 8, SLOT_OUT = 9, GRENADES = 8;
    // a slot with something that is not our grenade
    public static final String FOREIGN = "?";
    public static final int MAX = 6;
    public static final int PASS = -1, NO = 0, YES = 1;

    private PressRules() {
    }

    // Follow the selected layout only when it survived; NTM's recipe count is asked for only then.
    public static int follow(List<List<String>> next, @Nullable List<String> sel, IntSupplier recipes) {
        int at = indexOf(next, sel);
        return at < 0 ? -1 : recipes.getAsInt() + at;
    }

    public static int place(@Nullable List<String> layout, int selectedRecipe, int slot, @Nullable String kind, boolean emptyMagazine) {
        if (layout != null) return acceptsLayout(layout, slot, kind == null ? "" : kind, emptyMagazine) ? YES : NO;
        return accepts(selectedRecipe, slot, kind != null, emptyMagazine) ? YES : PASS;
    }

    public static boolean past(int selection, int recipes, int stored) {
        return selection >= recipes + stored;
    }

    // "forget the stored layout k" among the selections a window sends: below -1, which means no recipe
    public static int forgetting(int k) {
        return -2 - k;
    }

    // the layout such a selection asks to forget, -1 when it is a plain one
    public static int forgotten(int selection) {
        return selection < -1 ? -2 - selection : -1;
    }

    // is the press ours: no recipe chosen
    public static boolean ours(int selectedRecipe) {
        return selectedRecipe < 0;
    }

    // what the press lets be put in a slot while it is ours (NTM refuses everything with no recipe)
    public static boolean accepts(int selectedRecipe, int slot, boolean isGrenade, boolean isEmptyMagazine) {
        if (!ours(selectedRecipe)) return false;
        return slot >= 0 && slot < GRENADES ? isGrenade : slot == SLOT_MAG && isEmptyMagazine;
    }

    // the grenades of the new magazine in firing order: slots[i] is the kind of slot i ("" empty, FOREIGN another item);
    // null when nothing is to be made: a recipe is chosen, no empty magazine, the output taken, another item in, no grenade
    public static List<String> contents(int selectedRecipe, List<String> slots, boolean emptyMagazine, boolean outputFree) {
        if (!ours(selectedRecipe) || !emptyMagazine || !outputFree) return null;
        List<String> out = new ArrayList<>();
        for (int i = 0; i < GRENADES && i < slots.size(); i++) {
            String s = slots.get(i);
            if (s.isEmpty()) continue;
            if (s.equals(FOREIGN)) return null;
            out.add(s);
        }
        return out.isEmpty() ? null : out;
    }

    // what the press lets be put in a slot while a stored layout is selected: slot i takes the grenade layout[i] (the first
    // n slots), slot 8 the empty magazine, nothing else
    public static boolean acceptsLayout(List<String> layout, int slot, String kind, boolean isEmptyMagazine) {
        if (slot >= 0 && slot < GRENADES) return slot < layout.size() && layout.get(slot).equals(kind);
        return slot == SLOT_MAG && isEmptyMagazine;
    }

    // the grenades of the new magazine while a stored layout is selected: the layout itself, once its first n slots hold
    // exactly its grenades (the rest empty), the empty magazine is in and the output is free; null otherwise
    public static List<String> contentsLayout(List<String> layout, List<String> slots, boolean emptyMagazine, boolean outputFree) {
        if (!emptyMagazine || !outputFree || layout.isEmpty()) return null;
        for (int i = 0; i < GRENADES; i++) {
            String want = i < layout.size() ? layout.get(i) : "";
            if (!(i < slots.size() ? slots.get(i) : "").equals(want)) return null;
        }
        return layout;
    }

    // the stored layouts after a magazine with this layout was made: unchanged for a preset or an empty or too long
    // layout; a stored one moves to the newest place; a new one is added and the oldest goes when over MAX
    public static List<List<String>> remember(List<List<String>> stored, List<String> layout, Collection<List<String>> presets) {
        if (layout.isEmpty() || layout.size() > MagLogic.CAPACITY || presets.contains(layout)) return stored;
        List<List<String>> out = new ArrayList<>(stored);
        out.remove(layout);
        out.add(List.copyOf(layout));
        while (out.size() > MAX) out.remove(0);
        return out;
    }

    // one stored layout deleted; unchanged for an index out of range
    public static List<List<String>> forget(List<List<String>> stored, int index) {
        if (index < 0 || index >= stored.size()) return stored;
        List<List<String>> out = new ArrayList<>(stored);
        out.remove(index);
        return out;
    }

    // the stored layout k a selection index means (the index counts NTM's recipes first), -1 when it is not one
    public static int stored(int selection, int recipes, int count) {
        int k = selection - recipes;
        return selection >= recipes && k < count ? k : -1;
    }

    // where a selected layout went after the list changed (-1 = it is gone)
    public static int indexOf(List<List<String>> stored, List<String> layout) {
        return layout == null ? -1 : stored.indexOf(layout);
    }
}
