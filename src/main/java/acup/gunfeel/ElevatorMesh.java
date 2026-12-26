package acup.gunfeel;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

// The cargo elevator's platform and piston as NTM draws them (ntmgunfeel-elevator.properties), for both sides: a bullet
// stops only on a shown pixel of a face turned to it, so it goes through the platform's see-through parts (the client
// tests its holes the same way) and on to what lies under it.
public final class ElevatorMesh {
    private ElevatorMesh() {
    }

    private static ElevatorTris mesh;
    private static boolean loaded;

    private static synchronized boolean load() {
        if (loaded) return mesh != null;
        loaded = true;
        try (var in = ElevatorMesh.class.getResourceAsStream("/ntmgunfeel-elevator.properties")) {
            if (in == null) return false;
            Properties p = new Properties();
            p.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            mesh = new ElevatorTris(p.getProperty("texture"), p.getProperty("platform"), p.getProperty("piston"));
            return true;
        } catch (Exception e) {
            org.slf4j.LoggerFactory.getLogger("ntm-gunfeel").warn("Could not read the cargo elevator mesh: its platform stops bullets whole", e);
            mesh = null;
            return false;
        }
    }

    public static boolean available() {
        return load();
    }

    // The first shown pixel the bullet from `from` to `to` meets on the platform or the piston, inside block `pos`;
    // null = none there. `core` is the elevator's core block, `extension` its platform's height above the bottom.
    public static @Nullable BlockHitResult hit(BlockPos core, double extension, BlockPos pos, Vec3 from, Vec3 to) {
        if (!load()) return null;
        double ox = core.getX() + 0.5, oy = core.getY() + extension, oz = core.getZ() + 0.5;
        double[] o = {from.x - ox, from.y - oy, from.z - oz}, d = {to.x - from.x, to.y - from.y, to.z - from.z};
        double lo = pos.getX() - ox, loY = pos.getY() - oy, loZ = pos.getZ() - oz;
        ElevatorTris.Tri bestTri = mesh.hit(o, d, extension, lo, loY, loZ);
        double best = o[0];
        if (bestTri == null) return null;
        Vec3 at = from.add((to.x - from.x) * best, (to.y - from.y) * best, (to.z - from.z) * best);
        double[] n = bestTri.n();
        //? if >=26 {
        return new ModelSurface.FaceHit(at, Direction.getApproximateNearest(n[0], n[1], n[2]), pos, Slope.of(n[0], n[1], n[2]));
        //?} else {
        /*return new ModelSurface.FaceHit(at, Direction.getNearest(n[0], n[1], n[2]), pos, Slope.of(n[0], n[1], n[2]));
        *///?}
    }
}
