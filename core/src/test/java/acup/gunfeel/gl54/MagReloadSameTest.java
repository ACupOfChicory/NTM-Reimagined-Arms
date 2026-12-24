package acup.gunfeel.gl54;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import acup.gunfeel.host.MagShelf;

// GL-54 G3: MagReload (core) against the 26.2 GrenadeMagazine and GrenadeType it came from (main 91a0558), copied below as
// Old, each game call of theirs a call of the fake game here. Both sides run on twin fake worlds; every game call goes to a
// journal, and the journals, the answers, the guns, the inventories and what fell to the floor must be the same after every
// step. 3000 worlds × 12 steps: a reload asked and done, a reload done unasked, a shot, a choice in the wheel, setAmount, the
// lock flipped, the reads (wanted, count, magazines, counts). Magazines stack to 4; a player's inventory, a creative one
// (Inventory.add zeroes what does not fit, nothing is dropped), a full one, a SimpleContainer (addItem, its rest lost),
// another container (nothing given back), a mob (no inventory).
class MagReloadSameTest {
    static final int MAX = 4;
    static final String MAG = "mag", MAG_EMPTY = "mag_empty", ROCK = "rock", AIR = "air";
    static final List<String> KEYS = Arrays.stream(GrenadeKind.values()).map(k -> k.key).toList();

    // ---- the fake game

    static final class Stack {
        String item;
        List<String> contents; // the MAG_CONTENTS component, null for none
        int count;

        Stack(String item, List<String> contents, int count) {
            this.item = item;
            this.contents = contents;
            this.count = count;
        }

        boolean empty() {
            return item.equals(AIR) || count <= 0;
        }

        boolean same(Stack o) {
            return item.equals(o.item) && java.util.Objects.equals(contents, o.contents);
        }

        Stack copy() {
            return new Stack(item, contents, count);
        }

        @Override
        public String toString() {
            return empty() ? "-" : item + (contents == null ? "" : contents.toString()) + "x" + count;
        }
    }

    static final class Gun {
        GunMag mag; // null: no component
        boolean locked;
        final int capacity;

        Gun(GunMag mag, boolean locked, int capacity) {
            this.mag = mag;
            this.locked = locked;
            this.capacity = capacity;
        }
    }

    static final class Inv {
        final String kind; // player, creative, simple, other
        final Stack[] slots;
        final List<Stack> floor = new ArrayList<>();

        Inv(String kind, Stack[] slots) {
            this.kind = kind;
            this.slots = slots;
        }

        Inv copy() {
            Stack[] s = new Stack[slots.length];
            for (int i = 0; i < s.length; i++) s[i] = slots[i].copy();
            Inv c = new Inv(kind, s);
            for (Stack f : floor) c.floor.add(f.copy());
            return c;
        }

        @Override
        public String toString() {
            return kind + Arrays.toString(slots) + " floor " + floor;
        }
    }

    static final Object THE_MAG = new Object();

    // the game, each call journalled
    static final class Fake implements MagShelf {
        @Override public List<String> rounds(Object stack) { throw new AssertionError(); }
        @Override public Object grenade(String kind) { throw new AssertionError(); }
        @Override public String kind(Object stack) { throw new AssertionError(); }
        @Override public boolean emptyMagazine(Object stack) { throw new AssertionError(); }
        @Override public void setItem(Object inv, int slot, Object stack) { throw new AssertionError(); }
        final StringBuilder log = new StringBuilder();

        void j(String s) {
            log.append(s).append('\n');
        }

        @Override public GunMag gunMag(Object gun) { j("gunMag"); GunMag m = ((Gun) gun).mag; return m == null ? GunMag.NONE : m; }
        @Override public void setGunMag(Object gun, GunMag g) { j("setGunMag " + g); ((Gun) gun).mag = g; }
        @Override public boolean locked(Object gun) { j("locked"); return ((Gun) gun).locked; }
        @Override public int getCapacity(Object mag, Object gun) { j("getCapacity"); assertSame(THE_MAG, mag); return ((Gun) gun).capacity; }
        @Override public int getContainerSize(Object inv) { j("getContainerSize"); return ((Inv) inv).slots.length; }
        @Override public Object getItem(Object inv, int i) { j("getItem " + i); return ((Inv) inv).slots[i]; }

