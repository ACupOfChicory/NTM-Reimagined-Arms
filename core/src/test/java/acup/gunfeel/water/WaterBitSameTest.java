package acup.gunfeel.water;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

import org.junit.jupiter.api.Test;

import acup.gunfeel.GameRandom;
import acup.gunfeel.host.WorldView;

// WaterBit against WaterParticle's own lines before core (main 2eb09d4), copied as they were but for the level: the
// level's fluid states, blocks and surface come from one table world here, the same answers to both; the particle's
// generator and WaterFx.rnd's are seeded generators, one each, the same for both. What they make (bits, rings) and how
// each moves and looks, tick by tick and at the frame's times, bit for bit.
class WaterBitSameTest {
    // ---- a seeded generator with RandomSource's calls

    static final class Seeded implements GameRandom {
        final SplittableRandom r;
        int draws;

        Seeded(long seed) {
            r = new SplittableRandom(seed);
        }

        @Override public long nextLong() {
            draws++;
            return r.nextLong();
        }

        @Override public int nextInt(int bound) {
            draws++;
            return r.nextInt(bound);
        }

        @Override public double nextDouble() {
            draws++;
            return r.nextDouble();
        }

        @Override public boolean nextBoolean() {
            draws++;
            return r.nextBoolean();
        }

        @Override public float nextFloat() {
            draws++;
            return (float) (r.nextInt(1 << 24) * 0x1.0p-24);
        }

        @Override public double nextGaussian() {
            draws++;
            return r.nextGaussian();
        }
    }

    // ---- the table world: a pool of water with still and flowing cells, falling streams, solid blocks, air

    static final class Table implements WaterView {
        final long seed;
        // without a floor the pool hangs over the world's bottom (minY 50): what falls out of it goes past minY
        final boolean floor;
        final int minY;

        Table(long seed, boolean floor) {
            this.seed = seed;
            this.floor = floor;
            this.minY = floor ? -64 : 50;
        }

        long h(int x, int y, int z, int k) {
            long v = seed ^ (x * 0x9E3779B97F4A7C15L) ^ (y * 0xC2B2AE3D27D4EB4FL) ^ (z * 0x165667B19E3779F9L) ^ (k * 0x27D4EB2F165667C5L);
            v ^= v >>> 31;
            v *= 0xBF58476D1CE4E5B9L;
            v ^= v >>> 29;
            return v;
        }

        // water below y 64 in the pool (|x|, |z| < 6), else air; some falling cells, some solid ones
        @Override public boolean wet(int x, int y, int z) {
            if (Math.abs(x) >= 6 || Math.abs(z) >= 6 || y > 64 || y < 58) return y <= 64 && y >= 58 && (h(x, y, z, 1) & 15) == 0;
            return (h(x, y, z, 2) & 31) != 0 && !solid(x, y, z);
        }

        @Override public boolean falling(int x, int y, int z) {
            return wet(x, y, z) && (h(x, y, z, 3) & 7) == 0;
        }

        @Override public float fluidHeight(int x, int y, int z) {
            if (!wet(x, y, z)) return 0F;
            return falling(x, y, z) ? 1F : (8 - (h(x, y, z, 4) & 7)) / 9F;
        }

        boolean solid(int x, int y, int z) {
            return (floor && y < 58) || (y >= 58 && (h(x, y, z, 5) & 63) == 0);
        }

        @Override public boolean blocksMotion(int x, int y, int z) {
            return solid(x, y, z);
        }

        record S(double y, double fx, double fz, boolean still) implements WaterView.Surface {
        }

        @Override public Surface surface(double x, double y, double z) {
            M m = new M();
            return into(x, y, z, m) ? new S(m.y, m.fx, m.fz, m.still) : null;
        }

        // the surface into a held one: the view for counting what the bits allocate
        static final class M implements WaterView.Surface {
            double y, fx, fz;
            boolean still;

            @Override public double y() {
                return y;
            }

            @Override public double fx() {
                return fx;
            }

            @Override public double fz() {
                return fz;
            }

            @Override public boolean still() {
                return still;
            }
        }

