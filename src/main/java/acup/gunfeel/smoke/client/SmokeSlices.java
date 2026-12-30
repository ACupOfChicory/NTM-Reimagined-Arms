package acup.gunfeel.smoke.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import acup.gunfeel.host.Hook;
import acup.gunfeel.host.HookPoint;
import acup.gunfeel.smoke.SmokeClouds;
import acup.gunfeel.smoke.SmokeGrid;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
//? if >=26 {
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
//?} else {
/*import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
*///?}

/**
 * Client: the smoke drawn as slices (research, technique B), where the raymarch is not: with an Iris shader pack in use
 * (it draws into targets of its own), after the raymarch pass failed, or with {@code smokeQuality = slices}; and the
 * clouds past the raymarch's reach or number, which are all farther than those it draws, so they lie under it. A cloud is
 * a stack of translucent quads half a block apart across the axis nearest to the view, one quad a cell, its corners as
 * opaque as the smoke there. They go through the game's own translucent quads (depth tested, sorted far to near), so
 * walls and mobs cut them; with a shader pack on 26.2 through a layer of their own the pack knows ({@code
 * SmokePackSlices}). Rebuilt when the cloud
 * steps, the axis changes or the eye has moved: a cloud hides what is behind it as the raymarch's does from where it is
 * looked at. The quads themselves are core's ({@link SmokeSliceMesh}), their light and spots {@link SmokeShade}'s; here
 * the camera and the game's buffer.
 */
public final class SmokeSlices {
    private static final Map<Integer, Built> BUILT = new HashMap<>();
    private static int drawnLast;

    private SmokeSlices() {
    }

    // one cloud's quads: the corners relative to the cloud's cell (0, 0, 0), x, y, z each, their colours (ARGB) and the
    // shares of the kind's colour in them; shade: the cells' light and spots, looked up again with RELIGHT; stamp: the grid's contentHash they were built from, age: the tick they were last found to still fit, eye: where
    // they are looked at from
    private record Built(SmokeClouds.Cloud cloud, int age, int axis, long stamp, Vec3 eye, SmokeShade shade, float[] corners, int[] colours, float[] shades, int count, int[] cover) {
        // the eye has moved enough to see the slices at another angle: a thirtieth of the way to the cloud
        boolean seenElsewhere(Vec3 cam) {
            double far = Math.max(4, SmokeClient.distance(cloud, cam));
            return cam.distanceToSqr(eye) * 900 > far * far;
        }
    }

    // the light the colours were built with is looked up again this often (ticks)
    private static final int RELIGHT = 100;

    /** How many clouds were drawn as slices in the last frame. */
    public static int drawnLast() {
        return drawnLast;
    }

    /** Forgets the built slices (the player left the world). */
    public static void clear() {
        BUILT.clear();
        drawnLast = 0;
    }

