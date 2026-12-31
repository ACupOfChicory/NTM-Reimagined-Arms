package acup.ntmarms.water;

import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import acup.ntmarms.GameMath;
import acup.ntmarms.GameRandom;
import acup.ntmarms.QualityTable;
import acup.ntmarms.Vec3d;
import acup.ntmarms.host.WorldView;

/**
 * Client: the effects where a bullet meets water, as the owner's sandbox has them (notes/water/water-splash.tpl.html,
 * numbers and layers from there): the crown, the jet, the plume of a skip, rings, foam, bubbles, water dust, crumbs off a
 * shallow bottom, the spray of a waterfall; the bubbles of a bullet's path under water; a shot fired under water
 * (notes/water/bubble-demo.tpl.html): a gas bubble that swells and breaks into bubbles; a blast under water and the
 * column at the surface. Only bullets make them.
 *
 * <p>What it makes goes to the version's {@link WaterFxSink} (bits, rings, sounds, the game's own particles), what it
 * asks of the level to its {@link WaterView}; both pointed at the level of the call by the version. The random draws come
 * from {@code fx} (26.2: ThreadLocalRandom, the one the version's bits take their sprites from), in the order of the
 * lines before core (26.2 WaterFx, main badf67f).
 */
public final class WaterSplash {
    /** the budget of new bits a tick (times the particle setting) and the cap on the living */
    public static final int TICK_BUDGET = 1500, LIVE_MAX = 5000;

    private final WaterView w;
    private final WaterFxSink sink;
    private final GameRandom fx;

    /** for the stand: blasts under water and columns on the surface made */
    public int blasts, plumes;
    /** bullets handed over to a tracer (the stand) */
    public int tracedCount;

    public WaterSplash(WaterView w, WaterFxSink sink, GameRandom fx) {
        this.w = w;
        this.sink = sink;
        this.fx = fx;
    }

    private double rnd(double a, double b) {
        return a + fx.nextDouble() * (b - a);
    }

    // ---- limits: a budget a tick and a cap on the living ----
    private long budgetTick = Long.MIN_VALUE;
    private int budget;

    /** whether one more bit may be made at game time {@code tick}; {@code scale} = the particle setting's share */
    public boolean room(long tick, double scale) {
        if (tick != budgetTick) {
            budgetTick = tick;
            budget = (int) (TICK_BUDGET * scale);
        }
        if (budget <= 0 || WaterBit.live >= LIVE_MAX) return false;
        budget--;
        return true;
    }

    /**
     * n bits of a bullet's splash as the player's particle setting and the quality step let through, one at least where
     * the setting leaves any: a splash is thinner at a low step, not gone
     */
    private int few(int n) {
        return share(sink.scaled(n));
    }

    static int share(int n) {
        float share = QualityTable.SPLASH.now();
        return n <= 0 || share >= 1 ? n : Math.max(1, Math.round(n * share));
    }

    private @Nullable WaterBit drop(double x, double y, double z, double vx, double vy, double vz, double life, double size, float a) {
        WaterBit p = sink.bit(WaterBit.Kind.DROP, x, y, z, vx, vy, vz, life, size * 1.4, a);
        if (p != null) {
            p.grav = 20F;
            p.drag = 0.4F;
        }
        return p;
    }

    private void mist(double x, double y, double z, double vx, double vy, double vz, double life, double size, float a) {
        WaterBit p = sink.bit(WaterBit.Kind.MIST, x, y, z, vx, vy, vz, life, size, a);
        if (p != null) p.drag = 1.8F;
    }

    private void foam(double x, double y, double z, double vx, double vz, double life, int mode, double vy) {
        WaterBit p = sink.bit(WaterBit.Kind.FOAM, x, y, z, vx, vy, vz, life, rnd(0.24, 0.38), 0.95F);
        if (p != null) p.mode = mode;
    }

