package acup.gunfeel;

import java.util.*;
import acup.gunfeel.water.WaterSettings;
import static acup.gunfeel.TracerStepsContract.*;
import acup.gunfeel.TracerStepsContract.Shot;
import acup.gunfeel.TracerStepsContract.Vec3;
import acup.gunfeel.TracerStepsContract.BlockPos;
import acup.gunfeel.TracerStepsContract.Direction;
import acup.gunfeel.TracerStepsContract.HitResult;
import acup.gunfeel.TracerStepsContract.BlockHitResult;
import acup.gunfeel.TracerStepsContract.BulletConfig;
import acup.gunfeel.TracerStepsContract.BlockState;
import acup.gunfeel.TracerStepsContract.BuiltInRegistries;
import acup.gunfeel.TracerStepsContract.VoxelShape;
import acup.gunfeel.TracerStepsContract.Entity;
import acup.gunfeel.TracerStepsContract.Projectile;
import acup.gunfeel.TracerStepsContract.AABB;
import acup.gunfeel.TracerStepsContract.ClientLevel;
import acup.gunfeel.TracerStepsContract.ModelHits;
import acup.gunfeel.TracerStepsContract.HitReports;
import acup.gunfeel.TracerStepsContract.BeamLasers;
import acup.gunfeel.TracerStepsContract.PassableClip;
import acup.gunfeel.TracerStepsContract.Cells;
import acup.gunfeel.TracerStepsContract.BulletRules;
import acup.gunfeel.TracerStepsContract.ExplosiveAmmo;
import acup.gunfeel.TracerStepsContract.WorldLog;
import acup.gunfeel.TracerStepsContract.TestLog;
import acup.gunfeel.TracerStepsContract.Trace;
import acup.gunfeel.TracerStepsContract.BulletFx;
import acup.gunfeel.TracerStepsContract.Suppression;
import acup.gunfeel.TracerStepsContract.Vecs;
import acup.gunfeel.TracerStepsContract.WaterClasses;
import acup.gunfeel.TracerStepsContract.WaterTick;
import acup.gunfeel.TracerStepsContract.WaterEvents;
import acup.gunfeel.TracerStepsContract.WaterPath;
import acup.gunfeel.TracerStepsContract.WaterFx;
import acup.gunfeel.TracerStepsContract.Blocks;
import acup.gunfeel.TracerStepsContract.NoteBlockInstrument;

// Flight bodies copied from git 7f1483a, with game type names rebound to the contract fakes.
final class OldTracersFlight {
    private static final double[] VEC = new double[3];
    private static Vec3 tested(Shot s, double t) {
        Vec3 e = s.eye;
        TracerFlight.tested(s.start.x, s.start.y, s.start.z, s.v.x, s.v.y, s.v.z, s.g, e != null,
                e == null ? 0 : e.x, e == null ? 0 : e.y, e == null ? 0 : e.z, t, VEC);
        return new Vec3(VEC[0], VEC[1], VEC[2]);
    }

