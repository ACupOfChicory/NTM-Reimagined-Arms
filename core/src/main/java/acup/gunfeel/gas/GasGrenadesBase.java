package acup.gunfeel.gas;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.CoreServices;
import acup.gunfeel.gl54.GrenadeKind;
import acup.gunfeel.host.GasGround;
import acup.gunfeel.smoke.SmokeKind;

/**
 * What the smoke and gas grenades of the GL-54 do when they go off: let a cloud of the smoke system out where they
 * burst (the one entry 26.2's {@code Gl54Grenade} burst calls by kind). The smoke is the finished smoke cloud at one
 * grenade's charge (a wall of 5 to 6 blocks); each gas is its {@link GasKind}'s cloud.
 * The clouds come out through the version's smoke ({@link GasGround#spawn}).
 */
public class GasGrenadesBase {
    /** How far out of the face it hit a grenade lets its cloud out. */
    public static final double FACE_OUT = 0.1;

    private static final class Ports {
        static final GasGround GROUND = CoreServices.load(GasGround.class, GasGround.MISSING);
    }

    protected GasGrenadesBase() {
    }

    /** The cloud kind a grenade kind lets out, or null for a kind that is not a cloud. */
    public static @Nullable SmokeKind cloudOf(@Nullable GrenadeKind kind) {
        if (kind == null) return null;
        return switch (kind) {
            case SMOKE -> SmokeKind.SMOKE;
            case CHLORINE -> GasKind.CHLORINE.smoke();
            case PHOSGENE -> GasKind.PHOSGENE.smoke();
            case MUSTARD -> GasKind.MUSTARD.smoke();
            case ACID -> GasKind.ACID.smoke();
            default -> null;
        };
    }

    /**
     * A smoke or gas grenade burst at x, y, z flying dx, dy, dz: its cloud let out there, out of the block face it hit
     * (onFace, the face's steps), so a grenade in a wall lets its cloud out into the room and not into the stone.
     */
    public static void burst(Object level, SmokeKind cloud, double x, double y, double z, boolean onFace, int sx, int sy, int sz, double dx, double dy,
            double dz) {
        burst(level, cloud, x, y, z, onFace, sx, sy, sz, dx, dy, dz, Ports.GROUND);
    }

    static void burst(Object level, SmokeKind cloud, double x, double y, double z, boolean onFace, int sx, int sy, int sz, double dx, double dy, double dz,
            GasGround ground) {
        if (onFace) {
            x = x + sx * FACE_OUT;
            y = y + sy * FACE_OUT;
            z = z + sz * FACE_OUT;
        }
        spawn(level, cloud, x, y, z, dx, dy, dz, ground);
    }

    /** Lets one grenade's cloud out; the cloud's id, or -1 when none came out (off, or shut in). */
    public static int spawn(Object level, SmokeKind cloud, double x, double y, double z, double dx, double dy, double dz) {
        return spawn(level, cloud, x, y, z, dx, dy, dz, Ports.GROUND);
    }

    static int spawn(Object level, SmokeKind cloud, double x, double y, double z, double dx, double dy, double dz, GasGround ground) {
        return ground.spawn(level, x, y, z, dx, dy, dz, cloud, 1F);
    }
}
