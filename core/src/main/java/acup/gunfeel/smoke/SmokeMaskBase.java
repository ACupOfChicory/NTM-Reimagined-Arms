package acup.gunfeel.smoke;

/**
 * Which cells of a cloud are closed to smoke, as any version reads them: a cell of the box the cloud was born with is a
 * block of the world ({@code base} + the cell), a box that moved downwind asks with its shift added; a column is
 * roofed where the highest block that stops movement or holds a liquid is above the box's top. The version reads the
 * world (26.2: SmokeMask): the block and the heightmap.
 */
public abstract class SmokeMaskBase implements SmokeGrid.Mask {
    protected final int baseX, baseY, baseZ;

    /** The cloud's cells by the box it was born with. */
    protected SmokeMaskBase(SmokeCloud cloud) {
        this.baseX = cloud.originX - SmokeGrid.OX;
        this.baseY = cloud.originY - cloud.grid.oy();
        this.baseZ = cloud.originZ - SmokeGrid.OZ;
    }

    @Override
    public final boolean closed(int x, int y, int z) {
        return closedAt(baseX + x, baseY + y, baseZ + z);
    }

    @Override
    public final boolean roofed(int x, int z) {
        return motionTop(baseX + x, baseZ + z) > baseY + SmokeGrid.SY;
    }

    /** Whether the world's block x, y, z is closed to smoke. */
    protected abstract boolean closedAt(int x, int y, int z);

    /** The height over the highest block at x, z that stops movement or holds a liquid (the client has it too). */
    protected abstract int motionTop(int x, int z);
}