    public static void flyStep(Shot s, ClientLevel level, double t) {
        // a trace: the path is tested a whole tick at a time, as the server moves the bullet, and up to the whole tick
        // past the server's stop, so where it meets a block hangs neither on the frames nor on when the stop came
        t = TracerFlight.stepTo(t, s.confirmedEnd, Trace.ON);
        if (!Double.isNaN(s.end) || t <= s.checked) return;
        // water: not past where it cuts this piece
        water(s, level);
        if (!Double.isNaN(s.waterCut)) t = Math.min(t, s.waterCut);
        if (t <= s.checked) {
            // water cut it where the last step ended (a stop or a skip right at a tick's start)
            waterEnd(s, s.checked);
            return;
        }
        TestLog.shot(s.id);
        // the real path, without the muzzle offset, decides what is hit
        Vec3 ra = tested(s, s.checked), rb = tested(s, t);
        List<BlockHitResult> through = new ArrayList<>();
        Vec3 dir = rb.subtract(ra);
        double len = dir.length();
        double hitEntity = Double.NaN;
        if (len > 1e-6 && s.id<0 && !s.config.doesPenetrate) {
            AABB area = new AABB(ra, rb).inflate(1.0);
            java.util.function.Predicate<Entity> filter = e -> e.isPickable() && e.isAlive() && e.getId() != s.owner && !(e instanceof Projectile);
            for (Entity e : ModelHits.candidates(level, null, level.getEntities((Entity) null, area, filter), area, filter)) {
                var hit = e.getBoundingBox().inflate(0.3).clip(ra, rb);
                if (hit.isPresent()) {
                    double d = hit.get().distanceTo(ra);
                    if (Double.isNaN(hitEntity) || d < hitEntity) hitEntity = d;
                }
            }
        }
        // this player's own bullet: the models drawn here decide what it hits, and the server takes it (ClientHits)
        List<HitReports.Met> met = len > 1e-6 && s.reports ? HitReports.meet(level, s.owner,
                s.born - s.rootBorn + s.checked >= s.config.selfDamageDelay, s.checked <= 0 && s.born == s.rootBorn, ra, rb) : List.of();
        if (!met.isEmpty() && !s.config.doesPenetrate) hitEntity = met.getFirst().distance();
        // blocks it pierces (PassableClip.pierced, as the server has it): a hole where it goes in and where it comes out.
        // A mob's laser shot goes through glass, no hole on it (BeamLasers)
        Vec3 at = ra;
        BlockHitResult block = BeamLasers.clip(level, s.config, at, rb, through::add);
        for (int i = 0; i < 16 && len > 1e-6 && block.getType() != HitResult.Type.MISS; i++) {
            if (!Double.isNaN(hitEntity) && hitEntity < block.getLocation().distanceTo(ra)) break;
            Vec3 unit = dir.scale(1.0 / len);
            BlockPos pos = block.getBlockPos().immutable();
            if (s.config.onImpact != null) { // explosive: goes off on the first block
                logStop(s, level, block, "explosive", Float.NaN);
                break;
            }
            boolean once = PassableClip.paidOnce(block), known = once && s.pierced.contains(pos);
            BlockHitResult out = PassableClip.exit(level, block, unit);
            if (out == null) {
                logStop(s, level, block, "no_exit", Float.NaN);
                break;
            }
            // behind water f² of the damage, as the server has it (WaterTick.k)
            float wk = waterK(s, block.getLocation());
            float left = known ? s.damage : wk == 1F ? PassableClip.pierced(level, block, out, s.damage, s.config, s.penetration)
                    : wk <= 0F ? -1F : PassableClip.pierced(level, block, out, s.damage * wk, s.config, s.penetration) / wk;
            waterHole = waterHole(s, block.getLocation());
            if (left < 0F) {
                logStop(s, level, block, "held", (float) block.getLocation().distanceTo(out.getLocation()));
                break;
            }
            if (TestLog.client && !known) TestLog.c(s.id, "block", "block", level.getBlockState(pos), "pos", pos, "at", block.getLocation(),
                    "material", WorldLog.material(level, block), "result", "pierce", "damage", s.damage, "left", left,
                    "path", block.getLocation().distanceTo(out.getLocation()));
            standBlock(s, pos);
            if (!known) {
                if (once) s.pierced.add(pos);
                s.damage = left;
                // from one steel panel straight into the next (two stacked steel corners): no hole, sound or particles
                // on the face between them, where nothing shows; it went into this one from inside the last
                if (!once || !fromInside(level, block, unit)) hit(level, block, s.config, unit, false);
                // a window: one hole, seen from both sides, and no second one a pixel behind it
                if (once && !against(level, out)) hit(level, out, s.config, unit.scale(-1.0), false);
            }
            // it comes out beyond this step's end: inside the block till the next one
            if (out.getLocation().distanceTo(ra) >= len) {
                block = BlockHitResult.miss(rb, block.getDirection(), BlockPos.containing(rb));
                break;
            }
            at = out.getLocation().add(unit.scale(1e-3));
            block = BeamLasers.clip(level, s.config, at, rb, through::add);
        }
        double reach = block.getType() == HitResult.Type.MISS ? rb.distanceTo(ra) : block.getLocation().distanceTo(ra);
        if (block.getType() != HitResult.Type.MISS) waterHole = waterHole(s, block.getLocation());
        if (!Double.isNaN(hitEntity) && hitEntity >= reach) hitEntity = Double.NaN;
        // the hits before what stops it (the first one, unless it goes through mobs)
        for (var m : met) {
            if (m.distance() >= reach) break;
            HitReports.hit(s.id, m, TracerFlight.hitTime(s.born, s.rootBorn, s.checked, t, m.distance(), len));
            if (TestLog.client) TestLog.c(s.id, "client_hit", "target", m.entity().getId(), "zone", m.zone(), "at", m.point());
            if (!s.config.doesPenetrate) break;
        }
        Vec3 stop = rb;
        if (!Double.isNaN(hitEntity)) {
            s.end = TracerFlight.endByEntity(s.checked, t, hitEntity, len);
            TracerFlight.along(ra.x, ra.y, ra.z, dir.x, dir.y, dir.z, hitEntity / len, VEC);
            stop = new Vec3(VEC[0], VEC[1], VEC[2]);
            if (TestLog.client) TestLog.c(s.id, "end", "by", "entity", "at", stop);
        } else if (block.getType() != HitResult.Type.MISS) {
            s.end = TracerFlight.endByBlock(s.checked, t, reach, len);
            stop = block.getLocation();
            standBlock(s, block.getBlockPos());
            // through shallow water into the bottom: its crumbs (WaterTick.blocks has it for the bullet)
            if (s.waterPath != null) {
                var bottom = s.waterPath.bottom(Vecs.of(stop), block.getDirection().get3DDataValue());
                if (bottom != null) {
                    if (s.waterFx == null) s.waterFx = new java.util.ArrayList<>();
                    s.waterFx.add(new Object[] {s.end, bottom});
                }
            }
            if (TestLog.client) TestLog.c(s.id, "end", "by", "block", "block", level.getBlockState(block.getBlockPos()), "pos", block.getBlockPos(), "at", stop);
            Vec3 vel = new Vec3(s.v.x, TracerFlight.vy(s.v.y, s.g, s.end), s.v.z);
            if (len > 1e-6 && ricochet(s, level, block, vel)) {
                // NTM's standard ricochet: a scratch, no hit effects (the server plays the ricochet's sound; on steel
                // ours, BulletFx.ricochetSound); the bullet flies on mirrored on the face's axis unless that was its last
                if (TestLog.client) TestLog.c(s.id, "ricochet", "block", level.getBlockState(block.getBlockPos()), "pos", block.getBlockPos(),
                        "material", WorldLog.material(level, block.getBlockPos()), "result", "bounced", "bounce", s.ricochets + 1);
                if (holes(s.config)) {
                    scratch = vel.normalize();
                    try {
                        addHole(level, block, s.config, vel.normalize());
                    } finally {
                        scratch = null;
                    }
                }
                if (s.ricochets < s.config.maxRicochetCount) {
                    int ax = block.getDirection().getAxis().ordinal();
                    long left = TracerFlight.left(s.lifeTicks, s.end);
                    if (left > 0) {
                        // in water this tick: it bounces on at the f, damage and opening it has where it bounced, as the
                        // server's bullet (WaterTick.end), not at the tick's start
                        var wp = s.waterPath;
                        double q = wp != null && s.waterF > 0 ? TracerFlight.ratio(wp.fAt(Vecs.of(stop)), s.waterF) : 1;
                        TracerFlight.bounce(ax, vel.x, vel.y, vel.z, q, VEC);
                        Shot bounced = new Shot(s, stop, new Vec3(VEC[0], VEC[1], VEC[2]), s.born + s.end, left);
                        if (wp != null) {
                            bounced.waterF = s.waterF * q;
                            bounced.damage = s.damage * TracerFlight.k(q);
                            bounced.waterOpened = wp.openedAt(wp.t(Vecs.of(stop)));
                        }
                        BOUNCED.add(bounced);
                    }
                }
            } else if (len > 1e-6 && !ExplosiveAmmo.heavy(s.config)) {
                hit(level, block, s.config, dir.scale(1.0 / len), s.config.onImpact != null);
            }
        }
        if (!s.whizzed || !s.suppressed) {
            BulletFx.Pass pass = BulletFx.pass(s.owner, ra, stop);
            if (pass != null) {
                if (!s.whizzed) s.whizzed = BulletFx.whizz(level, pass, s.speed);
                if (!s.suppressed) s.suppressed = Suppression.pass(s.owner, s.config, pass.d(), s.speed);
            }
        }
        // blocks it flew through on the way (leaves): their crumbs, no hole
        if (len > 1e-6) {
            double far = stop.distanceToSqr(ra);
            for (BlockHitResult h : through) if (h.getLocation().distanceToSqr(ra) < far) {
                if (TestLog.client) TestLog.c(s.id, "through", "block", level.getBlockState(h.getBlockPos()), "pos", h.getBlockPos(), "at", h.getLocation());
                BulletFx.blockHit(level, h, dir.scale(1.0 / len), s.config.onImpact != null);
            }
        }
        s.checked = t;
        waterHole = 1F;
        waterEnd(s, t);
        if(!Double.isNaN(s.confirmedEnd) && t>=s.confirmedEnd)s.end=s.confirmedEnd;
        // how far its path is tested: done when it stopped and goes on as no other piece
        if (s.reports) HitReports.tested(s.id, Double.isNaN(s.end) ? s.born - s.rootBorn + t
                : goesOn(s) ? s.born - s.rootBorn + s.end : Double.POSITIVE_INFINITY);
        strike(s);
        TestLog.shot(-1);
    }

