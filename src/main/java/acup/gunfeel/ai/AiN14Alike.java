package acup.gunfeel.ai;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.jspecify.annotations.Nullable;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/**
 * N14's check, to go with its cleanup: core's sweep of a building (AiClearingBase.step) against the former code run dry
 * right after it (AiClearOld) on a copy of the level's sweeps as they were before core's call. Compared: the answer;
 * the sweep under the side's and target's key, all of it (the plan by identity, the cells in order, every room's
 * counts and flags, the entries, who has which room, its goal, what it was told); which sweeps are left; the cells
 * cleared; the counters' steps; what it did (a way, the gun held up: core's held back till the former code has run, so
 * both read the movers as they were); whom it asked about SEARCH (as a multiset: the identity maps are walked in their
 * tables' order, which a copy need not keep); the cells it read the building at (core's answers replayed); a fault
 * alike; then over and door on the state both left.
 */
final class AiN14Alike implements AiClearingBase.ClearCheck {
    /** a building core read for a cell, for the former code to be given again */
    record Placed(long cell, AiRooms.@Nullable Plan plan) {
    }

    static @Nullable AiN14Alike on;

    long steps, differ;
    /** answers: none, a cell; sweeps made with a building, rooms checked, stacks gone in from; faults */
    long none, cells, made, checks, stacks, faults;
    String first = "";

    private final List<String> journal = new ArrayList<>(), inSearch = new ArrayList<>();
    private final List<Placed> placed = new ArrayList<>();
    private final List<Runnable> later = new ArrayList<>();

    /** the staff it was given: its doings journaled and held back, its buildings kept */
    private final class Rec implements AiClearingBase.Staff<AiBot, Vec3> {
        final AiClearingBase.Staff<AiBot, Vec3> s;

        Rec(AiClearingBase.Staff<AiBot, Vec3> s) {
            this.s = s;
        }

        @Override public CellSource map(Object level) { return s.map(level); }
        @Override public VoxelRay.Source voxels(Object level) { return s.voxels(level); }
        @Override public AiGrenadesBase.Vectors<Vec3> vectors() { return s.vectors(); }
        @Override public boolean entryOn() { return s.entryOn(); }

        @Override
        public boolean inSearch(AiBot b) {
            inSearch.add(Integer.toString(b.mob.getId()));
            return s.inSearch(b);
        }

        @Override
        public AiRooms.@Nullable Plan place(CellSource map, long cell) {
            AiRooms.Plan p = s.place(map, cell);
            placed.add(new Placed(cell, p));
            return p;
        }

        @Override
        public void go(AiBot b, long cell, double radius) {
            journal.add("go " + cell + " " + radius);
            later.add(() -> s.go(b, cell, radius));
        }

        @Override
        public void stack(AiBot b, long until) {
            journal.add("stack " + until);
            later.add(() -> s.stack(b, until));
        }
    }

    private void differs(String what) {
        if (differ++ == 0) first = what;
    }

    private static boolean sameBits(@Nullable Vec3 a, @Nullable Vec3 b) {
        if (a == null || b == null) return a == b;
        return Double.doubleToRawLongBits(a.x) == Double.doubleToRawLongBits(b.x) && Double.doubleToRawLongBits(a.y) == Double.doubleToRawLongBits(b.y)
                && Double.doubleToRawLongBits(a.z) == Double.doubleToRawLongBits(b.z);
    }

    /** the sweep as the former code keeps it */
    private static AiClearOld.Sweep copy(AiClearingBase.Sweep<AiBot, Vec3> s) {
        AiClearOld.Sweep c = new AiClearOld.Sweep();
        c.plan = s.plan;
        c.made = s.made;
        c.nextPlan = s.nextPlan;
        c.lost = s.lost;
        c.cells = new long[s.cells.length][];
        for (int r = 0; r < s.cells.length; r++) c.cells[r] = s.cells[r].clone();
        c.left = s.left.clone();
        c.checked = s.checked.clone();
        c.entered = s.entered.clone();
        c.entries = new AiClearOld.Entry[s.entries.length];
        for (int r = 0; r < s.entries.length; r++) {
            AiClearingBase.Entry<AiBot, Vec3> e = s.entries[r];
            if (e == null) continue;
            AiClearOld.Entry o = c.entries[r] = new AiClearOld.Entry();
            o.phase = e.phase;
            o.phaseAt = e.phaseAt;
            o.slots = e.slots.clone();
            o.inner = e.inner.clone();
            o.members.addAll(e.members);
            o.done.addAll(e.done);
            o.door = e.door;
        }
        c.at = s.at.clone();
        c.done = s.done;
        c.rooms.putAll(s.rooms);
        c.goals.putAll(s.goals);
        c.told.putAll(s.told);
        return c;
    }

