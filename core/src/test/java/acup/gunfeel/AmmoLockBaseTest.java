package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import acup.gunfeel.host.AmmoShelf;

// AmmoLockBase against 26.2's AmmoLock as it was before it (2520a8b), copied as it was (Old below): each game call it
// made (a stack's isEmpty and getCount, a container's getItem and removeItem, a round's matchesAmmo, the gun's tags) is
// one call of a fake game here, logged with its arguments, in the same order. The new code reaches the same fake
// through Shelf, an AmmoShelf that only passes each call on. Two copies of one random game, one run by the old code
// and one by the new, must log byte for byte the same, answer the same and end in the same state; and the rounds are
// the player's items: none made, none lost, beyond what the old rule itself does (an infinite bag gives without
// losing; a reload of k-round items may round over the magazine and lose the rest, as NTM's did).
class AmmoLockBaseTest {
    static final class Log {
        final List<String> lines = new ArrayList<>();

        void add(String s) {
            lines.add(s);
        }
    }

    // ---- the fake game

    // a bullet config: its item kind, rounds an item loads
    static class Round {
        final String name;
        final int kind, ammoReloadCount;
        final Log log;

        Round(Log log, String name, int kind, int ammoReloadCount) {
            this.log = log;
            this.name = name;
            this.kind = kind;
            this.ammoReloadCount = ammoReloadCount;
        }

        int ammoReloadCount() {
            log.add("ammoReloadCount " + name);
            return ammoReloadCount;
        }

        boolean matchesAmmo(Stack s) {
            log.add("matchesAmmo " + name + " " + s.id);
            return s.count > 0 && s.bag == null && s.kind == kind;
        }

        @Override
        public String toString() {
            return name;
        }
    }

    // the GL-54's grenade type: counted its own way
    static final class Grenade extends Round {
        int held;

        Grenade(Log log, String name, int kind, int held) {
            super(log, name, kind, 1);
            this.held = held;
        }

        int count(Inv inv) {
            log.add("grenadeCount " + name);
            return held;
        }
    }

    static final class Stack {
        final String id;
        final int kind;
        int count;
        final @Nullable Inv bag;
        final boolean infinite;
        final Log log;

        Stack(Log log, String id, int kind, int count, @Nullable Inv bag, boolean infinite) {
            this.log = log;
            this.id = id;
            this.kind = kind;
            this.count = count;
            this.bag = bag;
            this.infinite = infinite;
        }

        boolean isEmpty() {
            log.add("isEmpty " + id);
            return count <= 0;
        }

        int getCount() {
            log.add("getCount " + id);
            return count;
        }

        @Nullable Inv ammoBag() {
            log.add("ammoBag " + id);
            return bag;
        }

        boolean isInfiniteBag() {
            log.add("isInfiniteBag " + id);
            return infinite;
        }
    }

    static final class Inv {
        final String id;
        final Stack[] slots;
        final Log log;

        Inv(Log log, String id, Stack[] slots) {
            this.log = log;
            this.id = id;
            this.slots = slots;
        }

        int getContainerSize() {
            log.add("getContainerSize " + id);
            return slots.length;
        }

        Stack getItem(int i) {
            log.add("getItem " + id + " " + i);
            return slots[i];
        }

        void removeItem(int i, int n) {
            log.add("removeItem " + id + " " + i + " " + n);
            // Container.removeItem: splits at most what is there off the slot
            Stack s = slots[i];
            s.count -= Math.min(Math.max(n, 0), Math.max(s.count, 0));
        }
    }

    static final class Gun {
        final Log log;
        boolean lock;
        @Nullable Round next;
        final Map<Integer, Integer> fromBag = new HashMap<>();
        @Nullable Round beltFed;

        Gun(Log log) {
            this.log = log;
        }

        boolean locked() {
            log.add("locked");
            return lock;
        }

        @Nullable Round chosen() {
            log.add("chosen");
            return next;
        }

        void unchoose() {
            log.add("unchoose");
            next = null;
        }

        int getFromBag(int index) {
            log.add("getFromBag " + index);
            return fromBag.getOrDefault(index, 0);
        }

