package acup.gunfeel.water;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import acup.gunfeel.GameRandom;
import acup.gunfeel.RenderPort26;
import acup.gunfeel.Vec3d;
import acup.gunfeel.Vecs;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

// W3: the vertices of the rounds in water, the bodies the water stops, the flying ones' opening, as before the move to
// core. The old lines of SunkBullets (main badf67f) are copied here, the game's light at a cell a table; both draw
// into a VertexConsumer that keeps every call with its arguments' raw bits (HoleDecalsBitTest's), core's through
// RenderPort26's writer, as the version gives it. The real models of the table (ammo.tsv), at three scales.
class SunkRoundsSameTest {
    // ---- the old lines

    private record Flying(AmmoModels.Model model, Vec3 head, Vec3 dir, double f, double speed, float open) {
    }

    private record Fuzed(AmmoModels.Model model, Vec3 at, Vec3 dir) {
    }

    private record Round(AmmoModels.@Nullable Model model, boolean jhp, double length) {
    }

    interface Light {
        int at(BlockPos p);
    }

    static final class Old {
        private static final double JHP_S = 0.12, SP_S = 0.2;
        final List<Flying> FLYING = new ArrayList<>();
        final java.util.Map<AmmoModels.Model, float[]> MORPH = new java.util.IdentityHashMap<>();

        // body(e) after the checks: m the round's model, calibre(config) of its ammo id
        void body(SunkPhysics phys, AmmoModels.Model m, @Nullable String calibre, Vec3 at, Vec3 dir, GameRandom rnd) {
            float open = m.expands ? 1F : 0F;
            double r = m.radius * (1 + 0.75 * m.expandAmount * open) * (m.capsule ? 1 : 0.9);
            double len = m.length * (1 - 0.3 * m.expandAmount * open);
            double h = m.capsule ? Math.max(0, len / 2 - r) : 0;
            Vec3 d = dir.lengthSqr() > 1e-9 ? dir.normalize() : new Vec3(0, -1, 0);
            double spin = (5 + rnd.nextDouble() * 5) * (rnd.nextBoolean() ? 1 : -1);
            double terminal = "flechette".equals(m.shape) ? 0.9 : ("stone".equals(calibre) && !"ball".equals(m.shape) ? 0.7 : 1.2);
            phys.add(new SunkRounds.Tag(m, open), at.x, at.y, at.z, d.x, d.y, d.z, r, h, d.x * 1.5, d.y * 1.5, d.z * 1.5, spin, terminal, 0, 0F,
                    false);
        }

        void fly(Round r, Vec3 head, Vec3 dir, double f, double speed) {
            AmmoModels.Model m = r.model();
            if (m == null) return;
            float open = 0F;
            if (m.expands) {
                double s = -r.length() * Math.log(Math.max(1e-6, f));
                open = (float) Math.min(1, s / (r.jhp() ? JHP_S : SP_S));
            }
            FLYING.add(new Flying(m, head, dir.normalize(), f, speed, open));
        }

        static String variant(String ammo) {
            int cut = ammo.indexOf('_');
            return cut < 0 ? "" : ammo.substring(cut + 1);
        }

        void models(Light level, PoseStack.Pose p, VertexConsumer vc, List<Flying> flying, List<Fuzed> fuzed, List<SunkPhysics.Body> bodies,
                Vec3 cam, float u, float v) {
            Quaternionf q = new Quaternionf();
            for (Flying fl : flying) {
                q.rotationTo(0, 0, -1, (float) fl.dir.x, (float) fl.dir.y, (float) fl.dir.z);
                Vec3 c = fl.head.subtract(fl.dir.scale(fl.model.length / 2));
                mesh(level, p, vc, fl.model, fl.open, q, c, cam, 1F, u, v);
            }
            for (Fuzed z : fuzed) {
                q.rotationTo(0, 0, -1, (float) z.dir.x, (float) z.dir.y, (float) z.dir.z);
                mesh(level, p, vc, z.model, 0F, q, z.at, cam, 1F, u, v);
            }
            for (SunkPhysics.Body b : bodies) {
                double dx = b.px - cam.x, dy = b.py - cam.y, dz = b.pz - cam.z;
                if (dx * dx + dy * dy + dz * dz > 48 * 48) continue;
                SunkRounds.Tag t = (SunkRounds.Tag) b.tag;
                q.set(b.q[0], b.q[1], b.q[2], b.q[3]);
                mesh(level, p, vc, t.model(), t.open(), q, new Vec3(b.px, b.py, b.pz), cam, Math.max(0.05F, b.fade), u, v);
            }
        }

