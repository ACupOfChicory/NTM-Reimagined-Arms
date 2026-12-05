package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class AiBunkerBuildSameTest {
    static final int BUNKER_AWAY = 20, BUNKER_WALL = 6;

    private record Vec3(double x, double y, double z) { }
    private record BlockPos(int x, int y, int z) { }
    private record Block(boolean brick) {
        boolean defaultBlockState() { return brick; }
    }
    private static final class Blocks {
        static final Block STONE_BRICKS = new Block(true), AIR = new Block(false);
    }
    private static final class Heightmap {
        enum Types { MOTION_BLOCKING_NO_LEAVES }
    }
    private static final class Mth {
        static int floor(double v) {
            int i = (int) v;
            return v < i ? i - 1 : i;
        }
    }
    private record Direction(int dx, int dz) {
        int getStepX() { return dx; }
        int getStepZ() { return dz; }
        Direction getOpposite() { return new Direction(-dx, -dz); }
        float toYRot() { return dx == 0 ? dz == 1 ? 0 : 180 : dx == 1 ? 270 : 90; }
    }
    private record Event(String kind, double x, double y, double z, int value) { }

    private static final class Level implements AiBunkerBuild.Site {
        final List<Event> calls = new ArrayList<>();
        final Map<Long, Integer> tops = new HashMap<>();
        private static long column(int x, int z) { return (long) x << 32 | z & 0xffffffffL; }
        int getHeight(Heightmap.Types type, int x, int z) { return height(x, z); }
        void setBlockAndUpdate(BlockPos p, boolean brick) { set(p.x, p.y, p.z, brick); }
        @Override public void set(int x, int y, int z, boolean brick) {
            calls.add(new Event("set", x, y, z, brick ? 1 : 0));
            if (brick) tops.merge(column(x, z), y + 1, Math::max);
        }
        @Override public int height(int x, int z) {
            int y = Math.max(50 + Math.floorMod(x * 7 + z * 11, 19), tops.getOrDefault(column(x, z), Integer.MIN_VALUE));
            calls.add(new Event("height", x, y, z, 0));
            return y;
        }
        List<Mob> spawn(String kind, Vec3 at, int requested, int actual) {
            calls.add(new Event(kind, at.x, at.y, at.z, requested));
            List<Mob> mobs = new ArrayList<>();
            for (int i = 0; i < actual; i++) mobs.add(new Mob(this, kind + i));
            // Spawned bodies can change the row's height.
            if (kind.equals("squad")) tops.put(column(Mth.floor(at.x), Mth.floor(at.z)), 99);
            return mobs;
        }
    }

    private record Mob(Level level, String name) {
        void setPos(double x, double y, double z) { level.calls.add(new Event(name, x, y, z, 0)); }
    }

    private static void oldBuild(Level level, Vec3 at, Direction f, int size, int actual) {
        int fx = f.getStepX(), fz = f.getStepZ(), rx = -fz, rz = fx;
        int cx = Mth.floor(at.x) + fx * BUNKER_AWAY, cz = Mth.floor(at.z) + fz * BUNKER_AWAY;
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, cx, cz);
        var brick = Blocks.STONE_BRICKS.defaultBlockState();
        var air = Blocks.AIR.defaultBlockState();
        // across a -3..3, along b -3..3 away from the place: the front wall two thick (b -3, -2) with the slit at a 0 a
        // block over the floor, the back wall (b 3) with a doorway at a 1; inside a -2..2, b -1..2; a roof over it all
        // (stone bricks: natural stone under a roof is a cave to the AI)
        for (int a = -3; a <= 3; a++)
            for (int b = -3; b <= 3; b++) {
                int x = cx + rx * a + fx * b, z = cz + rz * a + fz * b;
                level.setBlockAndUpdate(new BlockPos(x, y - 1, z), brick);
                boolean wall = Math.abs(a) == 3 || b == 3 || b <= -2;
                for (int h = 0; h < 3; h++) {
                    boolean open = a == 0 && h == 1 && b <= -2 || a == 1 && b == 3 && h < 2;
                    level.setBlockAndUpdate(new BlockPos(x, y + h, z), wall && !open ? brick : air);
                }
                level.setBlockAndUpdate(new BlockPos(x, y + 3, z), brick);
                level.setBlockAndUpdate(new BlockPos(x, y + 4, z), air);
            }
        // a low wall two ahead of the place, across: the squad starts out of the slit's sight, as in the stand, and has
        // its drill to do (out of the wedge, at the slit along the wall, a grenade in), not a shot at a head from afar
        int wx = Mth.floor(at.x) + fx * 2, wz = Mth.floor(at.z) + fz * 2;
        int half = Math.max(BUNKER_WALL, size + 1);
        for (int a = -half; a <= half; a++) {
            int x = wx + rx * a, z = wz + rz * a;
            int g = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            for (int h = 0; h < 2; h++) level.setBlockAndUpdate(new BlockPos(x, g + h, z), brick);
        }
        float toPlace = f.getOpposite().toYRot();
        double ix = cx - fx + 0.5, iz = cz - fz + 0.5;
        var inside = level.spawn("inside", new Vec3(ix, y, iz), 1, 1);
        var squad = level.spawn("squad", at, size, actual);
        for (var m : inside) m.setPos(ix, y, iz);
        // in a row behind the wall, two apart (spawned round the place, some stood before it in the slit's sight)
        for (int i = 0; i < squad.size(); i++) {
            double off = i * 2 - (squad.size() - 1), sx = at.x + rx * off, sz = at.z + rz * off;
            int g = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(sx), Mth.floor(sz));
            squad.get(i).setPos(sx, g, sz);
        }
    }

    private static void newBuild(Level level, Vec3 at, Direction f, int size, int actual) {
        var place = AiBunkerBuild.build(level, at.x, at.z, f.dx, f.dz, size);
        var inside = level.spawn("inside", new Vec3(place.x(), place.y(), place.z()), 1, 1);
        var squad = level.spawn("squad", at, size, actual);
        for (var m : inside) m.setPos(place.x(), place.y(), place.z());
        for (int i = 0; i < squad.size(); i++) {
            var p = AiBunkerBuild.row(level, at.x, at.z, f.dx, f.dz, i, squad.size());
            squad.get(i).setPos(p.x(), p.y(), p.z());
        }
    }

    @Test
    void everySiteCallAndSpawnPositionMatchesInOrder() {
        double[] coordinates = {-100.75, -20, -1.001, -0.5, 0, 0.5, 12, 53.999};
        for (Direction f : List.of(new Direction(1, 0), new Direction(-1, 0), new Direction(0, 1), new Direction(0, -1)))
            for (int size = 1; size <= 12; size++)
                for (double x : coordinates) for (double z : coordinates)
                    for (int actual : new int[] {0, 1, size}) {
                        Level expected = new Level(), actualLevel = new Level();
                        Vec3 at = new Vec3(x, 72.25, z);
                        oldBuild(expected, at, f, size, actual);
                        newBuild(actualLevel, at, f, size, actual);
                        assertEquals(expected.calls, actualLevel.calls, f + " " + size + " " + actual + " " + at);
                    }
    }
}
