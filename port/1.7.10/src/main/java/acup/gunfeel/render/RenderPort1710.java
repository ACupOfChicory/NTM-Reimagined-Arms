package acup.gunfeel.render;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;

import acup.gunfeel.GunClock;
import acup.gunfeel.host.render.CameraFrame;
import acup.gunfeel.host.render.Drawer;
import acup.gunfeel.host.render.Intent;
import acup.gunfeel.host.render.Layouts;
import acup.gunfeel.host.render.MaterialSpec;
import acup.gunfeel.host.render.ParamsWriter;
import acup.gunfeel.host.render.Part;
import acup.gunfeel.host.render.RenderPort;
import acup.gunfeel.host.render.RenderSink;
import acup.gunfeel.host.render.VertexWriter;

/**
 * The render port on 1.7.10: handles, the frame's queue and the order of the intents. No game and no GL here: the
 * frame's places call in from {@link RenderFrame1710}, what is drawn goes out through {@link Gpu}.
 * <p>
 * 1.7.10 draws a frame in one order (no transparency chain), so there are two places:
 * <pre>
 * OPAQUE  before the block cracks: the solid world and its mobs are drawn, particles, rain, water and glass are not
 *         QUEUE and AFTER_TERRAIN drawers fill the queue; AFTER_OPAQUE_SOLID; AFTER_OPAQUE; what was queued
 * LAST    after water, glass and the clouds, before a shader pack ends its frame
 *         what AFTER_TERRAIN queued; OVER_GLASS
 * </pre>
 * What a renderer of the game's queues while the mobs are drawn ({@link #submitAt}) is drawn with the rest at OPAQUE.
 * A queued part is written when it is drawn. A frame that did not reach a place drops what it had queued
 * ({@link #beginFrame}). The client's thread only.
 */
public final class RenderPort1710 implements RenderPort, RenderSink, CameraFrame {
    private static final int SUBMIT = 1, OPAQUE = 2, LAST = 3, LOCAL = 4;
    // the lists of what was queued
    private static final int NOW = 0, TERRAIN = 1;
    private static final int PARAMS = 1 << 24, TEXTURES = 1 << 25;

    private static final class Kept {
        int store, count, layout;
        boolean mesh;
    }

    private static final class Params {
        final String name;
        int buffer;
        boolean written, mapped;
        ByteBuffer staging;

        Params(String name) {
            this.name = name;
        }
    }

    private final Gpu gpu;
    private final List<MaterialSpec> materials = new ArrayList<>();
    private final List<Instanced> instanced = new ArrayList<>();
    private final Map<String, Instanced> instancedSources = new HashMap<>();
    private final List<Kept> buffers = new ArrayList<>();
    private final List<Part> parts = new ArrayList<>();
    private final Drawer[][] drawers = new Drawer[Intent.AFTER_TERRAIN + 1][0];
    private final List<Params> params = new ArrayList<>();
    private int[] textures = new int[4];
    private int textureCount, alignment;

    private final int[][] queuedMaterial = {new int[64], new int[64]}, queuedPart = {new int[64], new int[64]};
    private final int[] queued = new int[2];
    private final Vertices stream = new Vertices(), filling = new Vertices();
    private int streamStore;
    private final Writer partWriter = new Writer(stream);
    private final FillWriter fillWriter = new FillWriter(filling);
    private final MapWriter mapWriter = new MapWriter();

    // the place being drawn, the intent whose drawers run there, its frame; whether the card's state is taken
    private int place, drawing;
    private boolean taken;
    private Matrix4fc view;
    private double camX, camY, camZ;
    private long nanos, frame;
    private boolean shaderPack;

    RenderPort1710(Gpu gpu) {
        this.gpu = gpu;
        materials.add(null);
        instanced.add(null);
        buffers.add(null);
        parts.add(null);
    }

    // ---- the frame's places

    /** the world is about to be drawn: what the last frame left is dropped */
    void beginFrame(boolean pack) {
        frame++;
        shaderPack = pack;
        Arrays.fill(queued, 0);
        // a fill or a map its writer never finished (thrown out of): core's next one begins clean
        fillWriter.kept = null;
        fillWriter.to = null;
        mapWriter.abort();
    }

