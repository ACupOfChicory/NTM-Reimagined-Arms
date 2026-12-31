package acup.ntmarms;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import acup.ntmarms.water.LiquidPath;
import acup.ntmarms.water.LiquidEvents;
import acup.ntmarms.water.WaterClass;
import acup.ntmarms.water.WaterSettings;

/** Flight decisions; one staff and callback are reused on the client render thread. */
public final class TracerSteps<L, S, H, V, C, P, F, B, M, X> {
    /**
     * The game's side: L level, S the shot, H a block hit, V a point, C the bullet's config, P a block's place, F a face,
     * B a block state, M a model hit met on the way, X a pass by the player.
     */
    public interface Staff<L, S, H, V, C, P, F, B, M, X> {
        int id(S s);
        C config(S s);
        int owner(S s);
        V v(S s);
        float g(S s);
        double speed(S s);
        double born(S s);
        double rootBorn(S s);
        long lifeTicks(S s);
        double checked(S s);
        double end(S s);
        double confirmedEnd(S s);
        boolean reports(S s);
        float damage(S s);
        int ricochets(S s);
        double waterF(S s);
        int waterSkips(S s);
        int waterTick(S s);
        double waterCut(S s);
        LiquidPath.Result waterPath(S s);
        boolean waterFuzed(S s);
        boolean struck(S s);
        boolean whizzed(S s);
        boolean suppressed(S s);
        void checked(S s, double value);
        void end(S s, double value);
        void damage(S s, float value);
        void waterF(S s, double value);
        void waterOpened(S s, double value);
        void waterTick(S s, int value);
        void waterCut(S s, double value);
        void waterPath(S s, LiquidPath.Result value);
        void waterFuzed(S s, boolean value);
        void struck(S s, boolean value);
        void whizzed(S s, boolean value);
        void suppressed(S s, boolean value);
        boolean trace();
        V point(double x, double y, double z);
        V zero();
        double x(V p);
        double y(V p);
        double z(V p);
        V tested(S s, double t);
        V at(S s, double t);
        boolean penetrates(C config);
        boolean explosive(C config);
        int delay(C config);
        int maxRicochets(C config);
        boolean heavy(C config);
        boolean holes(C config);
        double entityHit(S s, L level, V a, V b);
        List<M> meet(L level, int owner, boolean self, boolean first, V a, V b);
        double distance(M met);
        void report(int id, M met, double time);
        void testedReport(int id, double time);
        H clip(L level, C config, V a, V b, java.util.function.Consumer<H> through);
        boolean miss(H hit);
        V location(H hit);
        P block(H hit);
        P immutable(P pos);
        F direction(H hit);
        int axis(F face);
        int nx(F face);
        int ny(F face);
        int nz(F face);
        H miss(V at, F face, P pos);
        P containing(V p);
        boolean paidOnce(H hit);
        boolean known(S s, P pos);
        void pierced(S s, P pos);
        H exit(L level, H hit, V unit);
        float pierce(L level, H hit, H out, float damage, S s);
        void standBlock(S s, P pos);
        void hit(L level, H hit, C config, V unit, boolean explosive);
        void addHole(L level, H hit, C config, V unit);
        void scratch(V direction);
        void waterHole(float value);
        java.lang.Iterable<S> bounced();
        void bounce(S s);
        S newBounce(S s, V stop, V v, double born, long left);
        S newWater(S s, V from, V v, double born, long left, double f, int skips, float damage);
        X pass(int owner, V a, V b);
        boolean whizz(L level, X pass, double speed);
        double passDistance(X pass);
        boolean suppress(int owner, C config, double d, double speed);
        void impact(int owner, C config, V at, double speed);
        void blockHit(L level, H hit, V dir, boolean explosive);
        boolean inside(H hit);
        B state(L level, P pos);
        boolean panel(B state);
        /** the state's collision shape at pos holds the point p, taken local to pos (false for an empty shape) */
        boolean covers(B state, L level, P pos, V p);
        void debugAgainst(H hit, P n);
        boolean standardRicochet(C config);
        boolean air(B state);
        boolean hat(B state);
        boolean glowstone(B state);
        boolean ricochetRule(L level, H hit, B state);
        /** the surface it met where that is no side of a block (a model's sloping face); null: the hit's side says it */
        default @Nullable Slope slope(H hit) { return null; }
        float angle(C config);
        LiquidPath.Settings settings();
        WaterClass waterClass(C config);
        boolean fuze(C config);
        LiquidPath.Result waterTrace(L level, V a, V b, S s, WaterClass cls, LiquidPath.Settings settings);
        ArrayList<Object[]> waterEvents(S s);
        void waterEvents(S s, ArrayList<Object[]> events);
        void waterFx(L level, LiquidPath.Result path);
        boolean logging();
        void shot(int id);
        void logPierce(S s, L level, H block, H out, P pos, float left);
        void logClientHit(S s, M met);
        void logEntityEnd(S s, V stop);
        void logBlockEnd(S s, L level, H block, V stop);
        void logRicochet(S s, L level, H block);
        void logThrough(S s, L level, H h);
        void logWaterEnd(S s);
        void logStop(S s, L level, H hit, String why, float path);
        Vec3d of(V point);
        V mc(Vec3d point);
        int face(H hit);
    }
    private final Staff<L, S, H, V, C, P, F, B, M, X> w;
    private final double[] VEC = new double[3];
    private final Through through = new Through();