        private void mesh(Light level, PoseStack.Pose p, VertexConsumer vc, AmmoModels.Model m, float open, Quaternionf q, Vec3 c, Vec3 cam,
                float scale, float u, float v) {
            int light = level.at(BlockPos.containing(c));
            float cx = (float) (c.x - cam.x), cy = (float) (c.y - cam.y), cz = (float) (c.z - cam.z);
            double d2 = cx * cx + cy * cy + cz * cz;
            Vector3f a = new Vector3f(), n = new Vector3f();
            if (d2 > 64) {
                prism(p, vc, m, q, cx, cy, cz, scale, light, u, v);
                return;
            }
            float[] pos = m.positions;
            if (open > 0 && m.mushroom != null) pos = m.morph(open, MORPH.computeIfAbsent(m, k -> new float[k.positions.length]));
            float[] nor = m.normals;
            int[] col = m.colors;
            int verts = m.positions.length / 3;
            if (pos.length < verts * 3 || nor.length < verts * 3 || col.length < verts) throw new IllegalStateException("broken model " + m.shape);
            for (int i = 0; i + 2 < verts; i += 3) {
                for (int k = 0; k < 4; k++) {
                    int j = i + Math.min(k, 2);
                    a.set(pos[j * 3], pos[j * 3 + 1], pos[j * 3 + 2]).mul(scale);
                    q.transform(a);
                    n.set(nor[j * 3], nor[j * 3 + 1], nor[j * 3 + 2]);
                    q.transform(n);
                    vc.addVertex(p, a.x + cx, a.y + cy, a.z + cz).setColor(0xFF000000 | col[j]).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                            .setLight(light).setNormal(p, n.x, n.y, n.z);
                }
            }
        }

        private static void prism(PoseStack.Pose p, VertexConsumer vc, AmmoModels.Model m, Quaternionf q, float cx, float cy, float cz, float scale,
                int light, float u, float v) {
            float r = m.radius * scale, hl = m.length / 2 * scale;
            int sides = 6;
            Vector3f a = new Vector3f(), n = new Vector3f();
            for (int s = 0; s < sides; s++) {
                double t0 = s * Math.PI * 2 / sides, t1 = (s + 1) * Math.PI * 2 / sides;
                float x0 = (float) Math.cos(t0) * r, y0 = (float) Math.sin(t0) * r, x1 = (float) Math.cos(t1) * r, y1 = (float) Math.sin(t1) * r;
                float nx = (float) Math.cos((t0 + t1) / 2), ny = (float) Math.sin((t0 + t1) / 2);
                float[][] side = {{x0, y0, hl}, {x1, y1, hl}, {x1, y1, -hl}, {x0, y0, -hl}};
                for (float[] w : side) {
                    a.set(w[0], w[1], w[2]);
                    q.transform(a);
                    n.set(nx, ny, 0);
                    q.transform(n);
                    int col = w[2] < 0 && m.capsule ? m.noseColor : m.bodyColor;
                    vc.addVertex(p, a.x + cx, a.y + cy, a.z + cz).setColor(0xFF000000 | col).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                            .setNormal(p, n.x, n.y, n.z);
                }
                for (int end = -1; end <= 1; end += 2) {
                    float z = end * hl;
                    float[][] cap = {{0, 0, z}, {x0, y0, z}, {x1, y1, z}, {x1, y1, z}};
                    if (end > 0) {
                        float[] tmp = cap[1];
                        cap[1] = cap[2];
                        cap[2] = tmp;
                    }
                    for (float[] w : cap) {
                        a.set(w[0], w[1], w[2]);
                        q.transform(a);
                        n.set(0, 0, end);
                        q.transform(n);
                        int col = end < 0 ? m.noseColor : m.bodyColor;
                        vc.addVertex(p, a.x + cx, a.y + cy, a.z + cz).setColor(0xFF000000 | col).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                                .setLight(light).setNormal(p, n.x, n.y, n.z);
                    }
                }
            }
        }

