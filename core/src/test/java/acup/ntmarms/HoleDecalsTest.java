package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import acup.ntmarms.host.render.Blend;
import acup.ntmarms.host.render.CameraFrame;
import acup.ntmarms.host.render.Intent;
import acup.ntmarms.host.render.RecordingRenderPort;

// What HoleDecals asks of the render port, frame by frame: which holes go in which batch and group, where each is drawn
// in each way the frame is laid, and when a batch is written anew (render-step1.md §3). The vertices themselves are
// HoleDecalsBitTest's (26.2: against the drawing before the port).
class HoleDecalsTest {
    private static final int K = HoleDecals.KINDS;
    private static final long NOW = 100_000_000_000L, SECOND = 1_000_000_000L;
    private RecordingRenderPort port;
    private final Set<HoleDecal> under = new HashSet<>();
    private int drawn;
    private boolean cache, holes, batches = true, hides = true, stops, apart;
    private float life;

    @BeforeEach
    void setUp() {
        cache = Config.holeCache;
        holes = Config.bulletHoles;
        life = Config.holeLife;
        Config.holeCache = true;
        Config.bulletHoles = true;
        Config.holeLife = 30F;
        port = new RecordingRenderPort();
        HoleDecals.clear();
        init();
        port.camX = 0.5;
        port.camY = 0.5;
        port.camZ = -5;
        port.nanos = NOW;
    }

    private void init() {
        HoleDecals.init(port, new HoleDecals.Host() {
            @Override
            public boolean under(HoleDecal h) {
                return h.late && under.contains(h);
            }

            @Override
            public boolean batches() {
                return batches;
            }

            @Override
            public boolean glassHides() {
                return hides;
            }

            @Override
            public boolean underStops() {
                return stops;
            }

            @Override
            public boolean underApart() {
                return apart;
            }

            @Override
            public void batchDrawn() {
                drawn++;
            }

            @Override
            public boolean wantProbe() {
                return false;
            }

            @Override
            public void probe(Runnable reference, Runnable cached) {
            }
        });
    }

    @AfterEach
    void tearDown() {
        HoleDecals.clear();
        Config.holeCache = cache;
        Config.bulletHoles = holes;
        Config.holeLife = life;
    }

    // a flat hole on a north face (z = 0, seen from -z), its rect the whole block face
    private HoleDecal hole(int kind, boolean late, boolean cull, long born) {
        HoleDecal h = new HoleDecal(0.5, 0.5, 0, 2, -1, 0, born, 0, kind, 0.2F, new double[] {0, 1, 0, 1}, 0, 0, 0, 0, null, Double.NaN, late, cull,
                null, false, false, false, false, null);
        HoleDecals.HOLES.addLast(h);
        return h;
    }

    private int material(int kind, boolean late, boolean cull) {
        return port.material(HoleDecals.material(kind, late, cull));
    }

    private static int queuedPart(int group) {
        return group + 1;
    }

    private static int latePart(int group) {
        return 4 * K + 1 + group;
    }

    private List<String> frame(int translucency) {
        port.translucency = translucency;
        port.log.clear();
        // the frame's order on 26.2 (RenderPort26): the queue is filled first (SubmitCustomGeometryEvent, and over the glass
        // there under the chain), then the passes run: after the solid features, then over the glass (AfterWeather)
        boolean chain = translucency == CameraFrame.VANILLA_CHAIN;
        port.run(Intent.QUEUE);
        if (chain) port.run(Intent.OVER_GLASS);
        port.run(Intent.AFTER_OPAQUE);
        if (!chain) port.run(Intent.OVER_GLASS);
        return List.copyOf(port.log);
    }

    @Test
    void registersOnce() {
        assertEquals(6 * K, port.parts());
        assertEquals(4 * K, port.materials.size() - 1);
        for (int intent : new int[] {Intent.AFTER_OPAQUE, Intent.QUEUE, Intent.OVER_GLASS}) assertEquals(1, port.drawers(intent));
    }

