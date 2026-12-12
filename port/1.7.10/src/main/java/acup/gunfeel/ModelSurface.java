package acup.gunfeel;

import org.jspecify.annotations.Nullable;

import net.minecraft.util.Vec3;

/** A model's exact faces (ModelSurfaceBase, core) met by a bullet on 1.7.10's vectors (26.2: ModelSurface). */
final class ModelSurface extends ModelSurfaceBase {
    private ModelSurface() {
    }

    /** a bullet met a machine's window: it pierces it as glass (PassableClip) */
    static final class GlassHit extends BlockHit {
        GlassHit(Vec3 at, int side, BlockAt pos) {
            super(at, side, pos, false);
        }
    }

    static @Nullable BlockHit hit(long[] shape, BlockAt pos, Vec3 from, Vec3 to, boolean leaving, boolean withinCell, int hidden) {
        double dx = to.xCoord - from.xCoord, dy = to.yCoord - from.yCoord, dz = to.zCoord - from.zCoord;
        Hit hit = hit(shape, from.xCoord - pos.x(), from.yCoord - pos.y(), from.zCoord - pos.z(), dx, dy, dz, leaving, withinCell, hidden);
        if (hit == null) return null;
        double t = hit.best();
        Vec3 at = Vec3.createVectorHelper(from.xCoord + dx * t, from.yCoord + dy * t, from.zCoord + dz * t);
        int side = BlockHit.nearest(hit.nx(), hit.ny(), hit.nz());
        return hit.metGlass() ? new GlassHit(at, side, pos) : new BlockHit(at, side, pos, false);
    }
}