    // the piece stopped and goes on as no other (a bounce, water's turn): where it stopped counts near the player once
    public static void strike(Shot s) {
        if (s.struck || Double.isNaN(s.end) || goesOn(s)) return;
        s.struck = true;
        Suppression.impact(s.owner, s.config, s.at(s.end), s.speed);
    }

    // a piece of the same bullet begun after this one (a bounce, water's turn)
    private static boolean goesOn(Shot s) {
        for (Shot b : BOUNCED) if (b.id == s.id && b != s && b.born >= s.born) return true;
        return false;
    }

    // water cut this piece by t: it stops, or goes on as a new piece, slower or turned
    private static void waterEnd(Shot s, double t) {
        if (!Double.isNaN(s.end) || Double.isNaN(s.waterCut) || t < s.waterCut - 1e-9) return;
        s.end = s.waterCut;
        Shot next = waterNext(s);
        if (next != null) BOUNCED.add(next);
        else if (TestLog.client) TestLog.c(s.id, "end", "by", "water", "at", s.at(s.end));
    }

    // a hole's size behind water, × (0.5 + 0.5·f) where it is (the hole code reads it while fly makes one)

    private static float waterHole(Shot s, Vec3 at) {
        double f = s.waterPath != null ? s.waterPath.fAt(Vecs.of(at)) : s.waterF;
        return (float) WaterPath.holeScale(f);
    }

