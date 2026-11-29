package acup.gunfeel.gl54;

import java.util.List;
import java.util.Locale;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.host.render.ScreenCanvas;

// The layouts an ammo press remembers, as entries of NTM's recipe selector after its own recipes (the selector is 4 columns
// by 3 rows of 18 px cells paged by 3). An entry's index in the press's selection is NTM's recipe count plus the layout's
// place. An entry: the magazine with its coloured marks; a tooltip with the order as names; Shift+click forgets it. Which
// entries, where, what a click does and what is drawn; the host builds the stacks and the tooltip's text, sends the click and
// draws (ScreenCanvas). Client only, one screen at a time.
public final class PressSelector {
    public static final int NOT_HIT = Integer.MIN_VALUE;

    public static int pages(int recipes, int shown) {
        return Math.max(0, (int) Math.ceil((recipes + shown - 12) / 3.0));
    }
    // the selected layout's ghost grenades: white at half alpha (26.2's ARGB.white(0.5F))
    public static final int GHOST = 0x7FFFFFFF;

    // What the press and the game give. The tokens it makes are kept here: a magazine per layout of the list they were made
    // for, a grenade per kind, the tooltip of the entry last under the mouse; all made again after reset().
    public interface Host {
        // a new magazine made of this layout
        Object magazine(List<String> layout);

        // a magazine's name, as the search reads it
        String name(Object magazine);

        // a new grenade of this kind, null for none
        @Nullable Object grenade(String kind);

        // the press's grenade slot i holds nothing
        boolean slotEmpty(int i);

        // the tooltip of a layout: its magazine's name, "order", one line per run of the same kind (keys[r] x runs[r]),
        // "Shift+click forgets"
        Object tooltip(Object magazine, String[] keys, int[] runs, int n);
    }

    private static final Object NONE = new Object();

    private @Nullable List<List<String>> seen;
    // the stored layouts the search lets through, by place
    private int[] shown = new int[8];
    private int count;
    // the tooltip last built: for this list's layout k
    private @Nullable Object tip;
    private @Nullable List<List<String>> tipList;
    private int tipK = -1;
    // the magazines of the list they were made for, made when first drawn or named
    private @Nullable List<List<String>> magsOf;
    private Object @Nullable [] mags;
    // a grenade per kind (NONE: no such grenade)
    private final java.util.Map<String, Object> grenades = new java.util.HashMap<>();
    private String[] keys = new String[MagLogic.CAPACITY];
    private int[] runs = new int[MagLogic.CAPACITY];
    // what the last click asked the press to forget, -1 for a selection
    private int forget = -1;

    public int shown() {
        return count;
    }

    public int forget() {
        return forget;
    }

    public boolean changed(List<List<String>> layouts) {
        return layouts != seen;
    }

    // the language changed: the tokens are made again
    public void reset() {
        tip = null;
        tipList = null;
        tipK = -1;
        magsOf = null;
        mags = null;
        grenades.clear();
    }

    Object magazine(Host host, List<List<String>> layouts, int k) {
        Object[] m = mags;
        if (layouts != magsOf || m == null) {
            magsOf = layouts;
            mags = m = new Object[layouts.size()];
        }
        if (m[k] == null) m[k] = host.magazine(layouts.get(k));
        return m[k];
    }

    @Nullable Object grenade(Host host, String kind) {
        Object g = grenades.get(kind);
        if (g == null) {
            g = host.grenade(kind);
            if (g == null) g = NONE;
            grenades.put(kind, g);
        }
        return g == NONE ? null : g;
    }

    // the entries the search term lets through (the same match as NTM's: the output's name)
    public void search(List<List<String>> layouts, String term, Host host) {
        seen = layouts;
        count = 0;
        String lower = term.toLowerCase(Locale.ROOT);
        for (int k = 0; k < layouts.size(); k++)
            if (lower.isEmpty() || host.name(magazine(host, layouts, k)).toLowerCase(Locale.ROOT).contains(lower)) {
                if (count == shown.length) shown = java.util.Arrays.copyOf(shown, count * 2);
                shown[count++] = k;
            }
    }