        void setFromBag(int index, int v) {
            log.add("setFromBag " + index + " " + v);
            fromBag.put(index, v);
        }

        @Nullable Round beltType() {
            log.add("beltType");
            return beltFed;
        }
    }

    static final class Mag {
        final Log log;
        final int index, capacity, getCapacity;
        final List<Round> acceptedBullets;
        int amount;
        @Nullable Round type;

        Mag(Log log, int index, int capacity, int getCapacity, List<Round> accepted) {
            this.log = log;
            this.index = index;
            this.capacity = capacity;
            this.getCapacity = getCapacity;
            this.acceptedBullets = accepted;
        }

        List<Round> accepted() {
            log.add("acceptedBullets");
            return acceptedBullets;
        }

        int capacityField() {
            log.add("capacity");
            return capacity;
        }

        int getAmount(Gun gun) {
            log.add("getAmount");
            return amount;
        }

        void setAmount(Gun gun, int n) {
            log.add("setAmount " + n);
            amount = n;
        }

        @Nullable Round getType(Gun gun) {
            log.add("getType");
            return type;
        }

        void setType(Gun gun, Round r) {
            log.add("setType " + r);
            type = r;
        }

        int getCapacity(Gun gun) {
            log.add("getCapacity");
            return getCapacity;
        }
    }

    // the new code's way to the same fake: each call passed on
    static final class Shelf implements AmmoShelf {
        @Override public boolean locked(@Nullable Object gun) { return ((Gun) gun).locked(); }
        @Override public @Nullable Object chosen(Object gun) { return ((Gun) gun).chosen(); }
        @Override public void unchoose(Object gun) { ((Gun) gun).unchoose(); }
        @Override public boolean fromBag(Object gun, Object mag) { return ((Gun) gun).getFromBag(((Mag) mag).index) != 0; }
        @Override public void setFromBag(Object gun, Object mag, boolean on) { ((Gun) gun).setFromBag(((Mag) mag).index, on ? 1 : 0); }
        @Override public @Nullable Object beltType(Object gun) { return ((Gun) gun).beltType(); }
        @Override public List<?> accepted(Object mag) { return ((Mag) mag).accepted(); }
        @Override public int getAmount(Object mag, Object gun) { return ((Mag) mag).getAmount((Gun) gun); }
        @Override public void setAmount(Object mag, Object gun, int n) { ((Mag) mag).setAmount((Gun) gun, n); }
        @Override public @Nullable Object getType(Object mag, Object gun) { return ((Mag) mag).getType((Gun) gun); }
        @Override public void setType(Object mag, Object gun, Object round) { ((Mag) mag).setType((Gun) gun, (Round) round); }
        @Override public int getCapacity(Object mag, Object gun) { return ((Mag) mag).getCapacity((Gun) gun); }
        @Override public int capacity(Object mag) { return ((Mag) mag).capacityField(); }
        @Override public int ammoReloadCount(Object round) { return ((Round) round).ammoReloadCount(); }
        @Override public boolean matchesAmmo(Object round, Object stack) { return ((Round) round).matchesAmmo((Stack) stack); }
        @Override public int ownCount(Object round, Object inv) { return round instanceof Grenade g ? g.count((Inv) inv) : NOT_OWN; }
        @Override public int getContainerSize(Object container) { return ((Inv) container).getContainerSize(); }
        @Override public Object getItem(Object container, int i) { return ((Inv) container).getItem(i); }
        @Override public void removeItem(Object container, int i, int n) { ((Inv) container).removeItem(i, n); }
        @Override public boolean isEmpty(Object stack) { return ((Stack) stack).isEmpty(); }
        @Override public int getCount(Object stack) { return ((Stack) stack).getCount(); }
        @Override public @Nullable Object ammoBag(Object stack) { return ((Stack) stack).ammoBag(); }
        @Override public boolean isInfiniteBag(Object stack) { return ((Stack) stack).isInfiniteBag(); }
    }

    static final Shelf SHELF = new Shelf();

    // ---- 26.2's AmmoLock at 2520a8b, its count, pick, belt and reload, on the fake (the game's calls as they were)

    static final class Old {
        static final int INFINITE = -1;

