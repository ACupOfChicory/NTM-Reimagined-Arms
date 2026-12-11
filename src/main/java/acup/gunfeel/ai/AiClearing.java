package acup.gunfeel.ai;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.ReaimTimes;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/**
 * Looking for a target lost in a building, room after room (stage 4.5d): core's AiClearingBase on this version's
 * soldiers, map, voxels and vectors. Its setting (aiClearing) is here.
 */
public final class AiClearing {
    public static final String KEY = "aiClearing";
    static boolean on = true;

    static final long NONE = AiClearingBase.NONE;

    static final AiClearingBase.Staff<AiBot, Vec3> STAFF = new AiClearingBase.Staff<>() {
        @Override public CellSource map(Object level) { return TacticalMap.of((ServerLevel) level); }
        @Override public VoxelRay.Source voxels(Object level) { return AiBots.voxels((ServerLevel) level); }
        @Override public AiGrenadesBase.Vectors<Vec3> vectors() { return AiGrenades.VECTORS; }
        @Override public boolean entryOn() { return AiEntryBase.entryOn(); }
        @Override public boolean inSearch(AiBot b) { return b.brain instanceof AiSoldier o && o.mode() == AiSoldier.Mode.SEARCH; }
        @Override public AiRooms.@Nullable Plan place(CellSource map, long cell) { return AiTrenches.place(map, cell); }

        @Override
        public void go(AiBot b, long cell, double radius) {
            b.mover.costs(PathSearch.Cost.NONE);
            b.mover.goTo(cell, radius, AiSoldier.RUN);
        }

        @Override public void stack(AiBot b, long until) { b.stackUntil = until; }
    };

    private AiClearing() {
    }

    static boolean on() {
        return on && ReaimTimes.flag(KEY, true);
    }

    public static void forget(ServerLevel level) {
        AiClearingBase.forget(level);
    }

    static boolean over(AiBot bot, ServerLevel level, TargetMemory.Contact c) {
        return AiClearingBase.over(bot, level, c);
    }

    static long step(AiBot bot, ServerLevel level, TargetMemory.Contact c, LongOpenHashSet cleared, long tick) {
        return AiClearingBase.step(STAFF, bot, level, c, cleared, tick);
    }

    static @Nullable Vec3 door(AiBot bot, ServerLevel level, TargetMemory.Contact c) {
        return AiClearingBase.<AiBot, Vec3>door(bot, level, c);
    }
}