    public TracerSteps(Staff<L, S, H, V, C, P, F, B, M, X> staff) { w = staff; }

    // The old through::add captured one list per clip. Keep a ready callback instead.
    private final class Through implements java.util.function.Consumer<H> {
        List<H> hits;
        @Override public void accept(H hit) { hits.add(hit); }
    }

    private H clip(L level, C config, V a, V b, List<H> hits) {
        through.hits = hits;
        try { return w.clip(level, config, a, b, through); }
        finally { through.hits = null; }
    }

    private V tested(S s, double t) { return w.tested(s, t); }

    // Vec3 arithmetic in the game's evaluation order, including its shared zero and float threshold.
    private V add(V a, double x, double y, double z) {
        return w.point(w.x(a) + x, w.y(a) + y, w.z(a) + z);
    }
    private V add(V a, V b) { return add(a, w.x(b), w.y(b), w.z(b)); }
    private V subtract(V a, V b) { return add(a, -w.x(b), -w.y(b), -w.z(b)); }
    private V scale(V a, double k) { return w.point(w.x(a) * k, w.y(a) * k, w.z(a) * k); }
    private double length(V a) {
        double x = w.x(a), y = w.y(a), z = w.z(a);
        return Math.sqrt(x * x + y * y + z * z);
    }
    private double distanceSqr(V a, V b) {
        double x = w.x(b) - w.x(a), y = w.y(b) - w.y(a), z = w.z(b) - w.z(a);
        return x * x + y * y + z * z;
    }
    private double distance(V a, V b) { return Math.sqrt(distanceSqr(a, b)); }
    private V normalize(V a) {
        double len = length(a);
        return len < 1.0E-5F ? w.zero() : w.point(w.x(a) / len, w.y(a) / len, w.z(a) / len);
    }