        @Override
        public List<String> contents(Object stack) {
            j("contents " + stack);
            Stack s = (Stack) stack;
            return s.item.equals(MAG) ? s.contents : null;
        }

        @Override public int getCount(Object stack) { j("getCount " + stack); return ((Stack) stack).empty() ? 0 : ((Stack) stack).count; }

        @Override
        public void removeItem(Object inv, int slot, int n) {
            j("removeItem " + slot + " " + n);
            Stack[] s = ((Inv) inv).slots;
            if (s[slot].empty() || n <= 0) return;
            s[slot].count -= n;
            if (s[slot].count <= 0) s[slot] = air();
        }

        @Override public void shrink(Object stack, int n) { j("shrink " + stack + " " + n); ((Stack) stack).count -= n; }
        @Override public void setContents(Object stack, List<String> rounds) { j("setContents " + stack + " " + rounds); ((Stack) stack).contents = List.copyOf(rounds); }
        @Override public Object magazine(List<String> rounds) { j("magazine " + rounds); return rounds.isEmpty() ? new Stack(MAG_EMPTY, null, 1) : new Stack(MAG, List.copyOf(rounds), 1); }
        @Override public boolean isEmpty(Object stack) { j("isEmpty " + stack); return ((Stack) stack).empty(); }
        @Override public boolean isPlayerInventory(Object inv) { j("isPlayerInventory"); String k = ((Inv) inv).kind; return k.equals("player") || k.equals("creative"); }

        // Inventory.add: onto stacks of the same with room, then into empty slots; what does not fit stays on the stack passed
        // in, and a creative player's is zeroed (the new magazine is the caller's own copy, see magazine; the shrink of a
        // poured-into stack is a call of its own)
        @Override
        public void add(Object inv, Object stack) {
            j("add " + stack);
            Inv in = (Inv) inv;
            Stack s = (Stack) stack;
            if (s.empty()) return;
            move(in.slots, s);
            if (!s.empty() && in.kind.equals("creative")) s.count = 0;
        }

        @Override public void drop(Object inv, Object stack) { j("drop " + stack); ((Inv) inv).floor.add(((Stack) stack).copy()); }
        @Override public boolean isSimpleContainer(Object inv) { j("isSimpleContainer"); return ((Inv) inv).kind.equals("simple"); }

        // SimpleContainer.addItem: works on a copy, the rest is returned (and lost here)
        @Override
        public void addItem(Object inv, Object stack) {
            j("addItem " + stack);
            Stack s = ((Stack) stack).copy();
            if (!s.empty()) move(((Inv) inv).slots, s);
        }

        static void move(Stack[] slots, Stack s) {
            for (Stack t : slots) {
                if (s.empty()) return;
                if (!t.empty() && t.same(s) && t.count < MAX) {
                    int k = Math.min(MAX - t.count, s.count);
                    t.count += k;
                    s.count -= k;
                }
            }
            for (int i = 0; i < slots.length && !s.empty(); i++) {
                if (slots[i].empty()) {
                    slots[i] = s.copy();
                    s.count = 0;
                }
            }
        }
    }

    static Stack air() {
        return new Stack(AIR, null, 0);
    }

    // ---- the 26.2 code as it was (main 91a0558), its game calls going to the fake

    static final class Old {
        final MagShelf g;

        Old(MagShelf g) {
            this.g = g;
        }

        // GrenadeMagazine.gun, set
        GunMag gun(Object stack) {
            return g.gunMag(stack);
        }

        void set(Gun stack, GunMag m) {
            g.setGunMag(stack, m);
        }