    // what is left of the piece's damage at a point of this tick's path (WaterTick.k)
    private static float waterK(Shot s, Vec3 at) {
        if (s.waterPath == null || s.waterF <= 0) return 1F;
        return TracerFlight.k(TracerFlight.ratio(s.waterPath.fAt(Vecs.of(at)), s.waterF));
    }

    // the water on the piece's next tick of path, worked out as the server's bullet does it (WaterTick): a whole tick
    // at a time, the speed changing at the tick's end, the path cut at a stop or a skip
    private static void water(Shot s, ClientLevel level) {
        int k = TracerFlight.tick(s.checked);
        if (k == s.waterTick || !Double.isNaN(s.waterCut)) return;
        s.waterTick = k;
        s.waterPath = null;
        var settings = WaterPath.Settings.current();
        if (!settings.on() || k >= s.lifeTicks) return;
        var cls = WaterClasses.of(s.config);
        boolean fuze = WaterClasses.fuze(s.config).any();
        if (fuze) settings = settings.fuzed();
        Vec3 a = tested(s, k), b = tested(s, k + 1);
        var r = WaterPath.trace(level, a, b, s.waterF, cls, WaterClasses.expansion(s.config),
                s.waterOpened, s.waterSkips, WaterTick.seed(s.id, s.waterSkips), settings, null);
        if (r.events.isEmpty() && r.water <= 0) return;
        s.waterPath = r;
        // as the server has it (WaterTick.fuze): an impact fuze from the air goes off where it meets the surface
        if (fuze && WaterSettings.fuze()) for (var e : r.events) {
            if (e.type() != WaterEvents.Type.ENTER) continue;
            s.waterCut = k + r.t(e.at());
            s.waterFuzed = true;
            return;
        }
        if (!r.events.isEmpty()) {
            if (s.waterFx == null) s.waterFx = new java.util.ArrayList<>();
            for (var e : r.events) s.waterFx.add(new Object[] {k + r.t(e.at()), e});
        }
        WaterFx.tracerTick(level, r);
        if (r.cut()) s.waterCut = k + r.t(r.end());
        else if (r.f < s.waterF - 1e-12 && k + 1 < s.lifeTicks) s.waterCut = k + 1;
    }

