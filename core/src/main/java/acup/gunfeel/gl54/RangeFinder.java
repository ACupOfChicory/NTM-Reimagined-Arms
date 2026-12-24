package acup.gunfeel.gl54;

import java.util.List;
import java.util.function.Function;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.CoreServices;
import acup.gunfeel.host.Gl54World;
import acup.gunfeel.host.RayHit;
import acup.gunfeel.host.WorldView;
import acup.gunfeel.host.Worlds;

/**
 * The GL-54's laser rangefinder's ray (what it is and why: 26.2's {@code Gl54Range.measure}): from the shooter's eye
 * along the look, through the blocks a grenade flies through, to the first block that stops it or the reach; then the
 * nearest creature the ray picks before that. The blocks and the ray through the level's {@link WorldView}, with the
 * shooter as the ray's collision context; the shooter, the creatures and their boxes through {@link Gl54World}. The
 * vector arithmetic is the game's Vec3's, written out (the same operations in the same order, so the same bits).
 */
public final class RangeFinder {
    private static final class Ports {
        static final Gl54World GL54 = CoreServices.load(Gl54World.class, Gl54World.MISSING);
    }

    private static final Function<Object, WorldView> WORLDS = Worlds::of;

    /** The point found and whether it is on a creature (else on a block). */
    public record Found(double x, double y, double z, boolean entity) {
    }

    // how far before a border the ray ends, blocks
    private static final double SHORT = 0.01;

    private RangeFinder() {
    }

    /** What the shooter's rangefinder finds in the level: null for nothing within the reach. */
    public static @Nullable Found measure(Object level, Object shooter) {
        return measure(level, shooter, Ports.GL54, WORLDS);
    }

    static @Nullable Found measure(Object level, Object shooter, Gl54World p, Function<Object, WorldView> worlds) {
        double[] eye = new double[3], look = new double[3];
        p.eye(shooter, eye);
        p.look(shooter, look);
        WorldView w = worlds.apply(level);
        double reach = ready(w, eye, look);
        if (reach <= 0.0) return null;
        // eye.add(look.scale(reach))
        double ex = eye[0] + look[0] * reach, ey = eye[1] + look[1] * reach, ez = eye[2] + look[2] * reach;
        RayHit hit = new RayHit();
        boolean blocked = false;
        double bx = 0, by = 0, bz = 0;
        double fx = eye[0], fy = eye[1], fz = eye[2];
        for (int i = 0; i < 64; i++) {
            w.clip(fx, fy, fz, ex, ey, ez, WorldView.COLLIDER, WorldView.FLUID_NONE, p.body(shooter), hit);
            if (!hit.block) break;
            if (p.through(w.state(hit.bx, hit.by, hit.bz))) {
                // on from just inside the block that lets the grenade through: hit.getLocation().add(look.scale(0.01))
                fx = hit.x + look[0] * 0.01;
                fy = hit.y + look[1] * 0.01;
                fz = hit.z + look[2] * 0.01;
                continue;
            }
            blocked = true;
            bx = hit.x;
            by = hit.y;
            bz = hit.z;
            break;
        }
        double limit = blocked ? distance(bx, by, bz, eye[0], eye[1], eye[2]) : reach;
        // eye.add(look.scale(limit))
        double sx = eye[0] + look[0] * limit, sy = eye[1] + look[1] * limit, sz = eye[2] + look[2] * limit;
        // new AABB(eye, stop).inflate(1.0)
        double x0 = Math.min(eye[0], sx) - 1.0, y0 = Math.min(eye[1], sy) - 1.0, z0 = Math.min(eye[2], sz) - 1.0;
        double x1 = Math.max(eye[0], sx) + 1.0, y1 = Math.max(eye[1], sy) + 1.0, z1 = Math.max(eye[2], sz) + 1.0;
        double best = Double.MAX_VALUE;
        boolean found = blocked, entity = false;
        double wx = bx, wy = by, wz = bz;
        double[] at = new double[3];
        List<?> near = p.pickable(level, shooter, x0, y0, z0, x1, y1, z1);
        for (Object e : near) {
            if (!p.pick(e, eye[0], eye[1], eye[2], sx, sy, sz, at)) continue;
            double d = distance(at[0], at[1], at[2], eye[0], eye[1], eye[2]);
            if (d < best) {
                best = d;
                wx = at[0];
                wy = at[1];
                wz = at[2];
                found = true;
                entity = true;
            }
        }
        if (!found) return null;
        return new Found(wx, wy, wz, entity);
    }

    // how far along the look the blocks can be read: REACH, or just short of the first chunk that is not there. To read a
    // block in it the server would stand still until the chunk is loaded or made. The chunks' columns in the ray's order
    private static double ready(WorldView w, double[] eye, double[] look) {
        int cx = Gl54Grenades.floor(eye[0]) >> 4, cz = Gl54Grenades.floor(eye[2]) >> 4;
        if (!w.chunkReady(cx, cz)) return 0.0;
        int sx = look[0] > 0 ? 1 : -1, sz = look[2] > 0 ? 1 : -1;
        // blocks along the look to the next border of each kind, and from one to the next
        double tx = look[0] == 0 ? Double.MAX_VALUE : ((cx + (sx > 0 ? 1 : 0)) * 16.0 - eye[0]) / look[0];
        double tz = look[2] == 0 ? Double.MAX_VALUE : ((cz + (sz > 0 ? 1 : 0)) * 16.0 - eye[2]) / look[2];
        double dx = look[0] == 0 ? 0.0 : 16.0 / Math.abs(look[0]), dz = look[2] == 0 ? 0.0 : 16.0 / Math.abs(look[2]);
        while (true) {
            double t = Math.min(tx, tz);
            if (t > Gl54Flight.REACH + SHORT) return Gl54Flight.REACH;
            // through a corner, as near as makes no difference: the ray may touch either of the two beside it
            boolean x = tx - t < SHORT, z = tz - t < SHORT;
            boolean there = !(x && z) || w.chunkReady(cx + sx, cz) && w.chunkReady(cx, cz + sz);
            if (x) {
                cx += sx;
                tx += dx;
            }
            if (z) {
                cz += sz;
                tz += dz;
            }
            if (!there || !w.chunkReady(cx, cz)) return Math.min(Gl54Flight.REACH, t - SHORT);
        }
    }

    // Vec3.distanceTo: this minus the other, squared and summed in x, y, z order
    static double distance(double x, double y, double z, double ox, double oy, double oz) {
        double a = x - ox, b = y - oy, c = z - oz;
        return Math.sqrt(a * a + b * b + c * c);
    }
}
