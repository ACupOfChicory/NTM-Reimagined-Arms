package acup.gunfeel;

import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;

/**
 * The client's model poses for hits (26.2's ModelHitClient): what ModelPoseCapture took as the mobs were drawn goes to
 * this client's own ModelHits and, at the frame's end, to the server within core's budget (ModelHitClientBase). A mob
 * is at its feet: EntityBody's y, as RendererLivingEntity draws the model from and as the server has it.
 */
public final class ModelHitClient {
    /** how far from the player a mob's pose counts; 26.2's ModelHits' numbers: an update each 2 ticks, 16 at once */
    static final double RANGE = 96;
    private static final int INTERVAL = 2, MAX_UPDATES = 16, MAX_SYNC_AGE = 5;

    private static final ModelHitClientBase<EntityLivingBase> BASE = new ModelHitClientBase<>(INTERVAL, MAX_UPDATES, MAX_SYNC_AGE,
            ModelPosePayload.MAX_BOXES);

    private static boolean enabled = true;
    private static @Nullable World level;
    private static long nextCheck, nextDiagnostic;

    private ModelHitClient() {
    }

    public static boolean enabled() {
        return enabled && level != null;
    }

    static void captureCost(long nanos) {
        BASE.captureCost(nanos);
    }

    /** once a frame, before the world is drawn */
    static void frame() {
        BASE.frame();
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld != level) {
            clear();
            level = mc.theWorld;
        }
        if (level == null || mc.thePlayer == null || mc.getNetHandler() == null) return;
        long now = GunClock.millis();
        if (now >= nextCheck) {
            enabled = ModelHits.enabled();
            nextCheck = now + 1000;
        }
    }

    /** the mobs of the frame are drawn and their poses taken */
    static void finishFrame() {
        if (!enabled()) return;
        long started = System.nanoTime();
        BASE.sync(PORT, level.getTotalWorldTime());
        BASE.captureCost(System.nanoTime() - started);
    }

    static boolean eligible(EntityLivingBase e) {
        EntityPlayer player = Minecraft.getMinecraft().thePlayer;
        return e.worldObj == level && e.isEntityAlive() && player != null && e.getDistanceSqToEntity(player) <= RANGE * RANGE;
    }

    /** a mob's boxes as drawn, the mob drawn at ox, oy, oz */
    static boolean publishAt(EntityLivingBase e, float yaw, List<ModelBox> boxes, String source, double ox, double oy, double oz) {
        try {
            var kept = PlaneHitPolicy.filter(e, AvatarHitPolicy.filter(e, boxes));
            return BASE.publish(PORT, e, yaw, kept, boxes.size(), source, ox, oy, oz, e.posX, EntityBody.of(e).y(), e.posZ, ModelHits.radius(e),
                    level.getTotalWorldTime());
        } catch (RuntimeException ex) {
            ModelHitLog.event("client", "publish_failed", e, () -> "source=" + source + " " + ex);
            return false;
        }
    }

    /** the game for ModelHitClientBase */
    private static final ModelHitClientBase.Port<EntityLivingBase> PORT = new ModelHitClientBase.Port<>() {
        @Override
        public UUID uuid(EntityLivingBase e) {
            return ModelHits.uuid(e);
        }

        @Override
        public boolean eligible(EntityLivingBase e) {
            return ModelHitClient.eligible(e);
        }

        @Override
        public boolean smoke() {
            return false;
        }

        @Override
        public void put(EntityLivingBase e, float yaw, List<ModelBox> rendered) {
            ModelHits.put(level, e, yaw, rendered);
        }

        @Override
        public void captured(EntityLivingBase e, List<ModelBox> rendered, String source) {
            ModelHitLog.count("client", "local_pose");
        }

        @Override
        public void rejected(EntityLivingBase e, String source, int cubes, List<ModelBox> filtered) {
            ModelHitLog.event("client", "capture_rejected", e, () -> "source=" + source + " cubes=" + cubes + " radius=" + ModelHits.radius(e)
                    + " invalid=" + filtered.stream().filter(b -> !b.valid(ModelHits.radius(e))).findFirst());
        }

        @Override
        public void sendMesh(ModelMesh mesh) {
            ModelMeshPayload.KIND.toServer(new ModelMeshPayload(mesh.id(), mesh.triangles()));
        }

        @Override
        public void sendPose(EntityLivingBase e, double ox, double oy, double oz, float yaw, List<ModelBox> boxes) {
            ModelPosePayload.KIND.toServer(new ModelPosePayload(e.getEntityId(), ModelHits.uuid(e), ox, oy, oz, yaw, boxes));
        }

        @Override
        public void sent(EntityLivingBase e, String source, int cubes, long tick) {
            ModelHitLog.event("client", "sent", e, () -> "source=" + source + " cubes=" + cubes + " tick=" + tick);
        }
    };

    static void diagnostics() {
        if (level == null) return;
        long now = System.currentTimeMillis();
        if (now < nextDiagnostic) return;
        nextDiagnostic = now + 5000;
        double[] cost = BASE.costs();
        GunFeel.LOGGER.info(
                "[modeldebug] client heartbeat enabled={} meshes_sent={} mesh_triangles_sent={} capture_ms/frame={} capture_peak_ms={} counters={} integrated_server={}",
                enabled, BASE.meshesSent(), BASE.meshTrianglesSent(), cost[0], cost[1], ModelHitLog.counts("client"),
                Minecraft.getMinecraft().getIntegratedServer() == null ? "remote" : ModelHitLog.counts("server"));
    }

    static void clear() {
        ModelHitDebug.clear();
        HeadDebug.clear();
        if (level != null) ModelHits.clear(level);
        BASE.clear();
        ModelPoseCapture.clear();
        ModelTextureMask.clear();
        level = null;
        nextCheck = 0;
    }
}
