package acup.ntmarms.gl54;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Function;

import org.jspecify.annotations.Nullable;

import acup.ntmarms.BulletRuleText;
import acup.ntmarms.CoreServices;
import acup.ntmarms.gl54.frag.FragBursts;
import acup.ntmarms.gl54.frag.FragSpec;
import acup.ntmarms.host.BulletBlocks;
import acup.ntmarms.host.Gl54World;
import acup.ntmarms.host.RayHit;
import acup.ntmarms.host.WorldView;
import acup.ntmarms.host.Worlds;

/**
 * The GL-54's grenade on the server (what it is and why: 26.2's {@code Gl54Grenade} and {@code Gl54Fuse}): where each
 * grenade began (its first tick's old position), the range fuse lit on that tick from the gun in the shooter's hand and
 * crossed in a later one, and the impact: a dud before the arming distance, else the smoke or gas cloud, the fragments,
 * or NTM's blast and the glass in its radius that it reaches. The grenade, its hits and the gun are the version's,
 * reached through {@link Gl54World}; the blocks and the rays through the level's {@link WorldView}, a block's break
 * rule through {@link BulletBlocks}. Server thread only (the flight's tick returns on a client).
 *
 * <p>The two maps are what 26.2 kept: synchronized weak maps keyed by the grenade entity itself (the weak key is what
 * clears them), the start the version's point object as before. Each access is one call on its map, as it was; none
 * walks a map.
 */
public final class Gl54Grenades {
    private static final class Ports {
        static final Gl54World GL54 = CoreServices.load(Gl54World.class, Gl54World.MISSING);
        static final BulletBlocks BLOCKS = CoreServices.load(BulletBlocks.class, BulletBlocks.MISSING);
    }

    /** FragBursts.onImpact: a fragment grenade goes off; forward: all its fragments ahead. */
    interface Frag {
        boolean burst(Object bullet, Object hit, boolean forward);
    }

    /** Where in a step a grenade goes off by an enemy, 0..1, and whether all its fragments go ahead. */
    private record Near(double t, boolean forward) {
    }

    private static final Function<Object, WorldView> WORLDS = Worlds::of;
    private static final Frag FRAG = FragBursts::onImpact;

    // where each grenade began (the version's point); the fuse's horizontal distance for each grenade that has one
    private static final Map<Object, Object> STARTS = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Object, Double> FUSES = Collections.synchronizedMap(new WeakHashMap<>());

    private Gl54Grenades() {
    }

    // ---- the flight

    /** Every tick of the flight (server): where it began, from the first tick's old position; the range fuse. */
    public static void update(Object entity) {
        update(entity, Ports.GL54, Ports.BLOCKS, WORLDS, FRAG, STARTS, FUSES);
    }

    static void update(Object entity, Gl54World p, BulletBlocks b, Function<Object, WorldView> worlds, Frag frag,
            Map<Object, Object> starts, Map<Object, Double> fuses) {
        if (p.clientSide(entity)) return;
        Object start = starts.get(entity);
        if (start == null) {
            start = p.oldPos(entity);
            starts.put(entity, start);
            if (p.bullet(entity)) light(entity, start, p, fuses);
        }
        if (p.bullet(entity)) step(entity, start, p, b, worlds, frag, starts, fuses);
    }

    // the grenade's first tick (it begins at start): reads the gun in the shooter's hand, the point it found if it kept
    // one, else the range
    static void light(Object bullet, Object start, Gl54World p, Map<Object, Double> fuses) {
        double f = fuse(bullet, start, p);
        if (!Double.isNaN(f)) fuses.put(bullet, f);
    }

    // the fuse of a grenade that begins at start, NaN for none
    private static double fuse(Object bullet, Object start, Gl54World p) {
        if (!Gl54Server.enabled()) return Double.NaN;
        Object stack = p.hand(bullet);
        if (stack == null || !p.smart(stack)) return Double.NaN;
        Object target = p.target(stack);
        return target != null ? Gl54Flight.fuse(p.px(target), p.pz(target), p.px(start), p.pz(start), p.offset(stack))
                : Gl54Flight.fuse(p.range(stack), p.offset(stack));
    }

