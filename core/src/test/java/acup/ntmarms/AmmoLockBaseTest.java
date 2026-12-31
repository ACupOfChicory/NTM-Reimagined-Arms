package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import acup.ntmarms.host.AmmoShelf;

// AmmoLockBase against 26.2's AmmoLock as it was before it (2520a8b), copied as it was (Old below): each game call it
// made (a stack's isEmpty and getCount, a container's getItem and removeItem, a round's matchesAmmo, the gun's tags) is
// one call of a fake game here, logged with its arguments, in the same order. The new code reaches the same fake
// through Shelf, an AmmoShelf that only passes each call on. Two copies of one random game, one run by the old code
// and one by the new, must log byte for byte the same, answer the same and end in the same state; and the rounds are
// the player's items: none made, none lost, beyond what the old rule itself does (an infinite bag gives without
// losing; a reload of k-round items may round over the magazine and lose the rest, as NTM's did). The unload (H2b):
// what the magazine gave back is on the shelves or in the world, rounds / k items of it, none while an infinite bag
// holds that ammo; in creative the game's Inventory.add takes all and keeps none (vanilla hasInfiniteMaterials).
class AmmoLockBaseTest {
    static final class Log {
        final List<String> lines = new ArrayList<>();
        int copies;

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
        int proto; // its ammoStack: 0 an item of its kind, 1 null, 2 an empty one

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

        @Nullable Stack ammoStack() {
            log.add("ammoStack " + name);
            if (proto == 1) return null;
            return new Stack(log, "p" + log.copies++, kind, proto == 2 ? 0 : 1, null, false);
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

        Stack copyWithCount(int n) {
            Stack c = new Stack(log, "c" + log.copies++, kind, n, bag, infinite);
            log.add("copyWithCount " + id + " " + n + " " + c.id);
            return c;
        }

        void shrink(int n) {
            log.add("shrink " + id + " " + n);
            count -= n;
        }

        static boolean isSameItemSameComponents(Stack a, Stack b) {
            a.log.add("isSameItemSameComponents " + a.id + " " + b.id);
            return a.bag == null && b.bag == null && a.kind == b.kind;
        }
    }

    static final class Inv {
        final String id;
        final Stack[] slots;
        final Log log;
        int maxStack = 64;
        boolean creative; // the player's inventory: the player has infinite materials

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

        int getMaxStackSize(Stack s) {
            log.add("getMaxStackSize " + id + " " + s.id);
            return maxStack;
        }

        void setItem(int j, Stack s) {
            log.add("setItem " + id + " " + j + " " + s.id);
            slots[j] = s;
        }

        // Inventory.add: in creative it empties the stack and takes it all; else onto its stacks, then into empty
        // slots, a stack at most 64, the stack passed shrinking by what was taken
        void add(Stack s) {
            log.add("add " + id + " " + s.id);
            if (creative) {
                s.count = 0;
                return;
            }
            for (int pass = 0; pass < 2 && s.count > 0; pass++) {
                for (int i = 0; i < slots.length && s.count > 0; i++) {
                    Stack in = slots[i];
                    if (pass == 0 && in.count > 0 && in.bag == null && in.kind == s.kind && in.count < 64) {
                        int n = Math.min(s.count, 64 - in.count);
                        in.count += n;
                        s.count -= n;
                    } else if (pass == 1 && in.count <= 0) {
                        int n = Math.min(s.count, 64);
                        slots[i] = new Stack(log, "a" + log.copies++, s.kind, n, null, false);
                        s.count -= n;
                    }
                }
            }
        }
    }

    static final class Player {
        final Log log;
        final Inv inv;
        final List<Stack> dropped = new ArrayList<>();

        Player(Log log, Inv inv) {
            this.log = log;
            this.inv = inv;
        }

        Inv getInventory() {
            log.add("getInventory");
            return inv;
        }

