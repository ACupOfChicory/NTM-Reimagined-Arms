package acup.gunfeel.water;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import java.util.function.BooleanSupplier;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import acup.gunfeel.Vec3d;
import acup.gunfeel.host.WorldView;
import acup.gunfeel.water.WaterBitSameTest.Seeded;
import acup.gunfeel.water.WaterBitSameTest.Table;

// WaterSplash against WaterFx's own lines before core (26.2, main badf67f), copied as they were but for the level: the
// level's water and blocks come from WaterBitSameTest's table world, the same answers to both; the game's Vec3,
// Direction and BlockPos are small copies of their arithmetic here; ThreadLocalRandom is one seeded generator, the same
// for both, drawn in the sink as the version's spawn draws it (the sprites of a drop and a foam). What both make (bits
// and how they were set up, rings, sounds, smoke, crumbs, the push of a blast, the bodies stopped, the jets of later
// ticks), op for op over a few hundred thousand random events, shots, blasts and ticks, bit for bit.
class WaterSplashSameTest {
    // ---- the game's types the old lines use, their arithmetic as 26.2 has it

    enum Direction {
        DOWN(0, -1, 0), UP(0, 1, 0), NORTH(0, 0, -1), SOUTH(0, 0, 1), WEST(-1, 0, 0), EAST(1, 0, 0);

        final int sx, sy, sz;

        Direction(int sx, int sy, int sz) {
            this.sx = sx;
            this.sy = sy;
            this.sz = sz;
        }

        Axis getAxis() {
            return sx != 0 ? Axis.X : sy != 0 ? Axis.Y : Axis.Z;
        }

        Direction getOpposite() {
            return values()[ordinal() ^ 1];
        }

        enum Axis {
            X, Y, Z
        }
    }

    static final class Vec3 {
        static final Vec3 ZERO = new Vec3(0.0, 0.0, 0.0);
        final double x, y, z;

        Vec3(double x, double y, double z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        static Vec3 mc(Vec3d v) {
            return new Vec3(v.x(), v.y(), v.z());
        }

        Vec3 add(Vec3 v) {
            return new Vec3(x + v.x, y + v.y, z + v.z);
        }

        Vec3 scale(double f) {
            return new Vec3(x * f, y * f, z * f);
        }

        Vec3 normalize() {
            double d = Math.sqrt(x * x + y * y + z * z);
            return d < 1.0E-5F ? ZERO : new Vec3(x / d, y / d, z / d);
        }

        double lengthSqr() {
            return x * x + y * y + z * z;
        }

        double distanceTo(Vec3 v) {
            double dx = v.x - x, dy = v.y - y, dz = v.z - z;
            return Math.sqrt(dx * dx + dy * dy + dz * dz);
        }

        double distanceToSqr(Vec3 v) {
            double dx = v.x - x, dy = v.y - y, dz = v.z - z;
            return dx * dx + dy * dy + dz * dz;
        }

        Vec3 relative(Direction d, double dist) {
            return new Vec3(x + dist * d.sx, y + dist * d.sy, z + dist * d.sz);
        }
    }

    record BlockPos(int x, int y, int z) {
        int getY() {
            return y;
        }

        static BlockPos containing(double x, double y, double z) {
            return new BlockPos(floor(x), floor(y), floor(z));
        }

        static BlockPos containing(Vec3 v) {
            return containing(v.x, v.y, v.z);
        }

        // Mth.floor
        static int floor(double v) {
            int i = (int) v;
            return v < i ? i - 1 : i;
        }
    }

    // WaterEvents.Event's fields the lines read, and the pellet the version works out of the round
    record Ev(LiquidEvents.Type type, Vec3 at, Direction face, Vec3 normal, double f, WaterClass cls, LiquidEvents.Kind kind, LiquidEvents.Liquid liquid,
            Vec3 flow, double depth, double under, Vec3 dir, boolean pellet) {
    }

    record Blast(Vec3 at, float size, boolean incendiary, boolean inWater, @Nullable Vec3 surface, LiquidEvents.Liquid liquid) {
    }

    // ---- what both make, written down; the version's spawn (the budget, the sprites' draws) for both

    static final class Run implements WaterFxSink {
        final Table table;
        final Seeded fx;
        final long seed;
        final double scale;
        final WaterBitSameTest.Out out = new WaterBitSameTest.Out();
        final List<WaterBit> bits = new ArrayList<>();
        final List<Seeded> owns = new ArrayList<>();
        BooleanSupplier room;

        Run(Table table, long seed, double scale) {
            this.table = table;
            this.seed = seed;
            this.fx = new Seeded(seed ^ 0x5DEECE66DL);
            this.scale = scale;
        }

        @Override public WaterBit bit(WaterBit.Kind kind, double x, double y, double z, double vx, double vy, double vz, double life, double size,
                float alpha) {
            if (!room.getAsBoolean()) {
                out.add("full " + kind);
                return null;
            }
            if (kind == WaterBit.Kind.DROP) fx.nextInt(4);
            if (kind == WaterBit.Kind.FOAM) fx.nextInt(3);
            out.add("bit " + kind, x, y, z, vx, vy, vz, life, size, alpha);
            Seeded own = new Seeded(seed * 31 + owns.size());
            owns.add(own);
            WaterBit b = new WaterBit(kind, x, y, z, vx, vy, vz, life, size, alpha, WaterBitSameTest.frames(kind), own);
            bits.add(b);
            return b;
        }

        @Override public void ring(double x, double y, double z, double delay, double life, double s0, double s1, float a, boolean adv) {
            out.add("ring " + adv, x, y, z, delay, life, s0, s1, a);
        }

        @Override public int scaled(int n) {
            return n <= 0 ? 0 : (int) Math.round(n * scale);
        }

        @Override public void sound(Sound sound, double x, double y, double z, float volume, float pitch) {
            out.add("sound " + sound, x, y, z, volume, pitch);
        }

        @Override public void smoke(double x, double y, double z, double vx, double vy, double vz) {
            out.add("smoke", x, y, z, vx, vy, vz);
        }

