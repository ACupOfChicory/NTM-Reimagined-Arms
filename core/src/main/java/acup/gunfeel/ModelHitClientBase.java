package acup.gunfeel;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * The client's model poses for hits (26.2's ModelHitClient, which takes them from the frame): a pose's cubes checked
 * and put where the mob is drawn, the frames counted, the poses sent to the server within a budget, the longest unsent
 * first. E is the version's mob; the game is reached through {@link Port}, passed in.
 */
public final class ModelHitClientBase<E> {
    /** the game for these poses */
    public interface Port<E> {
        UUID uuid(E e);

        /** the mob is still one whose poses count: alive, in this world, near the player */
        boolean eligible(E e);

        /** MobSmoke's frame counts are kept */
        boolean smoke();

        /** the pose for this client's own hits (ModelHits.put) */
        void put(E e, float yaw, List<ModelBox> rendered);

        /** the pose taken (MobSmoke.captured, ModelHitLog's count) */
        void captured(E e, List<ModelBox> rendered, String source);

        /** the pose refused: none left, too many cubes or one not valid */
        void rejected(E e, String source, int cubes, List<ModelBox> filtered);

        void sendMesh(ModelMesh mesh);

        /** the pose drawn at ({@code ox}, {@code oy}, {@code oz}) */
        void sendPose(E e, double ox, double oy, double oz, float yaw, List<ModelBox> boxes);

        /** the log of a pose sent */
        void sent(E e, String source, int cubes, long tick);
    }

    private record Sync<E>(E entity, float yaw, List<ModelBox> boxes, String source, long tick, double ox, double oy, double oz) {
    }

    private final int interval, maxUpdates, maxSyncAge, maxBoxes;
    private volatile long frame;
    private final AtomicLong poseSerial = new AtomicLong();
    private final Map<UUID, Long> appliedFrame = new ConcurrentHashMap<>(), publishedFrame = new ConcurrentHashMap<>();
    private final Map<UUID, Sync<E>> sync = new HashMap<>();
    private final Map<UUID, Long> sent = new HashMap<>();
    private final Set<Long> meshSent = new HashSet<>();
    private long meshTrianglesSent;
    private long sendPeriod = Long.MIN_VALUE;
    private int sendBudget;
    private long frameNanos, totalNanos, peakNanos, frames;

    /** ModelHits' INTERVAL, MAX_UPDATES, MAX_SYNC_AGE; ModelPosePayload's MAX_BOXES */
    public ModelHitClientBase(int interval, int maxUpdates, int maxSyncAge, int maxBoxes) {
        this.interval = interval;
        this.maxUpdates = maxUpdates;
        this.maxSyncAge = maxSyncAge;
        this.maxBoxes = maxBoxes;
    }

    // ---------------------------------------------------------------- frames

    /** the mob's pose applied is the one published this frame, none waiting ({@code pending}: one waits) */
    public boolean currentFrame(UUID id, boolean pending) {
        Long applied = appliedFrame.get(id);
        return applied != null && applied.equals(publishedFrame.get(id)) && !pending;
    }

    /** a pose applied and published this frame */
    public void applied(UUID id) {
        appliedFrame.put(id, frame);
        publishedFrame.put(id, frame);
    }

    /** a pose applied this frame (the drawn model's) */
    public void appliedNow(UUID id) {
        appliedFrame.put(id, frame);
    }

    /** a pose offered from a worker: its serial, applied under it with MobSmoke on */
    public long offered(UUID id, boolean smoke) {
        long serial = poseSerial.incrementAndGet();
        if (smoke) appliedFrame.put(id, serial);
        return serial;
    }

    /** an offered pose published under its serial */
    public void published(UUID id, long serial) {
        publishedFrame.put(id, serial);
    }

    public void captureCost(long nanos) {
        frameNanos += nanos;
    }

    /** a frame begins: the last one's capture cost counted */
    public void frame() {
        frame++;
        totalNanos += frameNanos;
        peakNanos = Math.max(peakNanos, frameNanos);
        frames++;
        frameNanos = 0;
    }

    // ---------------------------------------------------------------- a pose

