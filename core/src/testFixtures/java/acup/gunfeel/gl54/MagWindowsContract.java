package acup.gunfeel.gl54;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

import acup.gunfeel.host.MagShelf;

// The same seeded scenes run with and without Minecraft. The oracle is the pre-G5 source (18dedc9), with only its
// game operations replaced; both final state and the ordered journal are compared, including unsuccessful operations.
public abstract class MagWindowsContract {
    static final int SCENES = 2400;
    static final Map<String, Integer> hits = new TreeMap<>();
    static final String[] REQUIRED = {
            "а.locked.beforeItem", "б.notTakeCell", "б.emptyCell", "б.moved", "б.failedMove",
            "в.notGrenade", "в.full", "в.insert", "г.EMPTY", "д.locked", "д.open",
            "е.occupied", "е.notGrenade", "е.pickup", "е.notTakeCell",
            "ж.zero", "ж.other", "ж.refused", "з.other", "з.fixing", "з.own",
            "и.unknown", "и.drop", "и.noRemainder", "к.one", "к.many", "к.emptyMagazine",
            "л.null.noReads", "м.FOREIGN", "м.placeEmptyKey", "м.keyEmpty", "м.empty.noKind",
            "н.countAfterGive", "н.roundsOnce", "о.empty", "о.addAll", "о.drop",
            "п.readTenOnNull", "п.magazineAfterRemove", "р.equal", "р.noSelection", "р.gone", "р.moved",
            "р.lazyRecipes", "р.forget", "р.past", "р.below", "с.YES", "с.NO", "с.PASS",
            "т.client", "т.negativeIndex"
    };

    static void hit(String name) {
        hits.merge(name, 1, Integer::sum);
    }

    @AfterAll
    static void coverage() {
        for (String name : REQUIRED) {
            int n = hits.getOrDefault(name, 0);
            System.out.println("G5 " + name + "=" + n);
            assertTrue(n > 0, name);
        }
    }

    static final class Stack {
        final String item;
        final String kind;
        final List<String> rounds;
        int count;

        Stack(String item, String kind, int count, List<String> rounds) {
            this.item = item;
            this.kind = kind;
            this.count = count;
            this.rounds = List.copyOf(rounds);
        }

        Stack copy() { return new Stack(item, kind, count, rounds); }
        boolean empty() { return count <= 0 || item.equals("air"); }
        @Override public String toString() { return item + ":" + kind + ":" + count + rounds; }
    }

    static Stack air() { return new Stack("air", null, 0, List.of()); }
    static Stack grenade(String k, int n) { return new Stack("grenade", k, n, List.of()); }
    static Stack magazine(List<String> r, int n) { return new Stack(r.isEmpty() ? "empty" : "mag", null, n, r); }

    static final class World implements MagShelf, MagClicks.Window {
        final List<String> log = new ArrayList<>();
        final Stack[] slots = new Stack[44];
        final List<Stack> floor = new ArrayList<>();
        List<String> now = List.of();
        int room;
        boolean move;
        boolean session;
        boolean fixing;
        int locked;

        World() { Arrays.setAll(slots, i -> air()); }

        World copy() {
            World w = new World();
            for (int i = 0; i < slots.length; i++) w.slots[i] = slots[i].copy();
            w.now = List.copyOf(now);
            w.room = room;
            w.move = move;
            w.session = session;
            w.fixing = fixing;
            w.locked = locked;
            return w;
        }

