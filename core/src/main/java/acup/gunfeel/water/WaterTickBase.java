package acup.gunfeel.water;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.BulletMotion;
import acup.gunfeel.CoreServices;
import acup.gunfeel.TestLog;
import acup.gunfeel.Vec3d;
import acup.gunfeel.host.NtmBullets;
import acup.gunfeel.host.WaterShots;

/**
 * One tick of an NTM bullet in water, on both sides, the same on every version: the path is walked through liquid
 * before NTM tests it against blocks and mobs, cut where water stops or skips the bullet, and at the end of the tick
 * the bullet takes its new f, stops or turns. The bullet's damage stays in the units of the tick's starting f while
 * the tick runs; a hit at a point takes (f there / f at the start)² of it (kAt), and the end of the tick moves it to
 * the new f. The version's typed hooks (26.2: WaterTick) hand the game's objects here; the bullet's water state is
 * core's (LiquidBullet), the rest is read through NtmBullets (the bullet entity) and WaterShots (points, hits, liquids,
 * effects).
 */
public class WaterTickBase {
    protected WaterTickBase() {
    }

    private static final class Ports {
        static final NtmBullets BULLETS = CoreServices.load(NtmBullets.class, NtmBullets.MISSING);
        static final WaterShots WATER = CoreServices.load(WaterShots.class, WaterShots.MISSING);
    }

    // the tick's path: the point to test blocks up to (the stop or the skip, else `to` itself; a cut path's end is
    // made into the version's point once a tick, mobsToOf gives the same)
    public static Object pathOf(Object bullet, Object level, Object from, Object to) {
        return pathOf(bullet, level, from, to, Ports.BULLETS, Ports.WATER);
    }

    static Object pathOf(Object bullet, Object level, Object from, Object to, NtmBullets b, WaterShots ws) {
        LiquidBullet w = (LiquidBullet) bullet;
        w.gunfeel$waterTick(null);
        if (w.gunfeel$waterStopped()) return to; // a stopped explosive sinks (sink) and goes off where it touches
        LiquidPath.Settings s = LiquidPath.Settings.current();
        if (!s.on()) return to;
        long seed = seed(b.id(bullet), w.gunfeel$waterSkips());
        WaterClass cls = w.gunfeel$waterClass();
        // an impact fuze skips by the fuze's angle (waterFuzeSkipAngle), an explosive bullet of a rifle too
        if (ws.fuze(b.config(bullet)).any()) s = s.fuzed();
        // in the order the version's trace had them: the bullet's state, then the liquids and the two points
        double f = w.gunfeel$waterF();
        WaterClass.@Nullable Expansion ex = w.gunfeel$waterExpansion();
        double opened = w.gunfeel$waterOpened();
        int skips = w.gunfeel$waterSkips();
        LiquidPath.Fluids fluids = ws.liquids(level);
        Vec3d start = ws.of(from), end0 = ws.of(to);
        LiquidPath.Result r = LiquidPath.trace(fluids, start, end0, f, cls, ex, opened, skips, seed, s, bullet);
        if (r.events.isEmpty() && r.water <= 0) return to;
        w.gunfeel$waterTick(r);
        if (!r.cut()) return to;
        Vec3d e = r.end();
        Object end = ws.point(e.x(), e.y(), e.z());
        r.versionEnd = end;
        return end;
    }

    // a stopped bullet that sinks rather than goes: one with an impact fuze
    public static boolean sinksOf(Object bullet) {
        return sinksOf(bullet, Ports.BULLETS, Ports.WATER);
    }

    static boolean sinksOf(Object bullet, NtmBullets b, WaterShots ws) {
        return ws.fuze(b.config(bullet)).any();
    }

    // sinking: straight down by NTM's gravity (at least MIN_G a tick), no faster than SINK (1 block a second); its
    // its speed is 1 meanwhile (MixinWaterBullet), so the motion is the path a tick
    public static void sinkOf(Object bullet) {
        sinkOf(bullet, Ports.BULLETS);
    }

    static void sinkOf(Object bullet, NtmBullets b) {
        sinkOf(bullet, b, BulletMotion.ntm());
    }

    // an NTM that has the fall before the move would add it to the sinking on top of SINK: the version turns its gravity
    // off for a bullet that sinks, and the fall is taken here
    static void sinkOf(Object bullet, NtmBullets b, BulletMotion ntm) {
        double g = b.gravity(bullet);
        double vy = ntm.nextMove(b.motionY(bullet), g);
        b.move(bullet, 0, sinkSpeed(sinkVy(g, vy)), 0);
    }

