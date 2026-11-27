package acup.gunfeel.ai;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.EntityBody;
import acup.gunfeel.PosLong;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.WorldView;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;

/**
 * N17's check, to go with its cleanup: core's shaft geometry (AiHatchBase: offLadder, wayUp, shaft, down) against the
 * former code (AiHatchOld) run right after it on the same level, body, contact and path. Compared: the answer (each of
 * the shaft's fields, its hatch by position); the block reads in order (the state with its position, climbable,
 * doorState, the world's floor: core's through its WorldView, the former's as it read them); the map's wants in order
 * (core's made, the former's written down only).
 */
final class AiN17Alike implements AiHatchBase.Check {
    static @Nullable AiN17Alike on;

    long calls, differ;
    /** the parts gone through: off a ladder up, down, none; a way up at its foot, from near, none; a shaft with a
     * hatch, with none, none; a way ending in its column; one whose others wait at its rim (no cell BACK off); down or not */
    long offUp, offDown, offNone, upAt, upNear, upNone, withHatch, noHatch, noShaft, column, backRim, downYes, downNo;
    String first = "";

    private final List<String> journal = new ArrayList<>(), wants = new ArrayList<>();

    /** the staff as given, its world journaling each block read */
    private AiHatchBase.Staff journaled(AiHatchBase.Staff s) {
        return new AiHatchBase.Staff() {
            @Override
            public WorldView view(Object level) {
                WorldView v = s.view(level);
                return (WorldView) Proxy.newProxyInstance(WorldView.class.getClassLoader(), new Class<?>[] {WorldView.class}, (p, m, a) -> {
                    switch (m.getName()) {
                        case "state" -> journal.add("state " + a[0] + " " + a[1] + " " + a[2]);
                        case "climbable", "doorState", "minY" -> journal.add(m.getName());
                        default -> {
                        }
                    }
                    try {
                        return m.invoke(v, a);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
            }

            @Override
            public TacticalMapBase map(Object level) {
                return s.map(level);
            }
        };
    }

    private void begin() {
        calls++;
        journal.clear();
        wants.clear();
        AiHatchOld.journal.clear();
        AiHatchOld.wants.clear();
    }

    private void compare(String what, boolean same) {
        boolean reads = journal.equals(AiHatchOld.journal), asked = wants.equals(AiHatchOld.wants);
        if (same && reads && asked) return;
        differ++;
        if (first.isEmpty())
            first = what + (same ? "" : " (the answer)") + (reads ? "" : " reads " + journal + " vs " + AiHatchOld.journal) + (asked ? "" : " wants " + wants + " vs " + AiHatchOld.wants);
    }

    @Override
    public void wanted(int x, int y, int z, int radiusXZ, int radiusY) {
        wants.add(x + " " + y + " " + z + " " + radiusXZ + " " + radiusY);
    }

    @Override
    public long offLadder(AiHatchBase.Staff staff, Object level, Body mob, int way, int reach) {
        begin();
        long got = AiHatchBase.offLadderOf(journaled(staff), level, mob, way, reach);
        long was = AiHatchOld.offLadder((ServerLevel) level, (Mob) EntityBody.entity(mob), way, reach);
        if (got == AiHatchBase.NONE) offNone++;
        else if (PosLong.blockY(got) > mob.blockY()) offUp++;
        else offDown++;
        compare("offLadder " + mob.id() + " way " + way + " reach " + reach + ": " + PosLong.shortString(got) + " vs " + PosLong.shortString(was), got == was);
        return got;
    }

    @Override
    public long wayUp(AiHatchBase.Staff staff, Object level, Body m, TargetMemory.Contact k) {
        begin();
        long got = AiHatchBase.wayUpOf(journaled(staff), level, m, k);
        long was = AiHatchOld.wayUp((ServerLevel) level, (Mob) EntityBody.entity(m), k);
        if (got == AiHatchBase.NONE) upNone++;
        else if (PosLong.blockY(got) > m.blockY() + 1) upAt++;
        else upNear++;
        compare("wayUp " + m.id() + ": " + PosLong.shortString(got) + " vs " + PosLong.shortString(was), got == was);
        return got;
    }

    @Override
    public AiHatchBase.@Nullable Shaft shaft(AiHatchBase.Staff staff, Object level, long[] cells, long goal) {
        begin();
        AiHatchBase.Shaft got = AiHatchBase.shaftOf(journaled(staff), level, cells, goal);
        AiHatchOld.Shaft was = AiHatchOld.shaft((ServerLevel) level, cells, goal);
        boolean same;
        if (got == null || was == null) {
            same = got == null && was == null;
            noShaft++;
        } else {
            long hatch = was.hatch() == null ? AiHatchBase.NONE : was.hatch().asLong();
            same = got.rim == was.rim() && got.top == was.top() && got.foot == was.foot() && got.out == was.out() && got.hatch == hatch && got.rungs == was.rungs()
                    && got.back == was.back();
            if (got.hatch != AiHatchBase.NONE) withHatch++;
            else noHatch++;
            if (got.back == got.rim) backRim++;
        }
        long[] r = AiHatchBase.run(cells);
        if (got != null && r != null && PosLong.blockX(r[3]) == PosLong.blockX(r[2]) && PosLong.blockZ(r[3]) == PosLong.blockZ(r[2])) column++;
        compare("shaft over " + cells.length + " cells: " + (got == null ? "none" : "top " + PosLong.shortString(got.top)) + " vs " + (was == null ? "none" : "top " + PosLong.shortString(was.top())), same);
        return got;
    }

    @Override
    public boolean down(AiHatchBase.Shaft sh, TargetMemory.Contact k) {
        begin();
        boolean got = AiHatchBase.downOf(sh, k);
        AiHatchOld.Shaft old = new AiHatchOld.Shaft(sh.rim, sh.top, sh.foot, sh.out, null, sh.rungs, sh.back);
        boolean was = AiHatchOld.down(old, k);
        if (got) downYes++;
        else downNo++;
        compare("down " + PosLong.shortString(sh.top) + ": " + got + " vs " + was, got == was);
        return got;
    }

    boolean agrees() {
        return calls > 0 && differ == 0;
    }

    /**
     * the parts the stands go through every run (a shaft with no hatch, one whose others wait at its rim, a way with no
     * shaft: in none of the stages or not in every run, counted only; AiHatchBaseTest has them)
     */
    boolean complete() {
        return offUp > 0 && offDown > 0 && offNone > 0 && upAt > 0 && upNear > 0 && upNone > 0 && withHatch > 0 && column > 0 && downYes > 0 && downNo > 0;
    }

    String info() {
        return calls + " calls; off a ladder " + offUp + " up, " + offDown + " down, " + offNone + " none; a way up " + upAt + " at its foot, " + upNear + " from near, " + upNone
                + " none; shafts " + withHatch + " with a hatch, " + noHatch + " with none, " + noShaft + " none, " + column + " ending in the column, " + backRim
                + " waiting at the rim; down " + downYes + " yes, " + downNo + " no; " + differ + " differ" + (differ > 0 ? "; first: " + first : "");
    }
}