        // GrenadeMagazine.setAmount
        void setAmount(Gun stack, int amount) {
            GunMag gm = gun(stack);
            if (amount <= 0) {
                set(stack, new GunMag(List.of(), "", gm.want(), gm.inserted(), false));
                return;
            }
            List<String> all = new ArrayList<>();
            if (gm.hasChamber()) all.add(gm.chamber());
            all.addAll(gm.mag());
            while (all.size() < amount) all.add(GrenadeKind.HE.key);
            while (all.size() > amount) all.remove(all.size() - 1);
            set(stack, new GunMag(all.subList(1, all.size()), all.get(0), gm.want(), true, false));
        }

        // GrenadeMagazine.wanted
        List<String> wanted(Object stack, Object inv) {
            GunMag gm = gun(stack);
            return MagLogic.wantedContents(gm.want(), g.locked(stack), magazines(inv));
        }

        // GrenadeMagazine.canReload
        boolean canReload(Gun stack, Inv inventory) {
            GunMag gm = gun(stack);
            if (gm.fresh()) return false;
            if (inventory == null) return gm.count() < g.getCapacity(THE_MAG, stack) + 1;
            return MagSwap.of(gm, magazines(inventory), wanted(stack, inventory), g.locked(stack)) != null;
        }

        // GrenadeMagazine.reloadAction
        void reloadAction(Gun stack, Inv inventory) {
            GunMag gm = gun(stack);
            if (inventory == null) {
                List<String> full = java.util.Collections.nCopies(g.getCapacity(THE_MAG, stack), GrenadeKind.HE.key);
                set(stack, gm.withMagazine(full, full));
                return;
            }
            List<List<String>> mags = magazines(inventory);
            MagSwap swap = MagSwap.of(gm, mags, wanted(stack, inventory), g.locked(stack));
            if (swap == null) return;
            g.removeItem(inventory, swap.taken(), 1);
            set(stack, swap.gun());
            if (swap.pourSlot() >= 0) {
                Object target = g.getItem(inventory, swap.pourSlot());
                if (g.getCount(target) > 1) {
                    g.shrink(target, 1);
                    giveBack(inventory, swap.pourContents());
                } else {
                    g.setContents(target, swap.pourContents());
                }
            }
            if (swap.back() != null) giveBack(inventory, swap.back());
        }

        // GrenadeMagazine.giveBack
        void giveBack(Inv inventory, List<String> contents) {
            Object back = g.magazine(contents);
            if (g.isPlayerInventory(inventory)) {
                g.add(inventory, back);
                if (!g.isEmpty(back)) g.drop(inventory, back);
            } else if (g.isSimpleContainer(inventory)) {
                g.addItem(inventory, back);
            }
        }

        // GrenadeType.magazines, counts, count
        List<List<String>> magazines(Object inv) {
            List<List<String>> out = new ArrayList<>();
            if (inv == null) return out;
            for (int i = 0; i < g.getContainerSize(inv); i++) out.add(g.contents(g.getItem(inv, i)));
            return out;
        }

        int[] counts(Object inv) {
            int[] out = new int[inv == null ? 0 : g.getContainerSize(inv)];
            for (int i = 0; i < out.length; i++) out[i] = g.getCount(g.getItem(inv, i));
            return out;
        }

        int count(List<String> contents, Inv inv) {
            return contents == null ? 0 : MagLogic.reserve(magazines(inv), counts(inv), contents);
        }
    }

    // ---- worlds

    static List<String> rounds(Random r) {
        int n = 1 + r.nextInt(MagLogic.CAPACITY);
        List<String> out = new ArrayList<>();
        // mostly one kind (so that pours and stacks happen), now and then a mix
        String k = KEYS.get(r.nextInt(3));
        boolean mix = r.nextInt(4) == 0;
        for (int i = 0; i < n; i++) out.add(mix ? KEYS.get(r.nextInt(3)) : k);
        return out;
    }