        @Override public void crumb(int bx, int by, int bz, double x, double y, double z, double vx, double vy, double vz) {
            out.add("crumb " + bx + " " + by + " " + bz, x, y, z, vx, vy, vz);
        }

        @Override public void push(double x, double y, double z, double power, boolean incendiary) {
            out.add("push " + incendiary, x, y, z, power);
        }

        // the bits as the effects left them set up
        void bitsDown() {
            for (WaterBit b : bits) {
                out.add("bit " + b.kind + " mode " + b.mode, b.x, b.y, b.z, b.xo, b.yo, b.zo, b.vx, b.vy, b.vz, b.grav, b.drag, b.r, b.g, b.b, b.alpha,
                        b.quadSize, b.frame);
                if (b.gas != null) out.add("gas " + b.gas.n + " " + b.gas.still, b.gas.r, b.gas.originX, b.gas.originY, b.gas.originZ, b.gas.forwardX,
                        b.gas.forwardY, b.gas.forwardZ);
            }
        }
    }

    // ---- the old lines (WaterFx, main badf67f), the game's calls in their place

    static final class Old {
        static final int TICK_BUDGET = 1500, LIVE_MAX = 5000;
        final Table table;
        final Run sink;
        final Seeded fx;
        private long budgetTick = Long.MIN_VALUE;
        private int budget;
        int blasts, plumes;

        Old(Table table, Run sink) {
            this.table = table;
            this.sink = sink;
            this.fx = sink.fx;
        }

        double rnd(double a, double b) {
            return a + fx.nextDouble() * (b - a);
        }

        int scaled(int n) {
            return sink.scaled(n);
        }

        WaterBit spawn(WaterBit.Kind kind, double x, double y, double z, double vx, double vy, double vz, double life, double size, float alpha) {
            return sink.bit(kind, x, y, z, vx, vy, vz, life, size, alpha);
        }

        boolean pellet(Ev e) {
            return e.pellet();
        }

        boolean wet(BlockPos p) {
            return table.wet(p.x(), p.y(), p.z());
        }

        // ---- the strength of a splash by the bullet: the sandbox's weapons (9 mm 0.55, 7.62 1, .50 1.8, a pellet 0.4) ----
        double power(WaterClass cls) {
            return switch (cls.name()) {
                case "PISTOL" -> 0.55;
                case "RIFLE", "AP", "SLUG" -> 1.0;
                case "HEAVY" -> 1.8;
                case "SHOT" -> 0.4;
                case "DART" -> 0.45;
                case "GRENADE", "ROCKET" -> 1.4;
                default -> 0.6;
            };
        }

        // handle's switch
        void event(Ev e) {
            switch (e.type()) {
                case ENTER -> enter(e);
                case SKIP -> skip(e);
                case EXIT -> exit(e);
                case STOP -> stop(e);
                case BOTTOM -> bottom(e);
            }
        }

        // clientTick's part for the delayed effects
        void tick() {
            long now = ++ticks;
            int n = LATER.size();
            for (int i = 0; i < n; i++) {
                Later l = LATER.poll();
                if (l == null) break;
                if (l.at() <= now) l.run().run();
                else LATER.add(l);
            }
        }

        private boolean room() {
            long t = table.time;
            if (t != budgetTick) {
                budgetTick = t;
                budget = (int) (TICK_BUDGET * sink.scale);
            }
            if (budget <= 0 || WaterBit.live >= LIVE_MAX) return false;
            budget--;
            return true;
        }

        private @Nullable WaterBit drop(double x, double y, double z, double vx, double vy, double vz, double life,
                double size, float a) {
            WaterBit p = spawn(WaterBit.Kind.DROP, x, y, z, vx, vy, vz, life, size * 1.4, a);
            if (p != null) {
                p.grav = 20F;
                p.drag = 0.4F;
            }
            return p;
        }

        private void mist(double x, double y, double z, double vx, double vy, double vz, double life, double size, float a) {
            WaterBit p = spawn(WaterBit.Kind.MIST, x, y, z, vx, vy, vz, life, size, a);
            if (p != null) p.drag = 1.8F;
        }

        private void foam(double x, double y, double z, double vx, double vz, double life, int mode, double vy) {
            WaterBit p = spawn(WaterBit.Kind.FOAM, x, y, z, vx, vy, vz, life, rnd(0.24, 0.38), 0.95F);
            if (p != null) p.mode = mode;
        }

        // a splash's strength: the class's, a pellet's never under 0.8 (the owner asked for more and bigger drops), less
        // as the bullet slowed
        private double strength(Ev e) {
            double p = power(e.cls()) * Math.max(0.35, Math.min(1, e.f()));
            return pellet(e) ? Math.max(p, 0.8) : p;
        }

        private void enter(Ev e) {
            if (e.liquid() == LiquidEvents.Liquid.LAVA) return;
            double p = strength(e);
            if (e.kind() == LiquidEvents.Kind.FALLING) {
                Vec3 n = e.normal();
                if (e.face().getAxis() == Direction.Axis.Y) n = new Vec3(-e.dir().x, 0, -e.dir().z);
                double l = Math.hypot(n.x, n.z);
                if (l < 1e-6) n = new Vec3(1, 0, 0);
                else n = new Vec3(n.x / l, 0, n.z / l);
                splashFall(e.at(), e.dir(), n, p);
                sound(e.at(), e.cls(), p, pellet(e));
                return;
            }
            WaterView.Column s = table.column(e.at().x, e.at().y + 0.05, e.at().z);
            if (s == null) s = new WaterBitSameTest.Table.C(e.at().y, e.flow().x, e.flow().z, e.flow().lengthSqr() < 1e-9, e.depth());
            splashSurface(e.at(), e.dir(), s, p, false, false);
            sound(e.at(), e.cls(), p, pellet(e));
        }