    /** one of another side or target: the former code reads only when it was made (to let it go) */
    private static AiClearOld.Sweep other(AiClearingBase.Sweep<?, ?> s) {
        AiClearOld.Sweep c = new AiClearOld.Sweep();
        c.made = s.made;
        return c;
    }

    private static <K, T> boolean sameMap(Map<K, T> a, Map<K, T> b) {
        if (a.size() != b.size()) return false;
        for (var e : a.entrySet()) if (!b.containsKey(e.getKey()) || !Objects.equals(b.get(e.getKey()), e.getValue())) return false;
        return true;
    }

    private void same(String at, AiClearingBase.@Nullable Sweep<AiBot, Vec3> s, AiClearOld.@Nullable Sweep o) {
        if (s == null || o == null) {
            if ((s == null) != (o == null)) differs(at + "sweep: " + (s == null ? "none" : "one") + ", the former code " + (o == null ? "none" : "one"));
            return;
        }
        if (s.plan != o.plan) differs(at + "plan: another building");
        if (s.made != o.made || s.nextPlan != o.nextPlan || s.lost != o.lost)
            differs(at + "made/nextPlan/lost: " + s.made + "/" + s.nextPlan + "/" + s.lost + ", the former code " + o.made + "/" + o.nextPlan + "/" + o.lost);
        if (!Arrays.deepEquals(s.cells, o.cells)) differs(at + "cells");
        if (!Arrays.equals(s.left, o.left)) differs(at + "left: " + Arrays.toString(s.left) + ", the former code " + Arrays.toString(o.left));
        if (!Arrays.equals(s.checked, o.checked)) differs(at + "checked: " + Arrays.toString(s.checked) + ", the former code " + Arrays.toString(o.checked));
        if (!Arrays.equals(s.entered, o.entered)) differs(at + "entered: " + Arrays.toString(s.entered) + ", the former code " + Arrays.toString(o.entered));
        if (!Arrays.equals(s.at, o.at)) differs(at + "at: " + Arrays.toString(s.at) + ", the former code " + Arrays.toString(o.at));
        if (s.done != o.done) differs(at + "done: " + s.done + ", the former code " + o.done);
        if (s.entries.length != o.entries.length) differs(at + "entries: " + s.entries.length + ", the former code " + o.entries.length);
        else for (int r = 0; r < s.entries.length; r++) {
            AiClearingBase.Entry<AiBot, Vec3> e = s.entries[r];
            AiClearOld.Entry f = o.entries[r];
            if (e == null || f == null) {
                if ((e == null) != (f == null)) differs(at + "entry of room " + r + ": " + (e == null ? "none" : "one") + ", the former code " + (f == null ? "none" : "one"));
                continue;
            }
            if (e.phase != f.phase || e.phaseAt != f.phaseAt || !Arrays.equals(e.slots, f.slots) || !Arrays.equals(e.inner, f.inner) || !e.members.equals(f.members)
                    || !e.done.equals(f.done) || !sameBits(e.door, f.door))
                differs(at + "entry of room " + r + ": phase " + e.phase + " at " + e.phaseAt + ", the former code " + f.phase + " at " + f.phaseAt);
        }
        if (!sameMap(s.rooms, o.rooms)) differs(at + "rooms: " + s.rooms.values() + ", the former code " + o.rooms.values());
        if (!sameMap(s.goals, o.goals)) differs(at + "goals: " + s.goals.values() + ", the former code " + o.goals.values());
        if (!sameMap(s.told, o.told)) differs(at + "told: " + s.told.values() + ", the former code " + o.told.values());
    }