    /** the point {@code view} puts at 0 into {@code eye}, and {@code view} left laid from it; {@code inverse}: room */
    static void camera(Matrix4f view, Vector3f eye, Matrix4f inverse) {
        // (a whole inverse: nausea stretches the view)
        view.invertAffine(inverse).getTranslation(eye);
        view.translate(eye);
    }

    /** the frames drawn so far */
    public long frameNumber() {
        return frame;
    }

    void opaque(double x, double y, double z, long now, Matrix4fc worldView) {
        at(SUBMIT, x, y, z, now, null);
        try {
            run(Intent.QUEUE);
            run(Intent.AFTER_TERRAIN);
        } finally {
            leave();
        }
        at(OPAQUE, x, y, z, 0, worldView);
        try {
            run(Intent.AFTER_OPAQUE_SOLID);
            run(Intent.AFTER_OPAQUE);
            drawQueued(NOW);
        } finally {
            leave();
        }
    }

    void last(double x, double y, double z, Matrix4fc worldView) {
        at(LAST, x, y, z, 0, worldView);
        try {
            drawQueued(TERRAIN);
            run(Intent.OVER_GLASS);
        } finally {
            leave();
        }
    }

    /** a renderer of the game's own place (a bullet's): queued for {@code intent}, the camera at (x, y, z) */
    void submitAt(double x, double y, double z, long now, int intent, Drawer drawer) {
        at(SUBMIT, x, y, z, now, null);
        drawing = intent;
        try {
            drawer.draw(this);
        } finally {
            leave();
        }
    }

    /** drawn now with the matrices as they are: an item in the hand */
    public void submitLocal(Drawer drawer) {
        at(LOCAL, 0, 0, 0, 0, null);
        drawing = Intent.QUEUE;
        try {
            drawer.draw(this);
        } finally {
            leave();
        }
    }

    private void at(int where, double x, double y, double z, long now, Matrix4fc worldView) {
        if (place != 0) throw new IllegalStateException("a place of the frame within another");
        place = where;
        camX = x;
        camY = y;
        camZ = z;
        nanos = now;
        view = worldView;
    }

    private void leave() {
        place = drawing = 0;
        view = null;
        flush();
    }

    private void run(int intent) {
        drawing = intent;
        for (Drawer d : drawers[intent]) d.draw(this);
        drawing = 0;
    }

    // the card's state taken at a place's first draw, given back at its end (or at a flush)
    private void take() {
        if (taken) return;
        gpu.begin(view);
        taken = true;
    }

    @Override
    public void flush() {
        if (!taken) return;
        taken = false;
        gpu.end();
    }

    // ---- the tests' way in: one intent's drawers and a body at its place, its queue drained or kept

    void testAt(int intent, Consumer<RenderSink> body, boolean drain) {
        boolean queue = intent == Intent.QUEUE || intent == Intent.AFTER_TERRAIN;
        at(queue ? SUBMIT : intent == Intent.OVER_GLASS ? LAST : OPAQUE, 0, 0, 0, 0, null);
        try {
            run(intent);
            drawing = intent;
            body.accept(this);
        } finally {
            leave();
        }
        if (queue && drain) testDrain();
    }

    void testDrain() {
        at(LAST, 0, 0, 0, 0, null);
        try {
            drawQueued(NOW);
            drawQueued(TERRAIN);
        } finally {
            leave();
        }
    }

    // ---- RenderPort

    /** the program of core's instanced material of that name, before core asks for the material */
    public void instancedSource(String name, Instanced source) {
        instancedSources.put(name, source);
    }

    /**
     * A mesh the version made itself ({@link Layouts#MESH_ENTITY}), triangles laid as {@link Vertices} says,
     * {@code count} of them from the data's start: a kept buffer's handle.
     */
    public int keep(ByteBuffer data, int count) {
        Kept k = new Kept();
        k.layout = Layouts.MESH_ENTITY;
        k.mesh = true;
        k.count = count;
        data.clear();
        data.limit(count * Vertices.STRIDE);
        k.store = gpu.vertices(0, data, count * Vertices.STRIDE, true);
        buffers.add(k);
        return buffers.size() - 1;
    }

