package acup.gunfeel.gl54;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

// 26.2's PressScreenExtras and MagScreen as they were before they moved to core (main 7475aa2), line for line; only the
// game's calls are written as entries of a record (Rec): g.item -> "item", g.blit -> "blit" (no colour = -1, as the game's
// overload is), the pose push/translate/scale + itemDecorations + pop -> "count", the tooltip's components -> strings, the
// packet -> "send"; stacks are new Mag/Grenade values each time, as the old code made new ItemStacks.
final class OldPressScreens {
    record Mag(List<String> layout) {
    }

    record Grenade(String kind) {
    }

    // a magazine's name as the game would give it (mixed case, so the search's lower-casing matters)
    static String name(Mag m) {
        return "Magazine 20mm (" + String.join(" ", m.layout()).toUpperCase(Locale.ROOT) + ")";
    }

    static final class Press {
        List<List<String>> layouts = List.of();
        boolean[] empty = new boolean[10];
        int pressRecipes;
        java.util.Set<String> kinds = java.util.Set.of();
    }

    static final class Rec {
        final List<List<Object>> ops = new ArrayList<>();

        void add(Object... op) {
            ops.add(List.of(op));
        }
    }

    // ---- PressScreenExtras ----
    static final class Extras {
        static final int NOT_HIT = Integer.MIN_VALUE;
        static final Object TEXTURE = "hbm:textures/gui/processing/gui_ammo_press.png";

        private List<List<String>> seen;
        private final List<Integer> shown = new ArrayList<>();

        int shown() {
            return shown.size();
        }

        boolean changed(Press press) {
            return press.layouts != seen;
        }

        void search(Press press, String term, int recipes) {
            List<List<String>> layouts = press.layouts;
            seen = layouts;
            shown.clear();
            String lower = term.toLowerCase(Locale.ROOT);
            for (int k = 0; k < layouts.size(); k++)
                if (lower.isEmpty() || name(stack(layouts.get(k))).toLowerCase(Locale.ROOT).contains(lower)) shown.add(k);
        }

        static Mag stack(List<String> layout) {
            return new Mag(layout);
        }

        private int hit(int left, int top, int mx, int my, int index, int recipes) {
            for (int j = 0; j < shown.size(); j++) {
                int ind = recipes + j - index * 3;
                if (ind < 0 || ind >= 12) continue;
                int x = 16 + 18 * (ind / 3), y = 17 + 18 * (ind % 3);
                if (left + x <= mx && left + x + 18 > mx && top + y < my && top + y + 18 >= my) return j;
            }
            return -1;
        }

        int click(Rec rec, Press press, int left, int top, int mx, int my, int index, int recipes, boolean shift, int selection) {
            int j = hit(left, top, mx, my, index, recipes);
            if (j < 0) return NOT_HIT;
            int k = shown.get(j);
            String data;
            int next = selection;
            if (shift) {
                data = "gunfeelForget=" + k;
            } else {
                int clicked = press.pressRecipes + k;
                next = selection != clicked ? clicked : -1;
                data = "selection=" + next;
            }
            rec.add("send", data);
            rec.add("sound");
            return next;
        }

        void draw(Rec g, Press press, int index, int recipes, int selection) {
            List<List<String>> layouts = press.layouts;
            int recipeCount = press.pressRecipes;
            for (int j = 0; j < shown.size(); j++) {
                int ind = recipes + j - index * 3;
                if (ind < 0 || ind >= 12) continue;
                int k = shown.get(j);
                if (k >= layouts.size()) continue;
                int x = 16 + 18 * (ind / 3), y = 17 + 18 * (ind % 3);
                Mag out = stack(layouts.get(k));
                g.add("item", out, x + 1, y + 1);
                g.add("blit", TEXTURE, x, y, selection == recipeCount + k ? 194.0F : 212.0F, 0.0F, 18, 18, 256, 256, -1);
                g.add("count", out, (float) (x + 9), (float) (y + 9), 0.5F, "1");
            }
            int sel = stored(selection, recipeCount, layouts.size());
            if (sel < 0) return;
            List<String> layout = layouts.get(sel);
            for (int i = 0; i < layout.size() && i < 8; i++) {
                if (!press.empty[i]) continue;
                if (!press.kinds.contains(layout.get(i))) continue;
                int x = 116 + 18 * (i % 3), y = 18 + 18 * (i / 3);
                g.add("item", new Grenade(layout.get(i)), x, y);
                g.add("blit", TEXTURE, x, y, (float) x, (float) y, 18, 18, 256, 256, 0x7FFFFFFF);
            }
        }

        // PressLayouts.stored
        static int stored(int selection, int recipes, int count) {
            int k = selection - recipes;
            return selection >= recipes && k < count ? k : -1;
        }

        void tooltip(Rec g, int left, int top, int mx, int my, int index, int recipes) {
            int j = hit(left, top, mx, my, index, recipes);
            if (j < 0 || seen == null) return;
            int k = shown.get(j);
            if (k >= seen.size()) return;
            List<String> layout = seen.get(k);
            List<String> lines = new ArrayList<>();
            lines.add(name(stack(layout)));
            lines.add("order");
            int i = 0;
            while (i < layout.size()) {
                String key = layout.get(i);
                int run = 1;
                while (i + run < layout.size() && layout.get(i + run).equals(key)) run++;
                lines.add((run > 1 ? run + "× " : "") + key);
                i += run;
            }
            lines.add("forget");
            g.add("tooltip", lines, mx, my);
        }
    }

    // ---- MagScreen.extractBackground after super ----
    static final Object CRATE = "hbm:textures/gui/storage/gui_crate_tungsten.png";
    static final int MOUTH = 0xFFA0A0A0;
    static final int[][] ARROW = {{10, 26}, {11, 25}, {11, 26}, {11, 27}, {12, 24}, {12, 26}, {12, 28}, {13, 26}, {14, 26}};
    static final int[][] PIECES = {{0, 0, 176, 17, 0, 0}, {7, 17, 144, 18, 16, 17}, {0, 71, 176, 97, 0, 39}};

    static void magBackground(Rec g, int leftPos, int topPos) {
        blit(g, leftPos, topPos, PIECES[0]);
        for (int y = 17; y <= 38; y++) blit(g, leftPos, topPos, new int[] {0, 71, 176, 1, 0, y});
        blit(g, leftPos, topPos, PIECES[1]);
        blit(g, leftPos, topPos, PIECES[2]);
        for (int[] p : ARROW) g.add("fill", leftPos + p[0], topPos + p[1], leftPos + p[0] + 1, topPos + p[1] + 1, MOUTH);
    }

    private static void blit(Rec g, int leftPos, int topPos, int[] p) {
        g.add("blit", CRATE, leftPos + p[4], topPos + p[5], (float) p[0], (float) p[1], p[2], p[3], 256, 256, -1);
    }
}