    public void flyStep(S s, L level, double t) {
        // a trace: the path is tested a whole tick at a time, as the server moves the bullet, and up to the whole tick
        // past the server's stop, so where it meets a block hangs neither on the frames nor on when the stop came
        t = TracerFlight.stepTo(t, w.confirmedEnd(s), w.trace());
        if (!Double.isNaN(w.end(s)) || t <= w.checked(s)) return;
        // water: not past where it cuts this piece
        water(s, level);
        if (!Double.isNaN(w.waterCut(s))) t = Math.min(t, w.waterCut(s));
        if (t <= w.checked(s)) {
            // water cut it where the last step ended (a stop or a skip right at a tick's start)
            waterEnd(s, w.checked(s));
            return;
        }
        w.shot(w.id(s));
        // the real path, without the muzzle offset, decides what is hit
        V ra = tested(s, w.checked(s)), rb = tested(s, t);
        List<H> through = new ArrayList<>();
        V dir = subtract(rb, ra);
        double len = length(dir);
        double hitEntity = Double.NaN;
        if (len > 1e-6 && w.id(s)<0 && !w.penetrates(w.config(s))) {
            hitEntity = w.entityHit(s, level, ra, rb);
        }
        // this player's own bullet: the models drawn here decide what it hits, and the server takes it (ClientHits)
        List<M> met = len > 1e-6 && w.reports(s) ? w.meet(level, w.owner(s),
                w.born(s) - w.rootBorn(s) + w.checked(s) >= w.delay(w.config(s)), w.checked(s) <= 0 && w.born(s) == w.rootBorn(s), ra, rb) : List.of();
        if (!met.isEmpty() && !w.penetrates(w.config(s))) hitEntity = w.distance(met.getFirst());
        // blocks it pierces (PassableClip.pierced, as the server has it): a hole where it goes in and where it comes out.
        // A mob's laser shot goes through glass, no hole on it (BeamLasers)
        V at = ra;
        H block = clip(level, w.config(s), at, rb, through);
        for (int i = 0; i < 16 && len > 1e-6 && !w.miss(block); i++) {
            if (!Double.isNaN(hitEntity) && hitEntity < distance(w.location(block), ra)) break;
            V unit = scale(dir, 1.0 / len);
            P pos = w.immutable(w.block(block));
            if (w.explosive(w.config(s))) { // explosive: goes off on the first block
                logStop(s, level, block, "explosive", Float.NaN);
                break;
            }
            boolean once = w.paidOnce(block), known = once && w.known(s, pos);
            H out = w.exit(level, block, unit);
            if (out == null) {
                logStop(s, level, block, "no_exit", Float.NaN);
                break;
            }
            // behind water f² of the damage, as the server has it (WaterTick.k)
            float wk = waterK(s, w.location(block));
            float left = known ? w.damage(s) : wk == 1F ? w.pierce(level, block, out, w.damage(s), s)
                    : wk <= 0F ? -1F : w.pierce(level, block, out, w.damage(s) * wk, s) / wk;
            w.waterHole(waterHole(s, w.location(block)));
            if (left < 0F) {
                logStop(s, level, block, "held", (float) distance(w.location(block), w.location(out)));
                break;
            }
            if (w.logging() && !known) w.logPierce(s, level, block, out, pos, left);
            w.standBlock(s, pos);
            if (!known) {
                if (once) w.pierced(s, pos);
                w.damage(s, left);
                // from one steel panel straight into the next (two stacked steel corners): no hole, sound or particles
                // on the face between them, where nothing shows; it went into this one from inside the last
                if (!once || !fromInside(level, block, unit)) w.hit(level, block, w.config(s), unit, false);
                // a window: one hole, seen from both sides, and no second one a pixel behind it
                if (once && !against(level, out)) w.hit(level, out, w.config(s), scale(unit, -1.0), false);
            }
            // it comes out beyond this step's end: inside the block till the next one
            if (distance(w.location(out), ra) >= len) {
                block = w.miss(rb, w.direction(block), w.containing(rb));
                break;
            }
            at = add(w.location(out), scale(unit, 1e-3));
            block = clip(level, w.config(s), at, rb, through);
        }
        double reach = w.miss(block) ? distance(rb, ra) : distance(w.location(block), ra);
        if (!w.miss(block)) w.waterHole(waterHole(s, w.location(block)));
        if (!Double.isNaN(hitEntity) && hitEntity >= reach) hitEntity = Double.NaN;
        // the hits before what stops it (the first one, unless it goes through mobs)
        for (var m : met) {
            if (w.distance(m) >= reach) break;
            w.report(w.id(s), m, TracerFlight.hitTime(w.born(s), w.rootBorn(s), w.checked(s), t, w.distance(m), len));
            if (w.logging()) w.logClientHit(s, m);
            if (!w.penetrates(w.config(s))) break;
        }
        V stop = rb;
        if (!Double.isNaN(hitEntity)) {
            w.end(s, TracerFlight.endByEntity(w.checked(s), t, hitEntity, len));
            TracerFlight.along(w.x(ra), w.y(ra), w.z(ra), w.x(dir), w.y(dir), w.z(dir), hitEntity / len, VEC);
            stop = w.point(VEC[0], VEC[1], VEC[2]);
            if (w.logging()) w.logEntityEnd(s, stop);
        } else if (!w.miss(block)) {
            w.end(s, TracerFlight.endByBlock(w.checked(s), t, reach, len));
            stop = w.location(block);
            w.standBlock(s, w.block(block));
            // through shallow water into the bottom: its crumbs (WaterTick.blocks has it for the bullet)
            if (w.waterPath(s) != null) {
                var bottom = w.waterPath(s).bottom(w.of(stop), w.face(block));
                if (bottom != null) {
                    if (w.waterEvents(s) == null) w.waterEvents(s, new ArrayList<>());
                    w.waterEvents(s).add(new Object[] {w.end(s), bottom});
                }
            }
            if (w.logging()) w.logBlockEnd(s, level, block, stop);
            V vel = w.point(w.x(w.v(s)), TracerFlight.vy(w.y(w.v(s)), w.g(s), w.end(s)), w.z(w.v(s)));
            int ax = len > 1e-6 ? ricochet(s, level, block, vel) : -1;
            if (ax >= 0) {
                // NTM's standard ricochet: a scratch, no hit effects (the server plays the ricochet's sound; on steel
                // ours, BulletFx.ricochetSound); the bullet flies on mirrored on the face's axis unless that was its last
                if (w.logging()) w.logRicochet(s, level, block);
                if (w.holes(w.config(s))) {
                    w.scratch(normalize(vel));
                    try {
                        w.addHole(level, block, w.config(s), normalize(vel));
                    } finally {
                        w.scratch(null);
                    }
                }
                if (w.ricochets(s) < w.maxRicochets(w.config(s))) {
                    long left = TracerFlight.left(w.lifeTicks(s), w.end(s));
                    if (left > 0) {
                        // in water this tick: it bounces on at the f, damage and opening it has where it bounced, as the
                        // server's bullet (WaterTick.end), not at the tick's start
                        var wp = w.waterPath(s);
                        double q = wp != null && w.waterF(s) > 0 ? TracerFlight.ratio(wp.fAt(w.of(stop)), w.waterF(s)) : 1;
                        TracerFlight.bounce(ax, w.x(vel), w.y(vel), w.z(vel), q, VEC);
                        S bounced = w.newBounce(s, stop, w.point(VEC[0], VEC[1], VEC[2]), w.born(s) + w.end(s), left);
                        if (wp != null) {
                            w.waterF(bounced, w.waterF(s) * q);
                            w.damage(bounced, w.damage(s) * TracerFlight.k(q));
                            w.waterOpened(bounced, wp.openedAt(wp.t(w.of(stop))));
                        }
                        w.bounce(bounced);
                    }
                }
            } else if (len > 1e-6 && !w.heavy(w.config(s))) {
                w.hit(level, block, w.config(s), scale(dir, 1.0 / len), w.explosive(w.config(s)));
            }
        }
        if (!w.whizzed(s) || !w.suppressed(s)) {
            X pass = w.pass(w.owner(s), ra, stop);
            if (pass != null) {
                if (!w.whizzed(s)) w.whizzed(s, w.whizz(level, pass, w.speed(s)));
                if (!w.suppressed(s)) w.suppressed(s, w.suppress(w.owner(s), w.config(s), w.passDistance(pass), w.speed(s)));
            }
        }
        // blocks it flew through on the way (leaves): their crumbs, no hole
        if (len > 1e-6) {
            double far = distanceSqr(stop, ra);
            for (H h : through) if (distanceSqr(w.location(h), ra) < far) {
                if (w.logging()) w.logThrough(s, level, h);
                w.blockHit(level, h, scale(dir, 1.0 / len), w.explosive(w.config(s)));
            }
        }
        w.checked(s, t);
        w.waterHole(1F);
        waterEnd(s, t);
        if(!Double.isNaN(w.confirmedEnd(s)) && t>=w.confirmedEnd(s))w.end(s, w.confirmedEnd(s));
        // how far its path is tested: done when it stopped and goes on as no other piece
        if (w.reports(s)) w.testedReport(w.id(s), Double.isNaN(w.end(s)) ? w.born(s) - w.rootBorn(s) + t
                : goesOn(s) ? w.born(s) - w.rootBorn(s) + w.end(s) : Double.POSITIVE_INFINITY);
        strike(s);
        w.shot(-1);
    }

