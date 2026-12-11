package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

import org.junit.jupiter.api.Test;

import acup.gunfeel.water.LiquidPath;
import acup.gunfeel.water.LiquidResults;

// 26.2's Tracers.Shot as it was (main fd26003: its three constructors and stopFrom, word for word but the game's types:
// Vec3 a record of three doubles, the round an Object, a block a Long) against a shot on core's TracerShotState built
// the way Tracers.Shot is now: chains of pieces, each a ricochet or a water piece of a random one before, after random
// flights (tested path, ends, the server's stop, damage, blocks gone through, water), every field after every piece.
class TracerShotStateSameTest {
    record Vec3(double x, double y, double z) {
        static final Vec3 ZERO = new Vec3(0, 0, 0);
    }

    // the payload's numbers as the first piece takes them
    record Payload(int id, int owner, double x, double y, double z, float vx, float vy, float vz, float gravity, int life, float damage) {
    }

    static final int[] UNDRAWN = {0, 0};

    static final class Old {
        final int id;
        final Object config;
        final int owner;
        final Vec3 start;
        final Vec3 v;
        final float g;
        final double speed;
        final int dark, light;
        final boolean drawn;
        final double born;
        final double rootBorn;
        final long lifeTicks;
        Vec3 muzzleOffset = Vec3.ZERO;
        double checked;
        Vec3 eye;
        double end = Double.NaN;
        double confirmedEnd = Double.NaN;
        Vec3 stopPoint;
        boolean whizzed;
        boolean suppressed;
        boolean struck;
        boolean reports;
        volatile boolean gone;
        float damage;
        final Materials.Penetration penetration = new Materials.Penetration();
        final java.util.Set<Long> pierced = new java.util.HashSet<>();
        int ricochets;
        double waterF = 1;
        int waterSkips;
        double waterOpened;
        int waterTick = -1;
        double waterCut = Double.NaN;
        LiquidPath.Result waterPath;
        boolean waterFuzed;

        Old(Payload p, Object config, int[] colors, double born) {
            this.id = p.id();
            this.config = config;
            this.owner = p.owner();
            this.start = new Vec3(p.x(), p.y(), p.z());
            this.v = new Vec3(p.vx(), p.vy(), p.vz());
            this.g = p.gravity();
            this.speed = TracerFlight.speed(v.x, v.y, v.z);
            this.drawn = colors != UNDRAWN;
            this.dark = colors[0];
            this.light = colors[1];
            this.lifeTicks = p.life();
            this.damage = p.damage();
            this.born = born;
            this.rootBorn = this.born;
        }

        Old(Old from, Vec3 start, Vec3 v, double born, long lifeTicks) {
            this.id = from.id;
            this.config = from.config;
            this.owner = from.owner;
            this.start = start;
            this.v = v;
            this.g = from.g;
            this.speed = TracerFlight.speed(v.x, v.y, v.z);
            this.drawn = from.drawn;
            this.dark = from.dark;
            this.light = from.light;
            this.lifeTicks = lifeTicks;
            this.damage = from.damage;
            this.penetration.restore(from.penetration.spent());
            this.born = born;
            this.rootBorn = from.rootBorn;
            this.pierced.addAll(from.pierced);
            this.ricochets = from.ricochets + 1;
            this.whizzed = from.whizzed;
            this.suppressed = from.suppressed;
            this.reports = from.reports;
            this.checked = TracerFlight.BOUNCED_CHECKED;
            this.waterF = from.waterF;
            this.waterSkips = from.waterSkips;
            this.waterOpened = from.waterOpened;
            stopFrom(from);
        }

        Old(Old from, Vec3 start, Vec3 v, double born, long lifeTicks, double f, int skips, float damage) {
            this.id = from.id;
            this.config = from.config;
            this.owner = from.owner;
            this.start = start;
            this.v = v;
            this.g = from.g;
            this.speed = TracerFlight.speed(v.x, v.y, v.z);
            this.drawn = from.drawn;
            this.dark = from.dark;
            this.light = from.light;
            this.lifeTicks = lifeTicks;
            this.damage = damage;
            this.penetration.restore(from.penetration.spent());
            this.born = born;
            this.rootBorn = from.rootBorn;
            this.pierced.addAll(from.pierced);
            this.ricochets = from.ricochets;
            this.whizzed = from.whizzed;
            this.suppressed = from.suppressed;
            this.reports = from.reports;
            this.waterF = f;
            this.waterSkips = skips;
            this.waterOpened = from.waterPath != null ? from.waterPath.opened : from.waterOpened;
            stopFrom(from);
        }