        boolean into(double x, double y, double z, M out) {
            int bx = (int) Math.floor(x), bz = (int) Math.floor(z), by = (int) Math.floor(y) + 1;
            for (int k = by; k >= by - 4; k--) {
                if (!wet(bx, k, bz) || falling(bx, k, bz)) continue;
                if (wet(bx, k + 1, bz) && !falling(bx, k + 1, bz)) continue;
                double u = x - bx, v = z - bz;
                long f = h(bx, k, bz, 6);
                boolean still = (f & 3) == 0;
                double fx = still ? 0 : ((f >> 2 & 255) - 128) / 128.0, fz = still ? 0 : ((f >> 10 & 255) - 128) / 128.0;
                out.y = k + fluidHeight(bx, k, bz) - 0.05 * u * v;
                out.fx = fx;
                out.fz = fz;
                out.still = still;
                return true;
            }
            return false;
        }

        record C(double y, double fx, double fz, boolean still, double depth) implements WaterView.Column {
        }

        // the surface and, down from it, the water column to the first cell not water (WaterSplash's ask)
        @Override public Column column(double x, double y, double z) {
            M m = new M();
            if (!into(x, y, z, m)) return null;
            int bx = (int) Math.floor(x), bz = (int) Math.floor(z), k = (int) Math.floor(m.y);
            while (k > minY && wet(bx, k - 1, bz)) k--;
            return new C(m.y, m.fx, m.fz, m.still, m.y - k);
        }

        @Override public boolean crumbles(int x, int y, int z) {
            return solid(x, y, z);
        }

        long time;

        long gameTime() {
            return time;
        }

        @Override public boolean top(int bx, int bz, double y, int below) {
            int from = (int) Math.floor(y) + 1;
            for (int by = from; by >= from - 1 - below; by--) if (wet(bx, by, bz) && !falling(bx, by, bz)) return true;
            return false;
        }

        // the old code's view of it: the game's calls on the same table
        record Fluid(boolean wet, boolean falling, float height) {
        }

        Fluid fluidState(int x, int y, int z) {
            return new Fluid(wet(x, y, z), falling(x, y, z), fluidHeight(x, y, z));
        }
    }

    static WorldView world(int minY) {
        return world(minY, null);
    }

    // with the table's time (the splashes' sounds and shots a tick)
    static WorldView world(Table table) {
        return world(table.minY, table);
    }

    private static WorldView world(int minY, @org.jspecify.annotations.Nullable Table table) {
        return (WorldView) java.lang.reflect.Proxy.newProxyInstance(WorldView.class.getClassLoader(), new Class<?>[] {WorldView.class}, (p, m, a) -> {
            if (m.getName().equals("minY")) return minY;
            if (table != null && m.getName().equals("gameTime")) return table.time;
            throw new UnsupportedOperationException(m.getName());
        });
    }

    // ---- what both make, written down

    static final class Out {
        final List<String> log = new ArrayList<>();
        int pops, rises, rings, belowWorld;

        void add(String what, double... v) {
            StringBuilder b = new StringBuilder(what);
            for (double d : v) b.append(' ').append(Long.toHexString(Double.doubleToRawLongBits(d)));
            log.add(b.toString());
        }
    }

    // ---- the old lines (WaterParticle, main 2eb09d4), the game's fields and calls in their place

    static final class Old {
        static final double DT = 0.05, FLOW_SPEED = 1.6, FALL_SPEED = 8;
        final Table level;
        final Run run;
        final GameRandom random;
        final WaterBit.Kind kind;
        double x, y, z, xo, yo, zo;
        double vx, vy, vz;
        float size0, alpha0, grav, drag, quadSize, alpha, rCol = 1, gCol = 1, bCol = 1;
        int mode, age, lifetime, frame;
        double phase;
        double gasR;
        int gasN;
        boolean still, removed;
        double[] origin = {0, 0, 0}, forward = {0, 0, 0};
        final int frames;

        Old(Run run, WaterBit.Kind kind, double x, double y, double z, double vx, double vy, double vz, double life, double size, float alpha, int frames,
                GameRandom random) {
            this.run = run;
            this.level = run.table;
            this.random = random;
            random.nextFloat(); // SingleQuadParticle's quad size
            this.x = xo = x;
            this.y = yo = y;
            this.z = zo = z;
            this.kind = kind;
            this.frames = frames;
            this.vx = vx;
            this.vy = vy;
            this.vz = vz;
            this.lifetime = Math.max(1, (int) Math.round(life / DT));
            this.size0 = (float) size;
            this.quadSize = (float) size * 0.5F;
            this.alpha0 = alpha;
            this.alpha = alpha;
            this.phase = random.nextDouble() * 6.283;
        }