        void drop(Stack s) {
            log.add("drop " + s.id + " " + s.count);
            dropped.add(new Stack(log, s.id + "w", s.kind, s.count, null, false));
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
        @Override public @Nullable Object ammoStack(Object round) { return ((Round) round).ammoStack(); }
        @Override public Object copyWithCount(Object stack, int n) { return ((Stack) stack).copyWithCount(n); }
        @Override public void shrink(Object stack, int n) { ((Stack) stack).shrink(n); }
        @Override public boolean isSameItemSameComponents(Object a, Object b) { return Stack.isSameItemSameComponents((Stack) a, (Stack) b); }
        @Override public int getMaxStackSize(Object container, Object stack) { return ((Inv) container).getMaxStackSize((Stack) stack); }
        @Override public void setItem(Object container, int j, Object stack) { ((Inv) container).setItem(j, (Stack) stack); }
        @Override public void add(Object inv, Object stack) { ((Inv) inv).add((Stack) stack); }
        @Override public void drop(Object player, Object stack) { ((Player) player).drop((Stack) stack); }
        @Override public Object inventory(Object player) { return ((Player) player).getInventory(); }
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
                // not as it was: a choice this magazine does not take is not counted (it may have no item to count)
                Round next = gun.locked() ? null : gun.chosen();
                if (next != null && mag.accepted().contains(next) && count(next, inv) == 0) gun.unchoose();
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

        // d186958's unload, on the fake
        static void unload(Player player, @Nullable Round type, int rounds, boolean fromBag) {
            if (type == null) return;
            int items = rounds / Math.max(1, type.ammoReloadCount());
            Stack proto = type.ammoStack();
            if (items <= 0 || proto == null || proto.isEmpty()) return;
            var inv = player.getInventory();
            if (count(type, inv) == INFINITE) return;
            Stack left = proto.copyWithCount(items);
            if (fromBag) {
                List<Inv> bags = new ArrayList<>();
                for (int i = 0; i < inv.getContainerSize(); i++) {
                    Stack s = inv.getItem(i);
                    var bag = s.isEmpty() || s.isInfiniteBag() ? null : s.ammoBag();
                    if (bag == null) continue;
                    for (int j = 0; j < bag.getContainerSize(); j++) {
                        if (type.matchesAmmo(bag.getItem(j))) {
                            bags.add(bag);
                            break;
                        }
                    }
                }
                for (int pass = 0; pass < 2 && !left.isEmpty(); pass++) {
                    for (var bag : bags) {
                        for (int j = 0; j < bag.getContainerSize() && !left.isEmpty(); j++) {
                            Stack in = bag.getItem(j);
                            if (pass == 0 && !in.isEmpty() && Stack.isSameItemSameComponents(in, left)) {
                                int n = Math.min(left.getCount(), bag.getMaxStackSize(in) - in.getCount());
                                if (n <= 0) continue;
                                bag.setItem(j, in.copyWithCount(in.getCount() + n));
                                left.shrink(n);
                            } else if (pass == 1 && in.isEmpty()) {
                                int n = Math.min(left.getCount(), bag.getMaxStackSize(left));
                                bag.setItem(j, left.copyWithCount(n));
                                left.shrink(n);
                            }
                        }
                    }
                }
            }
            if (!left.isEmpty()) inv.add(left);
            if (!left.isEmpty()) player.drop(left);
        }
    }

    // ---- one random game, built twice from one seed

    static final class World {
        final Log log = new Log();
        final List<Round> rounds = new ArrayList<>();
        final Inv inv;
        final Player player;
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
            // the unload's: a creative player now and then, rounds without an item, smaller bags
            inv.creative = r.nextInt(6) == 0;
            for (Round q : rounds) q.proto = r.nextInt(12) == 0 ? 1 + r.nextInt(2) : 0;
            for (Stack s : slots) if (s.bag != null && r.nextInt(3) == 0) s.bag.maxStack = 16;
            player = new Player(log, inv);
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
            b.append("| world");
            for (Stack s : player.dropped) b.append(' ').append(s.id).append(':').append(s.count);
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

        // the items of kind k anywhere the player can reach (finite shelves) or in the world at them
        int finiteAndWorld(int kind) {
            int n = finite(kind);
            for (Stack s : player.dropped) if (s.kind == kind) n += s.count;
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
        return step(w, old, op, arg, limit, 0);
    }

