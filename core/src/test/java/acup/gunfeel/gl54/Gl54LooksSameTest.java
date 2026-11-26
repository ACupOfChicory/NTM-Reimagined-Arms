package acup.gunfeel.gl54;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.SplittableRandom;

import org.junit.jupiter.api.Test;

// G1: PressRules, MagLooks and Gl54Hud.reloadFrac against the 26.2 code they came from (Old, copied from main e9f4c44:
// PressLoading, PressLayouts, MagTint.colorOf, MagItem's bar and tooltip order, Gl54Gun.reloadFrac): the same answers on
// random presses, layouts and magazines, the same object where the old one gave back what it was given, and the floats bit
// for bit.
class Gl54LooksSameTest {
    static final int SEEDS = 3000;
    // the grenades' keys, an empty slot, another item, a key no kind has
    static final String[] KEYS = {"", "he", "ap", "airburst", "inc", "smoke", "chlorine", "phosgene", "mustard", "acid", "?", "x"};

    // ---- the old code (26.2 at e9f4c44), with the game's types taken out of the copies where they were only passed on
    static final class Old {
        static final int SLOT_MAG = 8, GRENADES = 8, CAPACITY = 8, MAX = 6;
        static final String FOREIGN = "?";

        static boolean ours(int selectedRecipe) {
            return selectedRecipe < 0;
        }

        static boolean accepts(int selectedRecipe, int slot, boolean isGrenade, boolean isEmptyMagazine) {
            if (!ours(selectedRecipe)) return false;
            return slot >= 0 && slot < GRENADES ? isGrenade : slot == SLOT_MAG && isEmptyMagazine;
        }

        static List<String> contents(int selectedRecipe, List<String> slots, boolean emptyMagazine, boolean outputFree) {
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

        static boolean acceptsLayout(List<String> layout, int slot, String kind, boolean isEmptyMagazine) {
            if (slot >= 0 && slot < GRENADES) return slot < layout.size() && layout.get(slot).equals(kind);
            return slot == SLOT_MAG && isEmptyMagazine;
        }

        static List<String> contentsLayout(List<String> layout, List<String> slots, boolean emptyMagazine, boolean outputFree) {
            if (!emptyMagazine || !outputFree || layout.isEmpty()) return null;
            for (int i = 0; i < GRENADES; i++) {
                String want = i < layout.size() ? layout.get(i) : "";
                if (!(i < slots.size() ? slots.get(i) : "").equals(want)) return null;
            }
            return layout;
        }

        static List<List<String>> remember(List<List<String>> stored, List<String> layout, Collection<List<String>> presets) {
            if (layout.isEmpty() || layout.size() > CAPACITY || presets.contains(layout)) return stored;
            List<List<String>> out = new ArrayList<>(stored);
            out.remove(layout);
            out.add(List.copyOf(layout));
            while (out.size() > MAX) out.remove(0);
            return out;
        }

        static List<List<String>> forget(List<List<String>> stored, int index) {
            if (index < 0 || index >= stored.size()) return stored;
            List<List<String>> out = new ArrayList<>(stored);
            out.remove(index);
            return out;
        }

        static int stored(int selection, int recipes, int count) {
            int k = selection - recipes;
            return selection >= recipes && k < count ? k : -1;
        }

        static int indexOf(List<List<String>> stored, List<String> layout) {
            return layout == null ? -1 : stored.indexOf(layout);
        }

        static final int EMPTY = 0xFF12121E;

        static int colorOf(List<String> rounds, int index) {
            return index < rounds.size() ? GrenadeKind.argbOf(rounds.get(index)) : EMPTY;
        }

        static boolean isBarVisible(boolean empty, int n) {
            return !empty && n > 0 && n < CAPACITY;
        }

        static int getBarWidth(int n) {
            return Math.round(13F * n / CAPACITY);
        }

        // the hue Mth.hsvToRgb was given
        static float barHue(int n) {
            return Math.max(0F, (float) n / CAPACITY) / 3F;
        }

        // the tooltip's order line: what was appended, in order ("text#rgb" for each literal, " " for a space)
        static List<String> order(List<String> rounds) {
            List<String> line = new ArrayList<>();
            int i = 0;
            while (i < rounds.size()) {
                String key = rounds.get(i);
                int run = 1;
                while (i + run < rounds.size() && rounds.get(i + run).equals(key)) run++;
                if (i > 0) line.add(" ");
                line.add((GrenadeKind.codeOf(key) + (run > 1 ? "×" + run : "")) + "#" + (GrenadeKind.argbOf(key) & 0xFFFFFF));
                i += run;
            }
            return line;
        }

        static final int RELOAD_BEGIN = 28, RELOAD_END = 12, RELOAD_EMPTY_POST = 10;

        // cue: 0 RELOAD, 1 RELOAD_END, 2 another; state: 0 RELOADING, 1 DRAWING, 2 another
        static float reloadFrac(int cue, int ticks, int state, boolean wasEmpty) {
            int total = RELOAD_BEGIN + RELOAD_END + (wasEmpty ? RELOAD_EMPTY_POST : 0);
            float t;
            if (cue == 0 && state == 0) t = ticks;
            else if (cue == 1 && state == 1) t = RELOAD_BEGIN + ticks;
            else return -1F;
            return Math.min(Math.max(t / total, 0F), 1F) >= 1F ? -1F : Math.max(t / total, 0F);
        }
    }

