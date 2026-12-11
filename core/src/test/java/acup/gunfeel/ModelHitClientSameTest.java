package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.Test;

/**
 * ModelHitClientBase with 26.2's ModelHitClient around it against the old ModelHitClient (fd26003: its frame counts,
 * publishChecked after the policies, sync; word for word but for the game's types) on random mobs, poses and frames:
 * every pose put, refused and sent, every mesh sent, in order and bit for bit, and each mob's frame state.
 */
class ModelHitClientSameTest {
    static final int RANGE_INTERVAL = 2, MAX_UPDATES = 16, MAX_SYNC_AGE = 5, MAX_BOXES = 128;

    static final class Mob {
        final UUID uuid;
        final int id;
        boolean eligible = true;
        double x, y, z;
        float yBodyRot;
        final double radius;

        Mob(UUID uuid, int id, double radius) {
            this.uuid = uuid;
            this.id = id;
            this.radius = radius;
        }

        UUID getUUID() {
            return uuid;
        }

        int getId() {
            return id;
        }
    }

    /** Vec3's subtract and lengthSqr, as 26.2 has them */
    record V3(double x, double y, double z) {
        V3 subtract(V3 v) {
            return new V3(x + -v.x, y + -v.y, z + -v.z);
        }

        double lengthSqr() {
            return x * x + y * y + z * z;
        }
    }

    static String boxes(List<ModelBox> l) {
        StringBuilder b = new StringBuilder();
        for (ModelBox m : l) {
            b.append(m.part()).append(m.mesh()).append(':');
            for (double d : m.numbers()) b.append(Long.toHexString(Double.doubleToRawLongBits(d))).append(',');
            b.append(';');
        }
        return b.toString();
    }

    static String rejected(String source, int cubes, double radius, List<ModelBox> filtered) {
        return "rejected source=" + source + " cubes=" + cubes + " radius=" + radius + " invalid="
                + filtered.stream().filter(b -> !b.valid(radius)).findFirst().map(b -> boxes(List.of(b)));
    }

    /** the old ModelHitClient's frames, publishChecked (after the policies) and sync */
    static final class Old {
        private record Sync(Mob entity, float yaw, List<ModelBox> boxes, String source, long tick, V3 origin) {}
        private volatile long frame;
        private final java.util.concurrent.atomic.AtomicLong POSE_SERIAL = new java.util.concurrent.atomic.AtomicLong();
        private final Map<UUID, Long> APPLIED_FRAME = new ConcurrentHashMap<>(), PUBLISHED_FRAME = new ConcurrentHashMap<>();
        private final Map<UUID, Sync> SYNC = new java.util.HashMap<>();
        private final Map<UUID, Long> SENT = new java.util.HashMap<>();
        private final java.util.Set<Long> MESH_SENT = new java.util.HashSet<>();
        private long meshTrianglesSent;
        private long sendPeriod = Long.MIN_VALUE;
        private int sendBudget;
        private long frameNanos, totalNanos, peakNanos, frames;
        final List<String> out = new ArrayList<>();
        boolean smoke;

        boolean currentFrame(Mob entity, boolean ready) {
            Long applied = APPLIED_FRAME.get(entity.getUUID());
            return applied != null && applied.equals(PUBLISHED_FRAME.get(entity.getUUID())) && !ready;
        }

        void applied(Mob entity) {
            APPLIED_FRAME.put(entity.getUUID(), frame);
            PUBLISHED_FRAME.put(entity.getUUID(), frame);
        }

        long offer(Mob entity) {
            long serial = POSE_SERIAL.incrementAndGet();
            if (smoke) APPLIED_FRAME.put(entity.getUUID(), serial);
            return serial;
        }

        void frame() {
            frame++;
            totalNanos += frameNanos;
            peakNanos = Math.max(peakNanos, frameNanos);
            frames++;
            frameNanos = 0;
        }

