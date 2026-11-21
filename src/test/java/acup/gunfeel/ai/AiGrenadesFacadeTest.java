package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import acup.gunfeel.Vec3d;
import net.minecraft.world.phys.Vec3;

class AiGrenadesFacadeTest {
    static Stream<Arguments> flights() {
        List<VoxelRay.Source> sources = List.of((x, y, z) -> Voxel.OPEN,
                (x, y, z) -> y < 0 ? Voxel.SOLID | Voxel.SIGHT : Voxel.OPEN,
                (x, y, z) -> y < 0 || x == 3 && y < 4 ? Voxel.SOLID | Voxel.SIGHT : Voxel.OPEN,
                (x, y, z) -> x == 1 ? Voxel.SOLID : Voxel.OPEN);
        return sources.stream().flatMap(src -> Stream.of(-1.0, -0.04, 0.0, 0.04, 1.0).map(vx -> Arguments.of(src, vx)));
    }

    @ParameterizedTest
    @MethodSource("flights")
    void flightOverloadsKeepBitsLandingAndExistingPath(VoxelRay.Source src, double vx) {
        for (double y : new double[] {-65, 0.02, 1.5}) for (int armed : new int[] {-1, 0, 1, 10}) {
            Vec3d expected = AiGrenadesBase.burst(src, 0.98, y, 0.5, vx, -0.04, 0.1, 60, armed, 0.5, -64, Vec3d::new);
            bits(expected, AiGrenades.burst(src, 0.98, y, 0.5, vx, -0.04, 0.1, 60, armed, 0.5, -64));
            expected = AiGrenadesBase.burst(src, 0.98, y, 0.5, vx, -0.04, 0.1, 60, armed, 0.5, -64, 0.01, 1, Vec3d::new);
            bits(expected, AiGrenades.burst(src, 0.98, y, 0.5, vx, -0.04, 0.1, 60, armed, 0.5, -64, 0.01, 1));
            List<double[]> basePath = new ArrayList<>(), path = new ArrayList<>();
            double[] prefix = {-0.0, 42};
            basePath.add(prefix); path.add(prefix);
            double[] baseLand = {1, 2, 3}, land = {1, 2, 3};
            expected = AiGrenadesBase.burst(src, 0.98, y, 0.5, vx, -0.04, 0.1, 60, armed, 0.5, -64,
                    0.03, 0.99, basePath, baseLand, Vec3d::new);
            bits(expected, AiGrenades.burst(src, 0.98, y, 0.5, vx, -0.04, 0.1, 60, armed, 0.5, -64,
                    0.03, 0.99, path, land));
            assertSame(prefix, path.getFirst());
            assertEquals(basePath.size(), path.size());
            for (int i = 0; i < path.size(); i++) bits(basePath.get(i), path.get(i));
            bits(baseLand, land);
        }
    }

    private static void bits(Vec3d expected, Vec3 answer) {
        if (expected == null) assertNull(answer);
        else {
            assertNotNull(answer);
            bits(new double[] {expected.x(), expected.y(), expected.z()}, new double[] {answer.x, answer.y, answer.z});
        }
    }

    private static void bits(double[] expected, double[] answer) {
        assertEquals(expected.length, answer.length);
        for (int i = 0; i < expected.length; i++)
            assertEquals(Double.doubleToRawLongBits(expected[i]), Double.doubleToRawLongBits(answer[i]));
    }
}