    // how near an enemy this grenade goes off by itself, blocks (FragSpec.near); 0: it does not
    private static double near(Object bullet, Gl54World p) {
        FragSpec spec = FragSpec.of(p.kind(bullet));
        return spec == null || !Gl54Server.enabled() ? 0 : spec.near();
    }

    // where in the step from its old place to (x, y, z) the grenade goes off by an enemy it goes by within r, null for
    // nowhere. Far from its shooter: nearest to them. Close to the shooter: a little before, for all its fragments go ahead;
    // it has to be armed by then. Never with a wall between
    private static @Nullable Near passes(Object bullet, Object start, double x, double y, double z, double r, Gl54World p, Function<Object, WorldView> worlds) {
        double xo = p.xo(bullet), yo = p.yo(bullet), zo = p.zo(bullet), sx = p.px(start), sy = p.py(start), sz = p.pz(start);
        double step = distance(xo, yo, zo, x, y, z);
        if (step < 1e-6) return null;
        double ux = (x - xo) / step, uy = (y - yo) / step, uz = (z - zo) / step;
        // close to the shooter it has to see them before it is beside them: as far on as it may go off before that
        boolean close = distance(sx, sy, sz, xo, yo, zo) < Gl54Flight.NEAR_DISTANCE;
        double look = close ? step + r + Gl54Flight.AHEAD : step;
        double ex = xo + ux * look, ey = yo + uy * look, ez = zo + uz * look;
        Near first = null;
        WorldView w = null;
        for (double[] box : p.foes(bullet, Math.min(xo, ex) - r, Math.min(yo, ey) - r, Math.min(zo, ez) - r, Math.max(xo, ex) + r, Math.max(yo, ey) + r, Math.max(zo, ez) + r)) {
            double beside = Gl54Flight.passes(xo, yo, zo, ex, ey, ez, box, r) * look;
            if (Double.isNaN(beside)) continue;
            double bx = xo + ux * beside, by = yo + uy * beside, bz = zo + uz * beside;
            boolean forward = distance(sx, sy, sz, bx, by, bz) < Gl54Flight.NEAR_DISTANCE;
            double at = beside;
            if (forward) {
                double by0 = Gl54Flight.off(bx, by, bz, box);
                // straight at them: it hits
                if (by0 < 1e-3) continue;
                double armed = Gl54Flight.ARM_DISTANCE + 1e-3 - distance(sx, sy, sz, xo, yo, zo);
                at = Math.max(beside - by0 - Gl54Flight.AHEAD, Math.max(0, armed));
                if (beside - at < by0 + Gl54Flight.AHEAD_LEAST) continue;
            }
            double t = at / step;
            if (t > 1 || first != null && t >= first.t) continue;
            if (w == null) w = worlds.apply(p.serverLevel(bullet));
            if (sees(w, xo + ux * at, yo + uy * at, zo + uz * at, box)) first = new Near(t, forward);
        }
        return first;
    }

    // the head, the middle or the feet of the box are in sight of the point
    private static boolean sees(WorldView w, double x, double y, double z, double[] box) {
        RayHit ray = new RayHit();
        for (int i = 2; i >= 0; i--) {
            w.clip(x, y, z, (box[0] + box[3]) / 2, box[1] + (box[4] - box[1]) * (i * 2 + 1) / 6, (box[2] + box[5]) / 2, WorldView.COLLIDER, WorldView.FLUID_NONE, null, ray);
            if (!ray.block) return true;
        }
        return false;
    }

