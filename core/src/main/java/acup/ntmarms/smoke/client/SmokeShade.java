package acup.ntmarms.smoke.client;

/**
 * The light and the lighter and darker spots of a cloud drawn as slices, a cell at a time: smoke_march.fsh's colour
 * ({@code 0.10 + 0.90 * light}, {@code 0.88 + 0.24 * noise}) at the cells' middles, so that a cloud under a shader pack
 * looks as the volume does. The volume's noise drifts; this one holds still, as the slices are built anew only now and
 * then. Kept while the cloud is, asked for a cell once: a cloud is built from every new place it is looked at.
 */
public final class SmokeShade implements SmokeSliceMesh.Shade {
    /** How lit a cell is (its place in the grid), 0..1. */
    public interface Light {
        float at(int x, int y, int z);
    }

    // the grid with a cell more on each side, as the slices' corners go
    private static final int XZ = 27, H = 15;
    private static final double SCALE = 0.9;
    // smoke_density.glsl's PERIOD: the noise repeats every thousand blocks, and near them only
    private static final int PERIOD = 1000;

    private final Light light;
    private final int baseX, baseY, baseZ;
    private final float[] kept = new float[XZ * XZ * H];

    /** For the cloud whose cell (0, 0, 0) is at this block. */
    public SmokeShade(int baseX, int baseY, int baseZ, Light light) {
        this.baseX = Math.floorMod(baseX, PERIOD);
        this.baseY = Math.floorMod(baseY, PERIOD);
        this.baseZ = Math.floorMod(baseZ, PERIOD);
        this.light = light;
        java.util.Arrays.fill(kept, -1F);
    }

    @Override
    public float at(int x, int y, int z) {
        if (x < -1 || y < -1 || z < -1 || x > XZ - 2 || y > H - 2 || z > XZ - 2) return made(x, y, z);
        int i = ((y + 1) * XZ + z + 1) * XZ + x + 1;
        float s = kept[i];
        if (s < 0F) kept[i] = s = made(x, y, z);
        return s;
    }

    private float made(int x, int y, int z) {
        float noise = noise((baseX + x + 0.5) * SCALE, (baseY + y + 0.5) * SCALE, (baseZ + z + 0.5) * SCALE);
        return (0.10F + 0.90F * light.at(x, y, z)) * (0.88F + 0.24F * noise);
    }

    // smoke_density.glsl's valueNoise and hash
    static float noise(double x, double y, double z) {
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y), iz = (int) Math.floor(z);
        float fx = smooth((float) (x - ix)), fy = smooth((float) (y - iy)), fz = smooth((float) (z - iz));
        float low = mix(mix(hash(ix, iy, iz), hash(ix + 1, iy, iz), fx), mix(hash(ix, iy + 1, iz), hash(ix + 1, iy + 1, iz), fx), fy);
        float high = mix(mix(hash(ix, iy, iz + 1), hash(ix + 1, iy, iz + 1), fx), mix(hash(ix, iy + 1, iz + 1), hash(ix + 1, iy + 1, iz + 1), fx), fy);
        return mix(low, high, fz);
    }

    private static float smooth(float f) {
        return f * f * (3F - 2F * f);
    }

    private static float mix(float a, float b, float f) {
        return a + (b - a) * f;
    }

    private static float fract(float v) {
        return v - (float) Math.floor(v);
    }

    private static float hash(int ix, int iy, int iz) {
        float x = fract(Math.floorMod(ix, 900) * 0.1031F), y = fract(Math.floorMod(iy, 900) * 0.1030F), z = fract(Math.floorMod(iz, 900) * 0.0973F);
        float dot = x * (y + 33.33F) + y * (x + 33.33F) + z * (z + 33.33F);
        return fract((x + dot + y + dot) * (z + dot));
    }
}
