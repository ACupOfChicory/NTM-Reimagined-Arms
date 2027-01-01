package acup.ntmarms.gl54.frag;

import java.util.List;
import java.util.function.Function;

import org.jspecify.annotations.Nullable;

import acup.ntmarms.CoreServices;
import acup.ntmarms.gl54.GrenadeKind;
import acup.ntmarms.host.ExplosiveShots;
import acup.ntmarms.host.FragWorld;
import acup.ntmarms.host.RayHit;
import acup.ntmarms.host.WorldView;
import acup.ntmarms.host.Worlds;

/**
 * The server's side of a fragment burst (what it is and why: 26.2's {@code FragBurst}). Whom it hurts is counted, not
 * flown: every creature near stops as many fragments as come its way past the blocks ({@link FragSpread}) and takes them
 * as one hurt, by NTM's damage with the grenade's threshold negation and armour piercing. {@link FragSpec#RAYS} of the
 * fragments fly for the blocks ({@link FragPattern} gives their directions, the client draws the same): a ray goes
 * through creatures, through leaves and what bullets fly through, wears the glass and other breakable blocks it meets by
 * the bullet rules and stops on the first block it does not pass. They fly first, so a pane they break covers nobody.
 * The incendiary lays fire on the floor under it. And the way in from a grenade that goes off (26.2's {@code Frag}). The
 * game is reached through {@link FragWorld}, the floor's blocks and the dice through the level's {@link WorldView}, the
 * hurt through {@link ExplosiveShots}; the vector arithmetic is the game's Vec3's, written out. Server thread only.
 */
public final class FragBursts {
    private static final class Ports {
        static final FragWorld FRAG = CoreServices.load(FragWorld.class, FragWorld.MISSING);
        static final ExplosiveShots SHOTS = CoreServices.load(ExplosiveShots.class, ExplosiveShots.MISSING);
    }

    private static final Function<Object, WorldView> WORLDS = Worlds::of;

    private FragBursts() {
    }

    // ---- a grenade that goes off

    /** The armed grenade {@code bullet} hit something: if it is a fragment kind it goes off here (and is gone), true; else false. */
    public static boolean onImpact(Object bullet, Object hit) {
        return onImpact(bullet, hit, false);
    }

    /** The same; {@code forward}: it went off by itself close to its shooter, all its fragments go ahead (FragSpec.forward). */
    public static boolean onImpact(Object bullet, Object hit, boolean forward) {
        return onImpact(bullet, hit, forward, Ports.FRAG, Ports.SHOTS, WORLDS);
    }

    static boolean onImpact(Object bullet, Object hit, boolean forward, FragWorld p, ExplosiveShots s, Function<Object, WorldView> worlds) {
        FragSpec spec = FragSpec.of(p.kind(bullet));
        if (spec == null) return false;
        Object level = p.serverLevel(bullet);
        if (level == null) return false;
        double[] dir = new double[3];
        p.motion(bullet, dir);
        if (dir[0] * dir[0] + dir[1] * dir[1] + dir[2] * dir[2] < 1e-8) p.look(bullet, dir);
        normalize(dir);
        // a little back from where it hit, so the rays do not start inside the block
        double[] at = new double[3];
        p.location(hit, at);
        double back = p.entityHit(hit) ? 0.0 : 0.05;
        double px = at[0] + -(dir[0] * back), py = at[1] + -(dir[1] * back), pz = at[2] + -(dir[2] * back);
        Object owner = p.owner(bullet);
        burst(forward ? spec.forward() : spec, level, owner, bullet, px, py, pz, dir[0], dir[1], dir[2], worlds.apply(level).random().nextLong(), p, s, worlds);
        p.discard(bullet);
        return true;
    }

    /**
     * A grenade of this kind goes off at the point flying along the direction (the range fuse's way in); {@code grenade}
     * is the entity it is (its owner and its id go with the damage). False for a kind that is not a fragment one.
     */
    public static boolean burst(@Nullable GrenadeKind kind, Object grenade, double px, double py, double pz, double dx, double dy, double dz) {
        return burst(kind, grenade, px, py, pz, dx, dy, dz, Ports.FRAG, Ports.SHOTS, WORLDS);
    }

