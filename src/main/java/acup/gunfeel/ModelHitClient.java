package acup.gunfeel;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Matrix4f;

// Пассивный съём уже рассчитанной позы: обычный ModelFeatureRenderer либо снимок Flywheel/Vanillate.
// Здесь никогда не создаётся render state, не вызывается setupAnim и не повторяется submit рендерера.
public final class ModelHitClient {
    private record Ready(LivingEntity entity, ModelPoseLayout layout, VanillatePose.Data pose,
            double x, double y, double z, float yaw, net.minecraft.world.phys.Vec3 origin,long frame) {}
    // кадры, проверка и отправка поз — в core (ModelHitClientBase); здесь съём позы и доступ к игре
    private static final ModelHitClientBase<LivingEntity> BASE = new ModelHitClientBase<>(ModelHits.INTERVAL, ModelHits.MAX_UPDATES,
            ModelHits.MAX_SYNC_AGE, ModelPosePayload.MAX_BOXES);
    static boolean currentFrame(LivingEntity entity) {
        return BASE.currentFrame(entity.getUUID(), READY.containsKey(entity.getUUID()));
    }
    public static void applied(LivingEntity entity) {
        BASE.applied(entity.getUUID());
    }
    private static final Map<UUID, Ready> READY = new ConcurrentHashMap<>();
    private static volatile boolean enabled = true;
    private static Level level;
    private static long nextCheck, nextDiagnostic;

    private ModelHitClient() {}

    public static boolean enabled() { return enabled; }
    public static void captureCost(long nanos) { BASE.captureCost(nanos); }

    // Вызывается с рабочих потоков. Снимок и его массивы неизменяемы; в очереди остаётся только последний.
    public static void offer(LivingEntity entity, ModelPoseLayout layout, VanillatePose.Data pose, double x, double y, double z, float yaw, net.minecraft.world.phys.Vec3 origin) {
        if (!enabled || READY.size() >= 512 && !READY.containsKey(entity.getUUID())) return;
        long serial=BASE.offered(entity.getUUID(),Wiring.checks().mobs());
        READY.put(entity.getUUID(), new Ready(entity, layout, pose, x, y, z, yaw,origin,serial));
        ModelHitLog.count("client", "flywheel_pose");
    }

