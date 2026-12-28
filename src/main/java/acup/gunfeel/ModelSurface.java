package acup.gunfeel;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

// Точные грани дополняют сетку 16³. Сервер получает вершины в координатах блока, координаты пикселей
// и маску прозрачности, без клиентских классов и атласа текстур. Сетка задаёт толщину открытой плоскости.
final class ModelSurface extends ModelSurfaceBase {
    private ModelSurface() {
    }

    // a bullet met a machine's window: it pierces it as glass (PassableClip)
    static final class GlassHit extends FaceHit {
        GlassHit(Vec3 at, Direction face, BlockPos pos) {
            this(at, face, pos, null);
        }

        GlassHit(Vec3 at, Direction face, BlockPos pos, @Nullable Slope slope) {
            super(at, face, pos, slope);
        }
    }

    // a bullet met the wire of a mesh (WireTextures): it pierces that alone, and what stands behind it in the block is met next
    static final class WireHit extends FaceHit {
        WireHit(Vec3 at, Direction face, BlockPos pos, @Nullable Slope slope) {
            super(at, face, pos, slope);
        }
    }

    // a bullet met a model's face: its side is the nearest of six, the surface itself is kept with it (Ricochet.side)
    static class FaceHit extends BlockHitResult {
        final @Nullable Slope slope;

        FaceHit(Vec3 at, Direction face, BlockPos pos, @Nullable Slope slope) {
            super(at, face, pos, false);
            this.slope = slope;
        }
    }

    static Face local(Face face, BlockPos pos, net.minecraft.world.level.block.Rotation rotation) {
        return ModelSurfaceBase.local(face, pos.getX(), pos.getY(), pos.getZ(), Structures.quarter(rotation));
    }

    static long[] rotate(long[] shape, net.minecraft.world.level.block.Rotation rotation) {
        return ModelSurfaceBase.rotate(shape, Structures.quarter(rotation));
    }

    static boolean overlaps(Face f, BlockPos pos) {
        return ModelSurfaceBase.overlaps(f, pos.getX(), pos.getY(), pos.getZ());
    }

    // Снаружи луч встречает лицевую грань. Выход через обратную грань задаёт толщину закрытой детали.
    // Для открытых двусторонних плоскостей остаётся толщина клетки.
    static @Nullable BlockHitResult hit(long[] shape, BlockPos pos, Vec3 from, Vec3 to, boolean leaving) {
        return hit(shape, pos, from, to, leaving, false);
    }

    static @Nullable BlockHitResult hit(long[] shape, BlockPos pos, Vec3 from, Vec3 to, boolean leaving, boolean withinCell) {
        return hit(shape, pos, from, to, leaving, withinCell, 0);
    }

    static @Nullable BlockHitResult hit(long[] shape, BlockPos pos, Vec3 from, Vec3 to, boolean leaving, boolean withinCell, int hidden) {
        double ox = from.x - pos.getX(), oy = from.y - pos.getY(), oz = from.z - pos.getZ();
        Vec3 d = to.subtract(from);
        Hit hit = ModelSurfaceBase.hit(shape, ox, oy, oz, d.x, d.y, d.z, leaving, withinCell, hidden);
        if (hit == null) return null;
        //? if >=26 {
        Direction face = Direction.getApproximateNearest(hit.nx(), hit.ny(), hit.nz());
        //?} else {
        /*Direction face = Direction.getNearest(hit.nx(), hit.ny(), hit.nz());
        *///?}
        double best = hit.best();
        Slope slope = Slope.of(hit.nx(), hit.ny(), hit.nz());
        if (hit.metWire()) return new WireHit(from.add(d.scale(best)), face, pos, slope);
        return hit.metGlass() ? new GlassHit(from.add(d.scale(best)), face, pos, slope) : new FaceHit(from.add(d.scale(best)), face, pos, slope);
    }
}