        static int count(@Nullable Round type, @Nullable Inv inv) {
            if (type == null || inv == null) return 0;
            if (type instanceof Grenade g) return g.count(inv);
            int n = 0;
            for (int i = 0; i < inv.getContainerSize(); i++) {
                Stack s = inv.getItem(i);
                if (s.isEmpty()) continue;
                if (type.matchesAmmo(s)) n += s.getCount();
                var bag = s.ammoBag();
                if (bag == null) continue;
                boolean infinite = s.isInfiniteBag();
                for (int j = 0; j < bag.getContainerSize(); j++) {
                    Stack in = bag.getItem(j);
                    if (in.isEmpty() || !type.matchesAmmo(in)) continue;
                    if (infinite) return INFINITE;
                    n += in.getCount();
                }
            }
            return n;
        }

        static @Nullable Round pick(List<Round> accepted, @Nullable Round current, Gun gun, Inv inv) {
            if (gun.locked()) return current != null && count(current, inv) != 0 ? current : null;
            Round next = gun.chosen();
            if (next != null && accepted.contains(next) && count(next, inv) != 0) return next;
            for (int pass = 0; pass < 3; pass++) {
                for (int i = 0; i < inv.getContainerSize(); i++) {
                    Stack s = inv.getItem(i);
                    if (s.isEmpty()) continue;
                    if (pass == 0) {
                        for (Round c : accepted) if (c.matchesAmmo(s)) return c;
                        continue;
                    }
                    var bag = s.ammoBag();
                    if (bag == null || s.isInfiniteBag() != (pass == 2)) continue;
                    for (int j = 0; j < bag.getContainerSize(); j++) {
                        Stack in = bag.getItem(j);
                        if (!in.isEmpty()) for (Round c : accepted) if (c.matchesAmmo(in)) return c;
                    }
                }
            }
            return null;
        }

        static List<Round> belt(Mag mag, @Nullable Gun stack) {
            if (stack == null || !stack.locked()) return mag.acceptedBullets;
            Round c = stack.beltType();
            return c != null && mag.acceptedBullets.contains(c) ? List.of(c) : mag.acceptedBullets;
        }

        static boolean reload(Mag mag, Gun gun, @Nullable Inv inv, int loadLimit) {
            if (inv == null) return false;
            int loaded = mag.getAmount(gun);
            Round type;
            if (loaded > 0) {
                type = mag.getType(gun);
                if (type == null) type = mag.accepted().get(0);
            } else {
                if (!gun.locked() && gun.chosen() != null && count(gun.chosen(), inv) == 0) gun.unchoose();
                type = pick(mag.accepted(), mag.getType(gun), gun, inv);
                if (type == null) return true;
            }
            mag.setType(gun, type);
            int per = Math.max(1, type.ammoReloadCount());
            int want = Math.min((int) Math.ceil((double) (mag.getCapacity(gun) - loaded) / per), loadLimit);
            int took = 0;
            boolean fromBag = false;
            for (int pass = 0; pass < 3 && took < want; pass++) {
                for (int i = 0; i < inv.getContainerSize() && took < want; i++) {
                    Stack s = inv.getItem(i);
                    if (s.isEmpty()) continue;
                    if (pass == 0) {
                        if (!type.matchesAmmo(s)) continue;
                        int n = Math.min(want - took, s.getCount());
                        inv.removeItem(i, n);
                        took += n;
                        continue;
                    }
                    var bag = s.ammoBag();
                    boolean infinite = s.isInfiniteBag();
                    if (bag == null || infinite != (pass == 2)) continue;
                    for (int j = 0; j < bag.getContainerSize() && took < want; j++) {
                        Stack in = bag.getItem(j);
                        if (in.isEmpty() || !type.matchesAmmo(in)) continue;
                        int n = infinite ? want - took : Math.min(want - took, in.getCount());
                        if (!infinite) {
                            bag.removeItem(j, n);
                            fromBag = true;
                        }
                        took += n;
                    }
                }
            }
            if (took == 0) return true;
            mag.setAmount(gun, Math.min(loaded + took * per, mag.capacityField()));
            gun.setFromBag(mag.index, fromBag || (loaded > 0 && gun.getFromBag(mag.index) != 0) ? 1 : 0);
            return true;
        }
    }

