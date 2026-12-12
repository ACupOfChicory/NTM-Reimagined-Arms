package acup.gunfeel.smoke.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import acup.gunfeel.Config;
import acup.gunfeel.host.Hook;
import acup.gunfeel.host.HookPoint;
import acup.gunfeel.host.render.Blend;
import acup.gunfeel.host.render.Intent;
import acup.gunfeel.host.render.Layouts;
import acup.gunfeel.host.render.MaterialSpec;
import acup.gunfeel.host.render.RenderSink;
import acup.gunfeel.host.render.VertexWriter;
import acup.gunfeel.render.RenderPort1710;
import acup.gunfeel.smoke.SmokeClouds;
import acup.gunfeel.smoke.SmokeGrid;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

/**
 * Client: the smoke drawn as slices (26.2: SmokeSlices), where the raymarch is not: with a shader pack in use, without
 * framebuffers or OpenGL 3.3, after the raymarch pass failed, or with {@code smokeQuality = slices}. A cloud is a stack
 * of translucent quads half a block apart across the axis nearest to the view, one quad a cell, its corners as opaque
 * as the smoke there; depth tested, so walls and mobs cut them, the far ones first. Over the glass and the water: on
 * 1.7.10 those write no depth, so smoke behind a pane is drawn over it. Rebuilt when the cloud steps or the axis
 * changes. The quads themselves are core's ({@link SmokeSliceMesh}); here the cloud's light and the camera.
 */
public final class SmokeSlices {
    private static final MaterialSpec MATERIAL = new MaterialSpec("debug_quads", "position_color", Layouts.COLOR, Blend.TRANSLUCENT, 0, true, false,
            0, 0, false, null, false, false);
    private static final Map<Integer, Built> BUILT = new HashMap<>();
    // this frame's, the far ones first, and the camera they are written from
    private static final List<Built> DRAW = new ArrayList<>();
    private static double camX, camY, camZ;
    private static int material, part, drawnLast;

    private SmokeSlices() {
    }

    // one cloud's quads: the corners relative to the cloud's cell (0, 0, 0), x, y, z each, and their colours (ARGB);
    // stamp: the grid's contentHash they were built from, age: the tick they were last found to still fit
    private record Built(SmokeClouds.Cloud cloud, int age, int axis, long stamp, float[] corners, int[] colours, int count) {
    }

    // the light the colours were built with is looked up again this often (ticks)
    private static final int RELIGHT = 100;

    static void init(RenderPort1710 port) {
        material = port.material(MATERIAL);
        part = port.part(SmokeSlices::write);
        port.drawer(Intent.OVER_GLASS, SmokeSlices::draw);
    }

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
    public static void draw(RenderSink out) {
        drawnLast = 0;
        SmokeClouds all = SmokeRender.slicesWanted() ? SmokeClient.current() : null;
        World level = Minecraft.getMinecraft().theWorld;
        if (all == null || all.isEmpty() || level == null) {
            if (!BUILT.isEmpty()) BUILT.clear();
            return;
        }
        long t0 = System.nanoTime();
        camX = out.frame().camX();
        camY = out.frame().camY();
        camZ = out.frame().camZ();
        Set<Integer> keep = new HashSet<>();
        EntityLivingBase viewer = Minecraft.getMinecraft().renderViewEntity;
        Vec3 look = viewer == null ? Vec3.createVectorHelper(0, 0, 1) : viewer.getLook(1F);
        int quads = 0;
        for (SmokeClouds.Cloud c : SmokeClient.nearest(all, camX, camY, camZ, level.getTotalWorldTime(), Config.smokeDistance, Config.smokeMaxClouds)) {
            keep.add(c.id);
            Built b = BUILT.get(c.id);
            int axis = SmokeSliceMesh.axis(c.grid, c.baseX(), c.baseY(), c.baseZ(), camX, camY, camZ, look.xCoord, look.yCoord, look.zCoord,
                    b == null ? -1 : b.axis);
            int age = c.grid.age();
            if (b == null || b.cloud != c || b.axis != axis || b.age / RELIGHT != age / RELIGHT) {
                b = build(level, c, axis);
                BUILT.put(c.id, b);
            } else if (b.age != age) {
                // a tick on: rebuilt only if a density changed (a cloud holding still for its 20 s costs nothing)
                long stamp = c.grid.contentHash();
                b = stamp == b.stamp ? new Built(c, age, b.axis, stamp, b.corners, b.colours, b.count) : build(level, c, axis);
                BUILT.put(c.id, b);
            }
            if (b.count == 0) continue;
            DRAW.add(0, b);
            quads += b.count;
        }
        BUILT.keySet().retainAll(keep);
        drawnLast = DRAW.size();
        try {
            if (quads > 0) out.queue(material, part, quads * 4);
        } finally {
            DRAW.clear();
        }
        SmokeStats.add(SmokeStats.SLICES, System.nanoTime() - t0);
    }

    private static void write(VertexWriter out) {
        for (Built b : DRAW) {
            SmokeClouds.Cloud c = b.cloud;
            float ox = (float) (c.baseX() - camX), oy = (float) (c.baseY() - camY), oz = (float) (c.baseZ() - camZ);
            float[] q = b.corners;
            int[] col = b.colours;
            // core lays the slices up the axis: from the far end, seen from beyond the stack's middle
            float cam = -(b.axis == 0 ? ox : b.axis == 1 ? oy : oz);
            boolean up = cam * 2F > q[b.axis] + q[(b.count * 4 - 1) * 3 + b.axis];
            for (int i = 0; i < b.count; i++) {
                int from = (up ? i : b.count - 1 - i) * 4;
                for (int v = from; v < from + 4; v++) out.color(ox + q[v * 3], oy + q[v * 3 + 1], oz + q[v * 3 + 2], col[v]);
            }
        }
    }

    private static Built build(World level, SmokeClouds.Cloud c, int axis) {
        SmokeGrid g = c.grid;
        int rgb = c.kind().rgb();
        float light = 0.10F + 0.90F * SmokeLight.brightness(level, c.originX, c.originY, c.originZ);
        int r = Math.round((rgb >> 16 & 255) * light), gr = Math.round((rgb >> 8 & 255) * light), bl = Math.round((rgb & 255) * light);
        SmokeSliceMesh.Mesh m = SmokeSliceMesh.build(g, axis, r << 16 | gr << 8 | bl);
        return new Built(c, g.age(), axis, g.contentHash(), m.corners(), m.colours(), m.count());
    }
}