    // the block NTM's path test found (or a miss): a hit under the liquid's surface is the bottom of shallow water. An
    // impact fuze coming from the air goes off on the surface (waterFuze): the hit NTM gets is the surface's
    public static Object blocksOf(Object bullet, Object hit) {
        return blocksOf(bullet, hit, Ports.BULLETS, Ports.WATER);
    }

    static Object blocksOf(Object bullet, Object hit, NtmBullets b, WaterShots ws) {
        LiquidPath.Result r = ((LiquidBullet) bullet).gunfeel$waterTick();
        if (r == null) return hit;
        Object fuze = surfaceFuze(bullet, r, hit, b, ws);
        if (fuze != null) {
            cutAt(r, fuze, false, ws);
            r.fuzeHit = fuze;
            return fuze;
        }
        if (ws.miss(hit)) return hit;
        cutAt(r, hit, true, ws);
        return hit;
    }

    // the surface an impact fuze meets before the block NTM found: the first entry from the air into liquid (where
    // lava, or water for the Daybreaker's flame, stops it at once, the stop there)
    static @Nullable Object surfaceFuze(Object bullet, LiquidPath.Result r, Object hit, NtmBullets b, WaterShots ws) {
        if (!WaterSettings.fuze() || !ws.fuze(b.config(bullet)).any()) return null;
        double block = ws.miss(hit) ? Double.POSITIVE_INFINITY : r.t(ws.of(ws.location(hit)));
        for (LiquidEvents.Hit e : r.events) {
            boolean entry = e.type() == LiquidEvents.Type.ENTER || e.type() == LiquidEvents.Type.STOP
                    && (e.liquid() == LiquidEvents.Liquid.LAVA || r.cls().length <= 0) && r.events.indexOf(e) == 0 && !r.startsIn();
            if (!entry) continue;
            if (r.t(e.at()) > block + 1e-7) return null;
            Vec3d at = e.at();
            return ws.blockHit(at.x(), at.y(), at.z(), e.face(), e.x(), e.y(), e.z());
        }
        return null;
    }

    // a hit is this tick's surface fuze (WaterImpact, ExplosiveDamage: no hole on water)
    public static boolean surfaceHitOf(Object bullet, Object hit) {
        if (!(bullet instanceof LiquidBullet w)) return false;
        LiquidPath.Result r = w.gunfeel$waterTick();
        return r != null && r.fuzeHit != null && r.fuzeHit == hit;
    }

    private static void cutAt(LiquidPath.Result r, Object hit, boolean block, WaterShots ws) {
        double t = r.t(ws.of(ws.location(hit)));
        r.blockT = t;
        // what lies past the block on the path does not happen
        r.events.removeIf(e -> r.t(e.at()) > t + 1e-7);
        if (!block) return;
        LiquidEvents.Hit bottom = r.bottom(ws.of(ws.location(hit)), ws.face(hit));
        if (bottom != null) r.events.add(bottom);
    }

    // NTM's test of a mob's hitbox: not past where water stopped or turned the bullet. (tx, ty, tz) is `to`'s point,
    // unpacked by the version; a null `to` fails where the version's own read of it would (a cut path)
    public static @Nullable Object mobsToOf(Object bullet, double tx, double ty, double tz, @Nullable Object to) {
        if (!(bullet instanceof LiquidBullet w)) return to;
        LiquidPath.Result r = w.gunfeel$waterTick();
        if (r == null || !r.cut()) return to;
        Vec3d end = r.end();
        if (to == null) throw new NullPointerException("to");
        return distanceToSqr(end.x(), end.y(), end.z(), r.from) < distanceToSqr(tx, ty, tz, r.from) ? r.versionEnd : to;
    }

    // what is left of the bullet's damage at a point of its path: (f there / f the damage is counted at)²
    public static float kAt(Object bullet, @Nullable Object at) {
        return kAt(bullet, at, Ports.WATER);
    }

    static float kAt(Object bullet, @Nullable Object at, WaterShots ws) {
        if (at == null || !(bullet instanceof LiquidBullet w)) return 1F;
        LiquidPath.Result r = w.gunfeel$waterTick();
        if (r == null || r.unit <= 0) return 1F;
        return kOf(r.fAt(ws.of(at)), r.unit);
    }

    // the end of the tick (after NTM moved the bullet and hit what it hit; the version keeps the sunk heading first)
    public static void endOf(Object bullet) {
        endOf(bullet, Ports.BULLETS, Ports.WATER);
    }