    public static void frame() {
        BASE.frame();
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != level) { clear(); level = mc.level; }
        if (level == null || mc.player == null || mc.getConnection() == null) return;
        long now = GunClock.millis();
        if (MobBenchMetrics.ENABLED || now >= nextCheck) { enabled = ModelHits.enabled(); nextCheck = now + 1000; }
        if (!enabled) return;
    }

    // После подготовки и применения моделей текущего кадра, а не перед их обновлением.
    public static void finishFrame() {
        if(!enabled || level==null) return;
        long started = System.nanoTime();
        for (var entry : READY.entrySet()) if (READY.remove(entry.getKey(), entry.getValue())) {
            Ready ready = entry.getValue();
            LivingEntity entity = ready.entity();
            if (!eligible(entity)) continue;
            var pose = ready.pose();
            try {
                Matrix4f root = new Matrix4f().translation((float) ready.x(), (float) ready.y(), (float) ready.z()).mul(pose.root());
                List<ModelBox> boxes = ready.layout().boxes(root, pose.transforms(), pose.draw(), pose.texture());
                boolean published=publishAt(entity, ready.yaw(), boxes, "flywheel_snapshot",ready.origin());
                if(published && Wiring.checks().mobs()) BASE.published(entity.getUUID(),ready.frame());
            } catch(RuntimeException ex) {
                ModelHitLog.event("client","gpu_capture_failed",entity,() -> ex.toString());
            }
        }
        long capture=MobBenchMetrics.start();
        NtmMeshHits.flush();
        MobBenchMetrics.add(MobBenchMetrics.CAPTURE,capture);
        long network=MobBenchMetrics.start();
        BASE.sync(PORT, FlightTicks.CLIENT.now());
        MobBenchMetrics.add(MobBenchMetrics.SYNC,network);
        BASE.captureCost(System.nanoTime() - started);
    }

    //? if >=26 {
    // Обычная отрисовка: модель уже прошла setupAnim. Забираем только основную модель, без брони и слоёв.
    public static void rendered(ModelFeatureRenderer.Submit<?> submit) {
        try { renderedChecked(submit); }
        catch(RuntimeException ex) {
            NtmMeshHits.failed(submit);
            var target=submit.state() instanceof ModelHitState state?state.gunfeel$target():null;
            ModelHitLog.event("client","prepared_capture_failed",target,() -> ex.toString());
        }
    }

    private static void renderedChecked(ModelFeatureRenderer.Submit<?> submit) {
        if(NtmMeshHits.prepared(submit)) return;
        if (!enabled || !(submit.state() instanceof EntityRenderState state)
                || !(state instanceof ModelHitState info) || info.gunfeel$primary() != submit.model()
                || !(submit.model() instanceof EntityModel<?> model)) return;
        LivingEntity entity = info.gunfeel$target();
        if (entity == null || !eligible(entity)) return;
        long started = System.nanoTime(), geometry=MobBenchMetrics.start();
        PoseStack pose = new PoseStack();
        pose.last().set(submit.pose());
        var camera = Minecraft.getInstance().gameRenderer.mainCamera().position();
        var result = ModelPoseCapture.collect(model.root(), pose, camera.x - state.x, camera.y - state.y,
                camera.z - state.z, ModelBodyGeometry.parts(model,info.gunfeel$texture(),state));
        float yaw = ModelHits.takenYaw(entity, state instanceof LivingEntityRenderState living ? living.bodyRot
                : net.minecraft.util.Mth.rotLerp(state.partialTick, entity.yBodyRotO, entity.yBodyRot), state.partialTick);
        MobBenchMetrics.add(MobBenchMetrics.GEOMETRY,geometry);
        if (result.complete()) {
            if(Wiring.checks().mobs()) BASE.appliedNow(entity.getUUID());
            publishAt(entity, yaw, result.boxes(), "vanilla_prepared",new net.minecraft.world.phys.Vec3(state.x,state.y,state.z));
        }
        BASE.captureCost(System.nanoTime() - started);
    }
    //?}

    public static boolean eligible(LivingEntity entity) {
        var mc = Minecraft.getInstance();
        return entity.level() == level && entity.isAlive() && mc.player != null && !NtmApi.shapeless(entity)
                && entity.distanceToSqr(mc.player) <= ModelHits.RANGE * ModelHits.RANGE;
    }

    public static boolean publishAt(LivingEntity entity,float yaw,List<ModelBox> boxes,String source,net.minecraft.world.phys.Vec3 origin) {
        long started=MobBenchMetrics.start();
        try { return publishChecked(entity,yaw,boxes,source,origin); }
        catch(RuntimeException ex) {
            ModelHitLog.event("client","publish_failed",entity,() -> "source="+source+" "+ex);
            return false;
        }
        finally { MobBenchMetrics.add(MobBenchMetrics.PUBLISH,started); }
    }

    private static boolean publishChecked(LivingEntity entity,float yaw,List<ModelBox> boxes,String source,net.minecraft.world.phys.Vec3 origin) {
        if(MobBenchMetrics.ENABLED) MobBenchMetrics.published++;
        var kept=PlaneHitPolicy.filter(entity,AvatarHitPolicy.filter(entity,boxes));
        var at=entity.position();
        return BASE.publish(PORT,entity,yaw,kept,boxes.size(),source,origin.x,origin.y,origin.z,at.x,at.y,at.z,ModelHits.radius(entity),FlightTicks.CLIENT.now());
    }

    /** the game for ModelHitClientBase */
    private static final ModelHitClientBase.Port<LivingEntity> PORT = new ModelHitClientBase.Port<>() {
        @Override public UUID uuid(LivingEntity e) { return e.getUUID(); }
        @Override public boolean eligible(LivingEntity e) { return ModelHitClient.eligible(e); }
        @Override public boolean smoke() { return Wiring.checks().mobs(); }
        @Override public void put(LivingEntity e, float yaw, List<ModelBox> rendered) { ModelHits.put(level, e, yaw, rendered); }
        @Override public void captured(LivingEntity e, List<ModelBox> rendered, String source) {
            Wiring.checks().mobCaptured(e, e.yBodyRot, rendered, source);
            ModelHitLog.count("client", "local_pose");
        }
        @Override public void rejected(LivingEntity entity, String source, int cubes, List<ModelBox> filtered) {
            ModelHitLog.event("client", "capture_rejected", entity, () -> "source=" + source + " cubes=" + cubes
                    +" radius="+ModelHits.radius(entity)+" invalid="+filtered.stream().filter(b -> !b.valid(ModelHits.radius(entity))).findFirst());
        }
        @Override public void sendMesh(ModelMesh mesh) { ClientPacketDistributor.sendToServer(new ModelMeshPayload(mesh.id(), mesh.triangles())); }
        @Override public void sendPose(LivingEntity e, double ox, double oy, double oz, float yaw, List<ModelBox> boxes) {
            ClientPacketDistributor.sendToServer(new ModelPosePayload(e.getId(), e.getUUID(), ox, oy, oz, yaw, boxes));
        }
        @Override public void sent(LivingEntity e, String source, int cubes, long tick) {
            ModelHitLog.event("client", "sent", e, () -> "source=" + source + " cubes=" + cubes + " tick=" + tick);
        }
    };

    public static void diagnostics() {
        if (level == null) return;
        long now = System.currentTimeMillis();
        if (now < nextDiagnostic) return;
        nextDiagnostic = now + 5000;
        double[] cost = BASE.costs();
        org.slf4j.LoggerFactory.getLogger("ntm-gunfeel").info(
                "[modeldebug] client heartbeat enabled={} pending={} meshes_sent={} mesh_triangles_sent={} capture_ms/frame={} capture_peak_ms={} counters={} integrated_server={}",
                enabled, READY.size(), BASE.meshesSent(), BASE.meshTrianglesSent(), cost[0], cost[1],
                ModelHitLog.counts("client"), Minecraft.getInstance().getSingleplayerServer() == null ? "remote" : ModelHitLog.counts("server"));
    }

    public static void clear() {
        ModelHitDebug.beginFrame();
        ModelBodyGeometry.clear();
        HeadDebug.clear();
        SkinLayerGeometry.clear();
        if (level != null) ModelHits.clear(level);
        READY.clear(); BASE.clear(); ModelTextureMask.clear();
        NtmMeshHits.clear();
        level = null;
        nextCheck = 0;
    }
}