    @Test
    void plainKeepsBatchesAndRewritesOnlyTheOpenOne() {
        hole(0, false, true, NOW - 10 * SECOND);
        HoleDecal glass = hole(1, true, true, NOW - 10 * SECOND);
        under.add(glass);
        // fading: sent each frame
        hole(0, false, true, NOW - 28 * SECOND);
        int early = material(0, false, true), late = material(1, true, true);
        String fading = "queue " + early + " " + queuedPart(2 * K) + " 0 -> 4";
        // the first frame: the fading one into the queue; the stone's batch (buffer 1) and the glass's (2, its backs 3:
        // none for a culled flat hole) written; the glass's backs drawn under the glass (none), its holes over it
        assertEquals(List.of(fading, "fill 1 64 -> 4", "drawAt " + early + " 1 0 4 0.5 0.5 0.0 1.0", "fill 2 64 -> 4", "fill 3 64 -> 0",
                "drawAt " + late + " 2 0 4 0.5 0.5 0.0 1.0"), frame(CameraFrame.PLAIN));
        assertEquals(2, drawn);
        // a frame more: nothing written anew
        assertEquals(List.of(fading, "drawAt " + early + " 1 0 4 0.5 0.5 0.0 1.0", "drawAt " + late + " 2 0 4 0.5 0.5 0.0 1.0"), frame(CameraFrame.PLAIN));
        // a hole more on stone: its open batch written anew, the glass's not
        hole(0, false, true, NOW);
        assertEquals(List.of(fading, "fill 1 128 -> 8", "drawAt " + early + " 1 0 8 0.5 0.5 0.0 1.0", "drawAt " + late + " 2 0 4 0.5 0.5 0.0 1.0"),
                frame(CameraFrame.PLAIN));
        // 18 s on: the first stone hole and the glass's fade, out of their batches (the glass's gone, its buffers freed;
        // the stone's written anew with the one left), the old fading one gone by age (Tracers expires them first). The
        // glass's drawn by the pass of its own over the glass, at the clock the frame reads there
        port.nanos = NOW + 18 * SECOND;
        HoleDecals.expire(port.nanos, HoleDecals.life());
        assertEquals(List.of("free 2", "free 3", fading, "fill 1 64 -> 4", "drawAt " + early + " 1 0 4 0.5 0.5 0.0 1.0",
                "queue " + late + " " + latePart(1 + K) + " 1024 -> 4"), frame(CameraFrame.PLAIN));
        assertEquals(1, HoleDecals.BATCHES.size());
    }

    // the glass writes no depth (1.7.10): over it only the fronts, or the back shows through it in its own full colour
    @Test
    void overGlassThatHidesNothingOnlyTheFronts() {
        hides = false;
        HoleDecal glass = hole(1, true, false, NOW - 10 * SECOND);
        under.add(glass);
        int late = material(1, true, true);
        assertEquals(List.of("fill 1 64 -> 8", "fill 2 64 -> 4", "drawAt " + late + " 2 0 4 0.5 0.5 0.0 1.0", "fill 3 64 -> 4",
                "drawAt " + late + " 3 0 4 0.5 0.5 0.0 1.0"), frame(CameraFrame.PLAIN));
        // on a glass that is not see-through terrain nothing is drawn early: both sides late, as ever
        HoleDecals.clear();
        hole(1, true, false, NOW - 10 * SECOND);
        assertEquals(1, frame(CameraFrame.PLAIN).stream().filter(l -> l.equals("drawAt " + late + " 4 0 8 0.5 0.5 0.0 1.0")).count());
        // fading, sent each frame: from in front late, from behind only the copy under the glass
        HoleDecals.clear();
        HoleDecal fading = hole(1, true, false, NOW - 28 * SECOND);
        under.add(fading);
        String over = "queue " + material(1, true, false) + " " + latePart(1) + " 1024 -> 4", beneath = "queue " + material(1, false, false) + " " + queuedPart(1) + " 0 -> 4";
        assertEquals(List.of(over), frame(CameraFrame.PLAIN));
        port.camZ = 5;
        assertEquals(List.of(beneath), frame(CameraFrame.PLAIN));
        hides = true;
        assertEquals(List.of(beneath, over), frame(CameraFrame.PLAIN));
    }