    // ---- one random game, built twice from one seed

    static final class World {
        final Log log = new Log();
        final List<Round> rounds = new ArrayList<>();
        final Inv inv;
        final Gun gun;
        final Mag mag;
        final Random r;
        int stacks;

        World(long seed) {
            r = new Random(seed);
            // item kinds 0..3; two rounds share kind 2 (both match its items: the first accepted wins)
            rounds.add(new Round(log, "r0", 0, 1));
            rounds.add(new Round(log, "r1", 1, r.nextBoolean() ? 1 : 3));
            rounds.add(new Round(log, "r2", 2, r.nextInt(3)));
            rounds.add(new Round(log, "r3", 2, 1));
            rounds.add(new Grenade(log, "g4", 3, r.nextInt(3)));
            List<Round> accepted = new ArrayList<>(rounds.subList(0, 4));
            java.util.Collections.shuffle(accepted, r);
            accepted = new ArrayList<>(accepted.subList(0, 1 + r.nextInt(4)));
            if (r.nextInt(8) == 0) accepted.add(rounds.get(4));
            int cap = 1 + r.nextInt(40);
            mag = new Mag(log, r.nextInt(3), cap, r.nextInt(4) == 0 ? cap + r.nextInt(6) : cap, List.copyOf(accepted));
            mag.amount = r.nextInt(3) == 0 ? 0 : r.nextInt(cap + 1);
            mag.type = r.nextInt(5) == 0 ? null : accepted.get(r.nextInt(accepted.size()));
            gun = new Gun(log);
            gun.lock = r.nextInt(3) == 0;
            gun.next = r.nextBoolean() ? null : rounds.get(r.nextInt(rounds.size()));
            if (r.nextBoolean()) gun.fromBag.put(mag.index, 1);
            gun.beltFed = r.nextBoolean() ? null : rounds.get(r.nextInt(rounds.size()));
            Stack[] slots = new Stack[r.nextInt(11)];
            for (int i = 0; i < slots.length; i++) slots[i] = stack(true);
            inv = new Inv(log, "inv", slots);
        }

        Stack stack(boolean bags) {
            String id = "s" + stacks++;
            int what = r.nextInt(bags ? 10 : 6);
            if (what <= 1) return new Stack(log, id, -1, 0, null, false); // empty
            if (what <= 5) {
                // ammo: now and then more than a stack holds (64), and now and then one of another mod's items
                int count = r.nextInt(8) == 0 ? 65 + r.nextInt(200) : 1 + r.nextInt(64);
                return new Stack(log, id, r.nextInt(6) == 0 ? 9 : r.nextInt(4), count, null, false);
            }
            boolean infinite = what == 9;
            Stack[] in = new Stack[r.nextInt(6)];
            for (int j = 0; j < in.length; j++) in[j] = stack(false);
            return new Stack(log, id, 8, 1, new Inv(log, id + "bag", in), infinite);
        }

        String state() {
            StringBuilder b = new StringBuilder();
            b.append("mag ").append(mag.amount).append(' ').append(mag.type)
                    .append(" gun ").append(gun.lock).append(' ').append(gun.next).append(' ').append(gun.fromBag)
                    .append(" | ");
            for (Stack s : inv.slots) {
                b.append(s.id).append(':').append(s.count);
                if (s.bag != null) {
                    b.append('[');
                    for (Stack in : s.bag.slots) b.append(in.id).append(':').append(in.count).append(' ');
                    b.append(']');
                }
                b.append(' ');
            }
            return b.toString();
        }

        // the items of kind k on finite shelves (the inventory and finite bags)
        int finite(int kind) {
            int n = 0;
            for (Stack s : inv.slots) {
                if (s.bag == null) {
                    if (s.kind == kind && s.count > 0) n += s.count;
                } else if (!s.infinite) {
                    for (Stack in : s.bag.slots) if (in.kind == kind && in.count > 0) n += in.count;
                }
            }
            return n;
        }