        boolean publishChecked(Mob entity, float yaw, List<ModelBox> boxes, List<ModelBox> kept, String source, V3 origin, long gameTime) {
            var sent = new ModelBox[kept.size()];
            for (int i = 0; i < sent.length; i++) sent[i] = kept.get(i).sent();
            var filtered = List.of(sent);
            double radius = entity.radius;
            boolean invalid = false;
            for (int i = 0; i < filtered.size() && !invalid; i++) invalid = !filtered.get(i).valid(radius);
            if (filtered.isEmpty() || filtered.size() > MAX_BOXES || invalid) {
                out.add(rejected(source, boxes.size(), entity.radius, filtered));
                return false;
            }
            var delta = origin.subtract(new V3(entity.x, entity.y, entity.z));
            var rendered = delta.lengthSqr() == 0 ? filtered : filtered.stream().map(b -> new ModelBox(b.part(), b.x() + delta.x, b.y() + delta.y, b.z() + delta.z,
                    b.ux(), b.uy(), b.uz(), b.vx(), b.vy(), b.vz(), b.wx(), b.wy(), b.wz(), b.mesh())).toList();
            out.add("put " + entity.id + " " + Float.floatToRawIntBits(yaw) + " " + boxes(rendered));
            if (smoke) PUBLISHED_FRAME.put(entity.getUUID(), frame);
            out.add("captured " + entity.id + " " + Float.floatToRawIntBits(entity.yBodyRot) + " " + source + " " + boxes(rendered));
            SYNC.put(entity.getUUID(), new Sync(entity, yaw, List.copyOf(filtered), source, gameTime, origin));
            return true;
        }

        void sync(long tick) {
            if (tick / RANGE_INTERVAL != sendPeriod) {
                sendPeriod = tick / RANGE_INTERVAL;
                sendBudget = MAX_UPDATES;
            }
            SYNC.entrySet().removeIf(e -> tick - e.getValue().tick() > MAX_SYNC_AGE || !e.getValue().entity().eligible);
            if (sendBudget <= 0) return;
            var selected = SYNC.values().stream().filter(s -> tick - SENT.getOrDefault(s.entity().getUUID(), Long.MIN_VALUE / 2) >= RANGE_INTERVAL)
                    .sorted(java.util.Comparator.comparingLong(s -> SENT.getOrDefault(s.entity().getUUID(), Long.MIN_VALUE / 2)))
                    .limit(sendBudget).toList();
            for (Sync pose : selected) {
                Mob entity = pose.entity();
                for (ModelBox box : pose.boxes()) if (box.mesh() != 0 && MESH_SENT.add(box.mesh())) {
                    ModelMesh mesh = ModelMesh.get(box.mesh());
                    out.add("mesh " + mesh.id() + " " + mesh.triangles().length);
                    meshTrianglesSent += mesh.triangleData().length / 9;
                }
                sendBudget--;
                SENT.put(entity.getUUID(), tick);
                out.add("pose " + entity.getId() + " " + Long.toHexString(Double.doubleToRawLongBits(pose.origin().x)) + " "
                        + Long.toHexString(Double.doubleToRawLongBits(pose.origin().y)) + " " + Long.toHexString(Double.doubleToRawLongBits(pose.origin().z)) + " "
                        + Float.floatToRawIntBits(pose.yaw()) + " " + boxes(pose.boxes()));
                out.add("sent " + entity.getId() + " source=" + pose.source() + " cubes=" + pose.boxes().size() + " tick=" + tick);
            }
            if (SENT.size() > 512) SENT.entrySet().removeIf(e -> tick - e.getValue() > 100);
        }

        double[] costs() {
            double[] c = { frames == 0 ? 0 : totalNanos / (frames * 1_000_000.0), peakNanos / 1_000_000.0 };
            frames = totalNanos = peakNanos = 0;
            return c;
        }

        void clear() {
            SENT.clear();
            MESH_SENT.clear();
            meshTrianglesSent = 0;
            SYNC.clear();
            APPLIED_FRAME.clear();
            PUBLISHED_FRAME.clear();
            sendPeriod = Long.MIN_VALUE;
        }
    }

    final List<String> out = new ArrayList<>();
    boolean smoke;

