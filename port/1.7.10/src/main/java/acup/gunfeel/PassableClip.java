package acup.gunfeel;

import acup.gunfeel.host.RayHit;
import acup.gunfeel.host.WorldView;
import acup.gunfeel.host.Worlds;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

// STUB (the fire's part) of the server side's PassableClip, its signature: the first collision shape, with no shapes
// looked through and no masks. The real one takes this file's place when the branches are merged.
public final class PassableClip {
    private PassableClip() {
    }

    /** the first block that stops a bullet going from {@code from} to {@code to}; a miss: {@link BlockHit#miss()} */
    public static BlockHit clip(World level, Vec3 from, Vec3 to) {
        RayHit h = new RayHit();
        if (!Worlds.of(level).clip(from.xCoord, from.yCoord, from.zCoord, to.xCoord, to.yCoord, to.zCoord, WorldView.COLLIDER, WorldView.FLUID_NONE, null, h))
            return BlockHit.miss(to, h.face);
        return new BlockHit(Vec3.createVectorHelper(h.x, h.y, h.z), h.face, new BlockAt(h.bx, h.by, h.bz), h.inside);
    }
}