        boolean infiniteHolds(int kind) {
            for (Stack s : inv.slots)
                if (s.bag != null && s.infinite) for (Stack in : s.bag.slots) if (in.kind == kind && in.count > 0) return true;
            return false;
        }
    }

    // one step: the same op on the old world (old code) and the new (AmmoLockBase); what each answered
    static String step(World w, boolean old, int op, int arg, int limit) {
        Round some = arg < w.rounds.size() ? w.rounds.get(arg) : null;
        switch (op) {
            case 0: {
                if (old) return "reload " + Old.reload(w.mag, w.gun, w.inv, limit);
                return "reload " + AmmoLockBase.reload(w.mag, w.gun, w.inv, limit, SHELF);
            }
            case 1: {
                if (old) return "reload-noinv " + Old.reload(w.mag, w.gun, null, limit);
                return "reload-noinv " + AmmoLockBase.reload(w.mag, w.gun, null, limit, SHELF);
            }
            case 2: {
                if (old) return "pick " + Old.pick(w.mag.acceptedBullets, some, w.gun, w.inv);
                return "pick " + AmmoLockBase.pick(w.mag.acceptedBullets, some, w.gun, w.inv, SHELF);
            }
            case 3: {
                if (old) return "count " + Old.count(some, w.inv);
                return "count " + AmmoLockBase.count(some, w.inv, SHELF);
            }
            case 4: {
                Gun g = arg == 0 ? null : w.gun;
                if (old) return "belt " + Old.belt(w.mag, g);
                return "belt " + AmmoLockBase.belt(w.mag.acceptedBullets, g, SHELF);
            }
            default: {
                // the player: the lock, the menu, rounds fired (not the code under test: not logged)
                switch (arg % 4) {
                    case 0 -> w.gun.lock = !w.gun.lock;
                    case 1 -> w.gun.next = some;
                    case 2 -> w.mag.amount = Math.max(0, w.mag.amount - limit);
                    default -> w.gun.beltFed = some;
                }
                return "player";
            }
        }
    }

    @Test
    void theNewDoesWhatTheOldDidCallForCallOnRandomGames() {
        int reloads = 0, took = 0, fromBags = 0, infinites = 0, overflows = 0, picks = 0, unchosen = 0;
        for (long seed = 1; seed <= 3000; seed++) {
            World a = new World(seed), b = new World(seed);
            assertEquals(a.state(), b.state());
            Random ops = new Random(seed * 31);
            for (int k = 0; k < 12; k++) {
                int op = ops.nextInt(7), arg = ops.nextInt(6), limit = new int[] {1, 2, 3, 100}[ops.nextInt(4)];
                int amountBefore = b.mag.amount;
                int[] finiteBefore = new int[4];
                for (int kind = 0; kind < 4; kind++) finiteBefore[kind] = b.finite(kind);
                Round nextBefore = b.gun.next;
                int logA = a.log.lines.size(), logB = b.log.lines.size();
                String ra = step(a, true, op, arg, limit), rb = step(b, false, op, arg, limit);
                List<String> la = a.log.lines.subList(logA, a.log.lines.size()), lb = b.log.lines.subList(logB, b.log.lines.size());
                String where = "seed " + seed + " step " + k + " op " + op;
                assertEquals(la, lb, where);
                assertEquals(ra, rb, where);
                assertEquals(a.state(), b.state(), where);
                if (op == 2 && !rb.equals("pick null")) picks++;
                if (op != 0) continue;
                reloads++;
                if (nextBefore != null && b.gun.next == null) unchosen++;
                // the rounds are the player's: items gone from the shelves are in the magazine; an infinite bag gives
                // without losing any; only a k-round item rounded over the magazine loses its last rounds
                int kind = b.mag.type == null ? -1 : b.mag.type.kind;
                for (int other = 0; other < 4; other++)
                    if (other != kind) assertEquals(finiteBefore[other], b.finite(other), where + " kind " + other);
                if (kind < 0) continue;
                int gone = finiteBefore[kind] - b.finite(kind);
                int gained = b.mag.amount - amountBefore;
                int per = Math.max(1, b.mag.type.ammoReloadCount);
                assertTrue(gone >= 0 && gained >= 0, where);
                if (gone > 0) took++;
                if (b.gun.fromBag.getOrDefault(b.mag.index, 0) != 0) fromBags++;
                if (b.infiniteHolds(kind)) {
                    infinites++;
                    // from finite shelves first: what came from them is at most what was loaded
                    assertTrue(gone * per <= gained + per - 1 || b.mag.amount == b.mag.capacity, where);
                    continue;
                }
                int lost = gone * per - gained;
                if (lost > 0) overflows++;
                assertTrue(lost >= 0, where + ": rounds made from nothing");
                assertTrue(lost < per || b.mag.amount == b.mag.capacity, where + ": rounds lost " + lost);
            }
        }
        // the random games reach every way through
        assertTrue(reloads > 3000 && took > 500 && fromBags > 100 && infinites > 50 && overflows > 10 && picks > 500 && unchosen > 10,
                reloads + " " + took + " " + fromBags + " " + infinites + " " + overflows + " " + picks + " " + unchosen);
    }