    @Hook(HookPoint.SMOKE_DRAW)
    // 1.21.1: at AFTER_TRANSLUCENT_BLOCKS (SmokeClientSetup), drawn there and then; before it beforeWater
    //? if >=26 {
    public static void submit(SubmitCustomGeometryEvent e) {
    //?} else {
    /*public static void submit(RenderLevelStageEvent e) {
    *///?}
        long t0 = System.nanoTime();
        //? if >=26 {
        Vec3 cam = e.getLevelRenderState().cameraRenderState.pos;
        List<Built> draw = gather(cam);
        //?} else {
        /*Vec3 cam = e.getCamera().getPosition();
        boolean again = under != null;
        List<Built> draw = again ? under : gather(cam);
        under = null;
        *///?}
        if (!draw.isEmpty()) {
            // 1.21.1: the game's buffer drawn at once: the stage's pose is the identity, the positions from the camera
            //? if >=26 {
            if (SmokePackSlices.wanted()) {
                SmokePackSlices.frame();
                int[] inPicture = new int[draw.size()];
                for (int k = 0; k < inPicture.length; k++) inPicture[k] = SmokePackSlices.colour(draw.get(k).cloud.kind().rgb());
                e.getSubmitNodeCollector().submitCustomGeometry(e.getPoseStack(), SmokePackSlices.type(), (p, vc) -> {
                    for (int k = 0; k < inPicture.length; k++) {
                        Built b = draw.get(k);
                        float ox = (float) (b.cloud.baseX() - cam.x), oy = (float) (b.cloud.baseY() - cam.y), oz = (float) (b.cloud.baseZ() - cam.z);
                        float[] q = b.corners;
                        int[] col = b.colours;
                        for (int i = 0, n = b.count * 4; i < n; i++)
                            vc.addVertex(p, ox + q[i * 3], oy + q[i * 3 + 1], oz + q[i * 3 + 2]).setUv(SmokeRamp.u(col[i] >>> 24), SmokeRamp.v(inPicture[k], b.shades[i]));
                    }
                });
            } else {
                // improved transparency lays the items, the particles, the rain and the sky's clouds by the depths
                if (SmokeRender.chained() && covers(draw)) e.getSubmitNodeCollector().order(SmokeCoverLayer.ORDER)
                        .submitCustomGeometry(e.getPoseStack(), SmokeCoverLayer.type(), (p, vc) -> cover(draw, cam, p, vc));
                e.getSubmitNodeCollector().submitCustomGeometry(e.getPoseStack(), RenderTypes.debugQuads(), acup.gunfeel.RibbonPasses26.smokeTwice((p, vc) -> {
                    for (Built b : draw) {
                        float ox = (float) (b.cloud.baseX() - cam.x), oy = (float) (b.cloud.baseY() - cam.y), oz = (float) (b.cloud.baseZ() - cam.z);
                        float[] q = b.corners;
                        int[] col = b.colours;
                        for (int i = 0, n = b.count * 4; i < n; i++)
                            vc.addVertex(p, ox + q[i * 3], oy + q[i * 3 + 1], oz + q[i * 3 + 2]).setColor(col[i]);
                    }
                }));
            }
            //?} else {
            /*var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
            // the game's debugQuads writes its depth on 1.21.1: what is drawn after it was cut out along the thinnest edge
            boolean plain = SmokeRender.irisPack();
            var type = plain ? RenderTypes.debugQuads() : again ? acup.gunfeel.SlicePasses.over() : acup.gunfeel.HoleRender.ribbons();
            var p = e.getPoseStack().last();
            write(draw, cam, p, buffers.getBuffer(type));
            buffers.endBatch(type);
            if (!plain && covers(draw)) {
                cover(draw, cam, p, buffers.getBuffer(acup.gunfeel.HoleRender.smokeCover()));
                buffers.endBatch(acup.gunfeel.HoleRender.smokeCover());
            }
            *///?}
        }
        drawnLast = draw.size();
        SmokeStats.add(SmokeStats.SLICES, System.nanoTime() - t0);
    }

    //? if <26 {
    /*// what beforeWater drew in this frame; null: nothing
    private static List<Built> under;

    // 1.21.1, right before the water and the glass (MixinFireStage). These write their depth, and the smoke behind them,
    // drawn after them only, was not seen at all: it is drawn here first, and at AFTER_TRANSLUCENT_BLOCKS once more where
    // it is nearer than what was drawn since (SlicePasses)
    public static void beforeWater(Vec3 cam) {
        under = null;
        if (!acup.gunfeel.SlicePasses.on()) return;
        long t0 = System.nanoTime();
        List<Built> draw = gather(cam);
        if (!draw.isEmpty() && acup.gunfeel.SlicePasses.before()) {
            var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
            var type = acup.gunfeel.HoleRender.ribbons();
            write(draw, cam, new com.mojang.blaze3d.vertex.PoseStack().last(), buffers.getBuffer(type));
            buffers.endBatch(type);
            under = draw;
        }
        SmokeStats.add(SmokeStats.SLICES, System.nanoTime() - t0);
    }

    private static void write(List<Built> draw, Vec3 cam, com.mojang.blaze3d.vertex.PoseStack.Pose p, com.mojang.blaze3d.vertex.VertexConsumer vc) {
        for (Built b : draw) {
            float ox = (float) (b.cloud.baseX() - cam.x), oy = (float) (b.cloud.baseY() - cam.y), oz = (float) (b.cloud.baseZ() - cam.z);
            float[] q = b.corners;
            int[] col = b.colours;
            for (int i = 0, n = b.count * 4; i < n; i++)
                vc.addVertex(p, ox + q[i * 3], oy + q[i * 3 + 1], oz + q[i * 3 + 2]).setColor(col[i]);
        }
    }
    *///?}