    // the entry at the mouse (its place in the shown list), -1 for none; `recipes` is how many of NTM's recipes the screen
    // lists
    int hit(int left, int top, int mx, int my, int index, int recipes) {
        for (int j = 0; j < count; j++) {
            int ind = recipes + j - index * 3;
            if (ind < 0 || ind >= 12) continue;
            int x = 16 + 18 * (ind / 3), y = 17 + 18 * (ind % 3);
            if (left + x <= mx && left + x + 18 > mx && top + y < my && top + y + 18 >= my) return j;
        }
        return -1;
    }

    // a click: NOT_HIT when it is not on an entry, else the screen's selection after it (a plain click selects or, on the
    // selected one, deselects; Shift+click asks the press to forget the layout and keeps the selection). forget() then
    // says which layout the press is to forget, -1 for the selection to send; `pressRecipes` is NTM's recipe count.
    public int click(int left, int top, int mx, int my, int index, int recipes, boolean shift, int selection, int pressRecipes) {
        int j = hit(left, top, mx, my, index, recipes);
        if (j < 0) return NOT_HIT;
        int k = shown[j];
        if (shift) {
            forget = k;
            return selection;
        }
        forget = -1;
        int clicked = pressRecipes + k;
        return selection != clicked ? clicked : -1;
    }

    // The labels' layer (the window's own corner is the origin). sel: the stored layout the selection is (-1 none);
    // grenades: the press's grenade slots.
    public void draw(ScreenCanvas c, Host host, Object texture, List<List<String>> layouts, int index, int recipes, int selection,
            int pressRecipes, int sel, int grenades) {
        for (int j = 0; j < count; j++) {
            int ind = recipes + j - index * 3;
            if (ind < 0 || ind >= 12) continue;
            int k = shown[j];
            if (k >= layouts.size()) continue;
            int x = 16 + 18 * (ind / 3), y = 17 + 18 * (ind % 3);
            Object out = magazine(host, layouts, k);
            c.item(out, x + 1, y + 1);
            c.blit(texture, x, y, selection == pressRecipes + k ? 194.0F : 212.0F, 0.0F, 18, 18, 256, 256, -1);
            c.count(out, x + 9, y + 9, 0.5F, "1");
        }
        // the selected layout: each empty slot shows the grenade it takes, as NTM does for its recipes
        if (sel < 0) return;
        List<String> layout = layouts.get(sel);
        for (int i = 0; i < layout.size() && i < grenades; i++) {
            if (!host.slotEmpty(i)) continue;
            Object g = grenade(host, layout.get(i));
            if (g == null) continue;
            int x = 116 + 18 * (i % 3), y = 18 + 18 * (i / 3);
            c.item(g, x, y);
            c.blit(texture, x, y, x, y, 18, 18, 256, 256, GHOST);
        }
    }

    public void tooltip(ScreenCanvas c, Host host, int left, int top, int mx, int my, int index, int recipes) {
        int j = hit(left, top, mx, my, index, recipes);
        List<List<String>> list = seen;
        if (j < 0 || list == null) return;
        int k = shown[j];
        if (k >= list.size()) return;
        if (tip == null || tipList != list || tipK != k) {
            List<String> layout = list.get(k);
            int n = 0, i = 0;
            while (i < layout.size()) {
                String key = layout.get(i);
                int run = 1;
                while (i + run < layout.size() && layout.get(i + run).equals(key)) run++;
                if (n == keys.length) {
                    keys = java.util.Arrays.copyOf(keys, n * 2);
                    runs = java.util.Arrays.copyOf(runs, n * 2);
                }
                keys[n] = key;
                runs[n++] = run;
                i += run;
            }
            tip = host.tooltip(magazine(host, list, k), keys, runs, n);
            tipList = list;
            tipK = k;
        }
        c.tooltip(tip, mx, my);
    }
}