        private void skip(Ev e) {
            double p = strength(e);
            WaterView.Column s = table.column(e.at().x, e.at().y + 0.05, e.at().z);
            if (s == null) return;
            // the plume goes on the way the bullet came in: the event's dir is the new one, its vertical mirrored back
            Vec3 in = new Vec3(e.dir().x, -Math.abs(e.dir().y), e.dir().z);
            splashSurface(e.at(), in, s, p, false, true);
            sound(e.at(), e.cls(), p * 0.7, pellet(e));
        }

        // out of the water into the air: under the surface going up (fired from under water) a crown and rings; through
        // a stream's far side a fan of drops, if air is there
        private void exit(Ev e) {
            if (e.liquid() == LiquidEvents.Liquid.LAVA) return;
            double p = strength(e), sq = Math.sqrt(p);
            Vec3 at = e.at(), d = e.dir();
            if (e.face() == Direction.UP && e.kind() != LiquidEvents.Kind.FALLING) {
                WaterView.Column s = table.column(at.x, at.y + 0.05, at.z);
                double y0 = (s != null ? s.y() : at.y) + 0.02;
                int n = scaled((int) Math.round(18 * p));
                for (int i = 0; i < n; i++) {
                    double a = rnd(0, Math.PI * 2), out = rnd(0.3, 1.2) * sq, up = rnd(1.5, 4.0) * sq;
                    drop(at.x + Math.cos(a) * 0.05, y0, at.z + Math.sin(a) * 0.05, Math.cos(a) * out + d.x * 2 * sq, up, Math.sin(a) * out + d.z * 2 * sq,
                            rnd(0.9, 1.5), rnd(0.12, 0.22) * Math.min(1.3, sq), 1F);
                }
                int m = scaled((int) Math.round(3 + 3 * p));
                for (int i = 0; i < m; i++)
                    mist(at.x + rnd(-.15, .15), y0 + rnd(0.05, 0.3), at.z + rnd(-.15, .15), rnd(-.4, .4) * sq, rnd(0.3, 1.0) * sq, rnd(-.4, .4) * sq,
                            rnd(1.0, 1.8), rnd(0.4, 0.7) * sq, 0.35F);
                if (s != null) sink.ring(at.x, s.y(), at.z, 0, 1.1, 0.2 * sq, 1.2 * sq, 0.6F, !s.still());
                sound(at, e.cls(), p * 0.6, pellet(e));
                return;
            }
            // a stream's far side, or the side of water against air: the fan
            BlockPos past = BlockPos.containing(at.add(d.scale(0.05)));
            if (table.blocksMotion(past.x(), past.y(), past.z()) || table.wet(past.x(), past.y(), past.z())) return;
            int nb = scaled((int) Math.round(12 * p));
            for (int i = 0; i < nb; i++)
                drop(at.x + d.x * 0.02, at.y, at.z + d.z * 0.02, d.x * rnd(2, 5) + rnd(-1, 1), d.y * rnd(2, 5) + rnd(-.5, 1) - 2,
                        d.z * rnd(2, 5) + rnd(-1, 1), rnd(0.5, 0.9), 0.14, 0.85F);
        }

        // the water stopped it: a puff of bubbles where it stopped, a quiet bubbling; lava: smoke and a hiss
        private void stop(Ev e) {
            Vec3 at = e.at();
            if (e.liquid() == LiquidEvents.Liquid.LAVA) {
                for (int i = 0; i < 4; i++) sink.smoke(at.x + rnd(-.1, .1), at.y + 0.1, at.z + rnd(-.1, .1), 0, 0.05, 0);
                sink.sound(WaterFxSink.Sound.EXTINGUISH, at.x, at.y, at.z, 0.25F, 1.6F + (float) rnd(0, 0.4));
                return;
            }
            int n = scaled(6);
            for (int j = 0; j < n; j++)
                spawn(WaterBit.Kind.RISE, at.x + rnd(-.05, .05), at.y + rnd(-.05, .05), at.z + rnd(-.05, .05), rnd(-.2, .2), rnd(0.2, 0.6),
                        rnd(-.2, .2), 10, rnd(0.05, 0.1), 1F);
            if (quietSounds()) sink.sound(WaterFxSink.Sound.POP, at.x, at.y, at.z, 0.25F,
                    1.2F + (float) rnd(0, 0.3));
            sink.out.add("stopped");
        }

        // through shallow water into the bottom: crumbs of the block (BlockParticleOption) and a few bubbles
        private void bottom(Ev e) {
            // e.pos() is the water cell; the block hit is behind its face
            BlockPos state = BlockPos.containing(e.at().relative(e.face().getOpposite(), 0.01));
            if (!table.crumbles(state.x(), state.y(), state.z())) return;
            double p = strength(e), sq = Math.sqrt(p);
            Vec3 at = e.at().add(e.normal().scale(0.05));
            int n = scaled((int) Math.round(6 + 6 * p));
            for (int i = 0; i < n; i++) {
                double sp = Math.min(1.4, sq);
                sink.crumb(state.x(), state.y(), state.z(), at.x, at.y, at.z, rnd(-1, 1) * sp * 0.05, rnd(1.5, 3.5) * sp * 0.05, rnd(-1, 1) * sp * 0.05);
            }
            int b = scaled(4);
            for (int j = 0; j < b; j++)
                spawn(WaterBit.Kind.RISE, at.x + rnd(-.05, .05), at.y + 0.05, at.z + rnd(-.05, .05), rnd(-.2, .2), rnd(0.3, 0.7), rnd(-.2, .2), 6,
                        rnd(0.05, 0.1), 1F);
        }

        private void trail(java.util.List<Vec3d[]> wet) {
            int made = 0;
            for (acup.gunfeel.Vec3d[] span : wet) {
                Vec3 a = Vec3.mc(span[0]), b = Vec3.mc(span[1]);
                double len = a.distanceTo(b);
                int n = Math.min(40 - made, scaled((int) Math.floor(len / 0.12)));
                for (int i = 0; i < n; i++) {
                    double t = fx.nextDouble();
                    double x = a.x + (b.x - a.x) * t + rnd(-.03, .03), y = a.y + (b.y - a.y) * t + rnd(-.03, .03), z = a.z + (b.z - a.z) * t;
                    if (!wet(BlockPos.containing(x, y, z))) continue;
                    spawn(WaterBit.Kind.RISE, x, y, z, rnd(-.1, .1), rnd(0.2, 0.5), rnd(-.1, .1), 10, rnd(0.05, 0.09), 1F);
                }
                made += n;
                if (made >= 40) break;
            }
        }