    /**
     * A pose's cubes, the policies' left ({@code kept}; {@code cubes} before them), checked against the mob's reach
     * ({@code radius}) and taken: put where it is drawn ({@code ox oy oz}, the mob at {@code px py pz}) and kept to
     * send. false: refused. The numbers, not vectors: no new object a mob a frame (Vec3's subtract's arithmetic inline).
     */
    public boolean publish(Port<E> port, E entity, float yaw, List<ModelBox> kept, int cubes, String source, double ox, double oy, double oz,
            double px, double py, double pz, double radius, long gameTime) {
        var sentBoxes = new ModelBox[kept.size()];
        for (int i = 0; i < sentBoxes.length; i++) sentBoxes[i] = kept.get(i).sent();
        var filtered = List.of(sentBoxes);
        boolean invalid = false;
        for (int i = 0; i < filtered.size() && !invalid; i++) invalid = !filtered.get(i).valid(radius);
        if (filtered.isEmpty() || filtered.size() > maxBoxes || invalid) {
            port.rejected(entity, source, cubes, filtered);
            return false;
        }
        // Vec3.subtract: the negated amounts added
        double dx = ox + -px, dy = oy + -py, dz = oz + -pz;
        var rendered = dx * dx + dy * dy + dz * dz == 0 ? filtered : filtered.stream().map(b -> new ModelBox(b.part(), b.x() + dx, b.y() + dy,
                b.z() + dz, b.ux(), b.uy(), b.uz(), b.vx(), b.vy(), b.vz(), b.wx(), b.wy(), b.wz(), b.mesh())).toList();
        port.put(entity, yaw, rendered);
        UUID id = port.uuid(entity);
        if (port.smoke()) publishedFrame.put(id, frame);
        port.captured(entity, rendered, source);
        sync.put(id, new Sync<>(entity, yaw, List.copyOf(filtered), source, gameTime, ox, oy, oz));
        return true;
    }

    // ---------------------------------------------------------------- to the server

    /** the poses due, to the server: a budget each period, the longest unsent first */
    public void sync(Port<E> port, long tick) {
        if (tick / interval != sendPeriod) {
            sendPeriod = tick / interval;
            sendBudget = maxUpdates;
        }
        sync.entrySet().removeIf(e -> tick - e.getValue().tick() > maxSyncAge || !port.eligible(e.getValue().entity()));
        if (sendBudget <= 0) return;
        // in a crowd the ones longest unsent go first, not the first drawn
        var selected = sync.values().stream().filter(s -> tick - sent.getOrDefault(port.uuid(s.entity()), Long.MIN_VALUE / 2) >= interval)
                .sorted(Comparator.comparingLong(s -> sent.getOrDefault(port.uuid(s.entity()), Long.MIN_VALUE / 2)))
                .limit(sendBudget).toList();
        for (Sync<E> pose : selected) {
            E entity = pose.entity();
            for (ModelBox box : pose.boxes()) if (box.mesh() != 0 && meshSent.add(box.mesh())) {
                ModelMesh mesh = ModelMesh.get(box.mesh());
                port.sendMesh(mesh);
                meshTrianglesSent += mesh.triangleData().length / 9;
            }
            sendBudget--;
            sent.put(port.uuid(entity), tick);
            port.sendPose(entity, pose.ox(), pose.oy(), pose.oz(), pose.yaw(), pose.boxes());
            port.sent(entity, pose.source(), pose.boxes().size(), tick);
        }
        if (sent.size() > 512) sent.entrySet().removeIf(e -> tick - e.getValue() > 100);
    }

    // ---------------------------------------------------------------- the log, a new world

    public int meshesSent() {
        return meshSent.size();
    }

    public long meshTrianglesSent() {
        return meshTrianglesSent;
    }

    /** capture ms a frame on average since the last call, and its peak; the counts start over */
    public double[] costs() {
        double[] out = { frames == 0 ? 0 : totalNanos / (frames * 1_000_000.0), peakNanos / 1_000_000.0 };
        frames = totalNanos = peakNanos = 0;
        return out;
    }

    public void clear() {
        sent.clear();
        meshSent.clear();
        meshTrianglesSent = 0;
        sync.clear();
        appliedFrame.clear();
        publishedFrame.clear();
        sendPeriod = Long.MIN_VALUE;
    }
}