    static List<String> newOrder(List<String> rounds) {
        List<String> line = new ArrayList<>();
        boolean first = true;
        for (MagLooks.Run run : MagLooks.runs(rounds)) {
            if (!first) line.add(" ");
            line.add(run.text() + "#" + run.rgb());
            first = false;
        }
        return line;
    }

    static String key(SplittableRandom r) {
        return KEYS[r.nextInt(KEYS.length)];
    }

    // a list of 0..10 keys, sometimes runs of one (a mixed magazine's order)
    static List<String> keys(SplittableRandom r, boolean blanks) {
        List<String> out = new ArrayList<>();
        int n = r.nextInt(11);
        String last = "he";
        for (int i = 0; i < n; i++) {
            String k = r.nextInt(3) == 0 ? last : key(r);
            if (!blanks && (k.isEmpty() || k.equals("?"))) k = "he";
            out.add(k);
            last = k;
        }
        return out;
    }

    static int slot(SplittableRandom r) {
        return r.nextInt(14) - 2;
    }

    static int recipe(SplittableRandom r) {
        return r.nextInt(5) - 2;
    }

    @Test
    void thePressRulesAnswerAsTheOld() {
        for (int seed = 0; seed < SEEDS; seed++) {
            SplittableRandom r = new SplittableRandom(seed);
            for (int step = 0; step < 12; step++) {
                int sel = recipe(r), slot = slot(r);
                boolean a = r.nextBoolean(), b = r.nextBoolean();
                List<String> slots = keys(r, true), layout = r.nextInt(4) == 0 ? new ArrayList<>(slots) : keys(r, false);
                String kind = key(r);
                String at = seed + "/" + step;
                assertEquals(Old.ours(sel), PressRules.ours(sel), at);
                assertEquals(Old.accepts(sel, slot, a, b), PressRules.accepts(sel, slot, a, b), at);
                assertEquals(Old.contents(sel, slots, a, b), PressRules.contents(sel, slots, a, b), at);
                assertEquals(Old.acceptsLayout(layout, slot, kind, a), PressRules.acceptsLayout(layout, slot, kind, a), at);
                List<String> o = Old.contentsLayout(layout, slots, a, b), n = PressRules.contentsLayout(layout, slots, a, b);
                assertEquals(o, n, at);
                assertEquals(o == layout, n == layout, at);
            }
        }
    }