        // ---- the splash on a surface (still, sloped, shallow), the sandbox's splashSurface ----
        void splashSurface(Vec3 p, Vec3 d, WaterView.Column s, double power, boolean boom, boolean skipped) {
            double sq = Math.sqrt(power);
            double fm = Math.hypot(s.fx(), s.fz()), fdx = fm > 0 ? s.fx() / fm : 0, fdz = fm > 0 ? s.fz() / fm : 0;
            double elev = Math.toDegrees(Math.asin(Math.min(1, -d.y))), steep = Math.clamp((elev - 10) / 50, 0, 1);
            double hl = Math.hypot(d.x, d.z);
            double hx = hl > 1e-9 ? d.x / hl : 0, hz = hl > 1e-9 ? d.z / hl : 0;
            boolean rico = (skipped || elev < 20) && !boom;
            boolean thin = s.depth() < 0.55;
            double y0 = s.y() + 0.02;
            double fs = WaterBit.FLOW_SPEED;
            // the crown: leans the way the bullet went, and downstream on a flow
            int n = scaled((int) Math.round((boom ? 90 : 28) * power * (rico ? 0.35 : 0.5 + steep * 0.6) * (thin ? 0.6 : 1)));
            for (int i = 0; i < n; i++) {
                double a = rnd(0, Math.PI * 2), cx = Math.cos(a), cz = Math.sin(a), fw = Math.max(0, cx * hx + cz * hz), dw = (cx * fdx + cz * fdz) * fm;
                double out = rnd(0.8, 2.4) * sq * (1 + (1 - steep) * 0.9 * fw) * (1 + 0.5 * dw);
                double up = rnd(1.6, 4.2) * sq * (0.45 + 0.55 * steep) * (1 + fw * (1 - steep) * 0.5) * (1 + 0.25 * dw) * (thin ? 0.7 : 1);
                WaterBit k = drop(p.x + cx * 0.12 * sq, y0, p.z + cz * 0.12 * sq, cx * out + fdx * fm * fs * 0.8, up, cz * out + fdz * fm * fs * 0.8,
                        rnd(1.2, 1.8), rnd(0.14, 0.26) * Math.min(1.3, sq), 1F);
                if (k != null) k.mode = 1;
            }
            // the jet: 2-4 ticks late, only steep and over deep enough water
            int jet = 0;
            if (!thin && !rico && (steep > 0.35 || boom)) {
                jet = scaled((int) Math.round((boom ? 40 : 8 + 10 * power) * (boom ? 1 : steep)));
                double delay = boom ? 0.05 : 0.11 + 0.06 * sq;
                int jn = jet;
                later(delay, () -> {
                    for (int i = 0; i < jn; i++) {
                        double f = (double) i / jn, spd = (boom ? 7 : 3.5) * sq * (0.45 + f * 0.9) + rnd(-.3, .3);
                        WaterBit k = drop(p.x + rnd(-.04, .04) * sq, y0, p.z + rnd(-.04, .04) * sq, rnd(-.25, .25) + fdx * fm * 0.9, spd,
                                rnd(-.25, .25) + fdz * fm * 0.9, rnd(1.3, 2.2), (0.14 + f * 0.12) * Math.min(1.3, sq), 1F);
                        if (k != null) k.mode = 1;
                    }
                });
            }
            // a skip: the plume goes on along the bullet
            int plume = 0;
            if (rico) {
                plume = scaled((int) Math.round(26 * power * (1 - Math.min(elev, 20) / 20) + 6));
                double rx = d.x, ry = Math.abs(d.y) * 0.7 + 0.12, rz = d.z, rl = Math.sqrt(rx * rx + ry * ry + rz * rz);
                for (int i = 0; i < plume; i++) {
                    double sp = rnd(4, 11) * sq;
                    WaterBit k = drop(p.x, y0, p.z, (rx / rl + rnd(-.12, .12)) * sp, (ry / rl + rnd(-.05, .12)) * sp, (rz / rl + rnd(-.12, .12)) * sp,
                            rnd(0.7, 1.3), rnd(0.1, 0.18) * Math.min(1.3, sq), 0.95F);
                    if (k != null) k.mode = 1;
                }
            }
            // rings: flat on the surface, drifting at half the flow, growing only downstream
            int rings = boom ? 3 : (rico ? 1 : 2);
            for (int i = 0; i < rings; i++)
                sink.ring(p.x + (rico ? hx * 0.4 : 0), s.y(), p.z + (rico ? hz * 0.4 : 0), i * 0.22, 1.3 + i * 0.2, 0.25 * sq,
                        (1.6 + i * 0.6) * sq * (boom ? 1.6 : 1), 0.75F - i * 0.15F, fm > 0.01);
            int nf = scaled((int) Math.round((boom ? 40 : 8) + 6 * power));
            for (int i = 0; i < nf; i++) {
                double a = rnd(0, Math.PI * 2), r = rnd(0, 0.25) * sq, v = rnd(0.2, 0.9) * sq;
                foam(p.x + Math.cos(a) * r, y0, p.z + Math.sin(a) * r, Math.cos(a) * v, Math.sin(a) * v, rnd(2.5, 5), 0, 0);
            }
            int nb = 0;
            if (!thin) {
                nb = scaled((int) Math.round((boom ? 60 : 12) * power * (rico ? 0.3 : 1)));
                double depth = Math.min(s.depth() - 0.2, (boom ? 2 : 1.6) * sq * (rico ? 0.2 : 1));
                for (int i = 0; i < nb; i++) {
                    double t = rnd(0, 1) * depth / Math.max(0.2, -d.y);
                    spawn(WaterBit.Kind.BUBBLE, p.x + d.x * t + rnd(-.08, .08), Math.max(s.y() - s.depth() + 0.1, p.y + d.y * t), p.z + d.z * t + rnd(-.08, .08),
                            fdx * fm * fs, rnd(0.9, 1.8), fdz * fm * fs, 6, rnd(0.1, 0.16) * (boom ? 1.4 : 1), 0.9F);
                }
            }
            int nm = scaled((int) Math.round((boom ? 28 : 4) + 5 * power));
            for (int i = 0; i < nm; i++)
                mist(p.x + rnd(-.2, .2) * sq, y0 + rnd(0.1, 0.5) * sq, p.z + rnd(-.2, .2) * sq, rnd(-.6, .6) * sq + (rico ? hx * 2 : 0) + fdx * fm * fs,
                        rnd(0.3, 1.4) * sq, rnd(-.6, .6) * sq + (rico ? hz * 2 : 0) + fdz * fm * fs, rnd(1.2, 2.2), rnd(0.5, 0.9) * sq, 0.35F);
        }

