package acup.ntmarms.gl54;

import acup.ntmarms.BulletMotion;

// How the GL-54's grenade flies, as NTM's bullet entity moves it each tick (EntityThrowableNT.tick): the position advances by
// the motion vector times the speed, then the motion keeps its drag (EntityBulletBaseMK4.getAirDrag: 1, none) and loses
// the gravity from its height. The motion starts as the unit heading, so the drop in blocks a tick is the gravity times
// the speed. NTM NEXT 1.0.5 takes the gravity off before the move and not after (BulletMotion): the sums are for the NTM
// given, or for the one the mod runs on. The grenade's config (Gl54Grenade) takes its numbers from here. Flat ground is
// assumed and the barrel's offset from the eye is ignored: the angles are against the horizontal through the eye.
public final class Gl54Ballistics {
    // NTM's EntityBulletBaseMK4.getAirDrag
    public static final double AIR_DRAG = 1.0;
    // the owner's: the real XM29 20 mm at about 180 m/s, scaled by NTM's own factor for the 40 mm (2.0 blocks a tick against a
    // real M203's 76 m/s)
    public static final float SPEED = 4.7F;
    // Earth's gravity (the owner's): 9.8 m/s^2 with a block a metre and 20 ticks a second is 9.8 / 400 = 0.0245 blocks a tick,
    // a tick. EntityThrowableNT keeps the heading as a unit vector, moves the grenade by it times the speed and takes the
    // gravity off the vector, so the drop it makes is the gravity times the speed: the parameter is 0.0245 / 4.7 = 0.0052128.
    public static final double GRAVITY = 0.0245 / SPEED;
    // the grenade lives this long (Gl54Grenade.LIFE)
    public static final int TICKS = 200;
    // the launch angles tried, radians above the horizontal, at most this
    private static final double STEEPEST = Math.toRadians(80);

    private Gl54Ballistics() {
    }

    // The horizontal distance at which a grenade fired `angle` radians above the horizontal comes down to `below` blocks under
    // the barrel (0: the eye's height, 1.62: the floor under a standing player), by the ticks' own steps; the last step is
    // cut where it crosses. Zero if it never does.
    static double range(BulletMotion ntm, double angle, double speed, double gravity, double drag, double below) {
        double mx = Math.cos(angle), my = ntm.nextMove(Math.sin(angle), gravity);
        double x = 0, y = 0;
        for (int tick = 0; tick < TICKS; tick++) {
            double nx = x + mx * speed, ny = y + my * speed;
            if (ny <= -below && (y > -below || (tick > 0 || ntm == BulletMotion.SPEED) && my < 0)) {
                double t = (y + below) / (y - ny);
                return x + (nx - x) * (Double.isFinite(t) ? t : 1.0);
            }
            x = nx;
            y = ny;
            mx *= drag;
            my = my * drag - gravity;
        }
        return 0;
    }

    public static double range(double angle, double speed, double gravity, double drag, double below) {
        return range(BulletMotion.ntm(), angle, speed, gravity, drag, below);
    }

    public static double range(double angle, double below) {
        return range(angle, SPEED, GRAVITY, AIR_DRAG, below);
    }

    // The steepest angle at which the grenade is still down within its life (steeper it is gone before it lands). With a drop as
    // light as Earth's the 45 degrees that would carry farthest take longer than that, so the farthest is this one.
    static double steepestInLife(BulletMotion ntm, double speed, double gravity, double drag) {
        if (range(ntm, STEEPEST, speed, gravity, drag, 0) > 0) return STEEPEST;
        double lo = 0, hi = STEEPEST;
        for (int i = 0; i < 60; i++) {
            double mid = (lo + hi) / 2;
            if (range(ntm, mid, speed, gravity, drag, 0) > 0) lo = mid;
            else hi = mid;
        }
        return lo;
    }

    // The height of the grenade, blocks above the barrel, when it has flown `distance` blocks out (horizontally) after a launch
    // `angle` above the horizontal, by the ticks' own steps; NaN if it is gone (its life ends) or never gets out that far.
    static double heightAt(BulletMotion ntm, double angle, double speed, double gravity, double drag, double distance) {
        double mx = Math.cos(angle), my = ntm.nextMove(Math.sin(angle), gravity);
        double x = 0, y = 0;
        for (int tick = 0; tick < TICKS; tick++) {
            double nx = x + mx * speed, ny = y + my * speed;
            if (nx >= distance) {
                double t = nx == x ? 1.0 : (distance - x) / (nx - x);
                return y + (ny - y) * t;
            }
            x = nx;
            y = ny;
            mx *= drag;
            my = my * drag - gravity;
        }
        return Double.NaN;
    }