        void frame(int i) {
            frame = Math.clamp(i, 0, frames - 1);
        }

        void remove() {
            removed = true;
        }

        float getQuadSize(float a) {
            if (kind == WaterBit.Kind.GAS) return (float) Math.max(0, gasRadius((age + a) * DT, gasR));
            if (kind == WaterBit.Kind.MIST) return quadSize + size0 * 0.35F * (float) DT * 0.5F * (age + a);
            return quadSize;
        }

        void fade(float a) {
            float t = age + a, f = 1F - t / lifetime;
            alpha = Math.max(0F, switch (kind) {
                case DROP -> alpha0 * Math.min(1F, f * 5F);
                case MIST -> alpha0 * Math.min(1F, (1 - f) * 6F) * f;
                case FOAM -> alpha0 * Math.min(1F, f * 3F);
                case DEBRIS -> Math.min(1F, (lifetime - t) * (float) DT * 2F) * alpha0;
                case FLASH -> (float) (alpha0 * (1 - t * DT / 0.05));
                default -> alpha;
            });
        }

        // extract's start: faded, and drawn or not
        boolean extract(float a) {
            fade(a);
            return !(kind == WaterBit.Kind.GAS && gasRadius((age + a) * DT, gasR) <= 0);
        }

        static double gasRadius(double t, double r) {
            double tk = t * 20;
            if (tk < 2) return r * (1 - Math.pow(1 - tk / 2, 2));
            if (tk < 3) return r * (1 - 0.6 * (tk - 2));
            if (tk < 4) return r * (0.4 + 0.3 * (tk - 3));
            return -1;
        }

        void moveBy(double dx, double dy, double dz) {
            x += dx;
            y += dy;
            z += dz;
        }

        boolean solidAt(double px, double py, double pz) {
            return level.solid((int) Math.floor(px), (int) Math.floor(py), (int) Math.floor(pz));
        }

        void tick() {
            xo = x;
            yo = y;
            zo = z;
            if (age++ >= lifetime) {
                remove();
                return;
            }
            float f = 1F - (float) age / lifetime;
            switch (kind) {
                case DROP -> drop();
                case MIST -> mist(f);
                case BUBBLE, RISE -> bubble();
                case POP -> {
                    if (!level.top((int) Math.floor(x), (int) Math.floor(z), y + 0.4, 3)) {
                        remove();
                        return;
                    }
                    frame(Math.min(4, age * 5 / Math.max(1, lifetime)));
                }
                case FOAM -> foam();
                case GAS -> gas();
                case FLASH -> {
                }
                case DEBRIS -> {
                    vy -= 1.2 * DT;
                    vx *= 1 - DT;
                    vz *= 1 - DT;
                    moveBy(vx * DT, vy * DT, vz * DT);
                    if (solidAt(x, y, z)) remove();
                }
            }
        }

        void drop() {
            double df = Math.max(0, 1 - drag * DT);
            vx *= df;
            vy *= df;
            vz *= df;
            vy -= grav * DT;
            moveBy(vx * DT, vy * DT, vz * DT);
            if (y < level.minY - 1 || solidAt(x, y, z)) {
                remove();
                return;
            }
            if (vy < 0 && nearWater()) {
                WaterView.Surface s = level.surface(x, y + 0.3, z);
                if (s != null && y <= s.y()) {
                    if (mode == 1 && random.nextFloat() < 0.25F) run.ring(x, s.y(), z, 0, 0.9, 0.1, 0.5, 0.5F, !s.still());
                    remove();
                }
            }
        }

        boolean nearWater() {
            int bx = (int) Math.floor(x), by = (int) Math.floor(y), bz = (int) Math.floor(z);
            return level.wet(bx, by, bz) || level.wet(bx, by - 1, bz);
        }

        void mist(float f) {
            double df = Math.max(0, 1 - drag * DT);
            vx *= df;
            vy *= df;
            vz *= df;
            vy += 0.25 * DT;
            moveBy(vx * DT, vy * DT, vz * DT);
            frame(Math.clamp(7 - (int) Math.floor(8 * (1 - f)), 0, 7));
        }