    // by its fields, not MaterialSpec.equals: a record's equals with floats is not to be leaned on under Java 8
    private static boolean same(MaterialSpec a, MaterialSpec b) {
        return a.name().equals(b.name()) && a.program().equals(b.program()) && a.layout() == b.layout() && a.blend() == b.blend()
                && Float.compare(a.alphaCutout(), b.alphaCutout()) == 0 && a.depthTest() == b.depthTest() && a.depthWrite() == b.depthWrite()
                && Float.compare(a.biasScale(), b.biasScale()) == 0 && Float.compare(a.biasConstant(), b.biasConstant()) == 0
                && a.cull() == b.cull() && java.util.Objects.equals(a.texture(), b.texture()) && a.lightmap() == b.lightmap()
                && a.overlay() == b.overlay();
    }

    /** {@link RenderPort#NONE} for an instanced material where the card cannot draw one: core then leaves it to NTM */
    @Override
    public int material(MaterialSpec spec) {
        for (int i = 1; i < materials.size(); i++) if (same(materials.get(i), spec)) return i;
        Instanced source = null;
        if (spec.layout() == Layouts.MESH_ENTITY) {
            source = instancedSources.get(spec.name());
            if (source == null) throw new IllegalArgumentException("no instanced program here for " + spec.name());
            if (!gpu.ready(source)) return NONE;
        } else layout(spec.layout());
        materials.add(spec);
        instanced.add(source);
        return materials.size() - 1;
    }

    private static void layout(int layout) {
        if (layout != Layouts.DECAL && layout != Layouts.COLOR && layout != Layouts.PARTICLE)
            throw new IllegalArgumentException("no such layout here: " + layout);
    }

    @Override
    public int buffer(int layout, int room) {
        layout(layout);
        Kept k = new Kept();
        k.layout = layout;
        buffers.add(k);
        return buffers.size() - 1;
    }

    private Kept kept(int buffer) {
        if (buffer <= 0 || buffer >= buffers.size()) throw new IllegalArgumentException("unknown buffer " + buffer);
        Kept k = buffers.get(buffer);
        if (k == null) throw new IllegalStateException("buffer " + buffer + " was freed");
        return k;
    }

    @Override
    public VertexWriter fill(int buffer, int room) {
        Kept k = kept(buffer);
        if (k.mesh) throw new IllegalArgumentException("buffer " + buffer + " is the version's mesh");
        if (fillWriter.kept != null) throw new IllegalStateException("buffer " + buffer + " filled while another is");
        filling.clear();
        filling.room(Math.max(0, room));
        fillWriter.start(k);
        return fillWriter;
    }

    @Override
    public void free(int handle) {
        if (handle >= TEXTURES) {
            int i = handle - TEXTURES;
            if (i >= textureCount || textures[i] == 0) return;
            gpu.deleteTexture(textures[i]);
            textures[i] = 0;
        } else if (handle >= PARAMS) {
            Params p = params(handle);
            if (p.buffer != 0) gpu.deleteParams(p.buffer);
            if (mapWriter.params == p) mapWriter.abort();
            p.buffer = 0;
            p.written = p.mapped = false;
            p.staging = null;
        } else {
            if (handle <= 0 || handle >= buffers.size()) return;
            Kept k = buffers.get(handle);
            if (k == null) return;
            if (k.store != 0) gpu.deleteVertices(k.store);
            buffers.set(handle, null);
        }
    }

    @Override
    public int part(Part part) {
        parts.add(part);
        return parts.size() - 1;
    }

    @Override
    public void drawer(int intent, Drawer drawer) {
        Drawer[] was = drawers[intent], now = Arrays.copyOf(was, was.length + 1);
        now[was.length] = drawer;
        drawers[intent] = now;
    }

    @Override
    public int params(String name) {
        params.add(new Params(name));
        return PARAMS + params.size() - 1;
    }

    private Params params(int handle) {
        int i = handle - PARAMS;
        if (i < 0 || i >= params.size()) throw new IllegalArgumentException("unknown params " + handle);
        return params.get(i);
    }

    @Override
    public int paramsAlignment() {
        if (alignment == 0) alignment = Math.max(1, gpu.paramsAlignment());
        return alignment;
    }

    @Override
    public ParamsWriter map(int handle, int length) {
        Params p = params(handle);
        if (p.written) throw new IllegalStateException("params " + p.name + " written by upload, then mapped");
        if (mapWriter.params != null) throw new IllegalStateException("params " + p.name + " mapped while " + mapWriter.params.name + " is");
        p.mapped = true;
        if (p.staging == null || p.staging.capacity() < length) p.staging = ByteBuffer.allocateDirect(length).order(ByteOrder.nativeOrder());
        mapWriter.start(p, length);
        return mapWriter;
    }