    // the piece stopped and goes on as no other (a bounce, water's turn): where it stopped counts near the player once
    public void strike(S s) {
        if (w.struck(s) || Double.isNaN(w.end(s)) || goesOn(s)) return;
        w.struck(s, true);
        w.impact(w.owner(s), w.config(s), w.at(s, w.end(s)), w.speed(s));
    }

    // a piece of the same bullet begun after this one (a bounce, water's turn)
    private boolean goesOn(S s) {
        for (S b : w.bounced()) if (w.id(b) == w.id(s) && b != s && w.born(b) >= w.born(s)) return true;
        return false;
    }

    // water cut this piece by t: it stops, or goes on as a new piece, slower or turned
    private void waterEnd(S s, double t) {
        if (!Double.isNaN(w.end(s)) || Double.isNaN(w.waterCut(s)) || t < w.waterCut(s) - 1e-9) return;
        w.end(s, w.waterCut(s));
        S next = waterNext(s);
        if (next != null) w.bounce(next);
        else if (w.logging()) w.logWaterEnd(s);
    }

    // a hole's size behind water, × (0.5 + 0.5·f) where it is (the hole code reads it while fly makes one)
    private float waterHole(S s, V at) {
        double f = w.waterPath(s) != null ? w.waterPath(s).fAt(w.of(at)) : w.waterF(s);
        return (float) LiquidPath.holeScale(f);
    }