    @Override
    @SuppressWarnings("unchecked")
    public <B extends AiBotBase, V> long step(AiClearingBase.Staff<B, V> staff, B bot, Object level, TargetMemory.Contact c, LongOpenHashSet cleared, long tick) {
        steps++;
        AiBot b = (AiBot) bot;
        ServerLevel lv = (ServerLevel) level;
        long key = AiClearingBase.key(b, c.id);
        Map<Long, AiClearingBase.Sweep<AiBot, Vec3>> before = AiClearingBase.sweepsOf(level);
        Map<Long, AiClearOld.Sweep> oldAll = new HashMap<>();
        if (before != null) for (var e : before.entrySet()) oldAll.put(e.getKey(), e.getKey() == key ? copy(e.getValue()) : other(e.getValue()));
        LongOpenHashSet oldCleared = new LongOpenHashSet(cleared);
        int sweeps0 = AiClearingBase.sweeps, checks0 = AiClearingBase.checks, stacks0 = AiClearingBase.stacks, faults0 = AiRooms.faults;
        journal.clear();
        inSearch.clear();
        placed.clear();
        later.clear();
        long r = AiClearingBase.stepOf(new Rec((AiClearingBase.Staff<AiBot, Vec3>) staff), b, level, c, cleared, tick);
        int sweeps = AiClearingBase.sweeps - sweeps0, checks = AiClearingBase.checks - checks0, stacks = AiClearingBase.stacks - stacks0, faults = AiRooms.faults - faults0;
        if (r == AiClearingBase.NONE) none++;
        else cells++;
        made += sweeps;
        this.checks += checks;
        this.stacks += stacks;
        this.faults += faults;

        String at = "step at " + tick + ", ";
        AiClearOld.all = oldAll;
        AiClearOld.journal.clear();
        AiClearOld.inSearch.clear();
        AiClearOld.places = List.copyOf(placed);
        AiClearOld.placeAt = 0;
        AiClearOld.placeDiffers = null;
        AiClearOld.faulted = false;
        AiClearOld.sweeps = AiClearOld.checks = AiClearOld.stacks = 0;
        try {
            long o = AiClearOld.step(b, lv, c, oldCleared, tick);
            if (o != r) differs(at + "answer: " + r + ", the former code " + o);
            if (!AiClearOld.journal.equals(journal)) differs(at + "doings: " + journal + ", the former code " + AiClearOld.journal);
            List<String> a = new ArrayList<>(inSearch), f = new ArrayList<>(AiClearOld.inSearch);
            Collections.sort(a);
            Collections.sort(f);
            if (!a.equals(f)) differs(at + "asked in SEARCH: " + a + ", the former code " + f);
            if (AiClearOld.placeDiffers != null) differs(at + "building: " + AiClearOld.placeDiffers);
            else if (AiClearOld.placeAt != placed.size()) differs(at + "building: core's read " + placed.size() + " cells, the former code " + AiClearOld.placeAt);
            if (AiClearOld.faulted != faults > 0) differs(at + "fault: core's " + faults + ", the former code " + AiClearOld.faulted);
            if (AiClearOld.sweeps != sweeps || AiClearOld.checks != checks || AiClearOld.stacks != stacks)
                differs(at + "counters: +" + sweeps + " +" + checks + " +" + stacks + ", the former code +" + AiClearOld.sweeps + " +" + AiClearOld.checks + " +" + AiClearOld.stacks);
            if (!oldCleared.equals(cleared)) differs(at + "cleared: " + cleared.size() + ", the former code " + oldCleared.size());
            Map<Long, AiClearingBase.Sweep<AiBot, Vec3>> after = AiClearingBase.sweepsOf(level);
            if (after == null || !after.keySet().equals(oldAll.keySet())) differs(at + "sweeps left: " + (after == null ? null : after.keySet()) + ", the former code " + oldAll.keySet());
            same(at, after == null ? null : after.get(key), oldAll.get(key));
            if (AiClearingBase.over(b, level, c) != AiClearOld.over(b, lv, c)) differs(at + "over: " + AiClearingBase.over(b, level, c) + ", the former code not");
            Vec3 door = AiClearingBase.<AiBot, Vec3>door(b, level, c), oldDoor = AiClearOld.door(b, lv, c);
            if (!sameBits(door, oldDoor)) differs(at + "door: " + door + ", the former code " + oldDoor);
        } catch (RuntimeException e) {
            differs(at + "the former code threw " + e);
        } finally {
            AiClearOld.all = new HashMap<>();
            AiClearOld.places = List.of();
            for (Runnable l : later) l.run();
            later.clear();
        }
        return r;
    }

    boolean agrees() {
        return steps > 0 && differ == 0;
    }

    /** the parts the stands go through every run: a building swept, a room of it checked, a stack gone in from */
    boolean complete() {
        return made > 0 && checks > 0 && stacks > 0;
    }

    String info() {
        return steps + " steps (" + none + " none, " + cells + " a cell), " + made + " sweeps made, " + checks + " rooms checked, " + stacks + " stacks, " + faults
                + " faults, " + differ + " differ" + (differ > 0 ? "; first: " + first : "");
    }
}