    // the piece that goes on after water cut this one (null: water stopped it). As on the server: after a skip it
    // waits at the surface till the tick's end, then flies off turned
    private static Shot waterNext(Shot s) {
        var r = s.waterPath;
        if (r == null || r.stop != null || s.waterF <= 0 || s.waterFuzed) return null;
        int k = s.waterTick;
        double at = k + 1;
        long left = TracerFlight.left(s.lifeTicks, at);
        if (left <= 0) return null;
        double f = r.skip != null ? r.skip.f() : r.f, ratio = TracerFlight.ratio(f, s.waterF);
        Vec3 from = r.skip != null ? Vecs.mc(r.skip.at()) : tested(s, at);
        var d = r.skip != null ? r.skip.dir() : null;
        TracerFlight.afterWater(s.v.x, s.v.y, s.v.z, s.g, at, d != null, d == null ? 0 : d.x(), d == null ? 0 : d.y(), d == null ? 0 : d.z(), ratio, VEC);
        Vec3 v = new Vec3(VEC[0], VEC[1], VEC[2]);
        return new Shot(s, from, v, s.born + at, left, f, s.waterSkips + (r.skip != null ? 1 : 0), s.damage * TracerFlight.k(ratio));
    }

    // NTM's steel panels: the only blocks the two rules below hold for (any other pair keeps its holes between them:
    // a grate against a scaffold, glass against glass)
    private static final java.util.Set<String> PANELS = java.util.Set.of("hbm:steel_corner", "hbm:steel_wall");

    private static boolean panel(BlockState state) {
        return PANELS.contains(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
    }

    // the bullet went into this steel panel straight from inside the last one: no hole where it went in
    private static boolean fromInside(ClientLevel level, BlockHitResult hit, Vec3 unit) {
        if (!hit.isInside() || !panel(level.getBlockState(hit.getBlockPos()))) return false;
        BlockPos was = BlockPos.containing(hit.getLocation().subtract(unit.scale(2e-3)));
        return panel(level.getBlockState(was));
    }

    // the steel panel's face lies against another panel's solid part (the bullet goes on straight into it): a hole
    // there could not be seen, it would only spill onto the faces around
    private static boolean against(ClientLevel level, BlockHitResult hit) {
        if (!panel(level.getBlockState(hit.getBlockPos()))) return false;
        Direction f = hit.getDirection();
        Vec3 p = hit.getLocation().add(f.getStepX() * 1e-3, f.getStepY() * 1e-3, f.getStepZ() * 1e-3);
        BlockPos n = BlockPos.containing(p);
        if (n.equals(hit.getBlockPos())) return false;
        BlockState st = level.getBlockState(n);
        if (!panel(st)) return false;
        VoxelShape shape = st.getCollisionShape(level, n);
        if (shape.isEmpty()) return false;
        Vec3 local = p.subtract(n.getX(), n.getY(), n.getZ());
        for (AABB b : shape.toAabbs()) if (b.contains(local)) {
            dbg("  no hole at {}: its face lies against {}", hit.getLocation(), n);
            return true;
        }
        return false;
    }

    // the test log: the bullet stops at this block on the client (the hit itself: "end" below in fly)
    private static void logStop(Shot s, ClientLevel level, BlockHitResult hit, String why, float path) {
        if (!TestLog.client) return;
        BlockPos pos = hit.getBlockPos();
        TestLog.c(s.id, "block", "block", level.getBlockState(pos), "pos", pos, "at", hit.getLocation(), "material", WorldLog.material(level, hit),
                "result", "stop", "why", why, "damage", s.damage, "path", Float.isNaN(path) ? null : path);
    }

    // NTM's standard ricochet (BulletConfig.LAMBDA_STANDARD_RICOCHET) as the server has it: a bullet without an impact
    // effect meeting a face at no more than its ricochetAngle bounces off; glass (hat instrument) and glowstone break
    private static boolean ricochet(Shot s, ClientLevel level, BlockHitResult hit, Vec3 vel) {
        BulletConfig c = s.config;
        if (c.onImpact != null || c.onRicochet != BulletConfig.LAMBDA_STANDARD_RICOCHET) return false;
        BlockState state = level.getBlockState(hit.getBlockPos());
        if (state.isAir()) return false;
        // the decision is core's (Ricochet); what NTM's ricochet breaks and the rules asked first, in the order they were
        boolean breaks = state.instrument() == NoteBlockInstrument.HAT
                || state.is(Blocks.GLOWSTONE);
        boolean rule = !breaks && BulletRules.ricochet(Cells.ruleState(level, hit.getBlockPos(), state));
        Direction f = hit.getDirection();
        return Ricochet.bounces(breaks, rule, f.getStepX(), f.getStepY(), f.getStepZ(), vel.x, vel.y, vel.z, c.ricochetAngle);
    }

}

