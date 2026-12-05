package acup.gunfeel.fire;

import dev.lambdaurora.lambdynlights.api.behavior.DynamicLightBehavior;
import net.minecraft.core.BlockPos;

/**
 * A fire's light as LambDynamicLights takes it: a class of its own, not a reflective proxy (12-03: LDL asks each light
 * about each particle and mob drawn, and the proxy's arguments' array and boxing were most of the particles' gathering
 * under many streams). Loaded only once FireLdl has found LDL (its interface is LDL's).
 */
final class FireLdlBehavior implements DynamicLightBehavior {
    private final FireLdl.Light li;

    private FireLdlBehavior(FireLdl.Light li) {
        this.li = li;
    }

    static Object of(FireLdl.Light li) {
        return new FireLdlBehavior(li);
    }

    /** LDL's box round a light at a block, {@code r} blocks each way. */
    static Object box(int bx, int by, int bz, int r) {
        return new BoundingBox(bx - r, by - r, bz - r, bx + r, by + r, bz + r);
    }

    @Override
    public double lightAtPos(BlockPos pos, double fall) {
        FireLdl.Light li = this.li;
        if (fall != FireLdl.falloff) FireLdl.falloff = fall;
        double lum = li.lum;
        double dx = pos.getX() + 0.5 - li.x, dy = pos.getY() + 0.5 - li.y, dz = pos.getZ() + 0.5 - li.z, d = dx * dx + dy * dy + dz * dz;
        // past its reach (most of the blocks LDL asks about): nothing, without the root
        return d * fall * fall >= lum * lum ? 0.0 : lum - Math.sqrt(d) * fall;
    }

    @Override
    public BoundingBox getBoundingBox() {
        Object b = li.boxed;
        if (b == null) li.boxed = b = box(li.bx, li.by, li.bz, li.reach);
        return (BoundingBox) b;
    }

    @Override
    public boolean hasChanged() {
        boolean c = li.changed;
        li.changed = false;
        return c;
    }

    @Override
    public boolean isRemoved() {
        return li.removed;
    }

    @Override
    public String toString() {
        return "NTM fire light";
    }
}