    static Stack stack(Random r, boolean full) {
        int c = r.nextInt(10);
        if (c < (full ? 0 : 3)) return air();
        if (c < 4) return new Stack(ROCK, null, 1 + r.nextInt(MAX));
        if (c < 5) return new Stack(MAG_EMPTY, null, 1 + r.nextInt(MAX));
        // a magazine item without contents is not a magazine of grenades
        if (c < 6 && r.nextInt(3) == 0) return new Stack(MAG, null, 1);
        return new Stack(MAG, rounds(r), r.nextInt(3) == 0 ? 1 + r.nextInt(MAX) : 1);
    }

    static Inv inv(Random r) {
        String kind = List.of("player", "player", "creative", "full", "simple", "other", "mob").get(r.nextInt(7));
        if (kind.equals("mob")) return null;
        boolean full = kind.equals("full");
        Stack[] s = new Stack[full ? 4 + r.nextInt(6) : 3 + r.nextInt(12)];
        for (int i = 0; i < s.length; i++) s[i] = stack(r, full);
        return new Inv(full ? "player" : kind, s);
    }

    static GunMag gunMag(Random r) {
        if (r.nextInt(5) == 0) return null;
        List<String> m = r.nextInt(4) == 0 ? List.of() : rounds(r);
        String ch = r.nextBoolean() ? KEYS.get(r.nextInt(3)) : "";
        List<String> want = r.nextInt(3) == 0 ? List.of() : rounds(r);
        return new GunMag(m, ch, want, r.nextInt(4) != 0, r.nextInt(6) == 0);
    }

    static String state(Gun gun, Inv inv) {
        return gun.mag + " locked " + gun.locked + " | " + inv;
    }

    @Test
    void theSwapsAreTheOldOnes() {
        Random r = new Random(54_03);
        int reloads = 0, swaps = 0, pours = 0, dropped = 0, creative = 0, simple = 0;
        for (int world = 0; world < 3000; world++) {
            Inv invA = inv(r), invB = invA == null ? null : invA.copy();
            GunMag gm = gunMag(r);
            boolean locked = r.nextBoolean();
            int cap = MagLogic.CAPACITY;
            Gun gunA = new Gun(gm, locked, cap), gunB = new Gun(gm, locked, cap);
            Fake fa = new Fake(), fb = new Fake();
            Old old = new Old(fa);
            for (int step = 0; step < 12; step++) {
                int op = r.nextInt(9);
                String what = "world " + world + " step " + step + " op " + op;
                String before = state(gunA, invA);
                Object a = null, b = null;
                switch (op) {
                    case 0 -> {
                        a = old.canReload(gunA, invA);
                        b = MagReload.canReload(THE_MAG, gunB, invB, fb);
                        if ((Boolean) a) {
                            old.reloadAction(gunA, invA);
                            MagReload.reloadAction(THE_MAG, gunB, invB, fb);
                            reloads++;
                        }
                    }
                    case 1 -> {
                        old.reloadAction(gunA, invA);
                        MagReload.reloadAction(THE_MAG, gunB, invB, fb);
                    }
                    case 2 -> {
                        // a shot and the after-reload clear (GrenadeMagazine.useUpAmmo, setAmountAfterReload: still 26.2's)
                        if (gunA.mag != null) {
                            gunA.mag = gunA.mag.afterShot().withFresh(false);
                            gunB.mag = gunA.mag;
                        }
                    }
                    case 3 -> {
                        // the wheel: contents of a magazine there is, or any
                        List<String> w = rounds(r);
                        if (invA != null && r.nextBoolean()) {
                            Stack s = invA.slots[r.nextInt(invA.slots.length)];
                            if (s.item.equals(MAG) && s.contents != null) w = s.contents;
                        }
                        GunMag g0 = gunA.mag == null ? GunMag.NONE : gunA.mag;
                        gunA.mag = g0.withWant(w);
                        gunB.mag = gunA.mag;
                    }
                    case 4 -> {
                        int n = r.nextInt(12) - 2;
                        old.setAmount(gunA, n);
                        MagReload.setAmount(gunB, n, fb);
                    }
                    case 5 -> {
                        gunA.locked = !gunA.locked;
                        gunB.locked = gunA.locked;
                    }
                    case 6 -> {
                        a = old.wanted(gunA, invA);
                        b = MagReload.wanted(gunB, invB, fb);
                    }
                    case 7 -> {
                        List<String> c = r.nextInt(5) == 0 ? null : rounds(r);
                        a = old.count(c, invA) + " " + old.magazines(invA);
                        b = MagReload.count(c, invB, fb) + " " + MagReload.magazines(invB, fb);
                    }
                    default -> {
                        a = Arrays.toString(old.counts(invA));
                        b = Arrays.toString(MagReload.counts(invB, fb));
                    }
                }
                assertEquals(a, b, what + " answer, from " + before);
                assertEquals(fa.log.toString(), fb.log.toString(), what + " journal, from " + before);
                assertEquals(state(gunA, invA), state(gunB, invB), what + " state, from " + before);
                swaps += count(fa.log, "removeItem");
                pours += count(fa.log, "setContents") + count(fa.log, "shrink");
                dropped += count(fa.log, "drop");
                simple += count(fa.log, "addItem");
                if (invA != null && invA.kind.equals("creative")) creative += count(fa.log, "add ");
                fa.log.setLength(0);
                fb.log.setLength(0);
            }
        }
        // the paths walked, each more than a few times
        String seen = "reloads " + reloads + " swaps " + swaps + " pours " + pours + " dropped " + dropped + " creative " + creative + " simple " + simple;
        System.out.println(seen);
        assertTrue(reloads > 500 && swaps > 1000 && pours > 200 && dropped > 30 && creative > 50 && simple > 50, seen);
    }