    /** 26.2's ModelHitClient.PORT on the fakes */
    final ModelHitClientBase.Port<Mob> port = new ModelHitClientBase.Port<>() {
        @Override public UUID uuid(Mob e) { return e.getUUID(); }
        @Override public boolean eligible(Mob e) { return e.eligible; }
        @Override public boolean smoke() { return smoke; }
        @Override public void put(Mob e, float yaw, List<ModelBox> rendered) { out.add("put " + e.id + " " + Float.floatToRawIntBits(yaw) + " " + boxes(rendered)); }
        @Override public void captured(Mob e, List<ModelBox> rendered, String source) {
            out.add("captured " + e.id + " " + Float.floatToRawIntBits(e.yBodyRot) + " " + source + " " + boxes(rendered));
        }
        @Override public void rejected(Mob e, String source, int cubes, List<ModelBox> filtered) { out.add(ModelHitClientSameTest.rejected(source, cubes, e.radius, filtered)); }
        @Override public void sendMesh(ModelMesh mesh) { out.add("mesh " + mesh.id() + " " + mesh.triangles().length); }
        @Override public void sendPose(Mob e, double ox, double oy, double oz, float yaw, List<ModelBox> boxes) {
            out.add("pose " + e.getId() + " " + Long.toHexString(Double.doubleToRawLongBits(ox)) + " "
                    + Long.toHexString(Double.doubleToRawLongBits(oy)) + " " + Long.toHexString(Double.doubleToRawLongBits(oz)) + " "
                    + Float.floatToRawIntBits(yaw) + " " + boxes(boxes));
        }
        @Override public void sent(Mob e, String source, int cubes, long tick) { out.add("sent " + e.getId() + " source=" + source + " cubes=" + cubes + " tick=" + tick); }
    };

    @Test
    void theSameAsTheOldOnRandomFrames() {
        long[] meshes = new long[3];
        for (int i = 0; i < meshes.length; i++) {
            float[] d = ModelMesh.CUBE.clone();
            for (int j = 0; j < d.length; j++) d[j] = d[j] * (0.5F + 0.1F * i);
            meshes[i] = ModelMesh.register(new ModelMesh(d)).id();
        }
        int puts = 0, poses = 0, refused = 0, meshSends = 0;
        for (int seed = 0; seed < 200; seed++) {
            String o = run(seed, meshes);
            puts += count(o, "\nput ");
            poses += count(o, "\npose ");
            refused += count(o, "\nrejected ");
            meshSends += count(o, "\nmesh ");
        }
        System.out.println("ModelHitClientSameTest: put " + puts + " sent " + poses + " refused " + refused + " meshes " + meshSends);
        assertTrue(puts > 0 && poses > 0 && refused > 0 && meshSends > 0);
    }

    static int count(String s, String what) {
        int n = 0;
        for (int i = s.indexOf(what); i >= 0; i = s.indexOf(what, i + 1)) n++;
        return n;
    }