    // every tick after the grenade moved: bursts it at the fuse's distance or by an enemy (start = where it was fired)
    static void step(Object bullet, Object start, Gl54World p, BulletBlocks b, Function<Object, WorldView> worlds, Frag frag,
            Map<Object, Object> starts, Map<Object, Double> fuses) {
        Double f = fuses.get(bullet);
        double near = near(bullet, p);
        if (f == null && near <= 0 || p.removed(bullet)) return;
        double d0 = Math.hypot(p.xo(bullet) - p.px(start), p.zo(bullet) - p.pz(start));
        double d1 = Math.hypot(p.x(bullet) - p.px(start), p.z(bullet) - p.pz(start));
        double t = f == null ? Double.NaN : Gl54Flight.crossing(d0, d1, f);
        Near by = near <= 0 ? null : passes(bullet, start, p.x(bullet), p.y(bullet), p.z(bullet), near, p, worlds);
        boolean foe = by != null && !(t <= by.t);
        if (foe) t = by.t;
        if (Double.isNaN(t)) return;
        // Vec3.lerp: Mth.lerp(t, from, to) = from + t * (to - from), x, y, z
        double xo = p.xo(bullet), yo = p.yo(bullet), zo = p.zo(bullet);
        double x = p.x(bullet), y = p.y(bullet), z = p.z(bullet);
        double ax = xo + t * (x - xo), ay = yo + t * (y - yo), az = zo + t * (z - zo);
        fuses.remove(bullet);
        impact(bullet, p.fuseHit(ax, ay, az), foe && by.forward, p, b, worlds, frag, starts);
    }

    /**
     * Asked before the game's impact of a grenade. The game looks for blocks and creatures along the whole step (4.7
     * blocks) before the flight's tick looks at the fuse, so what stands behind the fuse's point would take the blast.
     * Bursts the grenade at the point if the hit lies behind it, and by an enemy it goes past on its way to the hit;
     * true: done, the hit does not happen.
     */
    public static boolean burstBefore(Object bullet, Object hit) {
        return burstBefore(bullet, hit, Ports.GL54, Ports.BLOCKS, WORLDS, FRAG, STARTS, FUSES);
    }

    static boolean burstBefore(Object bullet, Object hit, Gl54World p, BulletBlocks b, Function<Object, WorldView> worlds,
            Frag frag, Map<Object, Object> starts, Map<Object, Double> fuses) {
        if (p.clientSide(bullet) || p.removed(bullet)) return false;
        Object start = starts.get(bullet);
        // on the first step the flight's tick has not lit the fuse yet
        boolean first = start == null;
        if (first) start = p.oldPos(bullet);
        Double lit = first ? (Double) fuse(bullet, start, p) : fuses.get(bullet);
        double f = lit == null ? Double.NaN : lit, near = near(bullet, p);
        if (Double.isNaN(f) && near <= 0) return false;
        double[] at = new double[3];
        p.location(hit, at);
        double xo = p.xo(bullet), yo = p.yo(bullet), zo = p.zo(bullet);
        double d0 = Math.hypot(xo - p.px(start), zo - p.pz(start)), d1 = Math.hypot(at[0] - p.px(start), at[2] - p.pz(start));
        // a hit at the very point is a hit
        double t = d1 > f ? Gl54Flight.crossing(d0, d1, f) : Double.NaN;
        Near by = near <= 0 ? null : passes(bullet, start, at[0], at[1], at[2], near, p, worlds);
        boolean foe = by != null && !(t <= by.t);
        if (foe) t = by.t;
        if (Double.isNaN(t)) return false;
        // the blocks flown are counted from the start; without a burst here a hit on the first step stays the dud it is
        if (first) starts.put(bullet, start);
        fuses.remove(bullet);
        impact(bullet, p.fuseHit(xo + t * (at[0] - xo), yo + t * (at[1] - yo), zo + t * (at[2] - zo)), foe && by.forward, p, b, worlds, frag, starts);
        return true;
    }

    // ---- the impact

    /** The grenade hit something (or its fuse burst it): a dud, the cloud, the fragments, or the blast and its glass. */
    public static void impact(Object bullet, Object hit) {
        impact(bullet, hit, false, Ports.GL54, Ports.BLOCKS, WORLDS, FRAG, STARTS);
    }

