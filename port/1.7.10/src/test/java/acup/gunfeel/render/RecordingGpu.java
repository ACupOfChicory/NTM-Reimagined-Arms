package acup.gunfeel.render;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.joml.Matrix4fc;

import acup.gunfeel.host.render.Layouts;
import acup.gunfeel.host.render.MaterialSpec;
import acup.gunfeel.host.render.RecordingRenderPort.Vertex;

/** A card that draws nothing and keeps the bytes it was given. */
final class RecordingGpu implements Gpu {
    boolean record = true, instancing = true;
    final List<String> log = new ArrayList<>();
    final List<Vertex> drawn = new ArrayList<>();
    final Map<Integer, byte[]> stores = new HashMap<>(), params = new HashMap<>();
    int made, begun, ended;

    private static byte[] bytes(ByteBuffer data, int length) {
        if (data.position() != 0 || data.limit() < length) throw new AssertionError("position " + data.position() + ", limit " + data.limit());
        byte[] out = new byte[length];
        for (int i = 0; i < length; i++) out[i] = data.get(i);
        return out;
    }

    List<Vertex> read(int store, int layout, int first, int count) {
        ByteBuffer b = ByteBuffer.wrap(stores.get(store)).order(ByteOrder.nativeOrder());
        List<Vertex> out = new ArrayList<>();
        for (int i = first; i < first + count; i++) {
            int at = i * Vertices.STRIDE;
            int argb = (b.get(at + 23) & 255) << 24 | (b.get(at + 20) & 255) << 16 | (b.get(at + 21) & 255) << 8 | b.get(at + 22) & 255;
            out.add(new Vertex(layout, b.getInt(at), b.getInt(at + 4), b.getInt(at + 8), argb, b.getInt(at + 12), b.getInt(at + 16),
                    b.getShort(at + 28) & 0xFFFF | b.getShort(at + 30) << 16, b.get(at + 24), b.get(at + 25), b.get(at + 26)));
        }
        return out;
    }

    @Override
    public boolean ready(Instanced material) {
        return instancing;
    }

    @Override
    public int vertices(int store, ByteBuffer data, int bytes, boolean kept) {
        int s = store == 0 ? ++made : store;
        if (record) stores.put(s, bytes(data, bytes));
        return s;
    }

    @Override
    public void deleteVertices(int store) {
        stores.remove(store);
        log.add("delete " + store);
    }

    @Override
    public int params(int buffer, ByteBuffer data, int length) {
        int b = buffer == 0 ? ++made : buffer;
        if (record) params.put(b, bytes(data, length));
        return b;
    }

    @Override
    public void deleteParams(int buffer) {
        params.remove(buffer);
    }

    @Override
    public int paramsAlignment() {
        return 256;
    }

    @Override
    public int texture(int width, int height) {
        return ++made;
    }

    @Override
    public void texels(int texture, int x, int y, int width, int height, ByteBuffer data) {
    }

    @Override
    public void deleteTexture(int texture) {
    }

    @Override
    public void begin(Matrix4fc view) {
        if (begun != ended) throw new AssertionError("begun twice");
        begun++;
    }

    @Override
    public void draw(MaterialSpec m, int store, int first, int count, float x, float y, float z, float pull) {
        if (begun == ended) throw new AssertionError("drawn outside begin and end");
        if (!record) return;
        log.add(m.name() + " " + count + " at " + x + " " + y + " " + z + " pull " + pull);
        drawn.addAll(read(store, m.layout(), first, count));
    }

    @Override
    public void instanced(Instanced m, int mesh, int count, int buffer, int offset, int n) {
        if (begun == ended) throw new AssertionError("drawn outside begin and end");
        log.add(m.program() + " " + count + " x " + n + " from " + offset);
    }

    @Override
    public void end() {
        ended++;
    }
}