    // ---- the cases echo named, each on its own

    static Inv invOf(Log log, Stack... slots) {
        return new Inv(log, "inv", slots);
    }

    static void sameAsOld(java.util.function.Function<Log, Object[]> build) {
        Log la = new Log(), lb = new Log();
        Object[] a = build.apply(la), b = build.apply(lb);
        boolean ra = Old.reload((Mag) a[0], (Gun) a[1], (Inv) a[2], (Integer) a[3]);
        boolean rb = AmmoLockBase.reload(b[0], b[1], b[2], (Integer) b[3], SHELF);
        assertEquals(la.lines, lb.lines);
        assertEquals(ra, rb);
    }

    @Test
    void aStackOverItsMaxGivesWhatIsAskedAndKeepsTheRest() {
        Log log = new Log();
        Round r = new Round(log, "r", 0, 1);
        Stack big = new Stack(log, "big", 0, 300, null, false);
        Mag mag = new Mag(log, 0, 150, 150, List.of(r));
        Gun gun = new Gun(log);
        assertTrue(AmmoLockBase.reload(mag, gun, invOf(log, big), 1000, SHELF));
        assertEquals(150, mag.amount);
        assertEquals(150, big.count);
        assertTrue(log.lines.contains("removeItem inv 0 150"));
        sameAsOld(l -> {
            Round q = new Round(l, "r", 0, 1);
            return new Object[] {new Mag(l, 0, 150, 150, List.of(q)), new Gun(l), invOf(l, new Stack(l, "big", 0, 300, null, false)), 1000};
        });
    }

    @Test
    void emptyStacksAreSkippedUnread() {
        Log log = new Log();
        Round r = new Round(log, "r", 0, 1);
        Stack empty = new Stack(log, "e", 0, 0, null, false);
        Mag mag = new Mag(log, 0, 10, 10, List.of(r));
        assertTrue(AmmoLockBase.reload(mag, new Gun(log), invOf(log, empty, empty), 10, SHELF));
        assertEquals(0, mag.amount);
        // an empty stack: isEmpty and nothing more, in every pass and in pick
        for (String l : log.lines) assertFalse(l.startsWith("matchesAmmo") || l.startsWith("getCount") || l.startsWith("ammoBag"), l);
        assertEquals(0, AmmoLockBase.count(r, invOf(log, empty), SHELF));
    }

    @Test
    void anInfiniteBagAtNothingLoadedGivesAllAndLosesNone() {
        Log log = new Log();
        Round r = new Round(log, "r", 0, 1);
        Stack one = new Stack(log, "one", 0, 1, null, false);
        Stack bag = new Stack(log, "bag", 8, 1, new Inv(log, "bagin", new Stack[] {one}), true);
        Mag mag = new Mag(log, 2, 30, 30, List.of(r));
        Gun gun = new Gun(log);
        gun.fromBag.put(2, 1);
        assertEquals(AmmoLockBase.INFINITE, AmmoLockBase.count(r, invOf(log, bag), SHELF));
        assertTrue(AmmoLockBase.reload(mag, gun, invOf(log, bag), 1000, SHELF));
        assertEquals(30, mag.amount);
        assertEquals(1, one.count);
        assertEquals(0, gun.fromBag.get(2)); // nothing loaded before it, nothing from a finite bag: not from a bag
        for (String l : log.lines) assertFalse(l.startsWith("removeItem"), l);
        sameAsOld(l -> {
            Round q = new Round(l, "r", 0, 1);
            Stack o = new Stack(l, "one", 0, 1, null, false);
            Gun g = new Gun(l);
            g.fromBag.put(2, 1);
            return new Object[] {new Mag(l, 2, 30, 30, List.of(q)), g,
                    invOf(l, new Stack(l, "bag", 8, 1, new Inv(l, "bagin", new Stack[] {o}), true)), 1000};
        });
    }