    static int count(CharSequence log, String what) {
        int n = 0;
        for (String l : log.toString().split("\n")) if (l.startsWith(what)) n++;
        return n;
    }

    static GunMag holding(List<String> mag, String chamber) {
        return new GunMag(mag, chamber, List.of(), true, false);
    }

    // the cases by hand: a stack of identical magazines poured into (shrink, and the poured one given back as an item of its
    // own), a full inventory (the old magazine to the floor), creative (zeroed, nothing dropped), a SimpleContainer (addItem),
    // another container (nothing back), a mob (a full HE magazine)
    @Test
    void theCasesByHand() {
        List<String> he3 = List.of("he", "he", "he"), he8 = java.util.Collections.nCopies(8, "he");
        // the gun holds 2 + 1 HE; the inventory a stack of 2 identical 3-HE magazines and a full one: the full one goes in,
        // the gun's 2 pour into one of the pair, which leaves the pair (5 HE) and lands on the slot the full one left
        Fake f = new Fake();
        Inv inv = new Inv("player", new Stack[] {new Stack(MAG, he3, 2), new Stack(MAG, he8, 1), air()});
        Gun gun = new Gun(holding(List.of("he", "he"), "he"), false, 8);
        MagReload.reloadAction(THE_MAG, gun, inv, f);
        assertEquals("[mag[he, he, he]x1, mag[he, he, he, he, he]x1, -] floor []", Arrays.toString(inv.slots) + " floor " + inv.floor, f.log.toString());
        assertEquals(he8, gun.mag.mag());
        assertEquals("he", gun.mag.chamber());
        assertTrue(f.log.indexOf("shrink mag[he, he, he]x2 1") >= 0, f.log.toString());

        // full: the empty old magazine has nowhere to go
        f = new Fake();
        inv = new Inv("player", new Stack[] {new Stack(MAG, he8, 2), new Stack(ROCK, null, 4)});
        gun = new Gun(holding(List.of(), "he"), false, 8);
        MagReload.reloadAction(THE_MAG, gun, inv, f);
        assertEquals("[mag[he, he, he, he, he, he, he, he]x1, rockx4]", Arrays.toString(inv.slots), f.log.toString());
        assertEquals("[mag_emptyx1]", inv.floor.toString(), f.log.toString());

        // the same in creative: zeroed by add, nothing on the floor
        f = new Fake();
        inv = new Inv("creative", new Stack[] {new Stack(MAG, he8, 2), new Stack(ROCK, null, 4)});
        gun = new Gun(holding(List.of(), "he"), false, 8);
        MagReload.reloadAction(THE_MAG, gun, inv, f);
        assertEquals("[]", inv.floor.toString());
        assertTrue(f.log.indexOf("isEmpty -") >= 0 && f.log.indexOf("drop") < 0, f.log.toString());

        // a SimpleContainer takes it with addItem; another container gets nothing
        for (String kind : List.of("simple", "other")) {
            f = new Fake();
            inv = new Inv(kind, new Stack[] {new Stack(MAG, he8, 1), air()});
            gun = new Gun(holding(List.of(), "he"), false, 8);
            MagReload.reloadAction(THE_MAG, gun, inv, f);
            assertEquals(kind.equals("simple") ? "[mag_emptyx1, -]" : "[-, -]", Arrays.toString(inv.slots), kind + "\n" + f.log);
            assertEquals(kind.equals("simple"), f.log.indexOf("addItem") >= 0, kind);
            assertTrue(f.log.indexOf("add mag") < 0 && f.log.indexOf("drop") < 0, kind);
        }

        // a mob: a full magazine of HE, the barrel's grenade kept
        f = new Fake();
        gun = new Gun(holding(List.of(), "ap"), false, 8);
        assertTrue(MagReload.canReload(THE_MAG, gun, null, f));
        MagReload.reloadAction(THE_MAG, gun, null, f);
        assertEquals(new GunMag(he8, "ap", he8, true, true), gun.mag);
        assertFalse(MagReload.canReload(THE_MAG, gun, null, f));
    }