        void j(String s) { log.add(s); }
        String state() { return Arrays.toString(slots) + now + ":" + room + ":" + floor; }
        @Override public List<String> rounds(Object s) { j("rounds"); return ((Stack) s).rounds; }
        @Override public Object grenade(String k) { j("grenade " + k); return k.equals("unknown") ? null : MagWindowsContract.grenade(k, 1); }
        @Override public String kind(Object s) { j("kind " + s); return ((Stack) s).kind; }
        @Override public boolean emptyMagazine(Object s) { j("emptyMagazine " + s); return ((Stack) s).item.equals("empty"); }
        @Override public Object getItem(Object inv, int i) { assertSame(this, inv); j("getItem " + i); return slots[i]; }
        @Override public void setItem(Object inv, int i, Object s) { assertSame(this, inv); j("setItem " + i + " " + s); slots[i] = (Stack) s; }
        @Override public boolean isEmpty(Object s) { j("isEmpty " + s); return ((Stack) s).empty(); }
        @Override public int getCount(Object s) { j("getCount " + s); return ((Stack) s).empty() ? 0 : ((Stack) s).count; }
        @Override public void shrink(Object s, int n) { j("shrink " + s + " " + n); ((Stack) s).count -= n; }
        @Override public void removeItem(Object inv, int i, int n) { assertSame(this, inv); j("removeItem " + i + " " + n); slots[i].count -= n; }
        @Override public Object magazine(List<String> r) { j("magazine " + r); return MagWindowsContract.magazine(r, 1); }
        @Override public void add(Object inv, Object s) {
            assertSame(this, inv);
            j("add " + s);
            Stack stack = (Stack) s;
            int n = Math.min(room, stack.count);
            stack.count -= n;
            room -= n;
        }
        @Override public void drop(Object inv, Object s) { assertSame(this, inv); j("drop " + s); floor.add(((Stack) s).copy()); }
        @Override public Object slot(int i) { j("slot " + i); if (i < 0 || i >= slots.length) throw new IndexOutOfBoundsException(i); return i; }
        @Override public int containerSlot(Object s) { j("containerSlot " + s); return (int) s - MagWindow.CELLS; }
        @Override public int locked() { j("locked"); return locked; }
        @Override public boolean hasItem(Object s) { j("hasItem " + s); return !slots[(int) s].empty(); }
        @Override public Object item(Object s) { j("item " + s); return slots[(int) s]; }
        @Override public Object one(Object s) { j("one " + s); Stack one = slots[(int) s].copy(); one.count = 1; return one; }
        @Override public void moveOut(Object s) { j("moveOut " + s); if (move) ((Stack) s).count = 0; }
        @Override public void shrink(Object s) { shrink(s, 1); }
        @Override public void changed(Object s) { j("changed " + s); }
        @Override public String key(Object s) { j("key " + s); String k = kind(s); return k == null ? "" : k; }
        @Override public List<String> remaining() { j("remaining"); return now; }
        @Override public void setCells(List<String> r) {
            j("setCells " + r);
            fixing = true;
            List<String> keys = MagWindow.cells(r);
            for (int i = 0; i < keys.size(); i++) {
                j("cell " + i + " " + keys.get(i));
                slots[i] = keys.get(i).isEmpty() ? air() : MagWindowsContract.grenade(keys.get(i), 1);
            }
            now = List.copyOf(r);
            fixing = false;
            if (session) { j("write " + r); j("broadcast"); }
        }

        void slotsChanged(boolean own) {
            j("super.slotsChanged");
            if (own && !fixing) setCells(remaining());
        }

        // These parts of the reload port are never used by the window, unload or press.
        @Override public GunMag gunMag(Object g) { throw new AssertionError(); }
        @Override public void setGunMag(Object g, GunMag m) { throw new AssertionError(); }
        @Override public boolean locked(Object g) { throw new AssertionError(); }
        @Override public int getCapacity(Object m, Object g) { throw new AssertionError(); }
        @Override public int getContainerSize(Object i) { throw new AssertionError(); }
        @Override public List<String> contents(Object s) { throw new AssertionError(); }
        @Override public void setContents(Object s, List<String> r) { throw new AssertionError(); }
        @Override public boolean isPlayerInventory(Object i) { throw new AssertionError(); }
        @Override public boolean isSimpleContainer(Object i) { throw new AssertionError(); }
        @Override public void addItem(Object i, Object s) { throw new AssertionError(); }
    }

    static void same(World a, World b) {
        assertEquals(a.log, b.log);
        assertEquals(a.state(), b.state());
    }