    // what is left of the piece's damage at a point of this tick's path (WaterTick.k)
    private float waterK(S s, V at) {
        if (w.waterPath(s) == null || w.waterF(s) <= 0) return 1F;
        return TracerFlight.k(TracerFlight.ratio(w.waterPath(s).fAt(w.of(at)), w.waterF(s)));
    }

    // the water on the piece's next tick of path, worked out as the server's bullet does it (WaterTick): a whole tick
    // at a time, the speed changing at the tick's end, the path cut at a stop or a skip
    private void water(S s, L level) {
        int k = TracerFlight.tick(w.checked(s));
        if (k == w.waterTick(s) || !Double.isNaN(w.waterCut(s))) return;
        w.waterTick(s, k);
        w.waterPath(s, null);
        var settings = w.settings();
        if (!settings.on() || k >= w.lifeTicks(s)) return;
        var cls = w.waterClass(w.config(s));
        boolean fuze = w.fuze(w.config(s));
        if (fuze) settings = settings.fuzed();
        V a = tested(s, k), b = tested(s, k + 1);
        var r = w.waterTrace(level, a, b, s, cls, settings);
        if (r.events.isEmpty() && r.water <= 0) return;
        w.waterPath(s, r);
        // as the server has it (WaterTick.fuze): an impact fuze from the air goes off where it meets the surface
        if (fuze && WaterSettings.fuze()) for (var e : r.events) {
            if (e.type() != LiquidEvents.Type.ENTER) continue;
            w.waterCut(s, k + r.t(e.at()));
            w.waterFuzed(s, true);
            return;
        }
        if (!r.events.isEmpty()) {
            if (w.waterEvents(s) == null) w.waterEvents(s, new ArrayList<>());
            for (var e : r.events) w.waterEvents(s).add(new Object[] {k + r.t(e.at()), e});
        }
        w.waterFx(level, r);
        if (r.cut()) w.waterCut(s, k + r.t(r.end()));
        else if (r.f < w.waterF(s) - 1e-12 && k + 1 < w.lifeTicks(s)) w.waterCut(s, k + 1);
    }