    static void impact(Object bullet, Object hit, boolean forward, Gl54World p, BulletBlocks b, Function<Object, WorldView> worlds, Frag frag,
            Map<Object, Object> starts) {
        Object level = p.serverLevel(bullet);
        if (level == null) return;
        double[] at = new double[3];
        p.location(hit, at);
        // blocks flown from where it was fired; 0 before the first tick is over (Vec3.distanceTo: the start minus the hit)
        Object began = starts.get(bullet);
        double flown = began == null ? 0.0 : distance(p.px(began), p.py(began), p.pz(began), at[0], at[1], at[2]);
        Object start = starts.remove(bullet);
        if (p.watching()) p.watch(hit, flown, Gl54Server.enabled() && Gl54Flight.armed(flown), start);
        if (!Gl54Server.enabled() || !Gl54Flight.armed(flown)) {
            // a dud: a hit on a creature is NTM's own hit with 4, on a block it falls
            if (p.entityHit(hit)) p.dud(bullet, Gl54Flight.DUD_DAMAGE);
            else p.discard(bullet);
            return;
        }
        // the smoke and the gas grenades let their cloud out instead of a blast
        if (p.gas(level, bullet, hit)) {
            p.discard(bullet);
            return;
        }
        // airburst, armour-piercing airburst and incendiary go off as fragments
        if (frag.burst(bullet, hit, forward)) return;
        p.strike(bullet, hit, Gl54Flight.STRIKE_DAMAGE);
        p.explode(bullet, hit, Gl54Flight.RADIUS / 2F);
        p.location(hit, at);
        breakGlass(level, bullet, at[0], at[1], at[2], p, b, worlds);
        p.discard(bullet);
    }

    // the glass in the blast's radius that the blast can reach takes the damage it would do there; the glass breaks by
    // the mod's rule for it (hp 10: cracks, then gone), NTM's explosion itself breaks no block. The cube in
    // BlockPos.betweenClosed's order: x fastest, then y, then z
    static void breakGlass(Object level, Object bullet, double cx, double cy, double cz, Gl54World p, BulletBlocks b, Function<Object, WorldView> worlds) {
        int r = (int) Math.ceil(Gl54Flight.RADIUS);
        int mx = floor(cx), my = floor(cy), mz = floor(cz);
        WorldView w = worlds.apply(level);
        RayHit ray = new RayHit();
        for (int z = mz - r; z <= mz + r; z++) {
            for (int y = my - r; y <= my + r; y++) {
                for (int x = mx - r; x <= mx + r; x++) {
                    int state = w.state(x, y, z);
                    if (w.air(state) || !glass(state, p, b)) continue;
                    // Vec3.atCenterOf
                    double tx = x + 0.5, ty = y + 0.5, tz = z + 0.5;
                    // the nearest point of its box is the glass's distance
                    double d = Gl54Flight.distanceToBlock(cx, cy, cz, x, y, z);
                    float damage = Gl54Flight.damageAt(d);
                    if (damage <= 0F || !reaches(w, cx, cy, cz, x, y, z, tx, ty, tz, ray)) continue;
                    p.glassHit(bullet, x, y, z, damage);
                }
            }
        }
    }

    // nothing else solid between the blast and the glass (the blast stands in front of it, or in the air next to it)
    static boolean reaches(WorldView w, double cx, double cy, double cz, int x, int y, int z, double tx, double ty, double tz, RayHit ray) {
        w.clip(cx, cy, cz, tx, ty, tz, WorldView.COLLIDER, WorldView.FLUID_NONE, null, ray);
        return !ray.block || ray.bx == x && ray.by == y && ray.bz == z;
    }

    // what counts as glass here: a block with a bullet break rule that is glass (a tag of any mod's, or glass in its id)
    static boolean glass(int state, Gl54World p, BulletBlocks b) {
        BulletRuleText.@Nullable Break rule = b.rule(state);
        if (rule == null || rule.mode() == 0) return false;
        return p.glassNamed(state);
    }

    // ---- the game's Vec3 and Mth, written out

    // Vec3.distanceTo: this minus the other, squared and summed in x, y, z order
    static double distance(double x, double y, double z, double ox, double oy, double oz) {
        double a = x - ox, b = y - oy, c = z - oz;
        return Math.sqrt(a * a + b * b + c * c);
    }

    // Mth.floor (BlockPos.containing)
    static int floor(double v) {
        int i = (int) v;
        return v < i ? i - 1 : i;
    }
}