        // ---- a waterfall: no rings and no jet; spray out along the face's normal and down with the stream, foam that
        // sticks to it and falls with it ----
        void splashFall(Vec3 p, Vec3 d, Vec3 n, double power) {
            double sq = Math.sqrt(power), nx = n.x, nz = n.z, fall = WaterBit.FALL_SPEED;
            int k = scaled((int) Math.round(26 * power));
            for (int i = 0; i < k; i++) {
                double out = rnd(1, 3.6) * sq, side = rnd(-2.4, 2.4) * sq;
                WaterBit q = drop(p.x + nx * 0.05 + rnd(-.08, .08) * Math.abs(nz), p.y + rnd(-.08, .08), p.z + nz * 0.05 + rnd(-.08, .08) * Math.abs(nx),
                        nx * out + side * Math.abs(nz) - d.x * 0.4 * sq, rnd(-1.2, 2.2) * sq - fall * 0.35, nz * out + side * Math.abs(nx) - d.z * 0.4 * sq,
                        rnd(0.9, 1.5), rnd(0.12, 0.22) * Math.min(1.3, sq), 1F);
                if (q != null) q.mode = 1;
            }
            int nf = scaled((int) Math.round(10 + 6 * power));
            for (int i = 0; i < nf; i++)
                foam(p.x + nx * 0.04 + rnd(-.25, .25) * sq * Math.abs(nz), p.y + rnd(-.2, .3) * sq, p.z + nz * 0.04 + rnd(-.25, .25) * sq * Math.abs(nx), 0, 0,
                        rnd(3, 5), 1, -rnd(1, 4));
            int nm = scaled((int) Math.round(4 + 4 * power));
            for (int i = 0; i < nm; i++)
                mist(p.x + nx * 0.3, p.y + rnd(-.2, .2), p.z + nz * 0.3, nx * rnd(0.4, 1.4) * sq + rnd(-.5, .5) * Math.abs(nz), -fall * 0.25 + rnd(-.3, .3),
                        nz * rnd(0.4, 1.4) * sq + rnd(-.5, .5) * Math.abs(nx), rnd(1.2, 2), rnd(0.5, 0.8) * sq, 0.35F);
        }

        // ---- sounds: vanilla splashes by strength; one shot's pellets do not each play one ----
        private long soundTick = Long.MIN_VALUE;
        private int sounds;

        private boolean quietSounds() {
            long t = table.time;
            if (t != soundTick) {
                soundTick = t;
                sounds = 0;
            }
            return sounds++ < 3;
        }

        private void sound(Vec3 at, WaterClass cls, double power, boolean pellet) {
            if (!quietSounds()) return;
            WaterFxSink.Sound ev;
            float vol;
            if (cls.explosive || power >= 1.5) {
                ev = WaterFxSink.Sound.SPLASH_HIGH;
                vol = 0.6F;
            } else if (pellet || power < 0.8) {
                ev = WaterFxSink.Sound.BOBBER;
                vol = 0.5F;
            } else {
                ev = WaterFxSink.Sound.SPLASH;
                vol = 0.5F;
            }
            sink.sound(ev, at.x, at.y, at.z, vol, 0.9F + (float) rnd(0, 0.3));
        }

        // ---- delayed effects (the jet), run on the client tick ----
        private record Later(long at, Runnable run) {
        }

        private final java.util.ArrayDeque<Later> LATER = new java.util.ArrayDeque<>();

        private long ticks;

        private void later(double seconds, Runnable r) {
            LATER.add(new Later(ticks + Math.max(1, Math.round(seconds * 20)), r));
        }

        private long gasTick = Long.MIN_VALUE;
        private Vec3 gasAt = Vec3.ZERO;

        public boolean wetAt(Vec3 p) {
            BlockPos pos = BlockPos.containing(p);
            return table.wet(pos.x(), pos.y(), pos.z()) && p.y < pos.getY() + table.fluidHeight(pos.x(), pos.y(), pos.z());
        }

        public void fired(Vec3 muzzle, Vec3 dir, @Nullable String config) {
            if (!wetAt(muzzle)) return;
            // the pellets of one shot come as several tracers: one bubble for them
            long tick = table.time;
            if (tick == gasTick && muzzle.distanceToSqr(gasAt) < 0.25) return;
            gasTick = tick;
            gasAt = muzzle;
            double r = gasRadius(config);
            WaterBit g = spawn(WaterBit.Kind.GAS, muzzle.x, muzzle.y, muzzle.z, 0, 0, 0, 0.3, 0.001, 1F);
            if (g == null) return;
            g.gas.r = r;
            g.gas.n = (int) Math.round(8 + 44 * r);
            g.gas.originX = muzzle.x;
            g.gas.originY = muzzle.y;
            g.gas.originZ = muzzle.z;
            Vec3 forward = dir.lengthSqr() > 1e-9 ? dir.normalize() : Vec3.ZERO;
            g.gas.forwardX = forward.x;
            g.gas.forwardY = forward.y;
            g.gas.forwardZ = forward.z;
            g.placeGas();
        }

