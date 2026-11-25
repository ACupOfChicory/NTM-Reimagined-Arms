package acup.gunfeel.water;

import java.util.ArrayList;
import java.util.List;

import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

import acup.gunfeel.GameMath;
import acup.gunfeel.GameRandom;
import acup.gunfeel.Vec3d;
import acup.gunfeel.host.render.VertexWriter;

/**
 * Bullets under water you can see, without the game (the version's SunkBullets holds its rounds, its world, its
 * entities and the frame's queue): the body a bullet becomes where the water stopped it, the bullets flying in water
 * this frame, the bodies' physics, and the vertices of them all, a model up close, a prism of its size far off, and the
 * light streak behind a flying one.
 */
public final class SunkRounds {
    /** The packed light of the block at a cell (26.2: LightCoordsUtil.getLightCoords). */
    public interface Light {
        int at(int x, int y, int z);
    }

    /** A body's model and how far it opened. */
    public record Tag(AmmoModels.Model model, float open) {
    }

    /** A bullet flying in water this frame: its head, its direction (unit), its f and speed (blocks a tick). */
    public record Flying(AmmoModels.Model model, Vec3d head, Vec3d dir, double f, double speed, float open) {
    }

    /** A round of the game's own sinking with an impact fuze: its model where the entity is, along its heading. */
    public record Fuzed(AmmoModels.Model model, Vec3d at, Vec3d dir) {
    }

    /** A round's model, once a round: whether a hollow point (else soft) and its length in water (0 when it does not open). */
    public record Round(AmmoModels.@Nullable Model model, boolean jhp, double length) {
    }

    /** What one frame draws, taken off the lists so the frame's queue draws it later. */
    public record Frame(List<Flying> flying, List<Fuzed> fuzed, List<SunkPhysics.Body> bodies) {
    }

    // how far a hollow / soft point has gone before it is fully open, and how far it opens (demo EXP)
    private static final double JHP_S = 0.12, SP_S = 0.2;

    private @Nullable SunkPhysics phys;
    private int physMax;
    private double physLie;
    private final List<Flying> flying = new ArrayList<>();

    // the opened shape of each model, one buffer per model
    private final java.util.Map<AmmoModels.Model, float[]> morph = new java.util.IdentityHashMap<>();

    /** the physics for at most max bodies lying lie seconds (waterBodyMax, waterBodyLife), made anew when they change */
    public SunkPhysics phys(int maxBodies, double life) {
        int max = Math.max(0, maxBodies);
        double lie = Math.max(1, life);
        if (phys == null || max != physMax || lie != physLie) {
            phys = new SunkPhysics(Math.max(1, max), lie);
            physMax = max;
            physLie = lie;
        }
        return phys;
    }

    /**
     * The water stopped a bullet (no impact fuze, not explosive; the version checks): a body where it stopped, moving
     * on at 1.5 blocks a second. ammo is the round's ammo id, for its calibre.
     */
    public void stopped(AmmoModels.Model m, @Nullable String ammo, Vec3d at, Vec3d dir, GameRandom rnd, int maxBodies, double life) {
        float open = m.expands ? 1F : 0F;
        double r = m.radius * (1 + 0.75 * m.expandAmount * open) * (m.capsule ? 1 : 0.9);
        double len = m.length * (1 - 0.3 * m.expandAmount * open);
        double h = m.capsule ? Math.max(0, len / 2 - r) : 0;
        Vec3d d = dir.lengthSqr() > 1e-9 ? dir.normalize() : new Vec3d(0, -1, 0);
        double spin = (5 + rnd.nextDouble() * 5) * (rnd.nextBoolean() ? 1 : -1);
        double terminal = "flechette".equals(m.shape) ? 0.9 : ("stone".equals(WaterSplash.calibre(ammo)) && !"ball".equals(m.shape) ? 0.7 : 1.2);
        phys(maxBodies, life).add(new Tag(m, open), at.x(), at.y(), at.z(), d.x(), d.y(), d.z(), r, h, d.x() * 1.5, d.y() * 1.5, d.z() * 1.5, spin,
                terminal, 0, 0F, false);
    }

    /** a blast nearby: the bodies near it pushed, the farther the less */
    public void blast(double x, double y, double z, double power, boolean inc) {
        if (phys != null) phys.blast(x, y, z, power, inc);
    }

    public void clear() {
        if (phys != null) phys.clear();
        flying.clear();
    }

    public int bodies() {
        return phys == null ? 0 : phys.bodies().size();
    }

    public int asleep() {
        if (phys == null) return 0;
        int n = 0;
        for (SunkPhysics.Body b : phys.bodies()) if (b.asleep) n++;
        return n;
    }

