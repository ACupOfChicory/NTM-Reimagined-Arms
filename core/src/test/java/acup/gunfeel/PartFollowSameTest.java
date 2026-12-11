package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

// 26.2's Tracers.Follow as it was (main fd26003, word for word but the game's types: BlockPos and Vec3 records with
// their getX and distanceToSqr, the light a recorded read, Perf.moved a recorded call) against core's PartFollow as
// Tracers.Follow is on it now: frames of a part that stands, moves, gets cut and uncut, with the poses' map kept or new
// and the same pose object again: what place says, the hole's point, mesh and light, every light read and Perf call.
// (The hole bench's legacy and motion check are off in tests: HoleBenchMetrics reads them from system properties.)
class PartFollowSameTest {
    record Pos(int x, int y, int z) {
        int getX() { return x; }
        int getY() { return y; }
        int getZ() { return z; }
    }

    record Vec3(double x, double y, double z) {
        // net.minecraft.world.phys.Vec3.distanceToSqr
        double distanceToSqr(Vec3 vec) {
            double d = vec.x - this.x, e = vec.y - this.y, f = vec.z - this.z;
            return d * d + e * e + f * f;
        }
    }

    record Key(int n) {
    }

    record PartPose(Matrix4fc pose, float[][] planes) {
    }

    static final List<String> LOG = new ArrayList<>();

    static int lightAt(double x, double y, double z) {
        LOG.add("light " + x + " " + y + " " + z);
        return (int) (Math.floor(x) * 7 + Math.floor(y) * 3 + Math.floor(z)) & 0xF00F0;
    }

    static final class Old {
        final Pos be;
        final Key key;
        final float[] model;
        final Vector3f center;
        Vec3 pos;
        float[] mesh;
        int light;
        private Matrix4f placed;
        private float[][] cut;
        private Map<Key, PartPose> lastPoses;
        private PartPose lastFound;

        PartPose pose(Map<Key, PartPose> poses) {
            if (poses != lastPoses || HoleBenchMetrics.legacy()) {
                lastFound = poses.get(key);
                lastPoses = poses;
            }
            return lastFound;
        }

        Old(Pos be, Key key, Matrix4fc anchor, Vector3d world, float[] mesh, int light) {
            this.be = be;
            this.key = key;
            Vector3f c = new Vector3f((float) (world.x - be.getX()), (float) (world.y - be.getY()), (float) (world.z - be.getZ()));
            center = new Vector3f();
            model = PartHoleMesh.toPart(anchor, c, mesh, center);
            placed = new Matrix4f(anchor);
            pos = new Vec3(world.x, world.y, world.z);
            this.mesh = mesh;
            this.light = light;
        }

        private PartPose lastPose;

        boolean place(PartPose now) {
            if (!HoleBenchMetrics.legacy() && lastPose == now) {
                if (HoleBenchMetrics.CHECK_MOTION) {
                    HoleBenchMetrics.poseChecks++;
                    if (!now.pose().equals(placed) || !java.util.Arrays.deepEquals(now.planes(), cut))
                        HoleBenchMetrics.failure = "Позу следа нельзя было пропустить: изменилась матрица или срез";
                }
                return false;
            }
            lastPose = now;
            boolean samePose = now.pose().equals(placed), sameCut = java.util.Arrays.deepEquals(now.planes(), cut);
            if (samePose && sameCut) return false;
            if (HoleBenchMetrics.CHECK_MOTION) HoleBenchMetrics.poseUpdates++;
            LOG.add("moved " + be + " " + !samePose + " " + !sameCut + " " + PartHoleMesh.poseDiff(now.pose(), placed) + " " + PartHoleMesh.cutDiff(now.planes(), cut));
            placed = new Matrix4f(now.pose());
            cut = now.planes() == null ? null : PartHoleMesh.copy(now.planes());
            Vector3f c = new Vector3f(), n = new Vector3f();
            mesh = PartHoleMesh.place(placed, cut, center, model, c, n);
            Vec3 at = new Vec3(be.getX() + c.x, be.getY() + c.y, be.getZ() + c.z);
            if (at.distanceToSqr(pos) > 1e-4) light = lightAt(at.x + n.x * 0.05, at.y + n.y * 0.05, at.z + n.z * 0.05);
            pos = at;
            return true;
        }
    }

    static final class Now extends PartFollow<Object, Key, PartPose> {
        final Pos be;

        Now(Pos be, Key key, Matrix4fc anchor, Vector3d world, float[] mesh, int light) {
            super(be, be.getX(), be.getY(), be.getZ(), key, anchor, world.x, world.y, world.z, mesh, light);
            this.be = be;
        }

        @Override
        protected Matrix4fc matrix(PartPose pose) {
            return pose.pose();
        }

        @Override
        protected float[][] planes(PartPose pose) {
            return pose.planes();
        }

        @Override
        protected int light(Object level, double x, double y, double z) {
            return lightAt(x, y, z);
        }

        @Override
        protected void moved(boolean byPose, boolean byCut, float poseDiff, float cutDiff) {
            LOG.add("moved " + be + " " + byPose + " " + byCut + " " + poseDiff + " " + cutDiff);
        }
    }