        static void streaks(PoseStack.Pose p, VertexConsumer vc, List<Flying> flying, Vec3 cam) {
            for (Flying fl : flying) {
                float op = (float) Math.clamp((fl.f - 0.2) / 0.6, 0, 1);
                if (op < 0.01F) continue;
                double vps = fl.speed * 20;
                double sl = Math.min(1.2, vps * 0.004);
                Vec3 b = fl.head.subtract(fl.dir.scale(fl.model.length)).subtract(cam);
                Vec3 t = b.subtract(fl.dir.scale(sl));
                Vec3 side = fl.dir.cross(b);
                if (side.lengthSqr() < 1e-12) continue;
                side = side.normalize().scale(fl.model.radius * 0.6);
                int head = argb(0.9F * op, 0.07F + 0.8F * op, 0.25F + 0.7F * op, 0.52F + 0.48F * op);
                int tail = argb(0F, 0.07F, 0.25F, 0.52F);
                for (int pass = 0; pass < 2; pass++) {
                    Vec3[] qd = {b.add(side), b.subtract(side), t.subtract(side), t.add(side)};
                    int[] cs = {head, head, tail, tail};
                    for (int j = 0; j < 4; j++) {
                        int i = pass == 0 ? j : 3 - j;
                        vc.addVertex(p, (float) qd[i].x, (float) qd[i].y, (float) qd[i].z).setColor(cs[i]);
                    }
                }
            }
        }

        private static int argb(float a, float r, float g, float b) {
            return ((int) (Math.clamp(a, 0, 1) * 255) << 24) | ((int) (r * 255) << 16) | ((int) (g * 255) << 8) | (int) (b * 255);
        }
    }

    // ---- the world, the dice

    static int light(int x, int y, int z) {
        int h = x * 73856093 ^ y * 19349663 ^ z * 83492791;
        return ((h & 15) << 4) | (((h >> 4) & 15) << 20);
    }

    static GameRandom seeded(long seed) {
        Random r = new Random(seed);
        return new GameRandom() {
            @Override public long nextLong() { return r.nextLong(); }
            @Override public int nextInt(int bound) { return r.nextInt(bound); }
            @Override public double nextDouble() { return r.nextDouble(); }
            @Override public boolean nextBoolean() { return r.nextBoolean(); }
            @Override public float nextFloat() { return r.nextFloat(); }
            @Override public double nextGaussian() { return r.nextGaussian(); }
        };
    }

    static final List<String> IDS = new ArrayList<>(AmmoModels.ids());

    static AmmoModels.@Nullable Model model(Random d) {
        String id = IDS.get(d.nextInt(IDS.size()));
        double scale = new double[] {1, 0.5, 2.5}[d.nextInt(3)];
        return AmmoModels.of(id, null, scale);
    }

    static Vec3 near(Random d, Vec3 cam, double far) {
        return cam.add((d.nextDouble() * 2 - 1) * far, (d.nextDouble() * 2 - 1) * far, (d.nextDouble() * 2 - 1) * far);
    }

    static Vec3 unit(Random d) {
        Vec3 v = new Vec3(d.nextDouble() * 2 - 1, d.nextDouble() * 2 - 1, d.nextDouble() * 2 - 1);
        if (d.nextInt(10) == 0) v = new Vec3(0, d.nextBoolean() ? 1 : -1, 0);
        if (d.nextInt(10) == 0) v = new Vec3(0, 0, -1);
        return v.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : v.normalize();
    }

