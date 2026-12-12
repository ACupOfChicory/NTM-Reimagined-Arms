package acup.gunfeel.fire;

/** Not in the mod: what the fire holds now, for the stand. */
public final class FireCounts {
    private FireCounts() {
    }

    public static int cubes() {
        return VoxelFire.SIM.count();
    }

    public static int cells() {
        return VoxelFire.FUEL.count;
    }
}