    @Test
    void theCreativeModeIsNotAsked() {
        // NTM's reload path (GunStateDecider -> IMagazine.reloadAction -> standardReload) reads no game mode, nor did
        // AmmoLock: a creative player's rounds are taken as anyone's. The shelf has nothing to ask it with.
        for (var m : AmmoShelf.class.getMethods()) {
            String n = m.getName().toLowerCase(java.util.Locale.ROOT);
            assertFalse(n.contains("creative") || n.contains("player") || n.contains("ability"), n);
        }
    }

    @Test
    void theMenusChoiceRunOutIsDroppedThenNtmsWay() {
        Log log = new Log();
        Round a = new Round(log, "a", 0, 1), b = new Round(log, "b", 1, 1);
        Stack bs = new Stack(log, "bs", 1, 5, null, false);
        Mag mag = new Mag(log, 0, 10, 10, List.of(a, b));
        Gun gun = new Gun(log);
        gun.next = a;
        assertTrue(AmmoLockBase.reload(mag, gun, invOf(log, bs), 10, SHELF));
        assertNull(gun.next);
        assertEquals(b, mag.type);
        assertEquals(5, mag.amount);
        assertEquals(0, bs.count);
    }

    @Test
    void aLockedGunWaitsForItsOwnRound() {
        Log log = new Log();
        Round a = new Round(log, "a", 0, 1), b = new Round(log, "b", 1, 1);
        Mag mag = new Mag(log, 0, 10, 10, List.of(a, b));
        mag.type = a;
        Gun gun = new Gun(log);
        gun.lock = true;
        Stack bs = new Stack(log, "bs", 1, 5, null, false);
        assertTrue(AmmoLockBase.reload(mag, gun, invOf(log, bs), 10, SHELF));
        assertEquals(0, mag.amount);
        assertEquals(5, bs.count);
        assertNull(AmmoLockBase.pick(mag.acceptedBullets, a, gun, invOf(log, bs), SHELF));
        // the belt: only the round it fed, if it takes it
        gun.beltFed = b;
        assertEquals(List.of(b), AmmoLockBase.belt(List.of(a, b), gun, SHELF));
        gun.beltFed = new Round(log, "c", 2, 1);
        assertEquals(List.of(a, b), AmmoLockBase.belt(List.of(a, b), gun, SHELF));
        gun.lock = false;
        assertEquals(List.of(a, b), AmmoLockBase.belt(List.of(a, b), gun, SHELF));
        assertEquals(List.of(a, b), AmmoLockBase.belt(List.of(a, b), null, SHELF));
    }

    @Test
    void theGl54sGrenadesAreCountedTheirOwnWay() {
        Log log = new Log();
        Grenade g = new Grenade(log, "g", 3, 7);
        Stack s = new Stack(log, "s", 3, 5, null, false);
        assertEquals(7, AmmoLockBase.count(g, invOf(log, s), SHELF));
        assertEquals(List.of("grenadeCount g"), log.lines);
        assertEquals(0, AmmoLockBase.count(null, invOf(log, s), SHELF));
        assertEquals(0, AmmoLockBase.count(g, null, SHELF));
    }

    @Test
    void withoutAGameItThrows() {
        assertThrows(UnsupportedOperationException.class, () -> AmmoShelf.MISSING.locked(null));
        assertEquals(-1, AmmoLockBase.INFINITE);
        assertEquals(23, AmmoShelf.class.getMethods().length);
    }
}