    // the clouds to be drawn as slices in this frame, built anew where they have to be
    private static List<Built> gather(Vec3 cam) {
        SmokeClouds all = SmokeClient.current();
        boolean every = SmokeRender.slicesWanted();
        if (all == null || all.isEmpty() || !every && SmokeAtlas.slices().isEmpty()) {
            if (!BUILT.isEmpty()) BUILT.clear();
            return List.of();
        }
        var mc = Minecraft.getInstance();
        long time = mc.level == null ? 0 : mc.level.getGameTime();
        List<SmokeClouds.Cloud> near = every ? SmokeClient.drawn(all, cam, time, 0, 0).slices() : SmokeAtlas.slices();
        java.util.Set<Integer> keep = new java.util.HashSet<>();
        List<Built> draw = new ArrayList<>();
        Vec3 look = mc.player == null ? new Vec3(0, 0, 1) : mc.player.getViewVector(1F);
        for (SmokeClouds.Cloud c : near) {
            keep.add(c.id);
            Built b = BUILT.get(c.id);
            int axis = axis(c, cam, look, b == null ? -1 : b.axis);
            int age = c.grid.age();
            if (b == null || b.cloud != c || b.axis != axis || b.age / RELIGHT != age / RELIGHT) {
                b = build(c, axis, cam, b != null && b.cloud == c && b.age / RELIGHT == age / RELIGHT ? b.shade : null);
                BUILT.put(c.id, b);
            } else if (b.age != age) {
                // a tick on: rebuilt only if a density changed or it is seen from elsewhere (a cloud holding still for its
                // 20 s before a player standing still costs nothing)
                long stamp = c.grid.contentHash();
                b = stamp == b.stamp && !b.seenElsewhere(cam) ? new Built(c, age, b.axis, stamp, b.eye, b.shade, b.corners, b.colours, b.shades, b.count, b.cover) : build(c, axis, cam, b.shade);
                BUILT.put(c.id, b);
            }
            if (b.count > 0) draw.add(b);
        }
        BUILT.keySet().retainAll(keep);
        return draw;
    }

    // the axis (0 x, 1 y, 2 z) nearest to the view of the cloud ({@link SmokeSliceMesh#axis})
    private static int axis(SmokeClouds.Cloud c, Vec3 cam, Vec3 look, int had) {
        return SmokeSliceMesh.axis(c.grid, c.baseX(), c.baseY(), c.baseZ(), cam.x, cam.y, cam.z, look.x, look.y, look.z, had);
    }

    // lit cell by cell, as the volume (SmokeAtlas)
    private static Built build(SmokeClouds.Cloud c, int axis, Vec3 eye, SmokeShade had) {
        SmokeGrid g = c.grid;
        SmokeShade shade = had;
        if (shade == null) {
            var level = Minecraft.getInstance().level;
            BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
            shade = new SmokeShade(c.baseX(), c.baseY(), c.baseZ(), (x, y, z) -> SmokeLight.brightness(level, at.set(c.baseX() + x, c.baseY() + y, c.baseZ() + z)));
        }
        SmokeSliceMesh.Mesh m = SmokeSliceMesh.build(g, axis, c.kind().rgb(), shade, eye.x - c.baseX(), eye.y - c.baseY(), eye.z - c.baseZ());
        return new Built(c, g.age(), axis, g.contentHash(), eye, shade, m.corners(), m.colours(), m.shades(), m.count(),
                SmokeSliceCover.quads(m, axis, eye.x - c.baseX(), eye.y - c.baseY(), eye.z - c.baseZ()));
    }

    private static boolean covers(List<Built> draw) {
        for (Built b : draw) if (b.cover.length > 0) return true;
        return false;
    }

    // the quads that cover, for their depth alone
    private static void cover(List<Built> draw, Vec3 cam, com.mojang.blaze3d.vertex.PoseStack.Pose p, com.mojang.blaze3d.vertex.VertexConsumer vc) {
        for (Built b : draw) {
            float ox = (float) (b.cloud.baseX() - cam.x), oy = (float) (b.cloud.baseY() - cam.y), oz = (float) (b.cloud.baseZ() - cam.z);
            float[] q = b.corners;
            for (int k : b.cover)
                for (int i = k * 4; i < k * 4 + 4; i++) vc.addVertex(p, ox + q[i * 3], oy + q[i * 3 + 1], oz + q[i * 3 + 2]).setColor(0xFF000000);
        }
    }
}
