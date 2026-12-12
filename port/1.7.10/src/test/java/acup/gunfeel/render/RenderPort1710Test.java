package acup.gunfeel.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.List;

import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

import acup.gunfeel.host.render.Blend;
import acup.gunfeel.host.render.CameraFrame;
import acup.gunfeel.host.render.Intent;
import acup.gunfeel.host.render.Layouts;
import acup.gunfeel.host.render.MaterialSpec;
import acup.gunfeel.host.render.RecordingRenderPort;
import acup.gunfeel.host.render.RenderPort;
import acup.gunfeel.host.render.RenderSink;
import acup.gunfeel.host.render.RenderSinkContract;

/** Core's contract held by 1.7.10's port, and the order of its own two places. */
class RenderPort1710Test extends RenderSinkContract {
    private final RecordingGpu gpu = new RecordingGpu();
    private boolean defer;

    @Override
    protected RenderPort port() {
        return new RenderPort1710(gpu);
    }

    @Override
    protected void at(RenderPort port, int intent, java.util.function.Consumer<RenderSink> body) {
        ((RenderPort1710) port).testAt(intent, body, !defer);
        assertEquals(gpu.begun, gpu.ended, "the card's state given back");
    }

    @Override
    protected byte[] uploaded(RenderPort port, int params, int length) {
        return Arrays.copyOf(gpu.params.get(((RenderPort1710) port).paramsBuffer(params)), length);
    }

    // meshes here are triangles only
    @Override
    protected int[] meshesOfTwoTopologies(RenderPort port) {
        return null;
    }

    // the contract draws decals with it
    @Override
    protected int instancedMaterial(RenderPort port) {
        return port.material(decal("contract"));
    }

    @Override
    protected void trace(RenderPort port, boolean enabled) {
        gpu.record = enabled;
    }

    @Override
    protected void defer(RenderPort port, boolean enabled) {
        defer = enabled;
    }

    @Override
    protected void drain(RenderPort port) {
        ((RenderPort1710) port).testDrain();
    }

    @Override
    protected List<RecordingRenderPort.Vertex> vertices(RenderPort port) {
        return gpu.drawn;
    }

    // the stores are numbered as they are made, the buffers of these tests too
    @Override
    protected List<RecordingRenderPort.Vertex> kept(RenderPort port, int buffer) {
        return gpu.read(buffer, 0, 0, gpu.stores.get(buffer).length / Vertices.STRIDE);
    }

    private static MaterialSpec decal(String name) {
        return new MaterialSpec(name, "p", Layouts.DECAL, Blend.TRANSLUCENT, 0.1F, true, false, 1, 10, true, "t", true, true);
    }

    private static MaterialSpec mesh() {
        return new MaterialSpec("mesh", "p", Layouts.MESH_ENTITY, Blend.OPAQUE, 0.1F, true, true, 0, 0, true, null, true, true);
    }

    private static int part(RenderPort p, float x) {
        return p.part(w -> w.decal(x, 0, 0, -1, 0, 0, 0, 0, 1, 0));
    }

    @Test
    void theFramesOrder() {
        RenderPort1710 p = (RenderPort1710) port();
        int m = p.material(decal("m")), b = p.buffer(Layouts.DECAL, 1);
        var w = p.fill(b, 1);
        w.decal(5, 0, 0, -1, 0, 0, 0, 0, 1, 0);
        w.done();
        int queued = part(p, 1), terrain = part(p, 2), glass = part(p, 3), bullet = part(p, 4), solid = part(p, 6);
        p.drawer(Intent.OVER_GLASS, s -> s.queue(m, glass, 1));
        p.drawer(Intent.AFTER_OPAQUE, s -> s.drawAt(m, b, 0, 1, 10, 0, 0, 1));
        p.drawer(Intent.AFTER_OPAQUE_SOLID, s -> s.queue(m, solid, 1));
        p.drawer(Intent.AFTER_TERRAIN, s -> s.queue(m, terrain, 1));
        p.drawer(Intent.QUEUE, s -> s.queue(m, queued, 1));
        p.beginFrame(false);
        p.submitAt(0, 0, 0, 0, Intent.QUEUE, s -> s.queue(m, bullet, 1));
        assertEquals(0, gpu.drawn.size());
        p.opaque(4, 0, 0, 7, new Matrix4f());
        assertEquals(List.of(6F, 5F, 4F, 1F), xs());
        assertEquals("m 1 at 6.0 0.0 0.0 pull 1.0", gpu.log.get(1), "the buffer's origin from the camera");
        p.last(4, 0, 0, new Matrix4f());
        assertEquals(List.of(6F, 5F, 4F, 1F, 2F, 3F), xs());
        assertEquals(gpu.begun, gpu.ended);
        assertEquals(2, gpu.begun, "the state taken once a place");
    }

    private List<Float> xs() {
        return gpu.drawn.stream().map(v -> Float.intBitsToFloat(v.x())).toList();
    }

    @Test
    void aFrameCutShortDropsItsQueue() {
        RenderPort1710 p = (RenderPort1710) port();
        int m = p.material(decal("m")), part = part(p, 1);
        p.beginFrame(false);
        p.submitAt(0, 0, 0, 0, Intent.QUEUE, s -> s.queue(m, part, 1));
        p.submitAt(0, 0, 0, 0, Intent.AFTER_TERRAIN, s -> s.queue(m, part, 1));
        p.beginFrame(false);
        p.opaque(0, 0, 0, 0, new Matrix4f());
        p.last(0, 0, 0, new Matrix4f());
        assertEquals(0, gpu.drawn.size());
        assertEquals(0, gpu.begun, "nothing drawn, no state taken");
    }

