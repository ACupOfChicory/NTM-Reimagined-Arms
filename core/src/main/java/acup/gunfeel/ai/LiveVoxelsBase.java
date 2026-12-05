package acup.gunfeel.ai;

/** The live world as {@link Voxel} bytes (what it is and why: 26.2's {@code LiveVoxels}); the last chunk kept, one not there too. */
public class LiveVoxelsBase implements VoxelRay.Source {
    public interface Staff {
        Object chunk(int x, int z);
        Object section(Object chunk, int y);
        boolean hasOnlyAir(Object section);
        int live(Object section, int x, int y, int z);
    }
    private static final int BELOW = Voxel.of(Voxel.SOLID, true, 3, false, false, false);
    private final Staff staff;
    private final int minY, maxY;
    private int lastX = Integer.MIN_VALUE, lastZ;
    private Object last;

    /** the version's class is its own {@link Staff}: one object a ray's source, as before */
    protected LiveVoxelsBase(int minY, int maxY) {
        this.minY = minY;
        this.maxY = maxY;
        this.staff = (Staff) this;
    }

    public LiveVoxelsBase(int minY, int maxY, Staff staff) {
        this.minY = minY;
        this.maxY = maxY;
        this.staff = staff;
    }

    @Override
    public int voxel(int x, int y, int z) {
        if (y < minY) return BELOW;
        if (y > maxY) return Voxel.AIR;
        int cx = x >> 4, cz = z >> 4;
        if (cx != lastX || cz != lastZ) {
            lastX = cx;
            lastZ = cz;
            last = staff.chunk(cx, cz);
        }
        if (last == null) return Voxel.UNKNOWN;
        Object s = staff.section(last, y);
        if (staff.hasOnlyAir(s)) return Voxel.AIR;
        return staff.live(s, x & 15, y & 15, z & 15);
    }
}