        // the gas bubble's radius by calibre (the owner's numbers): p22 .15, p9 .25, m357 .3, m44 .32, r556 .3, r762 .35,
        // bmg50 .5, b75 .3, g12 .4, g10 .45, stone .35
        private static final java.util.Map<String, Double> GAS = java.util.Map.ofEntries(java.util.Map.entry("p22", .15), java.util.Map.entry("p9", .25),
                java.util.Map.entry("m357", .3), java.util.Map.entry("m44", .32), java.util.Map.entry("r556", .3), java.util.Map.entry("r762", .35),
                java.util.Map.entry("bmg50", .5), java.util.Map.entry("b75", .3), java.util.Map.entry("g12", .4), java.util.Map.entry("g10", .45),
                java.util.Map.entry("stone", .35));

        double gasRadius(@Nullable String config) {
            String cal = calibre(config);
            Double r = cal == null ? null : GAS.get(cal);
            return r != null ? r : 0.3;
        }

        // "m44" of hbm:ammo_standard_m44_jhp
        @Nullable String calibre(@Nullable String config) {
            String id = config;
            if (id == null) return null;
            int cut = id.indexOf('_');
            return cut < 0 ? id : id.substring(0, cut);
        }

        public void blastAt(Blast b) {
            if (b.liquid() == LiquidEvents.Liquid.LAVA) return;
            double depth = b.surface() == null ? Double.POSITIVE_INFINITY : b.surface().y - b.at().y;
            if (b.inWater() && depth > 0.5) blast(b.at(), b.size(), b.incendiary());
            if (b.surface() == null) return;
            double k = depth <= 1 ? 1 : 1 - (depth - 1) / Math.max(1, b.size());
            if (k > 0.1) blastPlume(b.surface(), (float) (b.size() * k));
        }

        public void blast(Vec3 at, float size, boolean incendiary) {
            blasts++;
            blastPower(at, Math.clamp(size * 0.25, 0.2, 2.0), incendiary);
        }

        // the same in the demo's units (a round's charge: r762_he .35, bmg50_he .55, b75_exp .7, g12_explosive .6,
        // g10_explosive .25, b75_inc .25)
        void blastPower(Vec3 at, double p, boolean inc) {
            WaterBit g = spawn(WaterBit.Kind.GAS, at.x, at.y, at.z, 0, 0, 0, 0.3, 0.001, 1F);
            if (g != null) {
                g.gas.r = p;
                g.gas.n = (int) Math.round(20 + 80 * p);
                g.gas.originX = at.x;
                g.gas.originY = at.y;
                g.gas.originZ = at.z;
                g.gas.still = true;
                g.placeGas();
            }
            WaterBit f = spawn(WaterBit.Kind.FLASH, at.x, at.y, at.z, 0, 0, 0, 0.1, p * (inc ? 2.4 : 1.6), 0.9F);
            if (f != null) {
                if (inc) f.setColor(1F, 0.63F, 0.25F);
                else f.setColor(1F, 0.96F, 0.82F);
            }
            int n = scaled((int) Math.round(30 * p));
            for (int j = 0; j < n; j++) {
                double dx = rnd(-1, 1), dy = rnd(-.2, 1), dz = rnd(-1, 1), l = Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (l < 1e-6) continue;
                WaterBit q = spawn(WaterBit.Kind.DEBRIS, at.x, at.y + 0.05, at.z, dx / l * rnd(.5, 2), dy / l * rnd(.5, 2), dz / l * rnd(.5, 2), 0.8,
                        0.05, 1F);
                if (q != null) q.setColor(0.91F, 0.95F, 1F);
            }
            sink.push(at.x, at.y, at.z, p, inc);
            sink.sound(WaterFxSink.Sound.EXPLODE, at.x, at.y, at.z, (float) Math.min(1.0, 0.3 + p), 0.6F);
        }

        // A blast at the surface or within a block under it: a column of water instead of a fireball, a tall fountain of
        // drops and water dust, rings and foam. size = NTM's explosion size in blocks.
        public void blastPlume(Vec3 at, float size) {
            WaterView.Column s = table.column(at.x, at.y + 1.2, at.z);
            if (s == null) return;
            plumes++;
            double p = Math.clamp(size * 0.85, 0.5, 6.0);
            splashSurface(new Vec3(at.x, s.y(), at.z), new Vec3(0, -1, 0), s, p, true, false);
            sink.sound(WaterFxSink.Sound.SPLASH_HIGH, at.x, s.y(), at.z, 1F, 0.7F);
        }
    }

    // ---- one side of the comparison: the ops in the old one's terms or core's

    interface Side {
        void event(Ev e, LiquidEvents.Hit h);

        void trail(List<Vec3d[]> wet);

        void fired(Vec3d muzzle, Vec3d dir, @Nullable String ammo);

        void blastAt(Blast b, Vec3d at, @Nullable Vec3d surface);

        void blast(Vec3d at, float size, boolean inc);

        void plume(Vec3d at, float size);

        void tick();

        int blasts();

        int plumes();
    }

    static Vec3 mc(Vec3d v) {
        return Vec3.mc(v);
    }

    static Side old(Table table, Run run) {
        Old o = new Old(table, run);
        run.room = o::room;
        return new Side() {
            @Override public void event(Ev e, LiquidEvents.Hit h) {
                o.event(e);
            }

            @Override public void trail(List<Vec3d[]> wet) {
                o.trail(wet);
            }

            @Override public void fired(Vec3d muzzle, Vec3d dir, @Nullable String ammo) {
                o.fired(mc(muzzle), mc(dir), ammo);
            }

            @Override public void blastAt(Blast b, Vec3d at, @Nullable Vec3d surface) {
                o.blastAt(b);
            }

            @Override public void blast(Vec3d at, float size, boolean inc) {
                o.blast(mc(at), size, inc);
            }

            @Override public void plume(Vec3d at, float size) {
                o.blastPlume(mc(at), size);
            }

            @Override public void tick() {
                o.tick();
            }

            @Override public int blasts() {
                return o.blasts;
            }

            @Override public int plumes() {
                return o.plumes;
            }
        };
    }