    public static double heightAt(double angle, double speed, double gravity, double drag, double distance) {
        return heightAt(BulletMotion.ntm(), angle, speed, gravity, drag, distance);
    }

    // The launch angle that puts the grenade through a point `distance` blocks out and `height` blocks above (or, negative,
    // below) the barrel: the low arc, the first angle upward from straight down at which it gets as high as the point. The
    // range is not the eye's height now but the point's, so it is a hill or a hollow. Past the grenade's reach it is the
    // angle of the farthest range, and not reachable.
    static Holdover elevation(BulletMotion ntm, double distance, double height, double speed, double gravity, double drag) {
        double step = Math.toRadians(0.5), from = -Math.toRadians(80);
        double previous = from;
        for (double a = from; a <= STEEPEST; a += step) {
            double h = heightAt(ntm, a, speed, gravity, drag, distance);
            if (!Double.isNaN(h) && h >= height) {
                if (a == from) return new Holdover(a, true);
                double lo = previous, hi = a;
                for (int i = 0; i < 50; i++) {
                    double mid = (lo + hi) / 2;
                    double hm = heightAt(ntm, mid, speed, gravity, drag, distance);
                    if (Double.isNaN(hm) || hm < height) lo = mid;
                    else hi = mid;
                }
                return new Holdover((lo + hi) / 2, true);
            }
            previous = a;
        }
        return new Holdover(farthestAngle(ntm, speed, gravity, drag), false);
    }

    public static Holdover elevation(double distance, double height) {
        return elevation(BulletMotion.ntm(), distance, height, SPEED, GRAVITY, AIR_DRAG);
    }

    public static double farthestAngle(double speed, double gravity, double drag) {
        return farthestAngle(BulletMotion.ntm(), speed, gravity, drag);
    }

    // the launch angle that gives the farthest range at the eye's height (golden-section search; the range rises, then falls,
    // or rises to the life's end)
    static double farthestAngle(BulletMotion ntm, double speed, double gravity, double drag) {
        double lo = 0, hi = steepestInLife(ntm, speed, gravity, drag);
        double phi = (Math.sqrt(5) - 1) / 2;
        double a = hi - phi * (hi - lo), b = lo + phi * (hi - lo);
        double ra = range(ntm, a, speed, gravity, drag, 0), rb = range(ntm, b, speed, gravity, drag, 0);
        for (int i = 0; i < 60; i++) {
            if (ra < rb) {
                lo = a;
                a = b;
                ra = rb;
                b = lo + phi * (hi - lo);
                rb = range(ntm, b, speed, gravity, drag, 0);
            } else {
                hi = b;
                b = a;
                rb = ra;
                a = hi - phi * (hi - lo);
                ra = range(ntm, a, speed, gravity, drag, 0);
            }
        }
        return (lo + hi) / 2;
    }

    // The holdover: the barrel's raise above the line to the target for a target `distance` blocks away on level ground
    // (radians; the low arc), and whether the grenade reaches that far. Beyond reach it is the farthest angle.
    public record Holdover(double angle, boolean reachable) {
    }

    static Holdover holdover(BulletMotion ntm, double distance, double speed, double gravity, double drag) {
        double best = farthestAngle(ntm, speed, gravity, drag);
        double reach = range(ntm, best, speed, gravity, drag, 0);
        if (distance > reach) return new Holdover(best, false);
        // the least range is the flat shot's (the first steps carry it forward before it can fall to the eye's height)
        if (distance <= range(ntm, 0, speed, gravity, drag, 0)) return new Holdover(0, true);
        double lo = 0, hi = best;
        for (int i = 0; i < 60; i++) {
            double mid = (lo + hi) / 2;
            if (range(ntm, mid, speed, gravity, drag, 0) < distance) lo = mid;
            else hi = mid;
        }
        return new Holdover((lo + hi) / 2, true);
    }

    public static Holdover holdover(double distance) {
        return holdover(BulletMotion.ntm(), distance, SPEED, GRAVITY, AIR_DRAG);
    }
}
