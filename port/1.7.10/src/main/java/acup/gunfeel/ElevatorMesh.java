package acup.gunfeel;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

import org.jspecify.annotations.Nullable;

import net.minecraft.util.Vec3;

/**
 * The cargo elevator's platform and piston as NTM draws them (ntmgunfeel-elevator.properties), for both sides: a bullet
 * stops only on a shown pixel of a face turned to it, so it goes through the platform's see-through parts and on to what
 * lies under it (26.2: ElevatorMesh).
 */
public final class ElevatorMesh {
    private ElevatorMesh() {
    }

    private static @Nullable ElevatorTris mesh;
    private static boolean loaded;

    private static synchronized @Nullable ElevatorTris mesh() {
        if (loaded) return mesh;
        loaded = true;
        try (var in = ElevatorMesh.class.getResourceAsStream("/ntmgunfeel-elevator.properties")) {
            if (in == null) return null;
            Properties p = new Properties();
            p.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            mesh = new ElevatorTris(p.getProperty("texture"), p.getProperty("platform"), p.getProperty("piston"));
        } catch (Exception e) {
            GunFeel.LOGGER.warn("Could not read the cargo elevator mesh: its platform stops bullets whole", e);
        }
        return mesh;
    }

    public static boolean available() {
        return mesh() != null;
    }

    /**
     * The first shown pixel the bullet meets on the platform or the piston, inside the block {@code pos}; null: none.
     * {@code core} is the elevator's core block, {@code extension} its platform's height above the bottom.
     */
    static @Nullable BlockHit hit(BlockAt core, double extension, BlockAt pos, Vec3 from, Vec3 to) {
        ElevatorTris m = mesh();
        if (m == null) return null;
        double ox = core.x() + 0.5, oy = core.y() + extension, oz = core.z() + 0.5;
        double[] o = {from.xCoord - ox, from.yCoord - oy, from.zCoord - oz};
        double[] d = {to.xCoord - from.xCoord, to.yCoord - from.yCoord, to.zCoord - from.zCoord};
        ElevatorTris.Tri met = m.hit(o, d, extension, pos.x() - ox, pos.y() - oy, pos.z() - oz);
        if (met == null) return null;
        // hit leaves the way there in o[0]
        double t = o[0];
        double[] n = met.n();
        return new BlockHit(Vec3.createVectorHelper(from.xCoord + d[0] * t, from.yCoord + d[1] * t, from.zCoord + d[2] * t),
                BlockHit.nearest(n[0], n[1], n[2]), pos, false);
    }
}
