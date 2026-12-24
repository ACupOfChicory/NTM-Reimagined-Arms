package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import acup.gunfeel.ShapeCells;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

class FireStreamCollisionTest {
    private static long[] unpack(String encoded) throws Exception {
        var method = ShapeCells.class.getDeclaredMethod("unpack", String.class);
        method.setAccessible(true);
        return (long[]) method.invoke(null, encoded);
    }
    private static BlockHitResult miss(Vec3 to) { return BlockHitResult.miss(to, Direction.NORTH, BlockPos.ZERO); }

    @Test void glassStopsFromFarAwayAndLivingBoxWinsOnlyWhenInFront() {
        Vec3 from = new Vec3(0.2, 0.65, -10), to = new Vec3(0.2, 0.65, 2);
        var glass = new BlockHitResult(new Vec3(0.2, 0.65, 0), Direction.NORTH, BlockPos.ZERO, false);
        var mobBehind = new FireStreamContact.Target(2, true, new AABB(0, 0, 1, 1, 2, 2));
        var hit = FireStreamContact.hit(from, to, 1, glass, List.of(mobBehind));
        assertEquals(Direction.NORTH.get3DDataValue(), hit.face()); assertEquals(0, hit.position().z());
        var mobInFront = new FireStreamContact.Target(3, true, new AABB(0, 0, -2, 1, 2, -1));
        hit = FireStreamContact.hit(from, to, 1, glass, List.of(mobBehind, mobInFront));
        assertEquals(FireStreamDrops.LIVING, hit.face()); assertEquals(-2, hit.position().z());
    }

    @Test void fenceAndBarsUseTheSameGeometryAsPassableClip() throws Exception {
        Properties p = new Properties();
        try (var in = Files.newBufferedReader(Path.of("src/main/resources/ntmgunfeel-bullet-shapes.properties"))) { p.load(in); }
        Vec3 from = new Vec3(0.2, 0.65, -3), to = new Vec3(0.2, 0.65, 3);
        String fenceKey = "~fence[east=true,north=false,south=false,west=true]";
        assertNotNull(p.getProperty(fenceKey));
        long[] fence = unpack(p.getProperty(fenceKey));
        assertNotNull(fence);
        double[] at = new double[1];
        assertEquals(-1, ShapeCells.march(fence, 0.2 * 16, 0.65 * 16, 0, 0, 0, 1, 64, at));
        String barsKey = "minecraft:iron_bars[east=true,north=false,south=false,waterlogged=false,west=true]";
        String encoded = p.getProperty(barsKey); assertNotNull(encoded);
        if (encoded.startsWith("@")) encoded = p.getProperty(encoded);
        long[] bars = unpack(encoded); assertNotNull(bars);
        var hit = Class.forName("acup.gunfeel.ModelSurface").getDeclaredMethod("hit", long[].class, BlockPos.class, Vec3.class, Vec3.class, boolean.class);
        hit.setAccessible(true);
        int gaps = 0, solids = 0;
        for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) {
            Vec3 a = new Vec3((x + 0.5) / 16, (y + 0.5) / 16, -3), b = a.add(0, 0, 6);
            if (hit.invoke(null, bars, BlockPos.ZERO, a, b, false) == null) gaps++; else solids++;
        }
        assertTrue(gaps > 0 && solids > 0, "bars must pass gaps and stop on metal: " + gaps + "/" + solids);
        assertNull(FireStreamContact.hit(from, to, 1, miss(to), List.of()));
    }

    @Test void minecartAndBoatCannotCutStreamButMobCanAndOwnerCannot() {
        Vec3 from = Vec3.ZERO, to = new Vec3(0, 0, 10);
        AABB box = new AABB(-1, -1, 1, 1, 1, 2);
        var minecart = new FireStreamContact.Target(10, false, box);
        var boat = new FireStreamContact.Target(11, false, box);
        var owner = new FireStreamContact.Target(1, true, box);
        assertNull(FireStreamContact.hit(from, to, 1, miss(to), List.of(minecart, boat, owner)));
        var mob = new FireStreamContact.Target(12, true, box.move(0, 0, 2));
        var hit = FireStreamContact.hit(from, to, 1, miss(to), List.of(minecart, boat, owner, mob));
        assertNotNull(hit); assertEquals(FireStreamDrops.LIVING, hit.face()); assertEquals(3, hit.position().z());
    }

    @Test void aLobbedLumpFallsOnToTheBlockItMeetsNotIntoTheAir() {
        // the owner on X2218: «Если стрелять навесом, то куски напалма/balefire просто останавливаются в воздухе»: its
        // ground was 6 blocks under where it broke off; here a floor 20 blocks down and a wall 8 blocks on up to 10 over the floor
        var c = new FireCubes(4);
        c.spawn(0, 20, 0, 0, 0, 4, 3F, -64, FireCubes.FIRE, 1, FireStream.FALL, 0, -0.2F);
        c.obstacles = FireWalls.walls((a, b) -> {
            if (a.z < 8 && b.z >= 8 && b.y < 10) return new BlockHitResult(a.lerp(b, (8 - a.z) / (b.z - a.z)), Direction.NORTH, BlockPos.ZERO, false);
            if (a.y > 0 && b.y <= 0) return new BlockHitResult(a.lerp(b, a.y / (a.y - b.y)), Direction.UP, BlockPos.ZERO, false);
            return miss(b);
        });
        for (int i = 0; i < 170 && c.rise[0] != 0; i++) {
            c.step(1 / 60F, i / 60F);
            assertTrue(c.ay + c.y[0] > -0.01 && c.az + c.z[0] < 8.01, "through a block at " + (c.ay + c.y[0]) + ", " + (c.az + c.z[0]));
        }
        assertEquals(0F, c.rise[0], "it came to lie");
        assertEquals(FireCubes.LIFT, c.ay + c.y[0], 1e-3, "on the floor, not in the air");
    }

    @Test void streamTongueCannotDriftThroughGlassAfterDropStopped() {
        var c = new FireCubes(4);
        c.spawn(0, 1, -0.05, 0, 0, 10, 0.7F, -1, FireCubes.GAS, 1, 1, 0, 0);
        c.stream[0] = true;
        c.obstacles = FireWalls.walls((a, b) -> a.z < 0 && b.z >= 0
                ? new BlockHitResult(a.lerp(b, -a.z / (b.z - a.z)), Direction.NORTH, BlockPos.ZERO, false) : miss(b));
        for (int i = 0; i < 20; i++) {
            c.step(1 / 60F, i / 60F);
            assertTrue(c.z[0] < 0);
        }
    }
}