    @Test
    void aDrawerThatThrowsGivesTheStateAndThePlaceBack() {
        RenderPort1710 p = (RenderPort1710) port();
        int m = p.material(decal("m")), part = part(p, 1);
        boolean[] fail = {true};
        p.drawer(Intent.AFTER_OPAQUE, s -> {
            s.queue(m, part, 1);
            if (fail[0]) throw new IllegalArgumentException("a drawer's");
        });
        p.beginFrame(false);
        assertThrows(IllegalArgumentException.class, () -> p.opaque(0, 0, 0, 0, new Matrix4f()));
        assertEquals(gpu.begun, gpu.ended);
        fail[0] = false;
        p.beginFrame(false);
        p.opaque(0, 0, 0, 0, new Matrix4f());
        assertEquals(2, gpu.drawn.size());
    }

    @Test
    void aFillThrownOutOfIsForgottenByTheNextFrame() {
        RenderPort p = port();
        int b = p.buffer(Layouts.COLOR, 1);
        p.fill(b, 1).color(1, 2, 3, 4);
        ((RenderPort1710) p).beginFrame(false);
        var w = p.fill(b, 1);
        w.color(5, 6, 7, 8);
        assertEquals(1, w.done());
    }

    @Test
    void partsOfOneMaterialAreOneDraw() {
        RenderPort1710 p = (RenderPort1710) port();
        int a = p.material(decal("a")), b = p.material(decal("b")), part = part(p, 1);
        p.beginFrame(false);
        for (int m : new int[] {a, a, b, a}) p.submitAt(0, 0, 0, 0, Intent.QUEUE, s -> s.queue(m, part, 1));
        p.opaque(0, 0, 0, 0, new Matrix4f());
        assertEquals(List.of("a 2", "b 1", "a 1"), gpu.log.stream().map(l -> l.substring(0, 3)).toList());
    }

    @Test
    void anItemInTheHandIsDrawnAtOnce() {
        RenderPort1710 p = (RenderPort1710) port();
        int m = p.material(decal("m")), part = part(p, 1);
        p.submitLocal(s -> s.queue(m, part, 1));
        assertEquals(1, gpu.drawn.size());
    }

    @Test
    void instancedWhereTheCardCan() {
        RenderPort1710 p = (RenderPort1710) port();
        assertThrows(IllegalArgumentException.class, () -> p.material(mesh()), "no program given");
        p.instancedSource("mesh", new Instanced("casings", () -> 1, "Poses", 256));
        int m = p.material(mesh()), mesh = p.keep(ByteBuffer.allocateDirect(3 * Vertices.STRIDE), 3), params = p.params("poses");
        p.drawer(Intent.AFTER_OPAQUE_SOLID, s -> {
            s.upload(params, ByteBuffer.allocateDirect(512), 512);
            s.drawInstanced(m, mesh, params, 256, 7);
        });
        p.beginFrame(false);
        p.opaque(0, 0, 0, 0, new Matrix4f());
        assertEquals(List.of("casings 3 x 7 from 256"), gpu.log);
        gpu.instancing = false;
        RenderPort1710 old = (RenderPort1710) port();
        old.instancedSource("mesh", new Instanced("casings", () -> 1, "Poses", 256));
        assertEquals(RenderPort.NONE, old.material(mesh()));
    }

    @Test
    void materialsByTheirFields() {
        RenderPort p = port();
        assertEquals(p.material(decal(new String("m"))), p.material(decal("m")));
        assertNotEquals(p.material(decal("m")), p.material(decal("n")));
    }

    @Test
    void aBufferOfAnotherLayoutIsRefused() {
        RenderPort p = port();
        int b = p.buffer(Layouts.COLOR, 1), m = p.material(decal("m"));
        var w = p.fill(b, 1);
        assertThrows(IllegalStateException.class, () -> w.decal(0, 0, 0, 0, 0, 0, 0, 0, 1, 0));
        w.color(0, 0, 0, 0);
        w.done();
        assertThrows(IllegalArgumentException.class, () -> at(p, Intent.AFTER_OPAQUE, s -> s.drawAt(m, b, 0, 1, 0, 0, 0, 1)));
    }

    @Test
    void thePackIsTold() {
        RenderPort1710 p = (RenderPort1710) port();
        p.beginFrame(true);
        assertEquals(CameraFrame.SHADER_PACK, p.translucency());
        p.beginFrame(false);
        assertEquals(CameraFrame.PLAIN, p.translucency());
    }

    // vanilla's own numbers for a block's faces under the two lights (RenderHelper): up full, down 0.4
    @Test
    void theWorldsLightOnAFace() {
        assertEquals(1F, Shade.of(0, 1, 0));
        assertEquals(0.4F, Shade.of(0, -1, 0));
        assertEquals(Shade.of(1, 0, 0), Shade.of(-1, 0, 0), 1e-6F);
        assertEquals(Shade.of(0, 0, 1), Shade.of(0, 0, -1), 1e-6F);
        assertEquals(0.4F + 0.6F * 0.7F / 1.2369F, Shade.of(0, 0, 1), 1e-4F);
        assertEquals(0x80666666, Shade.lit(0x80FFFFFF, 0, -1, 0));
    }
}