    // a version that draws the depth of the copies under the glass: theirs alone, laid as their colour was, whatever else
    // there is; and one that does not is asked for nothing of it
    @Test
    void theCopiesUnderTheGlassStopWhatIsBehindThem() {
        assertEquals(0, port.drawers(Intent.UNDER_GLASS));
        stops = true;
        hides = false;
        port = new RecordingRenderPort();
        init();
        port.camX = 0.5;
        port.camY = 0.5;
        port.camZ = 5;
        port.nanos = NOW;
        assertEquals(1, port.drawers(Intent.UNDER_GLASS));
        under.add(hole(1, true, false, NOW - 10 * SECOND));
        under.add(hole(1, true, false, NOW - 28 * SECOND));
        hole(1, true, false, NOW - 10 * SECOND);
        hole(0, false, false, NOW - 10 * SECOND);
        hole(0, false, false, NOW - 28 * SECOND);
        List<String> colours = frame(CameraFrame.PLAIN);
        String back = colours.stream().filter(l -> l.startsWith("drawAt " + material(1, true, true) + " ") && l.contains(" 0 4 ")).findFirst().orElseThrow();
        int made = port.materials.size();
        int kept = port.material(HoleDecals.stop(1, true)), sent = port.material(HoleDecals.stop(1, false));
        assertEquals(made, port.materials.size(), "its materials are made at once, not in the frame");
        port.log.clear();
        port.run(Intent.UNDER_GLASS);
        assertEquals(List.of(back.replace("drawAt " + material(1, true, true) + " ", "drawAt " + kept + " "),
                "queue " + sent + " " + (6 * K + 1 + 1) + " 0 -> 4"), port.log);
        // from in front there is no copy sent; the batch's backs are turned away and the card leaves them out
        port.camZ = -5;
        frame(CameraFrame.PLAIN);
        port.log.clear();
        port.run(Intent.UNDER_GLASS);
        assertEquals(List.of(back.replace("drawAt " + material(1, true, true) + " ", "drawAt " + kept + " ")), port.log);
        Config.bulletHoles = false;
        frame(CameraFrame.PLAIN);
        port.log.clear();
        port.run(Intent.UNDER_GLASS);
        assertEquals(List.of(), port.log);
    }

    // copies drawn apart: none with the other early holes, their colour and then their depth under the glass, where the
    // version cuts them; the late ones are whole, both sides of them
    @Test
    void theCopiesUnderTheGlassApart() {
        stops = true;
        port = new RecordingRenderPort();
        init();
        port.camX = 0.5;
        port.camY = 0.5;
        port.camZ = 5;
        port.nanos = NOW;
        under.add(hole(1, true, false, NOW - 10 * SECOND));
        under.add(hole(1, true, false, NOW - 28 * SECOND));
        hole(0, false, false, NOW - 10 * SECOND);
        List<String> together = new ArrayList<>(frame(CameraFrame.PLAIN));
        port.log.clear();
        port.run(Intent.UNDER_GLASS);
        List<String> depth = new ArrayList<>(port.log);
        assertEquals(2, depth.size(), depth.toString());
        apart = true;
        List<String> early = new ArrayList<>(frame(CameraFrame.PLAIN));
        port.log.clear();
        port.run(Intent.UNDER_GLASS);
        List<String> copies = new ArrayList<>(port.log);
        assertEquals(depth, copies.subList(2, 4), "the depth as before, after the colour");
        int kept = port.material(HoleDecals.material(1, false, true)), sent = port.material(HoleDecals.material(1, false, false));
        assertTrue(copies.get(0).startsWith("drawAt " + kept + " "), copies.toString());
        assertTrue(copies.get(1).startsWith("queue " + sent + " "), copies.toString());
        // what was with the others is there and nowhere else
        assertTrue(together.stream().anyMatch(l -> l.startsWith("drawAt " + kept + " ")) && together.stream().anyMatch(l -> l.startsWith("queue " + sent + " ")), together.toString());
        assertTrue(early.stream().noneMatch(l -> l.startsWith("drawAt " + kept + " ") || l.startsWith("queue " + sent + " ")), early.toString());
    }

    @Test
    void theStoppingDepthLiesWhereTheColourDoes() {
        for (boolean cull : new boolean[] {false, true}) {
            var colour = HoleDecals.material(3, true, cull);
            var depth = HoleDecals.stop(3, cull);
            assertEquals(Blend.DEPTH, depth.blend());
            assertTrue(depth.depthWrite() && depth.depthTest());
            assertEquals(HolePasses.STOPS, depth.alphaCutout());
            assertEquals(List.of(colour.program(), colour.layout(), colour.biasScale(), colour.biasConstant(), colour.cull(), colour.texture(), colour.lightmap()),
                    List.of(depth.program(), depth.layout(), depth.biasScale(), depth.biasConstant(), depth.cull(), depth.texture(), depth.lightmap()));
        }
    }