    static Matrix4f pose(SplittableRandom r, Pos be) {
        return new Matrix4f().translate((float) (r.nextDouble() - 0.5), (float) r.nextDouble(), (float) (r.nextDouble() - 0.5))
                .rotateY((float) (r.nextDouble() * 6.3)).rotateX((float) (r.nextDouble() * 0.6 - 0.3));
    }

    // a hole's mesh as HoleMaker makes it: the normal, then polygons of (x, y, z, u, v, w) around its centre
    static float[] mesh(SplittableRandom r) {
        int polys = 1 + r.nextInt(3);
        List<Float> m = new ArrayList<>(List.of(0F, 0F, 1F));
        for (int p = 0; p < polys; p++) {
            int count = 3 + r.nextInt(3);
            m.add((float) count);
            for (int i = 0; i < count; i++) {
                double a = Math.PI * 2 * i / count;
                m.add((float) (Math.cos(a) * 0.1));
                m.add((float) (Math.sin(a) * 0.1));
                m.add((float) (r.nextDouble() * 0.01));
                m.add((float) r.nextDouble());
                m.add((float) r.nextDouble());
                m.add(1F);
            }
        }
        float[] out = new float[m.size()];
        for (int i = 0; i < out.length; i++) out[i] = m.get(i);
        return out;
    }

    static float[][] planes(SplittableRandom r) {
        return switch (r.nextInt(4)) {
            case 0 -> null;
            case 1 -> new float[][] {{1F, 0F, 0F, -0.02F}};
            case 2 -> new float[][] {{0F, 1F, 0F, (float) (r.nextDouble() * 0.4 - 0.2)}, {-1F, 0F, 0F, 0.3F}};
            default -> new float[][] {{1F, 0F, 0F, 5F}}; // all of it cut away
        };
    }

    static String state(Old o) {
        return o.pos.x + " " + o.pos.y + " " + o.pos.z + " " + java.util.Arrays.toString(o.mesh) + " " + o.light;
    }

    static String state(Now n) {
        return n.x() + " " + n.y() + " " + n.z() + " " + java.util.Arrays.toString(n.mesh()) + " " + n.light();
    }

    @Test
    void framesAsBefore() {
        SplittableRandom r = new SplittableRandom(263);
        int moved = 0, still = 0, skipped = 0, cutAway = 0;
        for (int run = 0; run < 300; run++) {
            Pos be = new Pos(r.nextInt(2000) - 1000, 60 + r.nextInt(10), r.nextInt(2000) - 1000);
            Key key = new Key(r.nextInt(4));
            Matrix4f anchor = pose(r, be);
            Vector3d world = new Vector3d(be.x + r.nextDouble(), be.y + r.nextDouble(), be.z + r.nextDouble());
            float[] mesh = mesh(r);
            int light = r.nextInt(0xF00F0);
            Old o = new Old(be, key, anchor, world, mesh.clone(), light);
            Now n = new Now(be, key, anchor, world, mesh.clone(), light);
            assertEquals(state(o), state(n), "run " + run);
            Map<Key, PartPose> poses = new HashMap<>();
            PartPose last = new PartPose(new Matrix4f(anchor), null);
            poses.put(key, last);
            for (int frame = 0; frame < 30; frame++) {
                String where = "run " + run + " frame " + frame;
                switch (r.nextInt(6)) {
                    case 0 -> { } // the same pose object, the same map
                    case 1 -> { // the same numbers in a new pose object and a new map
                        poses = new HashMap<>(poses);
                        last = new PartPose(new Matrix4f(last.pose()), last.planes() == null ? null : PartHoleMesh.copy(last.planes()));
                        poses.put(key, last);
                    }
                    case 2, 3 -> { // the part moved
                        poses = new HashMap<>(poses);
                        last = new PartPose(pose(r, be), last.planes());
                        poses.put(key, last);
                    }
                    case 4 -> { // cut otherwise
                        poses = new HashMap<>(poses);
                        last = new PartPose(last.pose(), planes(r));
                        poses.put(key, last);
                    }
                    default -> { // the map of another frame, without this part or with it
                        poses = new HashMap<>(poses);
                        if (r.nextInt(3) == 0) poses.remove(key);
                    }
                }
                LOG.clear();
                PartPose po = o.pose(poses);
                List<String> oldLog = new ArrayList<>(LOG);
                LOG.clear();
                PartPose pn = n.pose(poses);
                assertEquals(po, pn, where);
                assertEquals(oldLog, LOG, where);
                if (po == null) continue;
                LOG.clear();
                boolean om = o.place(po);
                oldLog = new ArrayList<>(LOG);
                LOG.clear();
                boolean nm = n.place(null, pn);
                assertEquals(om, nm, where);
                assertEquals(oldLog, LOG, where);
                assertEquals(state(o), state(n), where);
                if (om) moved++;
                else if (oldLog.isEmpty()) skipped++;
                else still++;
                if (om && o.mesh == null) cutAway++;
            }
        }
        assertEquals(true, moved > 1000 && skipped > 500 && cutAway > 50, moved + " " + still + " " + skipped + " " + cutAway);
    }
}