    /** the GL buffer a params buffer was last written into, to bind in a pass of the version's own (0: none yet) */
    public int paramsBuffer(int handle) {
        return params(handle).buffer;
    }

    @Override
    public void upload(int handle, ByteBuffer data, int length) {
        Params p = params(handle);
        if (p.mapped) throw new IllegalStateException("params " + p.name + " mapped, then uploaded");
        p.written = true;
        // 0..length whatever its position and limit are, and given back as they were
        int position = data.position(), limit = data.limit();
        data.clear();
        data.limit(length);
        try {
            p.buffer = gpu.params(p.buffer, data, length);
        } finally {
            data.clear();
            data.limit(limit);
            data.position(position);
        }
    }

    @Override
    public int texture(String name, int width, int height) {
        if (textureCount == textures.length) textures = Arrays.copyOf(textures, textureCount * 2);
        textures[textureCount++] = gpu.texture(width, height);
        return TEXTURES + textureCount - 1;
    }

    @Override
    public void texels(int texture, int x, int y, int width, int height, ByteBuffer data) {
        int id = textureName(texture);
        if (id == 0) throw new IllegalStateException("texture " + texture + " was freed");
        gpu.texels(id, x, y, width, height, data);
    }

    @Override
    public boolean live(int texture) {
        return textureName(texture) != 0;
    }

    /** a texture's GL name, to bind in a pass of the version's own (0: freed) */
    public int textureName(int texture) {
        int i = texture - TEXTURES;
        return i < 0 || i >= textureCount ? 0 : textures[i];
    }

    // ---- RenderSink

    @Override
    public CameraFrame frame() {
        return this;
    }

    private MaterialSpec spec(int material, int layout) {
        MaterialSpec m = materials.get(material);
        if (layout != 0 && m.layout() != layout) throw new IllegalArgumentException("a buffer of layout " + layout + " drawn as " + m.name());
        return m;
    }

    @Override
    public void drawAt(int material, int buffer, int first, int count, double ox, double oy, double oz, float pull) {
        if (place != OPAQUE && place != LAST) throw new IllegalStateException("drawAt only in a pass of the mod's own");
        Kept k = kept(buffer);
        if (count <= 0) return;
        if (first < 0 || first + count > k.count) throw new IndexOutOfBoundsException("elements " + first + " + " + count + " of " + k.count);
        MaterialSpec m = spec(material, k.layout);
        take();
        gpu.draw(m, k.store, first, count, (float) (ox - camX), (float) (oy - camY), (float) (oz - camZ), pull);
    }

    @Override
    public void queue(int material, int part, int room) {
        if (place == 0) throw new IllegalStateException("queue only at a place of the frame");
        if (place != SUBMIT) {
            stream.clear();
            stream.room(Math.max(0, room));
            write(material, part);
            send(material);
            return;
        }
        // under a pack OVER_GLASS has its own place as well: nothing is queued for it
        int list = drawing == Intent.AFTER_TERRAIN || drawing == Intent.OVER_GLASS ? TERRAIN : NOW, n = queued[list];
        if (n == queuedPart[list].length) {
            queuedPart[list] = Arrays.copyOf(queuedPart[list], n * 2);
            queuedMaterial[list] = Arrays.copyOf(queuedMaterial[list], n * 2);
        }
        queuedMaterial[list][n] = material;
        queuedPart[list][n] = part;
        queued[list] = n + 1;
    }

    // a list of what was queued, in its order: parts of one material one after another are one draw
    private void drawQueued(int list) {
        int n = queued[list];
        queued[list] = 0;
        int[] material = queuedMaterial[list], part = queuedPart[list];
        stream.clear();
        for (int i = 0; i < n; i++) {
            write(material[i], part[i]);
            if (i + 1 == n || material[i + 1] != material[i]) {
                send(material[i]);
                stream.clear();
            }
        }
    }

    private void write(int material, int part) {
        partWriter.layout = spec(material, 0).layout();
        partWriter.to = stream;
        try {
            parts.get(part).write(partWriter);
        } finally {
            partWriter.to = null;
        }
    }

    private void send(int material) {
        if (stream.count() == 0) return;
        take();
        streamStore = gpu.vertices(streamStore, stream.data(), stream.bytes(), false);
        gpu.draw(materials.get(material), streamStore, 0, stream.count(), 0F, 0F, 0F, 1F);
    }