        private void stopFrom(Old from) {
            if (Double.isNaN(from.confirmedEnd)) return;
            confirmedEnd = TracerStops.left(from.confirmedEnd, born - from.born);
            stopPoint = from.stopPoint;
            end = TracerFlight.endFrom(checked, confirmedEnd, end);
        }
    }

    // Tracers.Shot as it is now, on the stand-in types
    static final class Now extends TracerShotState<Long> {
        final Object config;
        final Vec3 start;
        final Vec3 v;
        final int dark, light;
        final boolean drawn;
        Vec3 muzzleOffset = Vec3.ZERO;
        Vec3 eye;
        Vec3 stopPoint;

        Now(Payload p, Object config, int[] colors, double born) {
            super(p.id(), p.owner(), p.gravity(), TracerFlight.speed(p.vx(), p.vy(), p.vz()), p.life(), p.damage(), born);
            this.config = config;
            this.start = new Vec3(p.x(), p.y(), p.z());
            this.v = new Vec3(p.vx(), p.vy(), p.vz());
            this.drawn = colors != UNDRAWN;
            this.dark = colors[0];
            this.light = colors[1];
        }

        Now(Now from, Vec3 start, Vec3 v, double born, long lifeTicks) {
            super(from, TracerFlight.speed(v.x, v.y, v.z), born, lifeTicks);
            this.config = from.config;
            this.start = start;
            this.v = v;
            this.drawn = from.drawn;
            this.dark = from.dark;
            this.light = from.light;
            if (stopped(from)) stopPoint = from.stopPoint;
        }

        Now(Now from, Vec3 start, Vec3 v, double born, long lifeTicks, double f, int skips, float damage) {
            super(from, TracerFlight.speed(v.x, v.y, v.z), born, lifeTicks, f, skips, damage);
            this.config = from.config;
            this.start = start;
            this.v = v;
            this.drawn = from.drawn;
            this.dark = from.dark;
            this.light = from.light;
            if (stopped(from)) stopPoint = from.stopPoint;
        }
    }

    static String bits(double d) {
        return Long.toHexString(Double.doubleToRawLongBits(d));
    }

    static List<Object> fields(Old s) {
        return List.of(s.id, String.valueOf(s.config), s.owner, s.start, s.v, Float.floatToRawIntBits(s.g), bits(s.speed), s.dark, s.light,
                s.drawn, bits(s.born), bits(s.rootBorn), s.lifeTicks, s.muzzleOffset, bits(s.checked), String.valueOf(s.eye), bits(s.end),
                bits(s.confirmedEnd), String.valueOf(s.stopPoint), s.whizzed, s.suppressed, s.struck, s.reports, s.gone,
                Float.floatToRawIntBits(s.damage), bits(s.penetration.spent()), new java.util.TreeSet<>(s.pierced), s.ricochets,
                bits(s.waterF), s.waterSkips, bits(s.waterOpened), s.waterTick, bits(s.waterCut), String.valueOf(s.waterPath), s.waterFuzed);
    }

    static List<Object> fields(Now s) {
        return List.of(s.id, String.valueOf(s.config), s.owner, s.start, s.v, Float.floatToRawIntBits(s.g), bits(s.speed), s.dark, s.light,
                s.drawn, bits(s.born), bits(s.rootBorn), s.lifeTicks, s.muzzleOffset, bits(s.checked), String.valueOf(s.eye), bits(s.end),
                bits(s.confirmedEnd), String.valueOf(s.stopPoint), s.whizzed, s.suppressed, s.struck, s.reports, s.gone,
                Float.floatToRawIntBits(s.damage), bits(s.penetration.spent()), new java.util.TreeSet<>(s.pierced), s.ricochets,
                bits(s.waterF), s.waterSkips, bits(s.waterOpened), s.waterTick, bits(s.waterCut), String.valueOf(s.waterPath), s.waterFuzed);
    }

    static double odd(SplittableRandom r) {
        return switch (r.nextInt(8)) {
            case 0 -> Double.NaN;
            case 1 -> 0;
            case 2 -> -0.0;
            default -> r.nextDouble() * 40 - 2;
        };
    }