    static boolean burst(@Nullable GrenadeKind kind, Object grenade, double px, double py, double pz, double dx, double dy, double dz,
            FragWorld p, ExplosiveShots s, Function<Object, WorldView> worlds) {
        FragSpec spec = FragSpec.of(kind);
        if (spec == null) return false;
        Object level = p.serverLevel(grenade);
        if (level == null) return false;
        Object owner = p.owner(grenade);
        burst(spec, level, owner, grenade, px, py, pz, dx, dy, dz, worlds.apply(level).random().nextLong(), p, s, worlds);
        return true;
    }

    // ---- the burst

    /** The burst itself: its rays from the point along the direction (any length; none points down), the seed the rays' pattern's. */
    public static void burst(FragSpec spec, Object level, @Nullable Object owner, @Nullable Object projectile, double px, double py, double pz,
            double dx, double dy, double dz, long seed) {
        burst(spec, level, owner, projectile, px, py, pz, dx, dy, dz, seed, Ports.FRAG, Ports.SHOTS, WORLDS);
    }

    static void burst(FragSpec spec, Object level, @Nullable Object owner, @Nullable Object projectile, double px, double py, double pz,
            double dx, double dy, double dz, long seed, FragWorld p, ExplosiveShots s, Function<Object, WorldView> worlds) {
        long t0 = System.nanoTime();
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-9) {
            dx = 0;
            dy = -1;
            dz = 0;
        } else {
            // the direction as the packet carries it (floats), so the client's rays are the server's
            dx = (float) (dx / len);
            dy = (float) (dy / len);
            dz = (float) (dz / len);
        }
        // the creatures near, once: their boxes as numbers
        double r = spec.range() + 0.5;
        List<?> near = p.near(level, px - r, py - r, pz - r, px + r, py + r, pz + r);
        int n = near.size();
        double[] box = new double[n * 6];
        for (int i = 0; i < n; i++) p.box(near.get(i), box, i * 6);
        int[] hits = new int[n];
        Object source = p.source(level, projectile, owner);
        int id = projectile != null ? p.id(projectile) : -1;
        double[] d = new double[3], at = new double[3];
        for (int ray = 0; ray < FragSpec.RAYS; ray++) {
            FragPattern.direction(spec, seed, ray, FragSpec.RAYS, dx, dy, dz, d);
            fly(level, owner, spec, id, px, py, pz, d, at, p);
        }
        FragSpread.Sight sight = (x, y, z) -> p.miss(p.clip(level, px, py, pz, x, y, z));
        for (int i = 0; i < n; i++) {
            hits[i] = FragSpread.thrown(FragSpread.expected(spec, px, py, pz, dx, dy, dz, box, i * 6, sight), seed, i);
            // it burst on them: that is the whole of it
            if (inside(px, py, pz, box, i * 6)) hits[i] = Math.max(hits[i], spec.full());
        }
        for (int i = 0; i < n; i++) {
            Object target = near.get(i);
            if (hits[i] == 0 || !s.alive(target)) continue;
            s.attack(target, source, spec.damage(hits[i]), true, true, 0.0, spec.threshold(), spec.piercing());
            if (spec.igniteTicks() > 0 && s.alive(target)) p.ignite(target, spec.igniteTicks() / 20F);
        }
        if (spec.igniteTicks() > 0) ground(level, owner, px, py, pz, p, worlds);
        p.sound(level, px, py, pz);
        p.send(level, spec.kind(), px, py, pz, dx, dy, dz, seed, spec.even() == 0);
        p.watch(spec.kind(), px, py, pz, t0, near, hits, spec.fragments());
    }

    // the burst is at the box's skin or in it
    private static boolean inside(double x, double y, double z, double[] box, int o) {
        double e = 0.05;
        return x > box[o] - e && x < box[o + 3] + e && y > box[o + 1] - e && y < box[o + 4] + e && z > box[o + 2] - e && z < box[o + 5] + e;
    }

    // one fragment to the first block it does not pass. Blocks it meets are worn by the bullet rules; the ones that break
    // and let a shot on (blockHit 2) it goes through
    private static void fly(Object level, @Nullable Object owner, FragSpec spec, int id, double px, double py, double pz, double[] d,
            double[] at, FragWorld p) {
        double fx = px, fy = py, fz = pz;
        for (int step = 0; step < 4; step++) {
            double left = spec.range() - distance(fx, fy, fz, px, py, pz);
            if (left <= 1e-3) return;
            Object hit = p.clip(level, fx, fy, fz, fx + d[0] * left, fy + d[1] * left, fz + d[2] * left);
            if (p.miss(hit) || p.blockHit(level, id, owner, spec.wear(), hit) != 2) return;
            p.location(hit, at);
            fx = at[0] + d[0] * 1e-3;
            fy = at[1] + d[1] * 1e-3;
            fz = at[2] + d[2] * 1e-3;
        }
    }

    /** Does the ray (origin, unit direction) cross the box (6 numbers at {@code o}) within {@code max}: the slab test. */
    public static boolean crosses(double ox, double oy, double oz, double dx, double dy, double dz, double[] box, int o, double max) {
        double tmin = 0, tmax = max;
        for (int a = 0; a < 3; a++) {
            double origin = a == 0 ? ox : a == 1 ? oy : oz, dir = a == 0 ? dx : a == 1 ? dy : dz;
            double lo = box[o + a], hi = box[o + 3 + a];
            if (Math.abs(dir) < 1e-12) {
                if (origin < lo || origin > hi) return false;
            } else {
                double t1 = (lo - origin) / dir, t2 = (hi - origin) / dir;
                if (t1 > t2) {
                    double t = t1;
                    t1 = t2;
                    t2 = t;
                }
                if (t1 > tmin) tmin = t1;
                if (t2 < tmax) tmax = t2;
                if (tmin > tmax) return false;
            }
        }
        return true;
    }

    // the faces' steps, by the game's Direction ordinals: DOWN, UP, NORTH, SOUTH, WEST, EAST; a face's opposite is its ordinal ^ 1
    private static final int[] FX = {0, 0, 0, 0, -1, 1}, FY = {-1, 1, 0, 0, 0, 0}, FZ = {0, 0, -1, 1, 0, 0};

    // the incendiary's fire on the floor under the burst (when it is within reach): NTM's lingering fire over a patch, and
    // fire in the air cells next to something flammable; none over liquid
    private static void ground(Object level, @Nullable Object owner, double px, double py, double pz, FragWorld p, Function<Object, WorldView> worlds) {
        WorldView w = worlds.apply(level);
        RayHit floor = new RayHit();
        if (!w.clip(px, py, pz, px + 0.0, py + -FragFireRules.FLOOR_REACH, pz + 0.0, WorldView.COLLIDER, WorldView.FLUID_NONE, null, floor)) return;
        // liquid between the burst and the floor: nothing burns under it, and the fire does not lie on it either
        RayHit top = new RayHit();
        if (w.clip(px, py, pz, px + 0.0, py + -FragFireRules.FLOOR_REACH, pz + 0.0, WorldView.COLLIDER, WorldView.FLUID_ANY, null, top) && top.y > floor.y) return;
        double y = floor.y;
        p.lingering(level, px, y, pz, FragFireRules.WIDTH, FragFireRules.HEIGHT, FragFireRules.TICKS);
        if (!p.serverPlayer(owner) && !p.mobGriefing(level)) return;
        int mx = floor(px), my = floor(y + 0.01), mz = floor(pz);
        int c = FragFireRules.CUBE;
        for (int z = mz - c; z <= mz + c; z++) {
            for (int yy = my - c; yy <= my + c; yy++) {
                for (int x = mx - c; x <= mx + c; x++) {
                    if (!w.air(w.state(x, yy, z))) continue;
                    int flammable = 0;
                    for (int f = 0; f < 6; f++) {
                        if (p.flammable(level, x + FX[f], yy + FY[f], z + FZ[f], f ^ 1)) flammable++;
                    }
                    if (FragFireRules.ignites(true, flammable)) p.fire(level, x, yy, z);
                }
            }
        }
    }

    // ---- the game's Vec3 and Mth, written out

    // Vec3.distanceTo: this minus the other, squared and summed in x, y, z order
    private static double distance(double x, double y, double z, double ox, double oy, double oz) {
        double a = x - ox, b = y - oy, c = z - oz;
        return Math.sqrt(a * a + b * b + c * c);
    }

    // Vec3.normalize: the zero vector under 1.0E-5F
    private static void normalize(double[] v) {
        double len = Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
        if (len < 1.0E-5F) {
            v[0] = 0;
            v[1] = 0;
            v[2] = 0;
        } else {
            v[0] /= len;
            v[1] /= len;
            v[2] /= len;
        }
    }

    // Mth.floor (BlockPos.containing)
    private static int floor(double v) {
        int i = (int) v;
        return v < i ? i - 1 : i;
    }
}