    // all a reload asks before the swap at 1.4 s (may it start, what it brings, what is drawn, what sounds) only reads: cut
    // short till then, by another slot or a death, the gun and the inventory hold what they did
    @Test
    void cutShortBeforeTheSwapAReloadChangesNothing() {
        List<String> he8 = java.util.Collections.nCopies(8, "he");
        for (GunMag was : List.of(holding(List.of("ap", "he"), "he"), holding(List.of(), ""), GunMag.NONE)) {
            Fake f = new Fake();
            Inv inv = new Inv("player", new Stack[] {new Stack(MAG, he8, 2), air()});
            Gun gun = new Gun(was, false, 8);
            assertTrue(MagReload.canReload(THE_MAG, gun, inv, f));
            for (int ms = 0; ms < Gl54Reload.BEGIN_MS; ms += 50) {
                Gl54Reload.grenadeShown(true, ms, f.gunMag(gun), MagReload.wanted(gun, inv, f));
                Gl54Reload.sound(true, true, false, was.count() == 0, ms / 50);
            }
            assertEquals(was, gun.mag);
            assertEquals(was.count(), gun.mag.count());
            assertEquals("[mag[he, he, he, he, he, he, he, he]x2, -]", Arrays.toString(inv.slots));
            for (String write : List.of("setGunMag", "setContents", "shrink", "removeItem", "add", "drop")) assertTrue(f.log.indexOf(write) < 0, f.log.toString());
        }
    }

    // the HUD's frame (Hud.glModel, ai.HudWas): reserve = MagLogic.reserve(magazines, counts, wanted), the old code against
    // core, interpreted, on a quiet game (no journal): a 41-slot inventory with 6 magazines
    @Test
    void theHudsBytesPerFrame() throws Exception {
        String java = ProcessHandle.current().info().command().orElseThrow();
        Process pr = new ProcessBuilder(java, "-Xint", "-cp", System.getProperty("java.class.path"), Alloc.class.getName())
                .redirectErrorStream(true).start();
        String out = new String(pr.getInputStream().readAllBytes());
        assertEquals(0, pr.waitFor(), out);
        System.out.println("MagReloadSameTest: HUD bytes per frame interpreted: " + out.trim());
        String[] w = out.trim().split("\\s+");
        // "hud old A core B": core allocates no more than the old code
        assertTrue(Long.parseLong(w[4]) <= Long.parseLong(w[2]), out);
    }