        void bubble() {
            if (kind == WaterBit.Kind.RISE) {
                vx *= Math.max(0, 1 - 2.5 * DT);
                vz *= Math.max(0, 1 - 2.5 * DT);
                vy += (1.6 - vy) * Math.min(1, DT * 2.2);
                phase += DT * 9;
                moveBy(vx * DT + Math.sin(phase) * 0.18 * DT, vy * DT, vz * DT + Math.cos(phase * 0.8) * 0.12 * DT);
            } else {
                phase += DT * 9;
                moveBy(vx * DT + Math.sin(phase) * 0.004, vy * DT, vz * DT);
            }
            int px = (int) Math.floor(x), py = (int) Math.floor(y), pz = (int) Math.floor(z);
            Table.Fluid fs = level.fluidState(px, py, pz);
            if (!fs.wet()) {
                int belowY = py - 1;
                Table.Fluid was = level.fluidState(px, belowY, pz);
                if (was.wet() && !was.falling()) pop(belowY + was.height());
                else remove();
                return;
            }
            if (fs.falling()) return;
            if (level.fluidState(px, py + 1, pz).wet()) return;
            double top = py + fs.height();
            if (y >= top - 0.05) pop(top);
        }

        void pop(double top) {
            run.oldSpawn(WaterBit.Kind.POP, x, top + 0.03, z, 0, 0, 0, 0.25, kind == WaterBit.Kind.RISE ? size0 * 1.6 : 0.22, 0.95F);
            remove();
        }

        void foam() {
            if (mode == 0) {
                WaterView.Surface s = level.surface(x, y + 0.4, z);
                if (s == null) {
                    remove();
                    return;
                }
                double tx = s.fx() * FLOW_SPEED, tz = s.fz() * FLOW_SPEED, kk = Math.min(1, DT * (s.still() ? 0.8 : 3));
                vx += (tx - vx) * kk;
                vz += (tz - vz) * kk;
                double nx = x + vx * DT, nz = z + vz * DT;
                WaterView.Surface s2 = level.surface(nx, y + 0.4, nz);
                if (s2 != null && s2.y() > y - 0.35) {
                    x = nx;
                    z = nz;
                    y = s2.y() + 0.02;
                } else {
                    double ox = Math.floor(x), oz = Math.floor(z);
                    x = Math.clamp(nx, ox - 0.04, ox + 1.04);
                    z = Math.clamp(nz, oz - 0.04, oz + 1.04);
                    vx *= 0.15;
                    vz *= 0.15;
                    vy = 0;
                    mode = 1;
                }
            } else {
                vy = Math.max(vy - 22 * DT, -FALL_SPEED);
                moveBy(vx * DT, vy * DT, vz * DT);
                if (y < level.minY || solidAt(x, y, z)) {
                    remove();
                    return;
                }
                WaterView.Surface s = level.surface(x, y + 0.3, z);
                if (s != null && y <= s.y() + 0.02) {
                    mode = 0;
                    y = s.y() + 0.02;
                    double a = random.nextDouble() * 6.283;
                    vx = Math.cos(a) * 0.4;
                    vz = Math.sin(a) * 0.4;
                } else if (s == null && !level.wet((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z))
                        && !level.wet((int) Math.floor(x), (int) Math.floor(y) - 1, (int) Math.floor(z)) && !nearStream()) {
                    remove();
                }
            }
        }

        boolean nearStream() {
            int bx = (int) Math.floor(x), by = (int) Math.floor(y), bz = (int) Math.floor(z);
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                if (level.fluidState(bx + dx, by, bz + dz).wet()) return true;
            }
            return false;
        }

        // Vec3's origin.add(still ? ZERO : forward.scale(r * 0.85)).add(0, rise, 0)
        double[] gasCentre(double tk) {
            double r = Math.max(0, gasRadius(Math.min(tk, 3.999) * DT, gasR));
            double[] a = still ? new double[] {0, 0, 0} : new double[] {forward[0] * (r * 0.85), forward[1] * (r * 0.85), forward[2] * (r * 0.85)};
            double[] o = {origin[0] + a[0], origin[1] + a[1], origin[2] + a[2]};
            double rise = tk * DT * 0.4 + (still ? r * 0.6 : 0);
            return new double[] {o[0] + 0, o[1] + rise, o[2] + 0};
        }