    // core's, with what the version does around it (WaterFx: the bodies stopped after a STOP in water, the radius of
    // the round's calibre)
    static Side now(Table table, Run run) {
        WaterSplash s = new WaterSplash(table, run, run.fx);
        WorldView world = WaterBitSameTest.world(table);
        run.room = () -> s.room(table.time, run.scale);
        return new Side() {
            @Override public void event(Ev e, LiquidEvents.Hit h) {
                s.event(world, h, e.pellet());
                if (h.type() == LiquidEvents.Type.STOP && h.liquid() != LiquidEvents.Liquid.LAVA) run.out.add("stopped");
            }

            @Override public void trail(List<Vec3d[]> wet) {
                s.trail(wet);
            }

            @Override public void fired(Vec3d muzzle, Vec3d dir, @Nullable String ammo) {
                s.fired(world, muzzle, dir, WaterSplash.gasRadius(ammo));
            }

            @Override public void blastAt(Blast b, Vec3d at, @Nullable Vec3d surface) {
                s.blastAt(at, b.size(), b.incendiary(), b.inWater(), surface, b.liquid());
            }

            @Override public void blast(Vec3d at, float size, boolean inc) {
                s.blast(at, size, inc);
            }

            @Override public void plume(Vec3d at, float size) {
                s.blastPlume(at, size);
            }

            @Override public void tick() {
                s.tick();
            }

            @Override public int blasts() {
                return s.blasts;
            }

            @Override public int plumes() {
                return s.plumes;
            }
        };
    }

    static final String[] AMMO = {"m44_jhp", "p9_fmj", "r762_sp", "bmg50_he", "g12", "g10_explosive", "stone", "p22_ap", "b75_inc", "m357", "r556_fmj",
            "nosuch_round", "plain", ""};

    static Vec3d point(SplittableRandom d) {
        return new Vec3d(d.nextDouble(-6.5, 6.5), d.nextDouble(57.5, 66), d.nextDouble(-6.5, 6.5));
    }

    static Vec3d unit(SplittableRandom d, double down) {
        double x = d.nextDouble(-1, 1), y = d.nextDouble(-1, down), z = d.nextDouble(-1, 1), l = Math.sqrt(x * x + y * y + z * z);
        return l < 1e-3 ? new Vec3d(0, -1, 0) : new Vec3d(x / l, y / l, z / l);
    }

    // a run of ops, the same dice for either side
    static void play(Side side, Table table, long seed, int ops) {
        SplittableRandom d = new SplittableRandom(seed);
        WaterBit.forget();
        table.time = 0;
        LiquidEvents.Type[] types = LiquidEvents.Type.values();
        LiquidEvents.Kind[] kinds = LiquidEvents.Kind.values();
        WaterClass[] classes = WaterClass.values();
        for (int op = 0; op < ops; op++) {
            int k = d.nextInt(100);
            if (k < 55) {
                LiquidEvents.Type type = types[d.nextInt(types.length)];
                LiquidEvents.Liquid liquid = d.nextInt(10) == 0 ? LiquidEvents.Liquid.LAVA : d.nextInt(10) == 0 ? LiquidEvents.Liquid.OTHER : LiquidEvents.Liquid.WATER;
                LiquidEvents.Kind kind = kinds[d.nextInt(kinds.length)];
                int face = d.nextInt(3) == 0 ? LiquidPath.UP : d.nextInt(6);
                Vec3d at = point(d);
                Vec3d normal = new Vec3d(LiquidPath.STEP_X[face], LiquidPath.STEP_Y[face], LiquidPath.STEP_Z[face]);
                double f = d.nextDouble(0, 1.3);
                WaterClass cls = classes[d.nextInt(classes.length)];
                Vec3d flow = d.nextInt(3) == 0 ? Vec3d.ZERO : new Vec3d(d.nextDouble(-1, 1), d.nextInt(4) == 0 ? -0.5 : 0, d.nextDouble(-1, 1));
                double depth = d.nextDouble(0, 3), under = d.nextDouble(0, 2);
                Vec3d dir = unit(d, d.nextBoolean() ? 0.2 : -0.05);
                if (d.nextInt(8) == 0) dir = new Vec3d(dir.x(), 0, dir.z());
                boolean pellet = d.nextInt(4) == 0;
                Direction fd = Direction.values()[face];
                Ev e = new Ev(type, mc(at), fd, mc(normal), f, cls, kind, liquid, mc(flow), depth, under, mc(dir), pellet);
                LiquidEvents.Hit h = new LiquidEvents.Hit(type, at, face, normal, f, cls, kind, liquid, flow, depth, under, dir, BlockPos.floor(at.x()),
                        BlockPos.floor(at.y()), BlockPos.floor(at.z()), null);
                side.event(e, h);
            } else if (k < 63) {
                List<Vec3d[]> wet = new ArrayList<>();
                for (int i = 1 + d.nextInt(3); i > 0; i--) {
                    Vec3d a = point(d);
                    wet.add(new Vec3d[] {a, d.nextInt(5) == 0 ? a : a.add(unit(d, 1).scale(d.nextDouble(0, 7)))});
                }
                side.trail(wet);
            } else if (k < 70) {
                Vec3d muzzle = point(d);
                Vec3d dir = d.nextInt(10) == 0 ? new Vec3d(0, 1e-6, 0) : unit(d, 1);
                String ammo = d.nextInt(10) == 0 ? null : AMMO[d.nextInt(AMMO.length)];
                side.fired(muzzle, dir, ammo);
                // the pellets of the shot: the same tick, the same muzzle or near it
                if (d.nextInt(3) == 0) side.fired(muzzle.add(d.nextDouble(-0.6, 0.6), 0, 0), dir, ammo);
            } else if (k < 76) {
                Vec3d at = point(d);
                float size = (float) d.nextDouble(0.3, 9);
                boolean inc = d.nextBoolean(), inWater = d.nextInt(4) != 0;
                Vec3d surface = d.nextInt(5) == 0 ? null : new Vec3d(at.x(), at.y() + d.nextDouble(-0.4, 4), at.z());
                LiquidEvents.Liquid liquid = d.nextInt(8) == 0 ? LiquidEvents.Liquid.LAVA : LiquidEvents.Liquid.WATER;
                side.blastAt(new Blast(mc(at), size, inc, inWater, surface == null ? null : mc(surface), liquid), at, surface);
            } else if (k < 79) {
                side.blast(point(d), (float) d.nextDouble(0.1, 12), d.nextBoolean());
            } else if (k < 82) {
                side.plume(point(d), (float) d.nextDouble(0.1, 9));
            } else if (k < 98) {
                for (int i = 1 + d.nextInt(3); i > 0; i--) {
                    if (d.nextInt(4) != 0) table.time++;
                    side.tick();
                }
            } else {
                // the bits die off (the engine's): room again under the cap
                WaterBit.forget();
            }
        }
    }