    static final class Quiet implements MagShelf {
        @Override public List<String> rounds(Object stack) { throw new AssertionError(); }
        @Override public Object grenade(String kind) { throw new AssertionError(); }
        @Override public String kind(Object stack) { throw new AssertionError(); }
        @Override public boolean emptyMagazine(Object stack) { throw new AssertionError(); }
        @Override public void setItem(Object inv, int slot, Object stack) { throw new AssertionError(); }
        @Override public GunMag gunMag(Object gun) { GunMag m = ((Gun) gun).mag; return m == null ? GunMag.NONE : m; }
        @Override public void setGunMag(Object gun, GunMag g) { ((Gun) gun).mag = g; }
        @Override public boolean locked(Object gun) { return ((Gun) gun).locked; }
        @Override public int getCapacity(Object mag, Object gun) { return ((Gun) gun).capacity; }
        @Override public int getContainerSize(Object inv) { return ((Inv) inv).slots.length; }
        @Override public Object getItem(Object inv, int i) { return ((Inv) inv).slots[i]; }
        @Override public List<String> contents(Object stack) { Stack s = (Stack) stack; return s.item.equals(MAG) ? s.contents : null; }
        @Override public int getCount(Object stack) { return ((Stack) stack).empty() ? 0 : ((Stack) stack).count; }
        @Override public void removeItem(Object inv, int slot, int n) { throw new AssertionError(); }
        @Override public void shrink(Object stack, int n) { throw new AssertionError(); }
        @Override public void setContents(Object stack, List<String> rounds) { throw new AssertionError(); }
        @Override public Object magazine(List<String> rounds) { throw new AssertionError(); }
        @Override public boolean isEmpty(Object stack) { return ((Stack) stack).empty(); }
        @Override public boolean isPlayerInventory(Object inv) { return true; }
        @Override public void add(Object inv, Object stack) { throw new AssertionError(); }
        @Override public void drop(Object inv, Object stack) { throw new AssertionError(); }
        @Override public boolean isSimpleContainer(Object inv) { return false; }
        @Override public void addItem(Object inv, Object stack) { throw new AssertionError(); }
    }

    static final class Alloc {
        static volatile Object sink;

        public static void main(String[] args) {
            Stack[] slots = new Stack[41];
            for (int i = 0; i < slots.length; i++) slots[i] = air();
            List<String> he8 = java.util.Collections.nCopies(8, "he"), mix = List.of("airburst", "he", "he", "ap");
            slots[0] = new Stack(ROCK, null, 4);
            slots[2] = new Stack(MAG, he8, 3);
            slots[5] = new Stack(MAG, List.of("he", "he"), 1);
            slots[9] = new Stack(MAG, mix, 1);
            slots[12] = new Stack(MAG_EMPTY, null, 2);
            slots[20] = new Stack(MAG, he8, 1);
            slots[33] = new Stack(MAG, List.of("ap", "ap", "ap"), 2);
            Inv inv = new Inv("player", slots);
            Gun gun = new Gun(new GunMag(List.of("he", "he", "he"), "he", he8, true, false), true, 8);
            Quiet q = new Quiet();
            Old old = new Old(q);
            int n = 500;
            for (int round = 0; round < 2; round++) {
                long a = bytes(() -> { for (int i = 0; i < n; i++) sink = MagLogic.reserve(old.magazines(inv), old.counts(inv), old.wanted(gun, inv)); });
                long b = bytes(() -> { for (int i = 0; i < n; i++) sink = MagLogic.reserve(MagReload.magazines(inv, q), MagReload.counts(inv, q), MagReload.wanted(gun, inv, q)); });
                if (round == 1) System.out.printf("hud old %d core %d%n", a / n, b / n);
            }
        }

        static long bytes(Runnable r) {
            com.sun.management.ThreadMXBean t = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
            long id = Thread.currentThread().threadId(), a = t.getThreadAllocatedBytes(id);
            r.run();
            return t.getThreadAllocatedBytes(id) - a;
        }
    }
}