    static String step(World w, boolean old, int op, int arg, int limit, int extra) {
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
            case 7: {
                Round type = arg < w.rounds.size() ? w.rounds.get(arg) : null;
                if (old) Old.unload(w.player, type, extra / 2, extra % 2 == 0);
                else AmmoLockBase.unload(w.player, type, extra / 2, extra % 2 == 0, SHELF);
                return "unload";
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
        int unloads = 0, intoBags = 0, dropped = 0, creative = 0, unloadInfinite = 0;
        for (long seed = 1; seed <= 3000; seed++) {
            World a = new World(seed), b = new World(seed);
            assertEquals(a.state(), b.state());
            Random ops = new Random(seed * 31);
            for (int k = 0; k < 12; k++) {
                int op = ops.nextInt(8), arg = ops.nextInt(6), limit = new int[] {1, 2, 3, 100}[ops.nextInt(4)];
                int extra = ops.nextInt(260);
                int[] reachBefore = new int[10];
                for (int kind = 0; kind < 10; kind++) reachBefore[kind] = b.finiteAndWorld(kind);
                int droppedBefore = b.player.dropped.size();
                int amountBefore = b.mag.amount;
                int[] finiteBefore = new int[4];
                for (int kind = 0; kind < 4; kind++) finiteBefore[kind] = b.finite(kind);
                Round nextBefore = b.gun.next;
                int logA = a.log.lines.size(), logB = b.log.lines.size();
                String ra = step(a, true, op, arg, limit, extra), rb = step(b, false, op, arg, limit, extra);
                List<String> la = a.log.lines.subList(logA, a.log.lines.size()), lb = b.log.lines.subList(logB, b.log.lines.size());
                String where = "seed " + seed + " step " + k + " op " + op;
                assertEquals(la, lb, where);
                assertEquals(ra, rb, where);
                assertEquals(a.state(), b.state(), where);
                if (op == 2 && !rb.equals("pick null")) picks++;
                if (op == 7) {
                    // the unload: what it gave back is on the shelves or in the world, rounds / k items of it
                    Round type = arg < b.rounds.size() ? b.rounds.get(arg) : null;
                    int kind = type == null ? -1 : type.kind;
                    for (int other = 0; other < 10; other++)
                        if (other != kind) assertEquals(reachBefore[other], b.finiteAndWorld(other), where + " kind " + other);
                    if (type == null) {
                        assertTrue(lb.isEmpty(), where);
                        continue;
                    }
                    int items = extra / 2 / Math.max(1, type.ammoReloadCount);
                    int given = b.finiteAndWorld(kind) - reachBefore[kind];
                    if (items <= 0 || type.proto != 0) assertEquals(0, given, where);
                    else if (!(type instanceof Grenade) && b.infiniteHolds(kind)) {
                        unloadInfinite++;
                        assertEquals(0, given, where);
                    } else if (b.inv.creative) {
                        creative++;
                        // Inventory.add takes all and keeps none: what is left is what went into bags first
                        assertTrue(given >= 0 && given <= items, where + " " + given);
                        assertEquals(droppedBefore, b.player.dropped.size(), where);
                    } else {
                        unloads++;
                        assertEquals(items, given, where + ": rounds made or lost");
                    }
                    if (lb.stream().anyMatch(l -> l.startsWith("setItem"))) intoBags++;
                    if (b.player.dropped.size() > droppedBefore) dropped++;
                    continue;
                }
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
        assertTrue(unloads > 1000 && intoBags > 100 && dropped > 50 && creative > 50 && unloadInfinite > 20,
                unloads + " " + intoBags + " " + dropped + " " + creative + " " + unloadInfinite);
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

    // a choice the gun does not take: another gun's round, one without an item (a config of NTM's that is no ammo: asked
    // whether a stack is its item it throws), and no round (a number out of the list, AmmoLock.chosen's null)
    static final class NoItem extends Round {
        NoItem(Log log) {
            super(log, "noitem", -2, 1);
        }

        @Override boolean matchesAmmo(Stack s) {
            throw new NullPointerException("ammoItem");
        }
    }

    @Test
    void aChoiceTheGunDoesNotTakeIsNone() {
        for (int choice = 0; choice < 3; choice++) for (int loaded : new int[] {0, 4, 10}) for (boolean lock : new boolean[] {false, true}) {
            Log log = new Log();
            Round a = new Round(log, "a", 0, 1), b = new Round(log, "b", 1, 1), other = new Round(log, "other", 2, 1);
            Stack bs = new Stack(log, "bs", 1, 20, null, false), as = new Stack(log, "as", 0, 20, null, false), os = new Stack(log, "os", 2, 20, null, false);
            Mag mag = new Mag(log, 0, 10, 10, List.of(a, b));
            mag.type = a;
            mag.amount = loaded;
            Gun gun = new Gun(log);
            gun.lock = lock;
            gun.next = choice == 0 ? other : choice == 1 ? new NoItem(log) : null;
            Inv inv = invOf(log, os, bs, as);
            String where = gun.next + " loaded " + loaded + " locked " + lock;
            Round want = loaded > 0 || lock ? a : b; // empty and not locked: the first there is, as NTM does
            assertEquals(lock ? a : b, AmmoLockBase.pick(mag.acceptedBullets, a, gun, inv, SHELF), where);
            assertTrue(AmmoLockBase.reload(mag, gun, inv, 100, SHELF), where);
            assertEquals(want, mag.type, where);
            assertEquals(10, mag.amount, where);
            assertEquals(20, os.count, where);
            assertEquals(40 - (10 - loaded), as.count + bs.count, where);
        }
    }

    @Test
    void anotherMagazineOfTheGunKeepsTheChoice() {
        // the choice is about the gun's first magazine: a second one that does not take it neither loads nor drops it
        Log log = new Log();
        Round a = new Round(log, "a", 0, 1), b = new Round(log, "b", 1, 1);
        Mag second = new Mag(log, 1, 10, 10, List.of(b));
        Gun gun = new Gun(log);
        gun.next = a;
        assertTrue(AmmoLockBase.reload(second, gun, invOf(log, new Stack(log, "bs", 1, 20, null, false)), 100, SHELF));
        assertEquals(a, gun.next);
        assertEquals(b, second.type);
        assertEquals(10, second.amount);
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

    // ---- the unload's cases (echo's H2b terms), each against the old code too

    // old and new on two copies of one setup: the same log and the same end
    static void sameUnloadAsOld(java.util.function.Function<Log, Object[]> build) {
        Log la = new Log(), lb = new Log();
        Object[] a = build.apply(la), b = build.apply(lb);
        Old.unload((Player) a[0], (Round) a[1], (Integer) a[2], (Boolean) a[3]);
        AmmoLockBase.unload(b[0], b[1], (Integer) b[2], (Boolean) b[3], SHELF);
        assertEquals(la.lines, lb.lines);
        assertEquals(describe((Player) a[0]), describe((Player) b[0]));
    }

    static String describe(Player p) {
        StringBuilder b = new StringBuilder();
        for (Stack s : p.inv.slots) {
            b.append(s.id).append(':').append(s.count);
            if (s.bag != null) for (Stack in : s.bag.slots) b.append(' ').append(in.id).append(':').append(in.count);
            b.append(" | ");
        }
        for (Stack s : p.dropped) b.append(s.id).append(':').append(s.count).append(' ');
        return b.toString();
    }

    @Test
    void theUnloadReadsInTheOldOrder() {
        Log log = new Log();
        Round r = new Round(log, "r", 0, 1);
        Player p = new Player(log, invOf(log));
        AmmoLockBase.unload(p, null, 30, false, SHELF);
        assertEquals(List.of(), log.lines);
        AmmoLockBase.unload(p, r, 0, false, SHELF);
        // items 0: no isEmpty of the proto, no inventory
        assertEquals(List.of("ammoReloadCount r", "ammoStack r"), log.lines);
        log.lines.clear();
        AmmoLockBase.unload(p, r, 5, false, SHELF);
        assertEquals(List.of("ammoReloadCount r", "ammoStack r", "isEmpty p1", "getInventory", "getContainerSize inv",
                "copyWithCount p1 5 c2", "isEmpty c2", "add inv c2", "isEmpty c2", "drop c2 5"), log.lines);
        assertEquals(5, p.dropped.get(0).count);
        for (int proto = 1; proto <= 2; proto++) {
            int pr = proto;
            sameUnloadAsOld(l -> {
                Round q = new Round(l, "r", 0, 1);
                q.proto = pr;
                return new Object[] {new Player(l, invOf(l)), q, 5, true};
            });
        }
    }

    @Test
    void whatTheInventoryTakesIsShrunkOffTheSameStackTheRestDrops() {
        Log log = new Log();
        Round r = new Round(log, "r", 0, 1);
        Stack mine = new Stack(log, "mine", 0, 60, null, false);
        Stack other = new Stack(log, "other", 5, 64, null, false);
        Player p = new Player(log, invOf(log, mine, other));
        AmmoLockBase.unload(p, r, 10, false, SHELF);
        assertEquals(64, mine.count);
        assertEquals(1, p.dropped.size());
        assertEquals(6, p.dropped.get(0).count);
        // isEmpty -> add -> isEmpty -> drop, all on the one stack the copy made
        String left = log.lines.stream().filter(l -> l.startsWith("copyWithCount")).findFirst().orElseThrow().split(" ")[3];
        List<String> tail = log.lines.subList(log.lines.size() - 4, log.lines.size());
        assertEquals(List.of("isEmpty " + left, "add inv " + left, "isEmpty " + left, "drop " + left + " 6"), tail);
        sameUnloadAsOld(l -> new Object[] {new Player(l, invOf(l, new Stack(l, "mine", 0, 60, null, false),
                new Stack(l, "other", 5, 64, null, false))), new Round(l, "r", 0, 1), 10, false});
    }

    @Test
    void inCreativeTheInventoryTakesAllAndNothingDrops() {
        // vanilla Inventory.add with hasInfiniteMaterials: the stack emptied, true, nothing kept: the rounds are gone
        Log log = new Log();
        Round r = new Round(log, "r", 0, 1);
        Inv inv = invOf(log, new Stack(log, "full", 5, 64, null, false));
        inv.creative = true;
        Player p = new Player(log, inv);
        AmmoLockBase.unload(p, r, 10, false, SHELF);
        assertEquals(List.of(), p.dropped);
        assertEquals(64, inv.slots[0].count);
        assertFalse(log.lines.stream().anyMatch(l -> l.startsWith("drop")));
        sameUnloadAsOld(l -> {
            Inv i = invOf(l, new Stack(l, "full", 5, 64, null, false));
            i.creative = true;
            return new Object[] {new Player(l, i), new Round(l, "r", 0, 1), 10, false};
        });
    }

    @Test
    void intoTheBagsHoldingItOntoItsStacksThenEmptySlotsAStackOverMaxSkipped() {
        java.util.function.Function<Log, Object[]> build = l -> {
            Stack over = new Stack(l, "over", 0, 70, null, false); // more than the bag's 64: no room on it
            Stack some = new Stack(l, "some", 0, 60, null, false);
            Stack hole = new Stack(l, "hole", -1, 0, null, false);
            Stack bag = new Stack(l, "bag", 8, 1, new Inv(l, "bagin", new Stack[] {over, hole, some}), false);
            Stack none = new Stack(l, "none", 8, 1, new Inv(l, "nonein", new Stack[] {new Stack(l, "e", -1, 0, null, false)}), false);
            return new Object[] {new Player(l, invOf(l, none, bag)), new Round(l, "r", 0, 1), 20, true};
        };
        Log log = new Log();
        Object[] w = build.apply(log);
        Player p = (Player) w[0];
        AmmoLockBase.unload(p, w[1], 20, true, SHELF);
        Inv bagin = p.inv.slots[1].bag;
        assertEquals(70, bagin.slots[0].count);
        assertEquals(16, bagin.slots[1].count);
        assertEquals(64, bagin.slots[2].count);
        // the bag without it is not one to put into: its empty slot stays empty
        assertEquals(0, p.inv.slots[0].bag.slots[0].count);
        assertEquals(List.of(), p.dropped);
        // matchesAmmo is asked of the empty slots too, as it was
        assertTrue(log.lines.contains("matchesAmmo r e"));
        sameUnloadAsOld(build);
    }

    @Test
    void anInfiniteBagHoldingItTakesNothingBack() {
        java.util.function.Function<Log, Object[]> build = l -> {
            Stack bag = new Stack(l, "bag", 8, 1, new Inv(l, "bagin", new Stack[] {new Stack(l, "one", 0, 1, null, false)}), true);
            return new Object[] {new Player(l, invOf(l, bag, new Stack(l, "hole", -1, 0, null, false))), new Round(l, "r", 0, 1), 30, true};
        };
        Log log = new Log();
        Object[] w = build.apply(log);
        AmmoLockBase.unload(w[0], w[1], 30, true, SHELF);
        Player p = (Player) w[0];
        assertEquals(0, p.inv.slots[1].count);
        assertEquals(List.of(), p.dropped);
        assertFalse(log.lines.stream().anyMatch(l -> l.startsWith("copyWithCount")));
        sameUnloadAsOld(build);
    }

    @Test
    void roundsShortOfAWholeItemAreNotGivenBack() {
        // k = 3: 7 rounds are 2 items; the 7th round is lost (bugs.md, as before)
        java.util.function.Function<Log, Object[]> build = l ->
                new Object[] {new Player(l, invOf(l, new Stack(l, "hole", -1, 0, null, false))), new Round(l, "r", 0, 3), 7, false};
        Log log = new Log();
        Object[] w = build.apply(log);
        AmmoLockBase.unload(w[0], w[1], 7, false, SHELF);
        assertEquals(2, ((Player) w[0]).inv.slots[0].count);
        sameUnloadAsOld(build);
        sameUnloadAsOld(l -> new Object[] {new Player(l, invOf(l)), new Round(l, "r", 0, 3), 2, false});
    }

    @Test
    void withoutAGameItThrows() {
        assertThrows(UnsupportedOperationException.class, () -> AmmoShelf.MISSING.locked(null));
        assertEquals(-1, AmmoLockBase.INFINITE);
        assertEquals(34, AmmoShelf.class.getMethods().length);
        assertThrows(UnsupportedOperationException.class, () -> AmmoShelf.MISSING.inventory(new Object()));
    }
}