    @Test
    void aHoleOnGlassInTheView() {
        // looking down +z from (0.5, 0.5, -5)
        FrustumIntersection view = new FrustumIntersection(new Matrix4f().perspective(1.2F, 1.6F, 0.05F, 100F).lookAt(0, 0, 0, 0, 0, 1, 0, 1, 0));
        hole(0, false, true, NOW);
        assertFalse(HoleDecals.lateInView(view, 0.5, 0.5, -5), "on stone");
        hole(1, true, true, NOW);
        assertTrue(HoleDecals.lateInView(view, 0.5, 0.5, -5));
        assertFalse(HoleDecals.lateInView(view, 0.5, 0.5, 5), "behind the camera");
        assertFalse(HoleDecals.lateInView(view, 30, 0.5, -5), "beside the view");
        assertFalse(HoleDecals.underInView(view, 0.5, 0.5, -5), "no copy under the glass");
        Config.bulletHoles = false;
        assertFalse(HoleDecals.lateInView(view, 0.5, 0.5, -5));
    }

    // a shader pack turned on and off in the game: nothing from the card in between, and every hole still drawn
    @Test
    void withoutBatchesAllAreSentEachFrame() {
        hole(0, false, true, NOW - 10 * SECOND);
        hole(1, true, true, NOW - 10 * SECOND);
        int early = material(0, false, true), late = material(1, true, true);
        frame(CameraFrame.PLAIN);
        batches = false;
        List<String> sent = List.of("queue " + early + " " + queuedPart(2 * K) + " 0 -> 4", "queue " + late + " " + latePart(1 + K) + " 1024 -> 4");
        assertEquals(sent, frame(CameraFrame.PLAIN).stream().filter(l -> !l.startsWith("free")).toList());
        assertEquals(sent, frame(CameraFrame.PLAIN));
        assertEquals(0, HoleDecals.BATCHES.size());
        batches = true;
        assertEquals(2, frame(CameraFrame.PLAIN).stream().filter(l -> l.startsWith("drawAt")).count());
    }

    @Test
    void chainSendsTheLateOnesEachFrameWithTheirCopyUnderTheGlass() {
        HoleDecal glass = hole(1, true, true, NOW - 10 * SECOND);
        under.add(glass);
        int lateCull = material(1, true, true), earlyCull = material(1, false, true);
        // the camera in front: the late group only
        assertEquals(List.of("queue " + lateCull + " " + queuedPart(1 + 3 * K) + " 0 -> 4"), frame(CameraFrame.VANILLA_CHAIN));
        // behind it (through its block): its copy under the glass first, with the early ones
        port.camZ = 5;
        assertEquals(List.of("queue " + earlyCull + " " + queuedPart(1 + 2 * K) + " 0 -> 4", "queue " + lateCull + " " + queuedPart(1 + 3 * K) + " 0 -> 4"),
                frame(CameraFrame.VANILLA_CHAIN));
        assertEquals(0, HoleDecals.BATCHES.size());
    }

    @Test
    void groupsGoInTheirOrderAndTwoSidedOnesApart() {
        // kinds and culling mixed, made out of order: sent by group (kind, then culled after not), each in the order made
        hole(2, false, true, NOW - 29 * SECOND);
        hole(0, false, false, NOW - 29 * SECOND);
        hole(2, false, true, NOW - 29 * SECOND);
        hole(1, false, false, NOW - 29 * SECOND);
        assertEquals(List.of("queue " + material(0, false, false) + " " + queuedPart(0) + " 0 -> 4", "queue " + material(1, false, false) + " " + queuedPart(1) + " 0 -> 4",
                "queue " + material(2, false, true) + " " + queuedPart(2 + 2 * K) + " 0 -> 8"), frame(CameraFrame.OIT));
    }

    @Test
    void nothingWhenHolesAreOff() {
        hole(0, false, true, NOW - 10 * SECOND);
        frame(CameraFrame.PLAIN);
        // off: the batches emptied (their buffers freed) and nothing drawn
        Config.bulletHoles = false;
        assertEquals(List.of("free 1"), frame(CameraFrame.PLAIN));
    }
}