    // the piece that goes on after water cut this one (null: water stopped it). As on the server: after a skip it
    // waits at the surface till the tick's end, then flies off turned
    private S waterNext(S s) {
        var r = w.waterPath(s);
        if (r == null || r.stop != null || w.waterF(s) <= 0 || w.waterFuzed(s)) return null;
        int k = w.waterTick(s);
        double at = k + 1;
        long left = TracerFlight.left(w.lifeTicks(s), at);
        if (left <= 0) return null;
        double f = r.skip != null ? r.skip.f() : r.f, ratio = TracerFlight.ratio(f, w.waterF(s));
        V from = r.skip != null ? w.mc(r.skip.at()) : tested(s, at);
        var d = r.skip != null ? r.skip.dir() : null;
        TracerFlight.afterWater(w.x(w.v(s)), w.y(w.v(s)), w.z(w.v(s)), w.g(s), at, d != null, d == null ? 0 : d.x(), d == null ? 0 : d.y(), d == null ? 0 : d.z(), ratio, VEC);
        V v = w.point(VEC[0], VEC[1], VEC[2]);
        return w.newWater(s, from, v, w.born(s) + at, left, f, w.waterSkips(s) + (r.skip != null ? 1 : 0), w.damage(s) * TracerFlight.k(ratio));
    }

    // NTM's steel panels: the only blocks the two rules below hold for (any other pair keeps its holes between them:
    // a grate against a scaffold, glass against glass)
    // the bullet went into this steel panel straight from inside the last one: no hole where it went in
    private boolean fromInside(L level, H hit, V unit) {
        if (!w.inside(hit) || !w.panel(w.state(level, w.block(hit)))) return false;
        P was = w.containing(subtract(w.location(hit), scale(unit, 2e-3)));
        return w.panel(w.state(level, was));
    }

    // the steel panel's face lies against another panel's solid part (the bullet goes on straight into it): a hole
    // there could not be seen, it would only spill onto the faces around
    private boolean against(L level, H hit) {
        if (!w.panel(w.state(level, w.block(hit)))) return false;
        F f = w.direction(hit);
        V p = add(w.location(hit), w.nx(f) * 1e-3, w.ny(f) * 1e-3, w.nz(f) * 1e-3);
        P n = w.containing(p);
        if (n.equals(w.block(hit))) return false;
        B st = w.state(level, n);
        if (!w.panel(st)) return false;
        if (!w.covers(st, level, n, p)) return false;
        w.debugAgainst(hit, n);
        return true;
    }

    // the test log: the bullet stops at this block on the client (the hit itself: "end" below in fly)
    private void logStop(S s, L level, H hit, String why, float path) {
        if (!w.logging()) return;
        w.logStop(s, level, hit, why, path);
    }

    // NTM's standard ricochet (BulletConfig.LAMBDA_STANDARD_RICOCHET) as the server has it: a bullet without an impact
    // effect meeting a face at no more than its ricochetAngle bounces off; glass (hat instrument) and glowstone break.
    // The axis it is mirrored on (0 x, 1 y, 2 z), or -1: none
    private int ricochet(S s, L level, H hit, V vel) {
        C c = w.config(s);
        if (w.explosive(c) || !w.standardRicochet(c)) return -1;
        B state = w.state(level, w.block(hit));
        if (w.air(state)) return -1;
        // the decision is core's (Ricochet); what NTM's ricochet breaks and the rules asked first, in the order they were
        boolean breaks = w.hat(state) || w.glowstone(state);
        boolean rule = !breaks && w.ricochetRule(level, hit, state);
        F f = w.direction(hit);
        double x = w.x(vel), y = w.y(vel), z = w.z(vel);
        if (!Ricochet.bounces(breaks, rule, w.nx(f), w.ny(f), w.nz(f), x, y, z, w.angle(c))) return -1;
        Slope slope = w.slope(hit);
        if (slope == null) return w.axis(f);
        // off a sloping face, by the side the server goes by (MixinBulletServer), and no bounce into what it hit
        int side = Ricochet.side(w.face(hit), slope, x, y, z, w.angle(c));
        if (!Ricochet.bounces(false, true, Ricochet.stepX(side), Ricochet.stepY(side), Ricochet.stepZ(side), x, y, z, w.angle(c))
                || slope.into(Ricochet.mirror(side, 0, x), Ricochet.mirror(side, 1, y), Ricochet.mirror(side, 2, z))) return -1;
        return MaskPixels.axis(side);
    }

}