    static PoseStack.Pose pose(Random r) {
        PoseStack ps = new PoseStack();
        if (r.nextInt(4) != 0) {
            ps.translate(r.nextFloat() * 4 - 2, r.nextFloat() * 4 - 2, r.nextFloat() * 4 - 2);
            ps.mulPose(new Quaternionf().rotateXYZ(r.nextFloat() * 6, r.nextFloat() * 6, r.nextFloat() * 6));
            if (r.nextBoolean()) ps.scale(0.5F + r.nextFloat(), 0.5F + r.nextFloat(), 0.5F + r.nextFloat());
        }
        return ps.last();
    }

    // ---- the frame's vertices: models, prisms, bodies, streaks

    @Test void theVerticesAsBefore() {
        Random d = new Random(26);
        int verts = 0, prisms = 0, meshes = 0, culled = 0, streaks = 0, opened = 0;
        for (int run = 0; run < 600; run++) {
            Vec3 cam = new Vec3(d.nextDouble() * 200 - 100, d.nextDouble() * 60, d.nextDouble() * 200 - 100);
            Old old = new Old();
            SunkRounds now = new SunkRounds();
            // the same bodies for both: their physics is core's already (SunkPhysicsTest)
            SunkPhysics phys = now.phys(64, 30);
            List<Fuzed> oldFuzed = new ArrayList<>();
            List<SunkRounds.Fuzed> fuzed = new ArrayList<>();
            int n = d.nextInt(12);
            for (int i = 0; i < n; i++) {
                AmmoModels.Model m = model(d);
                if (m == null) continue;
                int k = d.nextInt(3);
                double far = new double[] {3, 9, 60}[d.nextInt(3)];
                Vec3 at = near(d, cam, far), dir = unit(d);
                if (k == 0) {
                    Round r = new Round(m, d.nextBoolean(), m.expands ? 0.02 + d.nextDouble() * 0.5 : 0);
                    double f = d.nextInt(6) == 0 ? 0 : d.nextDouble(), speed = d.nextDouble() * 40;
                    // tracers' dir is not always a unit one
                    Vec3 dd = dir.scale(d.nextInt(3) == 0 ? 0.3 + d.nextDouble() * 3 : 1);
                    old.fly(r, at, dd, f, speed);
                    now.fly(new SunkRounds.Round(r.model(), r.jhp(), r.length()), Vecs.of(at), Vecs.of(dd), f, speed);
                } else if (k == 1) {
                    oldFuzed.add(new Fuzed(m, at, dir));
                    fuzed.add(new SunkRounds.Fuzed(m, Vecs.of(at), Vecs.of(dir)));
                } else {
                    float open = m.expands && d.nextBoolean() ? (d.nextBoolean() ? 1F : d.nextFloat()) : 0F;
                    if (open > 0) opened++;
                    SunkPhysics.Body b = phys.add(new SunkRounds.Tag(m, open), at.x, at.y, at.z, dir.x, dir.y, dir.z, m.radius, 0, 0, 0, 0, 1, 1, 0, 0F,
                            false);
                    Quaternionf q = new Quaternionf().rotateXYZ(d.nextFloat() * 6, d.nextFloat() * 6, d.nextFloat() * 6);
                    b.q[0] = q.x;
                    b.q[1] = q.y;
                    b.q[2] = q.z;
                    b.q[3] = q.w;
                    b.fade = d.nextInt(4) == 0 ? d.nextFloat() * 0.1F : d.nextFloat();
                }
            }
            for (SunkPhysics.Body b : phys.bodies()) {
                double dx = b.px - cam.x, dy = b.py - cam.y, dz = b.pz - cam.z;
                if (dx * dx + dy * dy + dz * dz > 48 * 48) culled++;
            }
            List<Flying> oldFlying = new ArrayList<>(old.FLYING);
            List<SunkPhysics.Body> oldBodies = new ArrayList<>(phys.bodies());
            SunkRounds.Frame fr = now.take(fuzed);
            if (fr == null) {
                assertTrue(oldFlying.isEmpty() && oldFuzed.isEmpty() && oldBodies.isEmpty(), "run " + run);
                continue;
            }
            assertEquals(oldFlying.size(), fr.flying().size());
            for (int i = 0; i < oldFlying.size(); i++) {
                Flying a = oldFlying.get(i);
                SunkRounds.Flying b = fr.flying().get(i);
                assertEquals(Float.floatToRawIntBits(a.open()), Float.floatToRawIntBits(b.open()), "open, run " + run);
                assertEquals(Vecs.of(a.dir()), b.dir(), "dir, run " + run);
            }
            float u = d.nextFloat(), v = d.nextFloat();
            PoseStack.Pose pose = pose(d);
            Rec ra = new Rec(), rb = new Rec();
            old.models(p -> light(p.getX(), p.getY(), p.getZ()), pose, ra, oldFlying, oldFuzed, oldBodies, cam, u, v);
            now.models(RenderPort26.writer(pose, rb), fr, Vecs.of(cam), u, v, SunkRoundsSameTest::light);
            same(ra, rb, "models, run " + run);
            verts += ra.vertices;
            Rec sa = new Rec(), sb = new Rec();
            Old.streaks(pose, sa, oldFlying, cam);
            SunkRounds.streaks(RenderPort26.writer(pose, sb), fr.flying(), Vecs.of(cam));
            // the old one went addVertex(pose, ...), the writer addVertex(pose.pose(), ...): VertexConsumer's
            // addVertex(Pose) is that call and nothing else (javap 26.2), so the same vertices
            sa.log.removeIf(l -> l.startsWith("addVertex(pose)"));
            same(sa, sb, "streaks, run " + run);
            streaks += sa.vertices;
            for (Flying fl : oldFlying) if (fl.head().subtract(cam).lengthSqr() > 64) prisms++; else meshes++;
        }
        System.out.println("[sunk-same] verts " + verts + " streak verts " + streaks + " far " + prisms + " near " + meshes + " culled bodies " + culled
                + " opened bodies " + opened);
        assertTrue(verts > 300_000 && streaks > 2000 && prisms > 200 && meshes > 200 && culled > 100 && opened > 100);
    }