    public List<SunkPhysics.Body> list() {
        return phys == null ? List.of() : phys.bodies();
    }

    public double physicsMs() {
        return phys == null ? 0 : phys.lastMs();
    }

    /** the ammo id's variant: what follows the first '_' (m44_jhp: jhp), empty without one */
    public static String variant(String ammo) {
        int cut = ammo.indexOf('_');
        return cut < 0 ? "" : ammo.substring(cut + 1);
    }

    /** A bullet in water this frame (in water, with a model; the version checks), its round's model once. */
    public void fly(Round r, Vec3d head, Vec3d dir, double f, double speed) {
        AmmoModels.Model m = r.model();
        if (m == null) return;
        float open = 0F;
        if (m.expands) {
            // opens over its first centimetres in water: the path so far from its f (f = exp(-s/L))
            double s = -r.length() * Math.log(Math.max(1e-6, f));
            open = (float) Math.min(1, s / (r.jhp() ? JHP_S : SP_S));
        }
        flying.add(new Flying(m, head, dir.normalize(), f, speed, open));
    }

    /** the bodies' physics a frame (not while the game is paused) */
    public void step(SunkPhysics.World world, double dt, boolean paused) {
        SunkPhysics ph = phys;
        if (ph != null && !ph.bodies().isEmpty() && !paused) ph.step(world, dt);
    }

    /** this frame's to draw, the flying taken off; null when there is nothing */
    public @Nullable Frame take(List<Fuzed> fuzed) {
        SunkPhysics ph = phys;
        boolean any = !flying.isEmpty() || !fuzed.isEmpty() || (ph != null && !ph.bodies().isEmpty());
        if (!any) return null;
        List<Flying> fl = new ArrayList<>(flying);
        flying.clear();
        List<SunkPhysics.Body> bodies = ph == null ? List.of() : new ArrayList<>(ph.bodies());
        return new Frame(fl, fuzed, bodies);
    }

    /** the models of a frame, positions from the camera; u, v: the middle of a white sprite */
    public void models(VertexWriter w, Frame fr, Vec3d cam, float u, float v, Light light) {
        Quaternionf q = new Quaternionf();
        for (Flying fl : fr.flying()) {
            // the model's nose is -Z: turn -Z onto the direction of flight
            q.rotationTo(0, 0, -1, (float) fl.dir().x(), (float) fl.dir().y(), (float) fl.dir().z());
            // the model's centre half a length behind the head
            Vec3d c = fl.head().subtract(fl.dir().scale(fl.model().length / 2));
            mesh(w, fl.model(), fl.open(), q, c, cam, 1F, u, v, light);
        }
        for (Fuzed z : fr.fuzed()) {
            q.rotationTo(0, 0, -1, (float) z.dir().x(), (float) z.dir().y(), (float) z.dir().z());
            mesh(w, z.model(), 0F, q, z.at(), cam, 1F, u, v, light);
        }
        for (SunkPhysics.Body b : fr.bodies()) {
            double dx = b.px - cam.x(), dy = b.py - cam.y(), dz = b.pz - cam.z();
            if (dx * dx + dy * dy + dz * dz > 48 * 48) continue;
            Tag t = (Tag) b.tag;
            q.set(b.q[0], b.q[1], b.q[2], b.q[3]);
            mesh(w, t.model(), t.open(), q, new Vec3d(b.px, b.py, b.pz), cam, Math.max(0.05F, b.fade), u, v, light);
        }
    }

    // one model: full detail up to 8 blocks away, farther a six-sided prism of its size (a few quads, not hundreds)
    private void mesh(VertexWriter w, AmmoModels.Model m, float open, Quaternionf q, Vec3d c, Vec3d cam, float scale, float u, float v, Light light) {
        int lit = light.at(GameMath.floor(c.x()), GameMath.floor(c.y()), GameMath.floor(c.z()));
        float cx = (float) (c.x() - cam.x()), cy = (float) (c.y() - cam.y()), cz = (float) (c.z() - cam.z());
        double d2 = cx * cx + cy * cy + cz * cz;
        Vector3f a = new Vector3f(), n = new Vector3f();
        if (d2 > 64) {
            prism(w, m, q, cx, cy, cz, scale, lit, u, v);
            return;
        }
        float[] pos = m.positions;
        if (open > 0 && m.mushroom != null) pos = m.morph(open, morph.computeIfAbsent(m, k -> new float[k.positions.length]));
        float[] nor = m.normals;
        int[] col = m.colors;
        int verts = m.positions.length / 3;
        // a model short of normals or colours fails here, before a corner of it is in the buffer: a half quad there
        // would shift all that is drawn after it
        if (pos.length < verts * 3 || nor.length < verts * 3 || col.length < verts) throw new IllegalStateException("broken model " + m.shape);
        for (int i = 0; i + 2 < verts; i += 3) {
            for (int k = 0; k < 4; k++) {
                int j = i + Math.min(k, 2);
                a.set(pos[j * 3], pos[j * 3 + 1], pos[j * 3 + 2]).mul(scale);
                q.transform(a);
                n.set(nor[j * 3], nor[j * 3 + 1], nor[j * 3 + 2]);
                q.transform(n);
                w.decal(a.x + cx, a.y + cy, a.z + cz, 0xFF000000 | col[j], u, v, lit, n.x, n.y, n.z);
            }
        }
    }