    /** drawn at once: the state is the place's, there is nothing to gather (26.2 gathers for one render pass) */
    @Override
    public void drawInstanced(int material, int mesh, int paramsHandle, int offset, int n) {
        if (place != OPAQUE && place != LAST) throw new IllegalStateException("drawInstanced only in a pass of the mod's own");
        Instanced m = instanced.get(material);
        if (m == null) throw new IllegalArgumentException("not an instanced material: " + material);
        Kept k = kept(mesh);
        if (!k.mesh) throw new IllegalArgumentException("buffer " + mesh + " is not a mesh");
        int buffer = params(paramsHandle).buffer;
        if (buffer == 0) throw new IllegalStateException("params not written yet");
        if (n <= 0) return;
        take();
        gpu.instanced(m, k.store, k.count, buffer, offset, n);
    }

    // ---- CameraFrame

    @Override
    public double camX() {
        return camX;
    }

    @Override
    public double camY() {
        return camY;
    }

    @Override
    public double camZ() {
        return camZ;
    }

    @Override
    public long nanos() {
        return place == SUBMIT ? nanos : GunClock.nanos();
    }

    @Override
    public int translucency() {
        return shaderPack ? SHADER_PACK : PLAIN;
    }

    // ---- the writers

    private static class Writer implements VertexWriter {
        final Vertices vertices;
        // null: not being written
        Vertices to;
        int layout;

        Writer(Vertices vertices) {
            this.vertices = vertices;
        }

        private Vertices as(int wanted) {
            if (to == null) throw new IllegalStateException("writer after end");
            if (layout != wanted) throw new IllegalStateException("an element of layout " + wanted + " written into layout " + layout);
            return to;
        }

        @Override
        public void color(float x, float y, float z, int argb) {
            as(Layouts.COLOR).add(x, y, z, argb, 0F, 0F, 0, 0F, 1F, 0F);
        }

        @Override
        public void particle(float x, float y, float z, int argb, float u, float v, int light) {
            as(Layouts.PARTICLE).add(x, y, z, argb, u, v, light, 0F, 1F, 0F);
        }

        @Override
        public void decal(float x, float y, float z, int argb, float u, float v, int light, float nx, float ny, float nz) {
            as(Layouts.DECAL).add(x, y, z, Shade.lit(argb, nx, ny, nz), u, v, light, nx, ny, nz);
        }

        @Override
        public int done() {
            throw new IllegalStateException("a part is finished by the version");
        }
    }

    private final class FillWriter extends Writer {
        Kept kept;

        FillWriter(Vertices vertices) {
            super(vertices);
        }

        void start(Kept k) {
            kept = k;
            layout = k.layout;
            to = vertices;
        }

        @Override
        public int done() {
            if (to == null) throw new IllegalStateException("writer done twice");
            Kept k = kept;
            kept = null;
            to = null;
            int n = vertices.count();
            if (n == 0) return 0;
            k.store = gpu.vertices(k.store, vertices.data(), vertices.bytes(), true);
            k.count = n;
            return n;
        }
    }

    // std140: each element at a multiple of 16
    private final class MapWriter implements ParamsWriter {
        Params params;
        int length;

        void start(Params p, int size) {
            params = p;
            length = size;
            p.staging.clear();
        }

        private ByteBuffer at(int size) {
            if (params == null) throw new IllegalStateException("params written after done");
            ByteBuffer data = params.staging;
            int pos = data.position() + 15 & ~15;
            if ((long) pos + size > length) throw new IndexOutOfBoundsException("params element");
            data.position(pos);
            return data;
        }

        @Override
        public ParamsWriter vec4(float x, float y, float z, float w) {
            at(16).putFloat(x).putFloat(y).putFloat(z).putFloat(w);
            return this;
        }

        @Override
        public ParamsWriter mat4(Matrix4fc m) {
            ByteBuffer to = at(64);
            m.get(to);
            to.position(to.position() + 64);
            return this;
        }

        @Override
        public void done() {
            if (params == null) throw new IllegalStateException("params done twice");
            Params p = params;
            params = null;
            if (p.staging.position() != length) throw new IllegalStateException("params size differs from specification");
            p.staging.flip();
            p.buffer = gpu.params(p.buffer, p.staging, length);
        }

        @Override
        public void abort() {
            params = null;
        }
    }
}
