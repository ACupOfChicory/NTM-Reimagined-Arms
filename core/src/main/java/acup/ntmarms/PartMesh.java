package acup.ntmarms;

/**
 * A model's part as the graphics card keeps it, once for all its draws: what its vertices are before a draw moves them.
 * Quads. Besides the place, the texture point and the normal, each vertex has what a shader pack's vertex holds and is
 * worked out from its whole quad: the quad's own normal, its direction of growing u, and its middle on the texture.
 * They are of the unmoved quad: a draw turns them as it turns the quad (see {@link #facing}).
 */
public final class PartMesh {
    /** floats a vertex: place 3, texture 2, normal 3, the quad's normal 3, its tangent 4 (the last its side), its middle 2 */
    public static final int FLOATS = 17;
    /** floats a vertex of what is read: place 3, texture 2, normal 3 */
    public static final int SOURCE = 8;

    private PartMesh() {
    }

    /** whether these vertices are a part's: whole quads of them, all there */
    public static boolean fits(float[] src, int stride, int count) {
        return stride == SOURCE && count > 0 && count % 4 == 0 && (long) count * stride <= src.length;
    }

    /** the part's vertices, FLOATS each, from SOURCE each */
    public static float[] of(float[] src, int count) {
        float[] out = new float[count * FLOATS];
        float[] quad = new float[9];
        for (int q = 0; q < count; q += 4) {
            int s = q * SOURCE;
            quad(src, s, quad);
            for (int v = 0; v < 4; v++) {
                int o = (q + v) * FLOATS;
                System.arraycopy(src, s + v * SOURCE, out, o, SOURCE);
                System.arraycopy(quad, 0, out, o + SOURCE, 9);
            }
        }
        return out;
    }

    // normal (3), tangent (3) and its side, the middle on the texture (2); 0 where the quad has none
    private static void quad(float[] p, int a, float[] out) {
        int b = a + SOURCE, c = b + SOURCE, d = c + SOURCE;
        // across the diagonals: a quad of three points (its last one twice) has its triangle's
        float ax = p[c] - p[a], ay = p[c + 1] - p[a + 1], az = p[c + 2] - p[a + 2];
        float bx = p[d] - p[b], by = p[d + 1] - p[b + 1], bz = p[d + 2] - p[b + 2];
        float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx;
        float n = unit(nx, ny, nz);
        nx *= n;
        ny *= n;
        nz *= n;
        float ex = p[b] - p[a], ey = p[b + 1] - p[a + 1], ez = p[b + 2] - p[a + 2];
        float fx = p[c] - p[a], fy = p[c + 1] - p[a + 1], fz = p[c + 2] - p[a + 2];
        float u1 = p[b + 3] - p[a + 3], v1 = p[b + 4] - p[a + 4], u2 = p[c + 3] - p[a + 3], v2 = p[c + 4] - p[a + 4];
        float det = u1 * v2 - u2 * v1, f = det == 0F ? 1F : 1F / det;
        float tx = f * (v2 * ex - v1 * fx), ty = f * (v2 * ey - v1 * fy), tz = f * (v2 * ez - v1 * fz);
        float t = unit(tx, ty, tz);
        tx *= t;
        ty *= t;
        tz *= t;
        // the direction of growing v, on the side of normal and tangent or on the other
        float wx = f * (u1 * fx - u2 * ex), wy = f * (u1 * fy - u2 * ey), wz = f * (u1 * fz - u2 * ez);
        float side = wx * (ty * nz - tz * ny) + wy * (tz * nx - tx * nz) + wz * (tx * ny - ty * nx);
        out[0] = nx;
        out[1] = ny;
        out[2] = nz;
        out[3] = tx;
        out[4] = ty;
        out[5] = tz;
        out[6] = side < 0F ? -1F : 1F;
        out[7] = (p[a + 3] + p[b + 3] + p[c + 3] + p[d + 3]) / 4F;
        out[8] = (p[a + 4] + p[b + 4] + p[c + 4] + p[d + 4]) / 4F;
    }

    private static float unit(float x, float y, float z) {
        double l = (double) x * x + (double) y * y + (double) z * z;
        return l == 0 ? 0F : (float) (1 / Math.sqrt(l));
    }

    /**
     * What turns a quad's own normal when a matrix moves the quad: the normal the moved quad has, also where the matrix
     * mirrors or stretches (its length is the draw's to set). {@code m}: the matrix's upper three columns, {@code out}:
     * three rows of three from {@code at}.
     */
    public static void facing(float m00, float m01, float m02, float m10, float m11, float m12, float m20, float m21, float m22, float[] out, int at) {
        out[at] = m11 * m22 - m12 * m21;
        out[at + 1] = m02 * m21 - m01 * m22;
        out[at + 2] = m01 * m12 - m02 * m11;
        out[at + 3] = m12 * m20 - m10 * m22;
        out[at + 4] = m00 * m22 - m02 * m20;
        out[at + 5] = m02 * m10 - m00 * m12;
        out[at + 6] = m10 * m21 - m11 * m20;
        out[at + 7] = m01 * m20 - m00 * m21;
        out[at + 8] = m00 * m11 - m01 * m10;
    }
}