        void placeGas() {
            double[] c0 = gasCentre(age), c1 = gasCentre(age + 1);
            xo = c0[0];
            yo = c0[1];
            zo = c0[2];
            x = c1[0];
            y = c1[1];
            z = c1[2];
        }

        void gas() {
            if (gasRadius(age * DT, gasR) > 0) {
                placeGas();
                return;
            }
            double big = gasR * 0.7;
            int n = run.scaled(gasN);
            for (int j = 0; j < n; j++) {
                double dx = random.nextDouble() * 2 - 1, dy = random.nextDouble() * 2 - 1, dz = random.nextDouble() * 2 - 1;
                double l = Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (l < 1e-6) continue;
                dx /= l;
                dy /= l;
                dz /= l;
                double rr = random.nextDouble() * big;
                run.oldSpawn(WaterBit.Kind.RISE, x + dx * rr, y + dy * rr, z + dz * rr, dx * run.rnd(0.3, 1.2), dy * run.rnd(0.3, 1.2) + 0.3,
                        dz * run.rnd(0.3, 1.2), 12, run.rnd(0.07, 0.16) * (0.7 + gasR), 1F);
            }
            remove();
        }
    }

    // ---- a run of either: its generators, its bits, what it made

    static final class Run implements WaterFxSink {
        final Table table;
        final Seeded fx;
        final long seed;
        int next;
        final double scale;
        final Out out = new Out();
        final List<Old> olds = new ArrayList<>();
        final List<WaterBit> bits = new ArrayList<>();
        final List<Seeded> owns = new ArrayList<>();

        Run(Table table, long seed, double scale) {
            this.table = table;
            this.seed = seed;
            this.fx = new Seeded(seed ^ 0x5DEECE66DL);
            this.scale = scale;
        }

        double rnd(double a, double b) {
            return a + fx.nextDouble() * (b - a);
        }

        Seeded own() {
            Seeded s = new Seeded(seed * 31 + next++);
            owns.add(s);
            return s;
        }

        Old oldSpawn(WaterBit.Kind kind, double x, double y, double z, double vx, double vy, double vz, double life, double size, float alpha) {
            out.add("bit " + kind, x, y, z, vx, vy, vz, life, size, alpha);
            if (kind == WaterBit.Kind.POP) out.pops++;
            if (kind == WaterBit.Kind.RISE) out.rises++;
            Old o = new Old(this, kind, x, y, z, vx, vy, vz, life, size, alpha, frames(kind), own());
            olds.add(o);
            return o;
        }

        @Override public WaterBit bit(WaterBit.Kind kind, double x, double y, double z, double vx, double vy, double vz, double life, double size,
                float alpha) {
            out.add("bit " + kind, x, y, z, vx, vy, vz, life, size, alpha);
            if (kind == WaterBit.Kind.POP) out.pops++;
            if (kind == WaterBit.Kind.RISE) out.rises++;
            Seeded own = own();
            own.nextFloat(); // SingleQuadParticle's quad size, drawn in the particle's constructor before the bit is made
            WaterBit b = new WaterBit(kind, x, y, z, vx, vy, vz, life, size, alpha, frames(kind), own);
            bits.add(b);
            return b;
        }

        @Override public void ring(double x, double y, double z, double delay, double life, double s0, double s1, float a, boolean adv) {
            out.add("ring " + adv, x, y, z, delay, life, s0, s1, a);
            out.rings++;
        }

        @Override public int scaled(int n) {
            return n <= 0 ? 0 : (int) Math.round(n * scale);
        }

        @Override public void sound(Sound sound, double x, double y, double z, float volume, float pitch) {
            throw new UnsupportedOperationException();
        }

        @Override public void smoke(double x, double y, double z, double vx, double vy, double vz) {
            throw new UnsupportedOperationException();
        }

        @Override public void crumb(int bx, int by, int bz, double x, double y, double z, double vx, double vy, double vz) {
            throw new UnsupportedOperationException();
        }

        @Override public void push(double x, double y, double z, double power, boolean incendiary) {
            throw new UnsupportedOperationException();
        }
    }

    static int frames(WaterBit.Kind kind) {
        return switch (kind) {
            case MIST -> 8;
            case POP -> 5;
            default -> 1;
        };
    }

    static final float[] AT = {0F, 0.25F, 0.5F, 0.999F};

    static void look(Out out, int i, double xo, double yo, double zo, double x, double y, double z, double vx, double vy, double vz, int mode, int frame,
            boolean removed, int age, double phase) {
        out.add("tick " + i + " mode " + mode + " frame " + frame + " removed " + removed + " age " + age, xo, yo, zo, x, y, z, vx, vy, vz, phase);
    }

    // the starting bits of a frame of splashes: every kind, as WaterFx sets them up
    static void seed(SplittableRandom d, Run old, Run now, int n) {
        WaterBit.Kind[] kinds = WaterBit.Kind.values();
        for (int i = 0; i < n; i++) {
            WaterBit.Kind kind = kinds[d.nextInt(kinds.length)];
            double x = d.nextDouble(-7, 7), y = d.nextDouble(58, 66.5), z = d.nextDouble(-7, 7);
            double vx = d.nextDouble(-3, 3), vy = d.nextDouble(-3, 5), vz = d.nextDouble(-3, 3);
            double life = d.nextDouble(0.1, 6), size = d.nextDouble(0.01, 0.6);
            float alpha = (float) d.nextDouble(0.2, 1);
            float grav = d.nextBoolean() ? 20F : 0F, drag = (float) d.nextDouble(0, 2);
            int mode = d.nextInt(2);
            boolean still = d.nextBoolean();
            double gasR = d.nextDouble(0.1, 2);
            int gasN = d.nextInt(0, 120);
            double ox = d.nextDouble(-5, 5), oy = d.nextDouble(59, 64), oz = d.nextDouble(-5, 5);
            double fl = d.nextInt(4) == 0 ? 0 : 1;
            double fx = d.nextDouble(-1, 1) * fl, fy = d.nextDouble(-1, 1) * fl, fz = d.nextDouble(-1, 1) * fl;
            boolean colour = d.nextBoolean();
            Old o = old.oldSpawn(kind, x, y, z, vx, vy, vz, life, size, alpha);
            WaterBit b = now.bit(kind, x, y, z, vx, vy, vz, life, size, alpha);
            o.grav = b.grav = grav;
            o.drag = b.drag = drag;
            o.mode = b.mode = mode;
            if (kind == WaterBit.Kind.MIST) {
                o.frame(7);
                b.frame(7);
            }
            if (colour) {
                o.rCol = 0.91F;
                b.setColor(0.91F, 0.95F, 1F);
            }
            if (kind == WaterBit.Kind.GAS) {
                o.gasR = b.gas.r = gasR;
                o.gasN = b.gas.n = gasN;
                o.still = b.gas.still = still;
                o.origin = new double[] {ox, oy, oz};
                o.forward = new double[] {fx, fy, fz};
                b.gas.originX = ox;
                b.gas.originY = oy;
                b.gas.originZ = oz;
                b.gas.forwardX = fx;
                b.gas.forwardY = fy;
                b.gas.forwardZ = fz;
                o.placeGas();
                b.placeGas();
            }
        }
    }

    @Test void theBitsAsBefore() {
        SplittableRandom dice = new SplittableRandom(26);
        Out total = new Out();
        int kindsSeen = 0;
        java.util.EnumSet<WaterBit.Kind> seen = java.util.EnumSet.noneOf(WaterBit.Kind.class);
        for (int run = 0; run < 400; run++) {
            long seed = dice.nextLong();
            Table table = new Table(seed, run % 4 != 0);
            double scale = new double[] {1, 0.5, 0.25}[dice.nextInt(3)];
            Run old = new Run(table, seed, scale), now = new Run(table, seed, scale);
            WorldView world = world(table.minY);
            seed(dice, old, now, 1 + dice.nextInt(30));
            for (int tick = 0; tick < 200; tick++) {
                // the engine ticks the bits in the order made, the new ones next tick
                int n = old.olds.size();
                assertEquals(n, now.bits.size());
                for (int i = 0; i < n; i++) {
                    Old o = old.olds.get(i);
                    WaterBit b = now.bits.get(i);
                    if (o.removed != b.removed) fail("run " + run + " tick " + tick + " bit " + i + " removed " + o.removed + " / " + b.removed);
                    if (o.removed) continue;
                    // a frame before its first tick (the engine draws what was just added)
                    if (o.age == 0) for (float a : AT) {
                        boolean drawn = o.extract(a);
                        old.out.add("first " + i + " " + drawn, a, o.alpha, o.getQuadSize(a));
                        b.fade(a);
                        now.out.add("first " + i + " " + !b.hidden(a), a, b.alpha, b.quadSize(a));
                    }
                    o.tick();
                    b.tick(world, table, now, now.owns.get(i), now.fx);
                    look(old.out, i, o.xo, o.yo, o.zo, o.x, o.y, o.z, o.vx, o.vy, o.vz, o.mode, o.frame, o.removed, o.age, o.phase);
                    look(now.out, i, b.xo, b.yo, b.zo, b.x, b.y, b.z, b.vx, b.vy, b.vz, b.mode, b.frame, b.removed, b.age, b.phase);
                    if (!o.removed) for (float a : AT) {
                        boolean drawn = o.extract(a);
                        old.out.add("frame " + i + " " + drawn, a, o.alpha, o.getQuadSize(a));
                        b.fade(a);
                        now.out.add("frame " + i + " " + !b.hidden(a), a, b.alpha, b.quadSize(a));
                    }
                    seen.add(o.kind);
                    if (o.removed && o.y < table.minY) total.belowWorld++;
                }
                assertEquals(old.out.log.size(), now.out.log.size(), "run " + run + " tick " + tick);
            }
            for (int k = 0; k < old.out.log.size(); k++)
                if (!old.out.log.get(k).equals(now.out.log.get(k))) fail("run " + run + " line " + k + ":\n" + old.out.log.get(k) + "\n" + now.out.log.get(k));
            // the generators drawn as often
            assertEquals(old.fx.draws, now.fx.draws, "run " + run);
            for (int i = 0; i < old.owns.size(); i++) assertEquals(old.owns.get(i).draws, now.owns.get(i).draws, "run " + run + " bit " + i);
            total.pops += old.out.pops;
            total.rises += old.out.rises;
            total.rings += old.out.rings;
            total.log.add("" + old.out.log.size());
        }
        assertEquals(WaterBit.Kind.values().length, seen.size(), seen.toString());
        assertTrue(total.belowWorld > 50, "under the world's bottom " + total.belowWorld);
        assertTrue(total.pops > 200 && total.rises > 500 && total.rings > 20, "pops " + total.pops + ", rises " + total.rises + ", rings " + total.rings);
    }

    // the live count: up for each bit, down once when it goes, not for an older world's
    @Test void theLiveCountAsBefore() {
        WaterBit.forget();
        Seeded r = new Seeded(1);
        WaterBit a = new WaterBit(WaterBit.Kind.DROP, 0, 0, 0, 0, 0, 0, 1, 0.1, 1F, 1, r), b = new WaterBit(WaterBit.Kind.FOAM, 0, 0, 0, 0, 0, 0, 1, 0.1, 1F, 1, r);
        assertEquals(2, WaterBit.live);
        a.remove();
        a.remove();
        assertEquals(1, WaterBit.live);
        WaterBit.forget();
        b.remove();
        assertEquals(0, WaterBit.live);
    }

    // the layer and the light by kind, as getLayer and getLightCoords had them
    // the gas bubble's numbers a GAS bit's only
    @Test void gasOnlyForGas() {
        for (WaterBit.Kind k : WaterBit.Kind.values()) {
            WaterBit b = new WaterBit(k, 0, 0, 0, 0, 0, 0, 1, 0.1, 1F, 1, new Seeded(2));
            assertEquals(k == WaterBit.Kind.GAS, b.gas != null, k.name());
            b.remove();
        }
    }

    @Test void layerAndLightAsBefore() {
        for (WaterBit.Kind k : WaterBit.Kind.values()) {
            boolean opaque = switch (k) {
                case BUBBLE, RISE, POP -> true;
                default -> false;
            };
            WaterBit b = new WaterBit(k, 0, 0, 0, 0, 0, 0, 1, 0.1, 1F, 1, new Seeded(2));
            assertEquals(opaque, b.opaque(), k.name());
            assertEquals(k == WaterBit.Kind.FLASH, b.fullBright(), k.name());
            b.remove();
        }
    }

    // WaterBit allocates nothing in its tick or at a frame: every kind over the table world, the view's surfaces two held
    // ones in turn (a foam tick holds two), the sink's budget spent (its bits are the version's)
    @Test void nothingMadeInTickOrFrame() {
        Table table = new Table(7, true);
        Table.M[] held = {new Table.M(), new Table.M()};
        WaterView view = new WaterView() {
            int turn;

            @Override public boolean wet(int x, int y, int z) {
                return table.wet(x, y, z);
            }

            @Override public boolean falling(int x, int y, int z) {
                return table.falling(x, y, z);
            }

            @Override public float fluidHeight(int x, int y, int z) {
                return table.fluidHeight(x, y, z);
            }

            @Override public boolean blocksMotion(int x, int y, int z) {
                return table.blocksMotion(x, y, z);
            }

            @Override public Surface surface(double x, double y, double z) {
                Table.M m = held[turn++ & 1];
                return table.into(x, y, z, m) ? m : null;
            }

            @Override public boolean top(int bx, int bz, double y, int below) {
                return table.top(bx, bz, y, below);
            }

            @Override public Column column(double x, double y, double z) {
                throw new UnsupportedOperationException();
            }

            @Override public boolean crumbles(int x, int y, int z) {
                throw new UnsupportedOperationException();
            }
        };
        WaterFxSink sink = new WaterFxSink() {
            @Override public WaterBit bit(WaterBit.Kind kind, double x, double y, double z, double vx, double vy, double vz, double life, double size,
                    float alpha) {
                return null;
            }

            @Override public void ring(double x, double y, double z, double delay, double life, double s0, double s1, float a, boolean adv) {
            }

            @Override public int scaled(int n) {
                return n;
            }

            @Override public void sound(Sound sound, double x, double y, double z, float volume, float pitch) {
            }

            @Override public void smoke(double x, double y, double z, double vx, double vy, double vz) {
            }

            @Override public void crumb(int bx, int by, int bz, double x, double y, double z, double vx, double vy, double vz) {
            }

            @Override public void push(double x, double y, double z, double power, boolean incendiary) {
            }
        };
        WorldView world = world(table.minY);
        Seeded own = new Seeded(3), fx = new Seeded(4);
        SplittableRandom d = new SplittableRandom(5);
        int n = 4000;
        WaterBit[] bits = new WaterBit[n];
        var bean = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
        long ticks = 0, bytes = 0;
        for (int round = 0; round < 6; round++) {
            for (int i = 0; i < n; i++) {
                WaterBit.Kind kind = WaterBit.Kind.values()[i % WaterBit.Kind.values().length];
                WaterBit b = new WaterBit(kind, d.nextDouble(-7, 7), d.nextDouble(58, 66.5), d.nextDouble(-7, 7), d.nextDouble(-3, 3), d.nextDouble(-3, 5),
                        d.nextDouble(-3, 3), d.nextDouble(0.1, 4), d.nextDouble(0.01, 0.6), 1F, frames(kind), own);
                b.grav = 20F;
                b.drag = 1F;
                b.mode = i & 1;
                if (b.gas != null) {
                    b.gas.r = 1;
                    b.gas.n = 40;
                    b.gas.still = (i & 2) == 0;
                    b.gas.forwardX = 1;
                }
                bits[i] = b;
            }
            long from = bean.getCurrentThreadAllocatedBytes(), t = 0;
            for (int tick = 0; tick < 100; tick++) for (WaterBit b : bits) {
                if (b.removed) continue;
                b.tick(world, view, sink, own, fx);
                for (float a : AT) {
                    b.fade(a);
                    b.quadSize(a);
                    b.hidden(a);
                }
                t++;
            }
            long used = bean.getCurrentThreadAllocatedBytes() - from;
            for (WaterBit b : bits) b.remove();
            // the first rounds warm up (the interpreter, the compiler's own)
            if (round >= 3) {
                ticks += t;
                bytes += used;
            }
        }
        assertTrue(ticks > 100_000, "ticks " + ticks);
        assertEquals(0, bytes, "bytes over " + ticks + " ticks");
    }
}
