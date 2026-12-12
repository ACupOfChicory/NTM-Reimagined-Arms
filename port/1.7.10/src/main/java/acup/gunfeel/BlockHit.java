package acup.gunfeel;

import java.util.List;

import org.jspecify.annotations.Nullable;

import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;

/**
 * Where a bullet's path meets a block (26.2: BlockHitResult), itself the game's MovingObjectPosition, as NTM takes it.
 * A miss is one of the type MISS: never given to NTM, which takes anything not null for a hit.
 * Sides are 26.2's Direction order, 1.7.10's side numbers too: down, up, north (-z), south (+z), west (-x), east (+x).
 */
public class BlockHit extends MovingObjectPosition {
    public final BlockAt pos;
    /** the path began inside the shape (26.2: isInside) */
    public final boolean inside;

    private BlockHit(Vec3 at, int side, BlockAt pos, boolean inside, boolean hit) {
        super(pos.x(), pos.y(), pos.z(), side, at, hit);
        this.pos = pos;
        this.inside = inside;
    }

    public BlockHit(Vec3 at, int side, BlockAt pos, boolean inside) {
        this(at, side, pos, inside, true);
    }

    static BlockHit miss(Vec3 to, int side) {
        return new BlockHit(to, side, BlockAt.of(to.xCoord, to.yCoord, to.zCoord), false, false);
    }

    /** a miss at the end of a path, on the side it looks away from along (dx, dy, dz) */
    static BlockHit miss(Vec3 to, double dx, double dy, double dz) {
        return miss(to, nearest(dx, dy, dz));
    }

    public boolean miss() {
        return typeOfHit == MovingObjectType.MISS;
    }

    /** the game's own hit on a block as ours; null for anything else */
    public static @Nullable BlockHit of(@Nullable MovingObjectPosition mop) {
        if (mop instanceof BlockHit h) return h;
        if (mop == null || mop.typeOfHit != MovingObjectType.BLOCK) return null;
        BlockAt at = new BlockAt(mop.blockX, mop.blockY, mop.blockZ);
        Vec3 v = mop.hitVec != null ? mop.hitVec : Vec3.createVectorHelper(at.x() + 0.5, at.y() + 0.5, at.z() + 0.5);
        return new BlockHit(v, mop.sideHit, at, false);
    }

    @Override
    public String toString() {
        return (miss() ? "miss " : "") + pos + " side " + sideHit + " at " + hitVec + (inside ? " inside" : "");
    }

    static int stepX(int side) {
        return side == 4 ? -1 : side == 5 ? 1 : 0;
    }

    static int stepY(int side) {
        return side == 0 ? -1 : side == 1 ? 1 : 0;
    }

    static int stepZ(int side) {
        return side == 2 ? -1 : side == 3 ? 1 : 0;
    }

    /** the side a way points most at, the first of a tie, north when none (26.2: Direction.getApproximateNearest, in floats) */
    static int nearest(double x, double y, double z) {
        float fx = (float) x, fy = (float) y, fz = (float) z, most = Float.MIN_VALUE;
        int best = 2;
        for (int s = 0; s < 6; s++) {
            float d = fx * stepX(s) + fy * stepY(s) + fz * stepZ(s);
            if (d > most) {
                most = d;
                best = s;
            }
        }
        return best;
    }

    /**
     * 26.2's VoxelShape.clip for a shape of boxes (the level's coordinates) in the block at pos: a point 0.001 along the
     * path inside one is a hit there "inside", else the nearest face it comes in through; null: it misses them. The
     * operations are 26.2's in their order, faces are met with its 1e-7 to spare.
     */
    static @Nullable BlockHit clip(List<AxisAlignedBB> boxes, Vec3 from, Vec3 to, BlockAt pos) {
        if (boxes.isEmpty()) return null;
        double fx = from.xCoord, fy = from.yCoord, fz = from.zCoord;
        double dx = to.xCoord - fx, dy = to.yCoord - fy, dz = to.zCoord - fz;
        if (dx * dx + dy * dy + dz * dz < 1.0E-7) return null;
        double px = fx + dx * 0.001, py = fy + dy * 0.001, pz = fz + dz * 0.001;
        for (AxisAlignedBB b : boxes)
            if (px >= b.minX && px < b.maxX && py >= b.minY && py < b.maxY && pz >= b.minZ && pz < b.maxZ)
                return new BlockHit(Vec3.createVectorHelper(px, py, pz), nearest(dx, dy, dz) ^ 1, pos, true);
        double[] t = {1.0};
        int side = -1;
        for (AxisAlignedBB b : boxes) {
            if (dx > 1.0E-7) side = face(t, side, dx, dy, dz, b.minX, b.minY, b.maxY, b.minZ, b.maxZ, 4, fx, fy, fz);
            else if (dx < -1.0E-7) side = face(t, side, dx, dy, dz, b.maxX, b.minY, b.maxY, b.minZ, b.maxZ, 5, fx, fy, fz);
            if (dy > 1.0E-7) side = face(t, side, dy, dz, dx, b.minY, b.minZ, b.maxZ, b.minX, b.maxX, 0, fy, fz, fx);
            else if (dy < -1.0E-7) side = face(t, side, dy, dz, dx, b.maxY, b.minZ, b.maxZ, b.minX, b.maxX, 1, fy, fz, fx);
            if (dz > 1.0E-7) side = face(t, side, dz, dx, dy, b.minZ, b.minX, b.maxX, b.minY, b.maxY, 2, fz, fx, fy);
            else if (dz < -1.0E-7) side = face(t, side, dz, dx, dy, b.maxZ, b.minX, b.maxX, b.minY, b.maxY, 3, fz, fx, fy);
        }
        if (side < 0) return null;
        return new BlockHit(Vec3.createVectorHelper(fx + t[0] * dx, fy + t[0] * dy, fz + t[0] * dz), side, pos, false);
    }

    private static int face(double[] t, int side, double da, double db, double dc, double plane, double minB, double maxB, double minC, double maxC,
            int its, double fa, double fb, double fc) {
        double s = (plane - fa) / da, b = fb + s * db, c = fc + s * dc;
        if (0.0 < s && s < t[0] && minB - 1.0E-7 < b && b < maxB + 1.0E-7 && minC - 1.0E-7 < c && c < maxC + 1.0E-7) {
            t[0] = s;
            return its;
        }
        return side;
    }
}