    @Test void theSplashesAsBefore() {
        SplittableRandom dice = new SplittableRandom(25);
        java.util.Map<String, Integer> seen = new java.util.TreeMap<>();
        for (int run = 0; run < 300; run++) {
            long seed = dice.nextLong();
            Table table = new Table(seed, run % 4 != 0);
            double scale = new double[] {1, 0.5, 0.25}[dice.nextInt(3)];
            int ops = 50 + dice.nextInt(400);
            Run a = new Run(table, seed, scale), b = new Run(table, seed, scale);
            Side old = old(table, a), now = now(table, b);
            play(old, table, seed, ops);
            a.bitsDown();
            play(now, table, seed, ops);
            b.bitsDown();
            assertEquals(old.blasts(), now.blasts(), "run " + run);
            assertEquals(old.plumes(), now.plumes(), "run " + run);
            int n = Math.min(a.out.log.size(), b.out.log.size());
            for (int i = 0; i < n; i++)
                if (!a.out.log.get(i).equals(b.out.log.get(i))) fail("run " + run + " line " + i + ":\n" + a.out.log.get(i) + "\n" + b.out.log.get(i));
            assertEquals(a.out.log.size(), b.out.log.size(), "run " + run);
            assertEquals(a.fx.draws, b.fx.draws, "run " + run);
            for (int i = 0; i < a.owns.size(); i++) assertEquals(a.owns.get(i).draws, b.owns.get(i).draws, "run " + run + " bit " + i);
            for (String line : a.out.log) seen.merge(line.split(" ")[0] + (line.startsWith("bit ") || line.startsWith("sound ") || line.startsWith("full ")
                    ? " " + line.split(" ")[1] : ""), 1, Integer::sum);
        }
        // what the runs went through: every kind of bit and sound, the budget and the cap, the game's particles
        for (WaterBit.Kind k : WaterBit.Kind.values()) if (k != WaterBit.Kind.POP) assertTrue(seen.getOrDefault("bit " + k, 0) > 50, k + " " + seen);
        for (WaterFxSink.Sound s : WaterFxSink.Sound.values()) assertTrue(seen.getOrDefault("sound " + s, 0) > 20, s + " " + seen);
        for (String w : new String[] {"ring", "smoke", "crumb", "push", "stopped", "gas"}) assertTrue(seen.keySet().stream().anyMatch(x -> x.startsWith(w)
                && seen.get(x) > 20), w + " " + seen);
        assertTrue(seen.keySet().stream().filter(x -> x.startsWith("full ")).mapToInt(seen::get).sum() > 1000, seen.toString());
        System.out.println("[splash-same] " + seen);
    }

    // the budget: TICK_BUDGET × the share a tick, none past the cap on the living, a new tick a new budget
    @Test void theBudgetAsBefore() {
        Table table = new Table(3, true);
        for (double scale : new double[] {1, 0.5, 0.25, 0}) {
            Run a = new Run(table, 1, scale), b = new Run(table, 1, scale);
            Old o = new Old(table, a);
            WaterSplash s = new WaterSplash(table, b, b.fx);
            WaterBit.forget();
            table.time = 0;
            for (int i = 0; i < 9000; i++) {
                if (i % 2000 == 1999) table.time++;
                if (i == 7000) WaterBit.live = WaterSplash.LIVE_MAX;
                assertEquals(o.room(), s.room(table.time, scale), "scale " + scale + " ask " + i);
            }
            WaterBit.forget();
        }
    }

    // the bubble's radius by the ammo id, and the calibre of an id, as the old ones of the round's
    @Test void gasRadiusAsBefore() {
        Old o = new Old(new Table(1, true), new Run(new Table(1, true), 1, 1));
        for (String ammo : AMMO) {
            assertEquals(o.calibre(ammo), WaterSplash.calibre(ammo), ammo);
            assertEquals(o.gasRadius(ammo), WaterSplash.gasRadius(ammo), ammo);
        }
        assertNull(WaterSplash.calibre(null));
        assertEquals(0.3, WaterSplash.gasRadius(null));
        assertEquals(0.32, WaterSplash.gasRadius("m44_jhp"));
        assertEquals(0.5, WaterSplash.gasRadius("bmg50"));
    }

    // the bullets a tracer has: the last 2048 kept, an unknown id (below 0) only counted
    @Test void tracedKeepsTheLast() {
        WaterSplash s = new WaterSplash(new Table(1, true), new Run(new Table(1, true), 1, 1), new Seeded(1));
        for (int id = 0; id < 3000; id++) s.traced(id);
        s.traced(-1);
        assertEquals(3001, s.tracedCount);
        assertFalse(s.isTraced(951));
        assertTrue(s.isTraced(952));
        assertTrue(s.isTraced(2999));
        assertFalse(s.isTraced(-1));
        s.clear();
        assertFalse(s.isTraced(2999));
    }
}