    String run(long seed, long[] meshes) {
        Random r = new Random(seed);
        Old old = new Old();
        old.smoke = smoke;
        ModelHitClientBase<Mob> base = new ModelHitClientBase<>(RANGE_INTERVAL, MAX_UPDATES, MAX_SYNC_AGE, MAX_BOXES);
        out.clear();
        List<Mob> mobs = new ArrayList<>();
        int n = 2 + r.nextInt(r.nextInt(4) == 0 ? 40 : 8);
        for (int i = 0; i < n; i++) {
            Mob m = new Mob(new UUID(r.nextLong(), r.nextLong()), i + 1, 1 + r.nextDouble() * 3);
            m.x = r.nextGaussian() * 20;
            m.y = 64;
            m.z = r.nextGaussian() * 20;
            mobs.add(m);
        }
        Map<UUID, Boolean> ready = new java.util.HashMap<>();
        long tick = r.nextInt(1000);
        StringBuilder all = new StringBuilder();
        for (int i = 0; i < 1500; i++) {
            String at = "seed " + seed + " op " + i;
            Mob m = mobs.get(r.nextInt(mobs.size()));
            switch (r.nextInt(12)) {
                case 0, 1, 2, 3 -> { // a pose published: the policies' cubes
                    List<ModelBox> boxes = new ArrayList<>();
                    int k = r.nextInt(20) == 0 ? 130 : r.nextInt(10) == 0 ? 0 : 1 + r.nextInt(6);
                    for (int j = 0; j < k; j++) boxes.add(box(r, meshes));
                    List<ModelBox> kept = r.nextInt(5) == 0 && !boxes.isEmpty() ? boxes.subList(0, r.nextInt(boxes.size())) : boxes;
                    float yaw = r.nextFloat() * 360;
                    m.yBodyRot = r.nextFloat() * 360;
                    double ox = r.nextInt(3) == 0 ? m.x : m.x + r.nextGaussian() * 0.1, oy = m.y, oz = m.z;
                    String source = "src" + r.nextInt(3);
                    boolean a = old.publishChecked(m, yaw, boxes, kept, source, new V3(ox, oy, oz), tick);
                    boolean b = base.publish(port, m, yaw, kept, boxes.size(), source, ox, oy, oz, m.x, m.y, m.z, m.radius, tick);
                    assertEquals(a, b, at);
                }
                case 4 -> {
                    old.frame();
                    base.frame();
                }
                case 5 -> {
                    tick += r.nextInt(3);
                    old.sync(tick);
                    base.sync(port, tick);
                }
                case 6 -> { // a worker's pose offered, published or still waiting
                    long a = old.offer(m), b = base.offered(m.getUUID(), smoke);
                    assertEquals(a, b, at);
                    if (r.nextBoolean()) {
                        old.PUBLISHED_FRAME.put(m.getUUID(), a);
                        base.published(m.getUUID(), b);
                        ready.remove(m.getUUID());
                    } else ready.put(m.getUUID(), true);
                }
                case 7 -> {
                    if (r.nextBoolean()) {
                        old.applied(m);
                        base.applied(m.getUUID());
                    } else {
                        old.APPLIED_FRAME.put(m.getUUID(), old.frame);
                        base.appliedNow(m.getUUID());
                    }
                }
                case 8 -> {
                    m.eligible = r.nextInt(4) != 0;
                    if (r.nextInt(4) == 0) smoke = old.smoke = r.nextBoolean();
                }
                case 9 -> {
                    long nanos = r.nextInt(5_000_000);
                    old.frameNanos += nanos;
                    base.captureCost(nanos);
                    if (r.nextInt(8) == 0) {
                        double[] a = old.costs(), b = base.costs();
                        assertEquals(Double.doubleToRawLongBits(a[0]), Double.doubleToRawLongBits(b[0]), at);
                        assertEquals(Double.doubleToRawLongBits(a[1]), Double.doubleToRawLongBits(b[1]), at);
                    }
                }
                case 10 -> {
                    if (r.nextInt(30) == 0) {
                        old.clear();
                        base.clear();
                    } else m.x += r.nextGaussian();
                }
                default -> tick += 1 + r.nextInt(4);
            }
            for (Mob x : mobs) {
                boolean pending = ready.getOrDefault(x.getUUID(), false);
                assertEquals(old.currentFrame(x, pending), base.currentFrame(x.getUUID(), pending), at + " mob " + x.id);
            }
            assertEquals(old.MESH_SENT.size(), base.meshesSent(), at);
            assertEquals(old.meshTrianglesSent, base.meshTrianglesSent(), at);
            assertEquals(String.join("\n", old.out), String.join("\n", out), at);
            for (String s : out) all.append('\n').append(s);
            old.out.clear();
            out.clear();
        }
        return all.toString();
    }

    static ModelBox box(Random r, long[] meshes) {
        double s = 0.2 + r.nextDouble();
        double a = r.nextDouble() * Math.PI;
        double c = Math.cos(a) * s, d = Math.sin(a) * s;
        double x = r.nextGaussian() * 0.5, y = r.nextDouble() * 2, z = r.nextGaussian() * 0.5;
        if (r.nextInt(25) == 0) x = Double.NaN;
        if (r.nextInt(25) == 0) x = 9;
        long mesh = r.nextInt(3) == 0 ? meshes[r.nextInt(meshes.length)] : r.nextInt(40) == 0 ? 12345 : 0;
        String part = r.nextInt(40) == 0 ? "" : "part" + r.nextInt(4);
        return new ModelBox(part, x, y, z, c, 0, d, 0, s, 0, -d, 0, c, mesh);
    }
}