    private static void prism(VertexWriter w, AmmoModels.Model m, Quaternionf q, float cx, float cy, float cz, float scale, int light, float u, float v) {
        float r = m.radius * scale, hl = m.length / 2 * scale;
        int sides = 6;
        Vector3f a = new Vector3f(), n = new Vector3f();
        for (int s = 0; s < sides; s++) {
            double t0 = s * Math.PI * 2 / sides, t1 = (s + 1) * Math.PI * 2 / sides;
            float x0 = (float) Math.cos(t0) * r, y0 = (float) Math.sin(t0) * r, x1 = (float) Math.cos(t1) * r, y1 = (float) Math.sin(t1) * r;
            float nx = (float) Math.cos((t0 + t1) / 2), ny = (float) Math.sin((t0 + t1) / 2);
            float[][] side = {{x0, y0, hl}, {x1, y1, hl}, {x1, y1, -hl}, {x0, y0, -hl}};
            for (float[] c : side) {
                a.set(c[0], c[1], c[2]);
                q.transform(a);
                n.set(nx, ny, 0);
                q.transform(n);
                int col = c[2] < 0 && m.capsule ? m.noseColor : m.bodyColor;
                w.decal(a.x + cx, a.y + cy, a.z + cz, 0xFF000000 | col, u, v, light, n.x, n.y, n.z);
            }
            // the ends: a fan of thin quads to the axis
            for (int end = -1; end <= 1; end += 2) {
                float z = end * hl;
                float[][] cap = {{0, 0, z}, {x0, y0, z}, {x1, y1, z}, {x1, y1, z}};
                if (end > 0) {
                    float[] tmp = cap[1];
                    cap[1] = cap[2];
                    cap[2] = tmp;
                }
                for (float[] c : cap) {
                    a.set(c[0], c[1], c[2]);
                    q.transform(a);
                    n.set(0, 0, end);
                    q.transform(n);
                    int col = end < 0 ? m.noseColor : m.bodyColor;
                    w.decal(a.x + cx, a.y + cy, a.z + cz, 0xFF000000 | col, u, v, light, n.x, n.y, n.z);
                }
            }
        }
    }

    /** the light streak behind each bullet in water, bright while it is fast, gone below a fifth of its speed */
    public static void streaks(VertexWriter w, List<Flying> flying, Vec3d cam) {
        for (Flying fl : flying) {
            float op = (float) Math.clamp((fl.f() - 0.2) / 0.6, 0, 1);
            if (op < 0.01F) continue;
            double vps = fl.speed() * 20;
            double sl = Math.min(1.2, vps * 0.004);
            Vec3d b = fl.head().subtract(fl.dir().scale(fl.model().length)).subtract(cam);
            Vec3d t = b.subtract(fl.dir().scale(sl));
            Vec3d side = fl.dir().cross(b);
            if (side.lengthSqr() < 1e-12) continue;
            side = side.normalize().scale(fl.model().radius * 0.6);
            int head = argb(0.9F * op, 0.07F + 0.8F * op, 0.25F + 0.7F * op, 0.52F + 0.48F * op);
            int tail = argb(0F, 0.07F, 0.25F, 0.52F);
            for (int pass = 0; pass < 2; pass++) {
                Vec3d[] qd = {b.add(side), b.subtract(side), t.subtract(side), t.add(side)};
                int[] cs = {head, head, tail, tail};
                for (int j = 0; j < 4; j++) {
                    int i = pass == 0 ? j : 3 - j;
                    w.color((float) qd[i].x(), (float) qd[i].y(), (float) qd[i].z(), cs[i]);
                }
            }
        }
    }

    private static int argb(float a, float r, float g, float b) {
        return ((int) (Math.clamp(a, 0, 1) * 255) << 24) | ((int) (r * 255) << 16) | ((int) (g * 255) << 8) | (int) (b * 255);
    }
}