    // the same flight on both: what Tracers and the steps write into a shot while it flies
    static void fly(SplittableRandom r, Old o, Now n) {
        double checked = r.nextDouble() * 30;
        o.checked = n.checked = checked;
        if (r.nextBoolean()) o.end = n.end = odd(r);
        if (r.nextInt(3) == 0) {
            double stop = odd(r);
            o.confirmedEnd = n.confirmedEnd = stop;
            Vec3 at = r.nextBoolean() ? new Vec3(r.nextDouble(), r.nextDouble(), r.nextDouble()) : null;
            o.stopPoint = n.stopPoint = at;
        }
        o.whizzed = n.whizzed = r.nextBoolean();
        o.suppressed = n.suppressed = r.nextBoolean();
        o.struck = n.struck = r.nextBoolean();
        o.reports = n.reports = r.nextBoolean();
        o.gone = n.gone = r.nextInt(5) == 0;
        float damage = (float) (r.nextDouble() * 20);
        o.damage = n.damage = damage;
        double spent = r.nextDouble() * 3;
        o.penetration.restore(spent);
        n.penetration.restore(spent);
        for (int i = r.nextInt(3); i > 0; i--) {
            long b = r.nextLong(64);
            o.pierced.add(b);
            n.pierced.add(b);
        }
        o.waterTick = n.waterTick = r.nextInt(40) - 1;
        o.waterCut = n.waterCut = odd(r);
        o.waterFuzed = n.waterFuzed = r.nextInt(4) == 0;
        o.waterOpened = n.waterOpened = r.nextDouble();
        LiquidPath.Result path = r.nextBoolean() ? LiquidResults.opened(r.nextDouble() * 2) : null;
        o.waterPath = n.waterPath = path;
        Vec3 eye = r.nextBoolean() ? new Vec3(1, 2, 3) : null;
        o.eye = n.eye = eye;
        Vec3 off = new Vec3(r.nextDouble(), 0, -r.nextDouble());
        o.muzzleOffset = n.muzzleOffset = off;
    }

    @Test
    void piecesCarryOnAsBefore() {
        SplittableRandom r = new SplittableRandom(51);
        int bounced = 0, watered = 0, stoppedBefore = 0;
        for (int run = 0; run < 400; run++) {
            Payload p = new Payload(r.nextInt(1000), r.nextInt(50), r.nextDouble() * 100, 64 + r.nextDouble(), -r.nextDouble() * 100,
                    (float) (r.nextDouble() * 8 - 4), (float) (r.nextDouble() - 0.5), (float) (r.nextDouble() * 8 - 4),
                    (float) (r.nextDouble() * 0.05), 20 + r.nextInt(200), (float) (r.nextDouble() * 30));
            int[] colors = r.nextInt(4) == 0 ? UNDRAWN : new int[] {r.nextInt(), r.nextInt()};
            Object config = "round " + r.nextInt(9);
            double born = r.nextDouble() * 1000;
            List<Old> olds = new ArrayList<>();
            List<Now> nows = new ArrayList<>();
            olds.add(new Old(p, config, colors, born));
            nows.add(new Now(p, config, colors, born));
            assertEquals(fields(olds.get(0)), fields(nows.get(0)), "run " + run + " first");
            for (int piece = 1; piece < 8; piece++) {
                int k = r.nextInt(olds.size());
                Old of = olds.get(k);
                Now nf = nows.get(k);
                fly(r, of, nf);
                if (!Double.isNaN(of.confirmedEnd)) stoppedBefore++;
                Vec3 start = new Vec3(r.nextDouble() * 50, r.nextDouble() * 50, r.nextDouble() * 50);
                Vec3 v = new Vec3(r.nextDouble() * 6 - 3, r.nextDouble() - 0.5, r.nextDouble() * 6 - 3);
                double at = of.born + odd(r);
                long left = r.nextInt(300);
                Old o;
                Now n;
                if (r.nextBoolean()) {
                    o = new Old(of, start, v, at, left);
                    n = new Now(nf, start, v, at, left);
                    bounced++;
                } else {
                    double f = r.nextDouble();
                    int skips = r.nextInt(4);
                    float damage = (float) (r.nextDouble() * 10);
                    o = new Old(of, start, v, at, left, f, skips, damage);
                    n = new Now(nf, start, v, at, left, f, skips, damage);
                    watered++;
                }
                olds.add(o);
                nows.add(n);
                assertEquals(fields(of), fields(nf), "run " + run + " piece " + piece + " (the one before)");
                assertEquals(fields(o), fields(n), "run " + run + " piece " + piece);
            }
        }
        assertEquals(true, bounced > 500 && watered > 500 && stoppedBefore > 300, bounced + " " + watered + " " + stoppedBefore);
    }
}