    @Test
    void theLayoutsAreRememberedAndForgottenAsBefore() {
        List<List<String>> presets = List.of(List.of("he", "he", "he", "he", "he", "he", "he", "he"), List.of("ap"), List.of("inc", "inc"));
        for (int seed = 0; seed < SEEDS; seed++) {
            SplittableRandom r = new SplittableRandom(seed);
            List<List<String>> oldStored = List.of(), newStored = List.of();
            for (int step = 0; step < 12; step++) {
                String at = seed + "/" + step;
                List<String> layout = r.nextInt(5) == 0 && !oldStored.isEmpty() ? oldStored.get(r.nextInt(oldStored.size()))
                        : r.nextInt(6) == 0 ? presets.get(r.nextInt(presets.size())) : keys(r, false);
                List<List<String>> o, n;
                if (r.nextInt(3) == 0) {
                    int i = r.nextInt(9) - 1;
                    o = Old.forget(oldStored, i);
                    n = PressRules.forget(newStored, i);
                } else {
                    o = Old.remember(oldStored, layout, presets);
                    n = PressRules.remember(newStored, layout, presets);
                }
                assertEquals(o, n, at);
                assertEquals(o == oldStored, n == newStored, at);
                oldStored = o;
                newStored = n;
                int sel = r.nextInt(20) - 2, recipes = r.nextInt(12), count = r.nextInt(8);
                assertEquals(Old.stored(sel, recipes, count), PressRules.stored(sel, recipes, count), at);
                List<String> find = r.nextInt(5) == 0 ? null : layout;
                assertEquals(Old.indexOf(oldStored, find), PressRules.indexOf(newStored, find), at);
            }
        }
    }

    @Test
    void theMagazineLooksAsBefore() {
        for (int seed = 0; seed < SEEDS; seed++) {
            SplittableRandom r = new SplittableRandom(seed);
            List<String> rounds = keys(r, false);
            String at = String.valueOf(seed);
            for (int i = -1; i < 10; i++) if (i >= 0) assertEquals(Old.colorOf(rounds, i), MagLooks.colorOf(rounds, i), at + "/" + i);
            assertEquals(Old.order(rounds), newOrder(rounds), at);
        }
        for (int n = -3; n <= 12; n++) {
            for (boolean empty : new boolean[] {false, true}) assertEquals(Old.isBarVisible(empty, n), MagLooks.barVisible(empty, n), "" + n);
            assertEquals(Old.getBarWidth(n), MagLooks.barWidth(n), "" + n);
            assertEquals(Float.floatToRawIntBits(Old.barHue(n)), Float.floatToRawIntBits(MagLooks.barHue(n)), "" + n);
        }
        assertEquals(Old.EMPTY, MagLooks.EMPTY);
    }

    @Test
    void theReloadIsAsFarAsBefore() {
        for (int cue = 0; cue < 3; cue++) {
            for (int state = 0; state < 3; state++) {
                int phase = cue == 0 && state == 0 ? Gl54Hud.PHASE_BEGIN : cue == 1 && state == 1 ? Gl54Hud.PHASE_END : Gl54Hud.PHASE_NONE;
                for (int ticks = -60; ticks <= 120; ticks++) {
                    for (boolean empty : new boolean[] {false, true}) {
                        assertEquals(Float.floatToRawIntBits(Old.reloadFrac(cue, ticks, state, empty)),
                                Float.floatToRawIntBits(Gl54Hud.reloadFrac(phase, ticks, empty)), cue + " " + state + " " + ticks + " " + empty);
                    }
                }
            }
        }
        assertEquals(Old.RELOAD_BEGIN, Gl54Hud.RELOAD_BEGIN);
        assertEquals(Old.RELOAD_END, Gl54Hud.RELOAD_END);
        assertEquals(Old.RELOAD_EMPTY_POST, Gl54Hud.RELOAD_EMPTY_POST);
    }

    @Test
    void theConstantsAreTheOld() {
        assertEquals(Old.SLOT_MAG, PressRules.SLOT_MAG);
        assertEquals(9, PressRules.SLOT_OUT);
        assertEquals(Old.GRENADES, PressRules.GRENADES);
        assertEquals(Old.FOREIGN, PressRules.FOREIGN);
        assertEquals(Old.MAX, PressRules.MAX);
        assertEquals(Old.CAPACITY, MagLogic.CAPACITY);
    }
}