    /** the strength of a splash by the bullet: the sandbox's weapons (9 mm 0.55, 7.62 1, .50 1.8, a pellet 0.4) */
    public static double power(WaterClass cls) {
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

    // ---- bullets a tracer has: the tracer makes their effects as its head passes the events (26.2 Tracers) ----
    private final Map<Integer, Boolean> traced = new LinkedHashMap<>(256, 0.75F, false) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Integer, Boolean> eldest) {
            return size() > 2048;
        }
    };

    /** a tracer took over the bullet of this id (below 0: one not yet known) */
    public void traced(int id) {
        tracedCount++;
        if (id >= 0) traced.put(id, Boolean.TRUE);
    }

    public boolean isTraced(int id) {
        return traced.containsKey(id);
    }

    // ---- the events ----

    /**
     * a bullet's event at a liquid; {@code pellet}: one of several of a shot (its splash at least 0.8 and its sound a
     * small one). The version adds what is its own after it (26.2: SunkBullets.stopped for a STOP in water).
     */
    public void event(WorldView world, LiquidEvents.Hit e, boolean pellet) {
        switch (e.type()) {
            case ENTER -> enter(world, e, pellet);
            case SKIP -> skip(world, e, pellet);
            case EXIT -> exit(world, e, pellet);
            case STOP -> stop(world, e);
            case BOTTOM -> bottom(e, pellet);
        }
    }

    // a splash's strength: the class's, a pellet's never under 0.8 (the owner asked for more and bigger drops), less as
    // the bullet slowed
    private static double strength(LiquidEvents.Hit e, boolean pellet) {
        double p = power(e.cls()) * Math.max(0.35, Math.min(1, e.f()));
        return pellet ? Math.max(p, 0.8) : p;
    }

    private record Col(double y, double fx, double fz, boolean still, double depth) implements WaterView.Column {
    }

    private void enter(WorldView world, LiquidEvents.Hit e, boolean pellet) {
        if (e.liquid() == LiquidEvents.Liquid.LAVA) return;
        double p = strength(e, pellet);
        Vec3d at = e.at();
        if (e.kind() == LiquidEvents.Kind.FALLING) {
            Vec3d n = e.normal();
            if (e.face() == LiquidPath.DOWN || e.face() == LiquidPath.UP) n = new Vec3d(-e.dir().x(), 0, -e.dir().z());
            double l = Math.hypot(n.x(), n.z());
            if (l < 1e-6) n = new Vec3d(1, 0, 0);
            else n = new Vec3d(n.x() / l, 0, n.z() / l);
            splashFall(at, e.dir(), n, p);
            sound(world, at, e.cls(), p, pellet);
            return;
        }
        WaterView.Column s = w.column(at.x(), at.y() + 0.05, at.z());
        if (s == null) s = new Col(at.y(), e.flow().x(), e.flow().z(), e.flow().lengthSqr() < 1e-9, e.depth());
        splashSurface(at, e.dir(), s, p, false, false);
        sound(world, at, e.cls(), p, pellet);
    }

    private void skip(WorldView world, LiquidEvents.Hit e, boolean pellet) {
        double p = strength(e, pellet);
        Vec3d at = e.at();
        WaterView.Column s = w.column(at.x(), at.y() + 0.05, at.z());
        if (s == null) return;
        // the plume goes on the way the bullet came in: the event's dir is the new one, its vertical mirrored back
        Vec3d in = new Vec3d(e.dir().x(), -Math.abs(e.dir().y()), e.dir().z());
        splashSurface(at, in, s, p, false, true);
        sound(world, at, e.cls(), p * 0.7, pellet);
    }

    // out of the water into the air: under the surface going up (fired from under water) a crown and rings; through a
    // stream's far side a fan of drops, if air is there
    private void exit(WorldView world, LiquidEvents.Hit e, boolean pellet) {
        if (e.liquid() == LiquidEvents.Liquid.LAVA) return;
        double p = strength(e, pellet), sq = Math.sqrt(p);
        Vec3d at = e.at(), d = e.dir();
        if (e.face() == LiquidPath.UP && e.kind() != LiquidEvents.Kind.FALLING) {
            WaterView.Column s = w.column(at.x(), at.y() + 0.05, at.z());
            double y0 = (s != null ? s.y() : at.y()) + 0.02;
            int n = few((int) Math.round(18 * p));
            for (int i = 0; i < n; i++) {
                double a = rnd(0, Math.PI * 2), out = rnd(0.3, 1.2) * sq, up = rnd(1.5, 4.0) * sq;
                drop(at.x() + Math.cos(a) * 0.05, y0, at.z() + Math.sin(a) * 0.05, Math.cos(a) * out + d.x() * 2 * sq, up, Math.sin(a) * out + d.z() * 2 * sq,
                        rnd(0.9, 1.5), rnd(0.12, 0.22) * Math.min(1.3, sq), 1F);
            }
            int m = sink.scaled((int) Math.round(3 + 3 * p));
            for (int i = 0; i < m; i++)
                mist(at.x() + rnd(-.15, .15), y0 + rnd(0.05, 0.3), at.z() + rnd(-.15, .15), rnd(-.4, .4) * sq, rnd(0.3, 1.0) * sq, rnd(-.4, .4) * sq,
                        rnd(1.0, 1.8), rnd(0.4, 0.7) * sq, 0.35F);
            if (s != null) sink.ring(at.x(), s.y(), at.z(), 0, 1.1, 0.2 * sq, 1.2 * sq, 0.6F, !s.still());
            sound(world, at, e.cls(), p * 0.6, pellet);
            return;
        }
        // a stream's far side, or the side of water against air: the fan
        Vec3d past = at.add(d.scale(0.05));
        int px = GameMath.floor(past.x()), py = GameMath.floor(past.y()), pz = GameMath.floor(past.z());
        if (w.blocksMotion(px, py, pz) || w.wet(px, py, pz)) return;
        int nb = few((int) Math.round(12 * p));
        for (int i = 0; i < nb; i++)
            drop(at.x() + d.x() * 0.02, at.y(), at.z() + d.z() * 0.02, d.x() * rnd(2, 5) + rnd(-1, 1), d.y() * rnd(2, 5) + rnd(-.5, 1) - 2, d.z() * rnd(2, 5) + rnd(-1, 1),
                    rnd(0.5, 0.9), 0.14, 0.85F);
    }

    // the water stopped it: a puff of bubbles where it stopped, a quiet bubbling; lava: smoke and a hiss
    private void stop(WorldView world, LiquidEvents.Hit e) {
        Vec3d at = e.at();
        if (e.liquid() == LiquidEvents.Liquid.LAVA) {
            for (int i = 0; i < 4; i++) sink.smoke(at.x() + rnd(-.1, .1), at.y() + 0.1, at.z() + rnd(-.1, .1), 0, 0.05, 0);
            sink.sound(WaterFxSink.Sound.EXTINGUISH, at.x(), at.y(), at.z(), 0.25F, 1.6F + (float) rnd(0, 0.4));
            return;
        }
        int n = few(6);
        for (int j = 0; j < n; j++)
            sink.bit(WaterBit.Kind.RISE, at.x() + rnd(-.05, .05), at.y() + rnd(-.05, .05), at.z() + rnd(-.05, .05), rnd(-.2, .2), rnd(0.2, 0.6), rnd(-.2, .2),
                    10, rnd(0.05, 0.1), 1F);
        if (quietSounds(world)) sink.sound(WaterFxSink.Sound.POP, at.x(), at.y(), at.z(), 0.25F, 1.2F + (float) rnd(0, 0.3));
    }

    // through shallow water into the bottom: crumbs of the block and a few bubbles
    private void bottom(LiquidEvents.Hit e, boolean pellet) {
        // the event's cell is the water's; the block hit is behind its face (the game's Vec3.relative of the opposite
        // face by 0.01)
        int f = e.face();
        Vec3d at0 = e.at();
        int bx = GameMath.floor(at0.x() + 0.01 * -LiquidPath.STEP_X[f]), by = GameMath.floor(at0.y() + 0.01 * -LiquidPath.STEP_Y[f]),
                bz = GameMath.floor(at0.z() + 0.01 * -LiquidPath.STEP_Z[f]);
        if (!w.crumbles(bx, by, bz)) return;
        double p = strength(e, pellet), sq = Math.sqrt(p);
        Vec3d at = at0.add(e.normal().scale(0.05));
        int n = few((int) Math.round(6 + 6 * p));
        for (int i = 0; i < n; i++) {
            double sp = Math.min(1.4, sq);
            sink.crumb(bx, by, bz, at.x(), at.y(), at.z(), rnd(-1, 1) * sp * 0.05, rnd(1.5, 3.5) * sp * 0.05, rnd(-1, 1) * sp * 0.05);
        }
        int b = few(4);
        for (int j = 0; j < b; j++)
            sink.bit(WaterBit.Kind.RISE, at.x() + rnd(-.05, .05), at.y() + 0.05, at.z() + rnd(-.05, .05), rnd(-.2, .2), rnd(0.3, 0.7), rnd(-.2, .2), 6,
                    rnd(0.05, 0.1), 1F);
    }

    /** a tick of a bullet in water (its path's spans in water, LiquidPath.Result.wet): bubbles along them, one each 0.12 blocks (the demo's trail), 40 at most */
    public void trail(java.util.List<Vec3d[]> wet) {
        int made = 0;
        for (Vec3d[] span : wet) {
            Vec3d a = span[0], b = span[1];
            double len = a.distanceTo(b);
            int n = Math.min(40 - made, few((int) Math.floor(len / 0.12)));
            for (int i = 0; i < n; i++) {
                double t = fx.nextDouble();
                double x = a.x() + (b.x() - a.x()) * t + rnd(-.03, .03), y = a.y() + (b.y() - a.y()) * t + rnd(-.03, .03), z = a.z() + (b.z() - a.z()) * t;
                if (!w.wet(GameMath.floor(x), GameMath.floor(y), GameMath.floor(z))) continue;
                sink.bit(WaterBit.Kind.RISE, x, y, z, rnd(-.1, .1), rnd(0.2, 0.5), rnd(-.1, .1), 10, rnd(0.05, 0.09), 1F);
            }
            made += n;
            if (made >= 40) break;
        }
    }

    // ---- the splash on a surface (still, sloped, shallow), the sandbox's splashSurface ----
    private void splashSurface(Vec3d p, Vec3d d, WaterView.Column s, double power, boolean boom, boolean skipped) {
        double sq = Math.sqrt(power);
        double fm = Math.hypot(s.fx(), s.fz()), fdx = fm > 0 ? s.fx() / fm : 0, fdz = fm > 0 ? s.fz() / fm : 0;
        double elev = Math.toDegrees(Math.asin(Math.min(1, -d.y()))), steep = Math.clamp((elev - 10) / 50, 0, 1);
        double hl = Math.hypot(d.x(), d.z());
        double hx = hl > 1e-9 ? d.x() / hl : 0, hz = hl > 1e-9 ? d.z() / hl : 0;
        boolean rico = (skipped || elev < 20) && !boom;
        boolean thin = s.depth() < 0.55;
        double y0 = s.y() + 0.02;
        double fs = WaterBit.FLOW_SPEED;
        // the crown: leans the way the bullet went, and downstream on a flow
        int n = (int) Math.round((boom ? 90 : 28) * power * (rico ? 0.35 : 0.5 + steep * 0.6) * (thin ? 0.6 : 1));
        n = boom ? sink.scaled(n) : few(n);
        for (int i = 0; i < n; i++) {
            double a = rnd(0, Math.PI * 2), cx = Math.cos(a), cz = Math.sin(a), fw = Math.max(0, cx * hx + cz * hz), dw = (cx * fdx + cz * fdz) * fm;
            double out = rnd(0.8, 2.4) * sq * (1 + (1 - steep) * 0.9 * fw) * (1 + 0.5 * dw);
            double up = rnd(1.6, 4.2) * sq * (0.45 + 0.55 * steep) * (1 + fw * (1 - steep) * 0.5) * (1 + 0.25 * dw) * (thin ? 0.7 : 1);
            WaterBit k = drop(p.x() + cx * 0.12 * sq, y0, p.z() + cz * 0.12 * sq, cx * out + fdx * fm * fs * 0.8, up, cz * out + fdz * fm * fs * 0.8,
                    rnd(1.2, 1.8), rnd(0.14, 0.26) * Math.min(1.3, sq), 1F);
            if (k != null) k.mode = 1;
        }
        // the jet: 2-4 ticks late, only steep and over deep enough water
        if (!thin && !rico && (steep > 0.35 || boom)) {
            int jet = (int) Math.round((boom ? 40 : 8 + 10 * power) * (boom ? 1 : steep)), jn = boom ? sink.scaled(jet) : few(jet);
            double delay = boom ? 0.05 : 0.11 + 0.06 * sq;
            later(delay, () -> {
                for (int i = 0; i < jn; i++) {
                    double f = (double) i / jn, spd = (boom ? 7 : 3.5) * sq * (0.45 + f * 0.9) + rnd(-.3, .3);
                    WaterBit k = drop(p.x() + rnd(-.04, .04) * sq, y0, p.z() + rnd(-.04, .04) * sq, rnd(-.25, .25) + fdx * fm * 0.9, spd,
                            rnd(-.25, .25) + fdz * fm * 0.9, rnd(1.3, 2.2), (0.14 + f * 0.12) * Math.min(1.3, sq), 1F);
                    if (k != null) k.mode = 1;
                }
            });
        }
        // a skip: the plume goes on along the bullet
        if (rico) {
            int plume = few((int) Math.round(26 * power * (1 - Math.min(elev, 20) / 20) + 6));
            double rx = d.x(), ry = Math.abs(d.y()) * 0.7 + 0.12, rz = d.z(), rl = Math.sqrt(rx * rx + ry * ry + rz * rz);
            for (int i = 0; i < plume; i++) {
                double sp = rnd(4, 11) * sq;
                WaterBit k = drop(p.x(), y0, p.z(), (rx / rl + rnd(-.12, .12)) * sp, (ry / rl + rnd(-.05, .12)) * sp, (rz / rl + rnd(-.12, .12)) * sp,
                        rnd(0.7, 1.3), rnd(0.1, 0.18) * Math.min(1.3, sq), 0.95F);
                if (k != null) k.mode = 1;
            }
        }
        // rings: flat on the surface, drifting at half the flow, growing only downstream
        int rings = boom ? 3 : (rico ? 1 : 2);
        for (int i = 0; i < rings; i++)
            sink.ring(p.x() + (rico ? hx * 0.4 : 0), s.y(), p.z() + (rico ? hz * 0.4 : 0), i * 0.22, 1.3 + i * 0.2, 0.25 * sq,
                    (1.6 + i * 0.6) * sq * (boom ? 1.6 : 1), 0.75F - i * 0.15F, fm > 0.01);
        int nf = (int) Math.round((boom ? 40 : 8) + 6 * power);
        nf = boom ? sink.scaled(nf) : few(nf);
        for (int i = 0; i < nf; i++) {
            double a = rnd(0, Math.PI * 2), r = rnd(0, 0.25) * sq, v = rnd(0.2, 0.9) * sq;
            foam(p.x() + Math.cos(a) * r, y0, p.z() + Math.sin(a) * r, Math.cos(a) * v, Math.sin(a) * v, rnd(2.5, 5), 0, 0);
        }
        if (!thin) {
            int nb = (int) Math.round((boom ? 60 : 12) * power * (rico ? 0.3 : 1));
            nb = boom ? sink.scaled(nb) : few(nb);
            double depth = Math.min(s.depth() - 0.2, (boom ? 2 : 1.6) * sq * (rico ? 0.2 : 1));
            for (int i = 0; i < nb; i++) {
                double t = rnd(0, 1) * depth / Math.max(0.2, -d.y());
                sink.bit(WaterBit.Kind.BUBBLE, p.x() + d.x() * t + rnd(-.08, .08), Math.max(s.y() - s.depth() + 0.1, p.y() + d.y() * t), p.z() + d.z() * t + rnd(-.08, .08),
                        fdx * fm * fs, rnd(0.9, 1.8), fdz * fm * fs, 6, rnd(0.1, 0.16) * (boom ? 1.4 : 1), 0.9F);
            }
        }
        int nm = sink.scaled((int) Math.round((boom ? 28 : 4) + 5 * power));
        for (int i = 0; i < nm; i++)
            mist(p.x() + rnd(-.2, .2) * sq, y0 + rnd(0.1, 0.5) * sq, p.z() + rnd(-.2, .2) * sq, rnd(-.6, .6) * sq + (rico ? hx * 2 : 0) + fdx * fm * fs,
                    rnd(0.3, 1.4) * sq, rnd(-.6, .6) * sq + (rico ? hz * 2 : 0) + fdz * fm * fs, rnd(1.2, 2.2), rnd(0.5, 0.9) * sq, 0.35F);
    }

    // ---- a waterfall: no rings and no jet; spray out along the face's normal (n, flat and unit) and down with the
    // stream, foam that sticks to it and falls with it ----
    private void splashFall(Vec3d p, Vec3d d, Vec3d n, double power) {
        double sq = Math.sqrt(power), nx = n.x(), nz = n.z(), fall = WaterBit.FALL_SPEED;
        int k = few((int) Math.round(26 * power));
        for (int i = 0; i < k; i++) {
            double out = rnd(1, 3.6) * sq, side = rnd(-2.4, 2.4) * sq;
            WaterBit q = drop(p.x() + nx * 0.05 + rnd(-.08, .08) * Math.abs(nz), p.y() + rnd(-.08, .08), p.z() + nz * 0.05 + rnd(-.08, .08) * Math.abs(nx),
                    nx * out + side * Math.abs(nz) - d.x() * 0.4 * sq, rnd(-1.2, 2.2) * sq - fall * 0.35, nz * out + side * Math.abs(nx) - d.z() * 0.4 * sq,
                    rnd(0.9, 1.5), rnd(0.12, 0.22) * Math.min(1.3, sq), 1F);
            if (q != null) q.mode = 1;
        }
        int nf = few((int) Math.round(10 + 6 * power));
        for (int i = 0; i < nf; i++)
            foam(p.x() + nx * 0.04 + rnd(-.25, .25) * sq * Math.abs(nz), p.y() + rnd(-.2, .3) * sq, p.z() + nz * 0.04 + rnd(-.25, .25) * sq * Math.abs(nx), 0, 0,
                    rnd(3, 5), 1, -rnd(1, 4));
        int nm = sink.scaled((int) Math.round(4 + 4 * power));
        for (int i = 0; i < nm; i++)
            mist(p.x() + nx * 0.3, p.y() + rnd(-.2, .2), p.z() + nz * 0.3, nx * rnd(0.4, 1.4) * sq + rnd(-.5, .5) * Math.abs(nz), -fall * 0.25 + rnd(-.3, .3),
                    nz * rnd(0.4, 1.4) * sq + rnd(-.5, .5) * Math.abs(nx), rnd(1.2, 2), rnd(0.5, 0.8) * sq, 0.35F);
    }

    // ---- sounds: splashes by strength, 3 a tick at most (one shot's pellets do not each play one) ----
    private long soundTick = Long.MIN_VALUE;
    private int sounds;

    private boolean quietSounds(WorldView world) {
        long t = world.gameTime();
        if (t != soundTick) {
            soundTick = t;
            sounds = 0;
        }
        return sounds++ < 3;
    }

    private void sound(WorldView world, Vec3d at, WaterClass cls, double power, boolean pellet) {
        if (!quietSounds(world)) return;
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
        sink.sound(ev, at.x(), at.y(), at.z(), vol, 0.9F + (float) rnd(0, 0.3));
    }

    // ---- delayed effects (the jet), run on the client's tick ----
    private record Later(long at, Runnable run) {
    }

    private final ArrayDeque<Later> later = new ArrayDeque<>();
    private long ticks;

    /** r run on the client's tick {@code seconds} on (one tick at least), after the ones due before it */
    public void later(double seconds, Runnable r) {
        later.add(new Later(ticks + Math.max(1, Math.round(seconds * 20)), r));
    }

    /** the client's tick (not while paused): the delayed effects due */
    public void tick() {
        long now = ++ticks;
        int n = later.size();
        for (int i = 0; i < n; i++) {
            Later l = later.poll();
            if (l == null) break;
            if (l.at() <= now) l.run().run();
            else later.add(l);
        }
    }

    /** another world or dimension, or the world left: what is pending belongs to the old one */
    public void clear() {
        later.clear();
        traced.clear();
        gasTick = Long.MIN_VALUE;
        gasAt = Vec3d.ZERO;
    }

    // ---- a shot under water: a gas bubble at the muzzle, of the calibre's size, that swells for 2 ticks, shrinks,
    // bounces and breaks into 8 + 44R bubbles ----
    private long gasTick = Long.MIN_VALUE;
    private Vec3d gasAt = Vec3d.ZERO;

    /** a point in water for the effects (any liquid but lava): under its cell's liquid height */
    public boolean wetAt(double x, double y, double z) {
        int bx = GameMath.floor(x), by = GameMath.floor(y), bz = GameMath.floor(z);
        return w.wet(bx, by, bz) && y < by + w.fluidHeight(bx, by, bz);
    }

    /** a shot fired at {@code muzzle} towards {@code dir}; {@code r} = its bubble's radius ({@link #gasRadius}) */
    public void fired(WorldView world, Vec3d muzzle, Vec3d dir, double r) {
        if (!wetAt(muzzle.x(), muzzle.y(), muzzle.z())) return;
        // the pellets of one shot come as several tracers: one bubble for them
        long tick = world.gameTime();
        if (tick == gasTick && muzzle.distanceToSqr(gasAt) < 0.25) return;
        gasTick = tick;
        gasAt = muzzle;
        WaterBit g = sink.bit(WaterBit.Kind.GAS, muzzle.x(), muzzle.y(), muzzle.z(), 0, 0, 0, 0.3, 0.001, 1F);
        if (g == null) return;
        g.gas.r = r;
        g.gas.n = (int) Math.round(8 + 44 * r);
        g.gas.originX = muzzle.x();
        g.gas.originY = muzzle.y();
        g.gas.originZ = muzzle.z();
        Vec3d forward = dir.lengthSqr() > 1e-9 ? dir.normalize() : Vec3d.ZERO;
        g.gas.forwardX = forward.x();
        g.gas.forwardY = forward.y();
        g.gas.forwardZ = forward.z();
        g.placeGas();
    }

    // the gas bubble's radius by calibre (the owner's numbers)
    private static final Map<String, Double> GAS = Map.ofEntries(Map.entry("p22", .15), Map.entry("p9", .25), Map.entry("m357", .3),
            Map.entry("m44", .32), Map.entry("r556", .3), Map.entry("r762", .35), Map.entry("bmg50", .5), Map.entry("b75", .3), Map.entry("g12", .4),
            Map.entry("g10", .45), Map.entry("stone", .35));

    /** the gas bubble's radius of a round by its ammo id ({@link #calibre}); 0.3 for an unknown one */
    public static double gasRadius(@Nullable String ammo) {
        String cal = calibre(ammo);
        Double r = cal == null ? null : GAS.get(cal);
        return r != null ? r : 0.3;
    }

    /** "m44" of the ammo id "m44_jhp" (the item's path past ammo_standard_ / ammo_secret_) */
    public static @Nullable String calibre(@Nullable String ammo) {
        if (ammo == null) return null;
        int cut = ammo.indexOf('_');
        return cut < 0 ? ammo : ammo.substring(0, cut);
    }

    // ---- explosions under water and at the surface ----

    /**
     * a blast at water from the server: on the surface (its centre within half a block of it) only the column; deeper
     * bubbles and a push, and a column that shrinks with the depth, none past a block plus the blast's size. size =
     * NTM's explosion size in blocks; surface = the surface's point over the centre, null when none is near
     */
    public void blastAt(Vec3d at, float size, boolean incendiary, boolean inWater, @Nullable Vec3d surface, LiquidEvents.Liquid liquid) {
        if (liquid == LiquidEvents.Liquid.LAVA) return;
        double depth = surface == null ? Double.POSITIVE_INFINITY : surface.y() - at.y();
        if (inWater && depth > 0.5) blast(at, size, incendiary);
        if (surface == null) return;
        double k = depth <= 1 ? 1 : 1 - (depth - 1) / Math.max(1, size);
        if (k > 0.1) blastPlume(surface, (float) (size * k));
    }

    /**
     * a blast whose centre is under water: a flash (orange and weaker for an incendiary), a big pulsing gas bubble that
     * breaks into a cloud of bubbles, bits flying out, the bodies on the bottom pushed away
     */
    public void blast(Vec3d at, float size, boolean incendiary) {
        blasts++;
        blastPower(at, Math.clamp(size * 0.25, 0.2, 2.0), incendiary);
    }

    // the same in the demo's units (a round's charge: r762_he .35, bmg50_he .55, b75_exp .7, g12_explosive .6,
    // g10_explosive .25, b75_inc .25)
    private void blastPower(Vec3d at, double p, boolean inc) {
        WaterBit g = sink.bit(WaterBit.Kind.GAS, at.x(), at.y(), at.z(), 0, 0, 0, 0.3, 0.001, 1F);
        if (g != null) {
            g.gas.r = p;
            g.gas.n = (int) Math.round(20 + 80 * p);
            g.gas.originX = at.x();
            g.gas.originY = at.y();
            g.gas.originZ = at.z();
            g.gas.still = true;
            g.placeGas();
        }
        WaterBit f = sink.bit(WaterBit.Kind.FLASH, at.x(), at.y(), at.z(), 0, 0, 0, 0.1, p * (inc ? 2.4 : 1.6), 0.9F);
        if (f != null) {
            if (inc) f.setColor(1F, 0.63F, 0.25F);
            else f.setColor(1F, 0.96F, 0.82F);
        }
        int n = sink.scaled((int) Math.round(30 * p));
        for (int j = 0; j < n; j++) {
            double dx = rnd(-1, 1), dy = rnd(-.2, 1), dz = rnd(-1, 1), l = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (l < 1e-6) continue;
            WaterBit q = sink.bit(WaterBit.Kind.DEBRIS, at.x(), at.y() + 0.05, at.z(), dx / l * rnd(.5, 2), dy / l * rnd(.5, 2), dz / l * rnd(.5, 2), 0.8, 0.05,
                    1F);
            if (q != null) q.setColor(0.91F, 0.95F, 1F);
        }
        sink.push(at.x(), at.y(), at.z(), p, inc);
        sink.sound(WaterFxSink.Sound.EXPLODE, at.x(), at.y(), at.z(), (float) Math.min(1.0, 0.3 + p), 0.6F);
    }

    /**
     * a blast at the surface or within a block under it: a column of water instead of a fireball, a tall fountain of
     * drops and water dust, rings and foam. size = NTM's explosion size in blocks
     */
    public void blastPlume(Vec3d at, float size) {
        WaterView.Column s = w.column(at.x(), at.y() + 1.2, at.z());
        if (s == null) return;
        plumes++;
        double p = Math.clamp(size * 0.85, 0.5, 6.0);
        splashSurface(new Vec3d(at.x(), s.y(), at.z()), new Vec3d(0, -1, 0), s, p, true, false);
        sink.sound(WaterFxSink.Sound.SPLASH_HIGH, at.x(), s.y(), at.z(), 1F, 0.7F);
    }
}
