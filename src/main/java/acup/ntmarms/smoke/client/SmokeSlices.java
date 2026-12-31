package acup.ntmarms.smoke.client;

import java.util.List;

import acup.ntmarms.host.Hook;
import acup.ntmarms.host.HookPoint;
import acup.ntmarms.smoke.SmokeClouds;
import acup.ntmarms.smoke.client.SmokeSliceSet.Built;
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
 * looked at ({@link SmokeSliceSet}). The quads themselves are core's ({@link SmokeSliceMesh}), their light and spots
 * {@link SmokeShade}'s; here the camera and the game's buffer.
 */
public final class SmokeSlices {
    private static final SmokeSliceSet BUILT = new SmokeSliceSet(new SmokeSliceSet.Light() {
        private final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();

        @Override
        public float at(int x, int y, int z) {
            return SmokeLight.brightness(Minecraft.getInstance().level, at.set(x, y, z));
        }
    });
    private static int drawnLast;

    private SmokeSlices() {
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
                for (int k = 0; k < inPicture.length; k++) inPicture[k] = SmokePackSlices.colour(draw.get(k).cloud().kind().rgb());
                e.getSubmitNodeCollector().submitCustomGeometry(e.getPoseStack(), SmokePackSlices.type(), (p, vc) -> {
                    for (int k = 0; k < inPicture.length; k++) {
                        Built b = draw.get(k);
                        float ox = (float) (b.cloud().baseX() - cam.x), oy = (float) (b.cloud().baseY() - cam.y), oz = (float) (b.cloud().baseZ() - cam.z);
                        float[] q = b.mesh().corners();
                        int[] col = b.mesh().colours();
                        for (int i = 0, n = b.mesh().count() * 4; i < n; i++)
                            vc.addVertex(p, ox + q[i * 3], oy + q[i * 3 + 1], oz + q[i * 3 + 2]).setUv(SmokeRamp.u(col[i] >>> 24), SmokeRamp.v(inPicture[k], b.mesh().shades()[i]));
                    }
                });
            } else {
                // improved transparency lays the items, the particles, the rain and the sky's clouds by the depths
                if (SmokeRender.chained() && covers(draw)) e.getSubmitNodeCollector().order(SmokeCoverLayer.ORDER)
                        .submitCustomGeometry(e.getPoseStack(), SmokeCoverLayer.type(), (p, vc) -> cover(draw, cam, p, vc));
                e.getSubmitNodeCollector().submitCustomGeometry(e.getPoseStack(), RenderTypes.debugQuads(), acup.ntmarms.RibbonPasses26.smokeTwice((p, vc) -> {
                    for (Built b : draw) {
                        float ox = (float) (b.cloud().baseX() - cam.x), oy = (float) (b.cloud().baseY() - cam.y), oz = (float) (b.cloud().baseZ() - cam.z);
                        float[] q = b.mesh().corners();
                        int[] col = b.mesh().colours();
                        for (int i = 0, n = b.mesh().count() * 4; i < n; i++)
                            vc.addVertex(p, ox + q[i * 3], oy + q[i * 3 + 1], oz + q[i * 3 + 2]).setColor(col[i]);
                    }
                }));
            }
            //?} else {
            /*var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
            // the game's debugQuads writes its depth on 1.21.1: what is drawn after it was cut out along the thinnest edge
            boolean plain = SmokeRender.irisPack();
            var type = plain ? RenderTypes.debugQuads() : again ? acup.ntmarms.SlicePasses.over() : acup.ntmarms.HoleRender.ribbons();
            var p = e.getPoseStack().last();
            write(draw, cam, p, buffers.getBuffer(type));
            buffers.endBatch(type);
            if (!plain && covers(draw)) {
                cover(draw, cam, p, buffers.getBuffer(acup.ntmarms.HoleRender.smokeCover()));
                buffers.endBatch(acup.ntmarms.HoleRender.smokeCover());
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
        if (!acup.ntmarms.SlicePasses.on()) return;
        long t0 = System.nanoTime();
        List<Built> draw = gather(cam);
        if (!draw.isEmpty() && acup.ntmarms.SlicePasses.before()) {
            var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
            var type = acup.ntmarms.HoleRender.ribbons();
            write(draw, cam, new com.mojang.blaze3d.vertex.PoseStack().last(), buffers.getBuffer(type));
            buffers.endBatch(type);
            under = draw;
        }
        SmokeStats.add(SmokeStats.SLICES, System.nanoTime() - t0);
    }

    private static void write(List<Built> draw, Vec3 cam, com.mojang.blaze3d.vertex.PoseStack.Pose p, com.mojang.blaze3d.vertex.VertexConsumer vc) {
        for (Built b : draw) {
            float ox = (float) (b.cloud().baseX() - cam.x), oy = (float) (b.cloud().baseY() - cam.y), oz = (float) (b.cloud().baseZ() - cam.z);
            float[] q = b.mesh().corners();
            int[] col = b.mesh().colours();
            for (int i = 0, n = b.mesh().count() * 4; i < n; i++)
                vc.addVertex(p, ox + q[i * 3], oy + q[i * 3 + 1], oz + q[i * 3 + 2]).setColor(col[i]);
        }
    }
    *///?}

    // the clouds to be drawn as slices in this frame, built anew where they have to be
    private static List<Built> gather(Vec3 cam) {
        SmokeClouds all = SmokeClient.current();
        boolean every = SmokeRender.slicesWanted();
        if (all == null || all.isEmpty() || !every && SmokeAtlas.slices().isEmpty()) {
            BUILT.clear();
            return List.of();
        }
        var mc = Minecraft.getInstance();
        long time = mc.level == null ? 0 : mc.level.getGameTime();
        List<SmokeClouds.Cloud> near = every ? SmokeClient.drawn(all, cam, time, 0, 0).slices() : SmokeAtlas.slices();
        Vec3 look = mc.player == null ? new Vec3(0, 0, 1) : mc.player.getViewVector(1F);
        return BUILT.gather(near, cam.x, cam.y, cam.z, look.x, look.y, look.z);
    }

    private static boolean covers(List<Built> draw) {
        for (Built b : draw) if (b.cover().length > 0) return true;
        return false;
    }

    // the quads that cover, for their depth alone
    private static void cover(List<Built> draw, Vec3 cam, com.mojang.blaze3d.vertex.PoseStack.Pose p, com.mojang.blaze3d.vertex.VertexConsumer vc) {
        for (Built b : draw) {
            float ox = (float) (b.cloud().baseX() - cam.x), oy = (float) (b.cloud().baseY() - cam.y), oz = (float) (b.cloud().baseZ() - cam.z);
            float[] q = b.mesh().corners();
            for (int k : b.cover())
                for (int i = k * 4; i < k * 4 + 4; i++) vc.addVertex(p, ox + q[i * 3], oy + q[i * 3 + 1], oz + q[i * 3 + 2]).setColor(0xFF000000);
        }
    }
}