    static List<String> rounds(Random r, int n) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < n; i++) out.add(new String[] { "he", "ap", "smoke", "unknown" }[r.nextInt(4)]);
        return out;
    }

    @Test
    void unloadAndGiveHaveTheOldJournal() {
        Random r = new Random(540501);
        for (int scene = 0; scene < SCENES; scene++) {
            List<String> rounds = rounds(r, r.nextInt(9));
            Stack held = magazine(rounds, r.nextInt(4) + 1), held2 = held.copy();
            World old = new World();
            old.room = r.nextInt(12);
            World core = old.copy();
            Object a = OldMagWindows.use(old, held, old), b = MagUnload.use(core, held2, core);
            assertEquals(String.valueOf(a), String.valueOf(b));
            assertEquals(held.toString(), held2.toString());
            same(old, core);
            hit(held.count == 1 && a != null ? "к.one" : "к.many");
            if (rounds.isEmpty()) hit("к.emptyMagazine");
            if (rounds.contains("unknown")) hit("и.unknown");
            hit(core.floor.isEmpty() ? "и.noRemainder" : "и.drop");
            assertEquals(1, Collections.frequency(core.log, "rounds"));
            hit("н.roundsOnce");
            int count = -1;
            for (int i = 0; i < core.log.size(); i++) if (core.log.get(i).startsWith("getCount ")) count = i;
            assertTrue(count > core.log.indexOf("magazine []"));
            for (int i = count + 1; i < core.log.size(); i++) assertFalse(core.log.get(i).startsWith("grenade "));
            assertFalse(core.log.subList(count + 1, core.log.size()).stream().anyMatch(x -> x.startsWith("add grenade")));
            hit("н.countAfterGive");

            Stack give = grenade("he", r.nextInt(5)), give2 = give.copy();
            old = new World(); old.room = r.nextInt(6); core = old.copy();
            OldMagWindows.give(old, give, old);
            MagUnload.give(core, give2, core);
            same(old, core);
            assertEquals(give.toString(), give2.toString());
            if (old.log.size() == 1) hit("о.empty");
            else hit(old.floor.isEmpty() ? "о.addAll" : "о.drop");
        }
    }

    @Test
    void quickMoveHasTheOldJournalEvenWhenThereIsNothingToMove() {
        Random r = new Random(540502);
        for (int scene = 0; scene < SCENES; scene++) {
            World old = new World();
            int mode = scene % 9;
            old.now = rounds(r, mode == 5 ? 8 : r.nextInt(8));
            if (mode >= 1 && mode <= 3 && old.now.isEmpty()) old.now = List.of("he");
            List<String> keys = MagWindow.cells(old.now);
            for (int i = 0; i < 8; i++) old.slots[i] = keys.get(i).isEmpty() ? air() : grenade(keys.get(i), 1);
            old.session = r.nextBoolean();
            old.move = mode == 2 || r.nextBoolean() && mode != 3;
            int index = mode <= 3 ? (mode == 0 ? r.nextInt(8) : MagWindow.takeCell(old.now)) : 8 + r.nextInt(36);
            old.locked = mode == 8 ? index - 8 + 1 : 0;
            if (mode == 1) old.slots[index] = air();
            if (index >= 8) old.slots[index] = mode == 4 || mode == 8 ? new Stack("rock", null, 3, List.of()) : grenade("he", r.nextInt(64) + 1);
            World core = old.copy();
            OldMagWindows.quickMove(old, index);
            MagClicks.quickMove(core, index);
            same(old, core);
            hit("г.EMPTY");
            if (index < 8) assertFalse(core.log.contains("locked"));
            if (mode == 8) {
                assertEquals(List.of("slot " + index, "containerSlot " + index, "locked"), core.log);
                hit("а.locked.beforeItem");
            }
            if (index < 8) {
                if (!core.log.contains("hasItem " + index)) hit("б.notTakeCell");
                else if (!core.log.contains("one " + index)) hit("б.emptyCell");
                else hit(core.log.stream().anyMatch(x -> x.startsWith("setCells ")) ? "б.moved" : "б.failedMove");
            } else if (mode != 8) {
                if (mode == 4) { hit("в.notGrenade"); hit("м.keyEmpty"); }
                else if (mode == 5) hit("в.full");
                else if (core.log.contains("changed " + index)) hit("в.insert");
            }
            if (!core.session && core.log.stream().anyMatch(x -> x.startsWith("setCells "))) {
                assertFalse(core.log.stream().anyMatch(x -> x.startsWith("write ") || x.equals("broadcast")));
                hit("т.client");
            }
        }
        World old = new World(), core = old.copy();
        assertThrows(IndexOutOfBoundsException.class, () -> OldMagWindows.quickMove(old, -1));
        assertThrows(IndexOutOfBoundsException.class, () -> MagClicks.quickMove(core, -1));
        assertEquals(List.of("slot -1"), core.log);
        same(old, core);
        hit("т.negativeIndex");
    }

    @Test
    void clickedAndSlotsKeepTheirShortCircuits() {
        Random r = new Random(540503);
        for (int scene = 0; scene < SCENES; scene++) {
            int locked = scene % 3 == 0 ? 0 : r.nextInt(41) + 1;
            int slot = scene % 2 == 0 ? locked - 1 : r.nextInt(41);
            World old = new World(), core = old.copy();
            // Held: the super permission is read only on an unlocked slot, for both methods.
            for (String method : List.of("mayPlace", "mayPickup")) {
                boolean allowed = r.nextBoolean();
                old.j("containerSlot"); old.j("locked");
                boolean a = slot != locked - 1 && permission(old, method, allowed);
                core.j("containerSlot"); core.j("locked");
                boolean b = MagClicks.open(slot, locked) && permission(core, method, allowed);
                assertEquals(a, b);
                hit(slot == locked - 1 ? "д.locked" : "д.open");
            }
            boolean occupied = r.nextBoolean(), grenade = r.nextBoolean();
            old.j("hasItem");
            boolean a = !occupied && permission(old, "getItem.instanceof", grenade);
            core.j("hasItem");
            boolean b = MagClicks.cellPlace(occupied, !occupied && permission(core, "getItem.instanceof", grenade));
            assertEquals(a, b);
            if (occupied) hit("е.occupied"); else if (!grenade) hit("е.notGrenade");
            List<String> now = rounds(r, r.nextInt(9));
            int cell = scene % 2 == 0 ? MagWindow.takeCell(now) : r.nextInt(8);
            old.j("containerSlot"); old.j("remaining");
            a = cell == MagWindow.takeCell(now);
            core.j("containerSlot"); core.j("remaining");
            b = MagClicks.cellPickup(cell, now);
            assertEquals(a, b);
            hit(a ? "е.pickup" : "е.notTakeCell");

            boolean swap = r.nextBoolean();
            int button = scene % 2 == 0 ? locked - 1 : r.nextInt(41);
            a = swap && readLock(old, locked) > 0 && button == readLock(old, locked) - 1;
            b = MagClicks.refused(swap, swap && readLock(core, locked) > 0 ? readLock(core, locked) : 0, button);
            assertEquals(a, b);
            if (!a) { old.j("super.clicked"); core.j("super.clicked"); }
            if (swap) hit(locked == 0 ? "ж.zero" : button == locked - 1 ? "ж.refused" : "ж.other");
            same(old, core);

            old.log.clear(); core.log.clear();
            boolean own = scene % 3 != 0;
            old.fixing = core.fixing = scene % 3 == 1;
            old.session = core.session = r.nextBoolean();
            old.now = core.now = now;
            old.j("super.slotsChanged");
            if (own && !old.fixing) old.setCells(old.remaining());
            core.slotsChanged(own);
            same(old, core);
            hit(!own ? "з.other" : scene % 3 == 1 ? "з.fixing" : "з.own");
        }
    }

    static int readLock(World w, int n) { w.j("locked"); return n; }
    static boolean permission(World w, String name, boolean allowed) { w.j(name); return allowed; }

    @Test
    void thePressReadsAllSlotsBeforeDecidingAndConsumesBeforeMaking() {
        Random r = new Random(540504);
        for (int scene = 0; scene < SCENES; scene++) {
            World old = new World();
            int mode = scene % 7;
            List<String> layout = mode == 1 || mode == 5 ? rounds(r, r.nextInt(8) + 1) : null;
            int selected = mode == 6 || layout != null ? r.nextInt(20) : -1;
            for (int i = 0; i < 8; i++) {
                if (layout != null) old.slots[i] = i < layout.size() ? grenade(layout.get(i), r.nextInt(64) + 1) : air();
                else old.slots[i] = r.nextBoolean() ? grenade("he", r.nextInt(64) + 1) : air();
            }
            if (mode == 2) old.slots[r.nextInt(8)] = new Stack("rock", null, 1, List.of());
            if (mode == 3) old.slots[r.nextInt(8)] = new Stack("rock", null, 0, List.of());
            old.slots[8] = mode == 4 ? air() : magazine(List.of(), r.nextInt(16) + 1);
            old.slots[9] = mode == 5 ? magazine(List.of("he"), 1) : air();
            World core = old.copy();
            assertEquals(OldMagWindows.perform(selected, layout, old, old), PressWork.perform(selected, layout, core, core));
            same(old, core);
            if (mode == 6) {
                assertTrue(core.log.isEmpty());
                hit("л.null.noReads");
                continue;
            }
            List<String> reads = core.log.stream().filter(x -> x.startsWith("getItem ")).toList();
            assertEquals(List.of("getItem 0", "getItem 1", "getItem 2", "getItem 3", "getItem 4", "getItem 5", "getItem 6", "getItem 7", "getItem 8", "getItem 9"), reads);
            if (mode == 2) {
                assertTrue(core.log.stream().anyMatch(x -> x.startsWith("kind rock")));
                assertTrue(core.log.stream().noneMatch(x -> x.startsWith("removeItem ")));
                hit("м.FOREIGN");
            }
            for (String line : core.log) if (line.startsWith("isEmpty ") && line.contains(":0[")) {
                String s = line.substring("isEmpty ".length());
                assertFalse(core.log.contains("kind " + s));
                hit("м.empty.noKind");
            }
            int made = -1;
            for (int i = 0; i < core.log.size(); i++) if (core.log.get(i).startsWith("magazine ")) made = i;
            if (made < 0) hit("п.readTenOnNull");
            else {
                assertEquals("removeItem 8 1", core.log.get(made - 1));
                assertTrue(core.log.get(made + 1).startsWith("setItem 9 "));
                hit("п.magazineAfterRemove");
            }
        }
    }

    @Test
    void placeHasAllThreeAnswersAndPagesHaveTheOldFormula() {
        Random r = new Random(540505);
        for (int scene = 0; scene < SCENES; scene++) {
            List<String> layout = r.nextBoolean() ? rounds(r, r.nextInt(9)) : null;
            int selected = r.nextInt(5) - 2, slot = r.nextInt(14) - 2;
            String kind = r.nextBoolean() ? null : new String[] { "he", "ap", "", "unknown" }[r.nextInt(4)];
            boolean empty = r.nextBoolean();
            int answer = PressRules.place(layout, selected, slot, kind, empty);
            assertEquals(OldMagWindows.place(layout, selected, slot, kind, empty), answer);
            hit(answer == PressRules.YES ? "с.YES" : answer == PressRules.NO ? "с.NO" : "с.PASS");
            if (layout != null && kind == null) hit("м.placeEmptyKey");
            int recipes = r.nextInt(300), shown = r.nextInt(7);
            assertEquals(OldMagWindows.pages(recipes, shown), PressSelector.pages(recipes, shown));
        }
        for (int n : new int[] { Integer.MIN_VALUE, -1, 0, 11, 12, 13, Integer.MAX_VALUE })
            assertEquals(OldMagWindows.pages(n, 6), PressSelector.pages(n, 6));
    }

    static final class Press {
        final List<String> log = new ArrayList<>();
        List<List<String>> layouts;
        int selection;
        int recipes;

        Press(List<List<String>> layouts, int selection, int recipes) { this.layouts = layouts; this.selection = selection; this.recipes = recipes; }
        int recipes() { log.add("recipes"); return recipes; }
        List<String> selected() { log.add("selected"); int k = PressRules.stored(selection, recipes(), layouts.size()); return k < 0 ? null : layouts.get(k); }
        void setSelection(int n) { log.add("setter " + n); selection = n; }
        void changed() { log.add("setChanged"); log.add("broadcast"); }

        // Copied from 18dedc9:MixinAmmoPress.gunfeel$store; only the game's effects are journalled.
        void oldStore(List<List<String>> next) {
            log.add("next.equals");
            if (next.equals(layouts)) return;
            List<String> sel = selected();
            layouts = next; log.add("layouts");
            if (sel != null) {
                int at = PressRules.indexOf(next, sel);
                setSelection(at < 0 ? -1 : recipes() + at);
            }
            changed();
        }

        void store(List<List<String>> next) {
            log.add("next.equals");
            if (next.equals(layouts)) return;
            List<String> sel = selected();
            layouts = next; log.add("layouts");
            if (sel != null) setSelection(PressRules.follow(next, sel, this::recipes));
            changed();
        }

        void control(boolean core, boolean forget, int value) {
            log.add("contains forget");
            if (forget) {
                log.add("get forget");
                List<List<String>> next = PressRules.forget(layouts, value);
                if (core) store(next); else oldStore(next);
                log.add("cancel");
            } else {
                log.add("get selection");
                int n = recipes();
                if (core ? PressRules.past(value, n, layouts.size()) : value >= n + layouts.size()) log.add("cancel");
            }
        }
    }

    static void same(Press a, Press b) {
        assertEquals(a.log, b.log);
        assertEquals(a.layouts, b.layouts);
        assertEquals(a.selection, b.selection);
    }

    @Test
    void storeAndControlKeepTheirEffectsAndLazyRecipeReads() {
        Random r = new Random(540506);
        for (int scene = 0; scene < SCENES; scene++) {
            List<String> a = rounds(r, r.nextInt(7) + 1), b = new ArrayList<>(a);
            b.add("smoke");
            List<List<String>> layouts = List.of(a, b);
            int recipes = r.nextInt(80), mode = scene % 4;
            int selection = mode == 1 ? -1 : recipes;
            List<List<String>> next = mode == 0 ? new ArrayList<>(layouts) : mode == 2 ? List.of(b) : List.of(b, a);
            Press old = new Press(layouts, selection, recipes), core = new Press(layouts, selection, recipes);
            old.oldStore(next); core.store(next); same(old, core);
            hit(mode == 0 ? "р.equal" : mode == 1 ? "р.noSelection" : mode == 2 ? "р.gone" : "р.moved");
            long reads = core.log.stream().filter(x -> x.equals("recipes")).count();
            assertEquals(mode == 0 ? 0 : mode == 3 ? 2 : 1, reads);
            if (mode != 3) hit("р.lazyRecipes");
            assertEquals(-1, PressRules.follow(next, null, () -> { throw new AssertionError("eager recipes"); }));
            boolean forget = scene % 3 == 0;
            int value = forget ? r.nextInt(6) - 2 : scene % 3 == 1 ? recipes + core.layouts.size() + r.nextInt(4) : recipes - 1;
            old.log.clear(); core.log.clear();
            old.control(false, forget, value); core.control(true, forget, value); same(old, core);
            hit(forget ? "р.forget" : scene % 3 == 1 ? "р.past" : "р.below");
        }
    }
}
