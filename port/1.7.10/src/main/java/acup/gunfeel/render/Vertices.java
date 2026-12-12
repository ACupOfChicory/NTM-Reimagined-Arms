package acup.gunfeel.render;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Vertices in memory, laid as 1.7.10's Tessellator lays them: position (3 floats), uv (2 floats, at 12), colour (RGBA
 * bytes, 20), normal (3 bytes, 24), light (2 shorts, 28: block, sky; the packed light as it is). Grows as they come and
 * keeps its memory: a frame like the last one allocates nothing.
 */
final class Vertices {
    static final int STRIDE = 32, UV = 12, COLOR = 20, NORMAL = 24, LIGHT = 28;

    private ByteBuffer data = ByteBuffer.allocateDirect(64 * STRIDE).order(ByteOrder.nativeOrder());
    private int count;

    void clear() {
        count = 0;
    }

    int count() {
        return count;
    }

    int bytes() {
        return count * STRIDE;
    }

    /** the memory, position 0, limit at the last vertex */
    ByteBuffer data() {
        data.clear();
        data.limit(bytes());
        return data;
    }

    void room(int vertices) {
        long need = (long) (count + vertices) * STRIDE;
        if (need <= data.capacity()) return;
        if (need > Integer.MAX_VALUE - STRIDE) throw new IllegalStateException("too many vertices: " + (count + vertices));
        ByteBuffer more = ByteBuffer.allocateDirect((int) Math.min(Integer.MAX_VALUE - STRIDE + 1L, Math.max(need, data.capacity() * 2L)))
                .order(ByteOrder.nativeOrder());
        more.put(data());
        data = more;
        data.clear();
    }

    void add(float x, float y, float z, int argb, float u, float v, int light, float nx, float ny, float nz) {
        room(1);
        int at = count * STRIDE;
        data.limit(data.capacity());
        data.putFloat(at, x).putFloat(at + 4, y).putFloat(at + 8, z).putFloat(at + UV, u).putFloat(at + UV + 4, v);
        data.put(at + COLOR, (byte) (argb >> 16)).put(at + COLOR + 1, (byte) (argb >> 8)).put(at + COLOR + 2, (byte) argb)
                .put(at + COLOR + 3, (byte) (argb >>> 24));
        data.put(at + NORMAL, (byte) (nx * 127F)).put(at + NORMAL + 1, (byte) (ny * 127F)).put(at + NORMAL + 2, (byte) (nz * 127F))
                .put(at + NORMAL + 3, (byte) 0);
        data.putShort(at + LIGHT, (short) light).putShort(at + LIGHT + 2, (short) (light >>> 16));
        count++;
    }
}