    static void same(Rec a, Rec b, String what) {
        int n = Math.min(a.log.size(), b.log.size());
        for (int i = 0; i < n; i++) if (!a.log.get(i).equals(b.log.get(i))) fail(what + " call " + i + ":\n" + a.log.get(i) + "\n" + b.log.get(i));
        assertEquals(a.log.size(), b.log.size(), what);
    }

    // ---- the body where the water stopped a bullet; the bullets' opening; the variant of an id

    @Test void theBodiesAsBefore() {
        Random d = new Random(27);
        String[] ammo = {"m44_jhp", "g12", "stone", "stone_shot", "p9_fmj", "nosuch", "", null};
        int stones = 0, flechettes = 0;
        for (int run = 0; run < 200; run++) {
            long seed = d.nextLong();
            GameRandom ga = seeded(seed), gb = seeded(seed);
            SunkPhysics a = new SunkPhysics(32, 30);
            SunkRounds now = new SunkRounds();
            int max = 1 + d.nextInt(40);
            for (int i = 0; i < 60; i++) {
                AmmoModels.Model m = model(d);
                if (m == null) continue;
                String id = ammo[d.nextInt(ammo.length)];
                Vec3 at = new Vec3(d.nextDouble() * 10, d.nextDouble() * 10, d.nextDouble() * 10);
                Vec3 dir = d.nextInt(8) == 0 ? Vec3.ZERO : d.nextInt(8) == 0 ? new Vec3(0, 1e-5, 0) : unit(d).scale(0.2 + d.nextDouble() * 3);
                if ("stone".equals(WaterSplash.calibre(id)) && !"ball".equals(m.shape)) stones++;
                if ("flechette".equals(m.shape)) flechettes++;
                new Old().body(a, m, WaterSplash.calibre(id), at, dir, ga);
                now.stopped(m, id, Vecs.of(at), Vecs.of(dir), gb, 32, 30);
            }
            assertEquals(a.bodies().size(), now.list().size());
            for (int i = 0; i < a.bodies().size(); i++) {
                SunkPhysics.Body x = a.bodies().get(i), y = now.list().get(i);
                assertEquals(fields(x), fields(y), "run " + run + " body " + i);
                assertEquals(x.tag, y.tag);
            }
            assertEquals(ga.nextLong(), gb.nextLong(), "the dice drawn as often, run " + run);
            if (max == 0) now.clear();
        }
        assertTrue(stones > 20 && flechettes > 20, stones + " " + flechettes);
    }