    static void endOf(Object bullet, NtmBullets b, WaterShots ws) {
        LiquidBullet w = (LiquidBullet) bullet;
        LiquidPath.Result r = w.gunfeel$waterTick();
        if (r == null) {
            if (w.gunfeel$waterStopped() && !b.removed(bullet)) sinkOf(bullet, b);
            return;
        }
        w.gunfeel$waterMet(true);
        Object level = b.level(bullet);
        boolean server = !ws.clientLevel(level);
        double f0 = r.startF();
        double hitT = r.blockT;
        boolean blocked = inPath(hitT) && before(hitT, r.t(r.end()));
        double f1 = blocked ? r.fAt(hitT) : r.f;
        if (server && f0 > 0) b.scaleDamage(bullet, damageMult(f0, f1));
        w.gunfeel$waterF(f1);
        w.gunfeel$waterOpened(blocked ? r.openedAt(hitT) : r.opened);
        r.unit = f1;
        if (server && TestLog.server) for (LiquidEvents.Hit e : r.events) {
            int id = b.id(bullet);
            Vec3d at = e.at();
            TestLog.s(id, "water", "event", e.type(), "at", ws.point(at.x(), at.y(), at.z()), "f", e.f(),
                    "kind", e.kind(), "liquid", e.liquid(), "class", e.cls(), "depth", e.depth(), "under", e.under(), "path", r.water);
        }
        ws.effects(level, bullet, r);
        if (blocked || b.removed(bullet)) return;
        if (r.stop != null) {
            b.setPos(bullet, r.stop.x(), r.stop.y(), r.stop.z());
            w.gunfeel$waterStopped(true);
            // a bullet is gone where water stopped it; one with an impact fuze sinks and goes off where it touches,
            // or is gone without a blast when NTM's life of the round (BulletConfig.expires) ends first, as in the air
            if (!sinksOf(bullet, b, ws)) {
                if (server && TestLog.server) {
                    int id = b.id(bullet);
                    Vec3d at = r.stop;
                    TestLog.s(id, "end", "by", "water", "at", ws.point(at.x(), at.y(), at.z()), "path", r.water);
                }
                b.discard(bullet);
            } else {
                if (server && TestLog.server) {
                    int id = b.id(bullet);
                    Vec3d at = r.stop;
                    TestLog.s(id, "water", "sinks", "at", ws.point(at.x(), at.y(), at.z()), "path", r.water);
                }
                b.stopMotion(bullet);
            }
        } else if (r.skip != null) {
            LiquidPath.Skip k = r.skip;
            b.setPos(bullet, k.at().x(), k.at().y(), k.at().z());
            // Vec3.scale on core's dir: (x·len, y·len, z·len)
            double len = b.speed(bullet);
            b.move(bullet, k.dir().x() * len, k.dir().y() * len, k.dir().z() * len);
            w.gunfeel$waterSkips(w.gunfeel$waterSkips() + 1);
        }
    }

    // sinking: straight down by NTM's gravity (at least MIN_G a tick), no faster than SINK (1 block a second); its
    // its speed is 1 meanwhile (MixinWaterBullet), so the motion is the path a tick
    public static final double SINK = 0.05, MIN_G = 0.01;
    // a level part of a motion shorter than this is none (straight down or up)
    public static final double FLAT_MIN = 1e-4;

    // the sinking bullet's vertical motion with NTM's gravity g: at least MIN_G a tick
    public static double sinkVy(double g, double vy) {
        if (g < MIN_G) vy -= MIN_G - g;
        return vy;
    }

    public static double sinkSpeed(double vy) {
        return Math.clamp(vy, -SINK, 0);
    }

    // the length of the level part of a motion
    public static double flatLength(double x, double z) {
        return Math.sqrt(x * x + z * z);
    }

    // the skip's turn: by the bullet's id and its skips so far, the same on the server, the client's bullet and the
    // tracer
    public static long seed(int id, int skips) {
        return id * 0x9E3779B97F4A7C15L + skips * 7919L;
    }

    // what is left of the bullet's damage at a point of its path: (f there / f the damage is counted at)²
    public static float kOf(double fAt, double unit) {
        double q = fAt / unit;
        return (float) (q * q);
    }

    // NTM's test found a block this tick (hitT: where along the path, NaN: none)
    public static boolean inPath(double hitT) {
        return !Double.isNaN(hitT);
    }

    // the block is before the end of the path (endT: the end's place along it)
    public static boolean before(double hitT, double endT) {
        return hitT < endT - 1e-7;
    }

    // Vec3.distanceToSqr(other) of the point (x, y, z) on core's other: other − this, (dx² + dy²) + dz² as there
    public static double distanceToSqr(double x, double y, double z, acup.gunfeel.Vec3d other) {
        double dx = other.x() - x, dy = other.y() - y, dz = other.z() - z;
        return dx * dx + dy * dy + dz * dz;
    }

    // the damage's factor from the tick's starting f0 to its new f1
    public static float damageMult(double f0, double f1) {
        return (float) ((f1 / f0) * (f1 / f0));
    }
}
