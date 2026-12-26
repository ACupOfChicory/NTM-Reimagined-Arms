package acup.gunfeel.water;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.SplittableRandom;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** Whether a point is in water, asked of a level with nothing kept: as core asks it through the effects' one view (WaterSplash.wetAt). */
class WaterSurfaceWetTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        WaterSurfaceAllocTest.bootstrap();
    }

    // core's view of a box
    private static WaterView view(WaterSurfaceSameTest.Box box) {
        return (WaterView) java.lang.reflect.Proxy.newProxyInstance(WaterView.class.getClassLoader(), new Class<?>[] {WaterView.class}, (p, m, a) -> {
            BlockPos at = new BlockPos((int) a[0], (int) a[1], (int) a[2]);
            return switch (m.getName()) {
                case "wet" -> WaterSurface.wet(box.getFluidState(at));
                case "fluidHeight" -> box.getFluidState(at).getHeight(box, at);
                default -> throw new AssertionError(m);
            };
        });
    }

    @Test
    void asCoreSaysIt() {
        int wet = 0, dry = 0;
        for (long seed = 0; seed < 60; seed++) {
            var r = new SplittableRandom(seed);
            var box = new WaterSurfaceSameTest.Box(r);
            var core = new WaterSplash(view(box), null, null);
            for (int n = 0; n < 2000; n++) {
                double x = box.x0 + r.nextDouble(-1, 12), y = box.y0 + r.nextDouble(-1, 8), z = box.z0 + r.nextDouble(-1, 12);
                boolean is = WaterSurface.wetAt(box, x, y, z);
                assertEquals(core.wetAt(x, y, z), is, "seed " + seed + ": " + x + " " + y + " " + z);
                if (is) wet++;
                else dry++;
            }
        }
        assertTrue(wet > 10_000 && dry > 10_000, wet + " in water, " + dry + " not");
    }

    @Test
    void theTopOfStillWaterIsNotTheTopOfItsBlock() {
        for (long seed = 0; seed < 200; seed++) {
            var box = new WaterSurfaceSameTest.Box(new SplittableRandom(seed));
            BlockPos at = new BlockPos(box.x0 + 5, box.y0 + 3, box.z0 + 5);
            var fluid = box.getFluidState(at);
            if (!WaterSurface.wet(fluid) || !fluid.isSource() || !box.getBlockState(at.relative(Direction.UP)).isAir()) continue;
            assertTrue(WaterSurface.wetAt(box, at.getX() + 0.5, at.getY() + 0.8, at.getZ() + 0.5));
            assertFalse(WaterSurface.wetAt(box, at.getX() + 0.5, at.getY() + 0.95, at.getZ() + 0.5));
            return;
        }
        throw new AssertionError("no still water in any box");
    }
}