    // a body's numbers, bit for bit
    static String fields(SunkPhysics.Body b) {
        StringBuilder s = new StringBuilder();
        for (java.lang.reflect.Field f : SunkPhysics.Body.class.getFields()) {
            if (f.getName().equals("tag") || f.getName().equals("id")) continue;
            try {
                Object o = f.get(b);
                if (o instanceof float[] q) for (float x : q) s.append(Integer.toHexString(Float.floatToRawIntBits(x))).append(' ');
                else if (o instanceof Double x) s.append(Long.toHexString(Double.doubleToRawLongBits(x))).append(' ');
                else if (o instanceof Float x) s.append(Integer.toHexString(Float.floatToRawIntBits(x))).append(' ');
                else s.append(o).append(' ');
            } catch (IllegalAccessException e) {
                throw new AssertionError(e);
            }
        }
        return s.toString();
    }

    @Test void theVariantAsBefore() {
        for (String a : new String[] {"m44_jhp", "g12", "r762_sp", "a_b_c", "_x", "x_", ""}) assertEquals(Old.variant(a), SunkRounds.variant(a), a);
    }

    // every call with its arguments' raw bits (HoleDecalsBitTest's)
    static final class Rec implements VertexConsumer {
        final List<String> log = new ArrayList<>();
        int vertices;

        private VertexConsumer put(String name, float... v) {
            StringBuilder b = new StringBuilder(name);
            for (float f : v) b.append(' ').append(Integer.toHexString(Float.floatToRawIntBits(f)));
            log.add(b.toString());
            return this;
        }

        private VertexConsumer puti(String name, int... v) {
            StringBuilder b = new StringBuilder(name);
            for (int i : v) b.append(' ').append(i);
            log.add(b.toString());
            return this;
        }

        @Override public VertexConsumer addVertex(float x, float y, float z) {
            vertices++;
            return put("addVertex", x, y, z);
        }

        @Override public VertexConsumer setColor(int r, int g, int b, int a) {
            return puti("setColor4", r, g, b, a);
        }

        @Override public VertexConsumer setColor(int argb) {
            return puti("setColor", argb);
        }

        @Override public VertexConsumer setUv(float u, float v) {
            return put("setUv", u, v);
        }

        @Override public VertexConsumer setUv1(int u, int v) {
            return puti("setUv1", u, v);
        }

        @Override public VertexConsumer setUv2(int u, int v) {
            return puti("setUv2", u, v);
        }

        @Override public VertexConsumer setNormal(float x, float y, float z) {
            return put("setNormal", x, y, z);
        }

        @Override public VertexConsumer setLineWidth(float w) {
            return put("setLineWidth", w);
        }

        @Override public VertexConsumer addVertex(PoseStack.Pose p, float x, float y, float z) {
            put("addVertex(pose)", x, y, z);
            return VertexConsumer.super.addVertex(p, x, y, z);
        }

        @Override public VertexConsumer setNormal(PoseStack.Pose p, float x, float y, float z) {
            put("setNormal(pose)", x, y, z);
            return VertexConsumer.super.setNormal(p, x, y, z);
        }

        @Override public VertexConsumer setLight(int light) {
            puti("setLight", light);
            return VertexConsumer.super.setLight(light);
        }

        @Override public VertexConsumer setOverlay(int overlay) {
            puti("setOverlay", overlay);
            return VertexConsumer.super.setOverlay(overlay);
        }
    }
}
