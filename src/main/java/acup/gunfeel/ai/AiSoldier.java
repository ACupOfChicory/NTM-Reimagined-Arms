package acup.gunfeel.ai;

import java.util.List;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.GameRandoms;
import acup.gunfeel.Vecs;
import acup.gunfeel.ai.AiThoughtsBase.Why;
import acup.gunfeel.EntityBody;
import acup.gunfeel.host.Body;
import acup.gunfeel.ai.imitation.AiChoice;
import acup.gunfeel.ai.imitation.Ask;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;

/**
 * A rifleman's mind, stage 1: what it does with what it has seen and heard.
 * <ul>
 * <li>Someone in sight: into cover from them (a cell their eyes do not reach, picked by {@link CoverQuery}, run to by
 * a path that keeps out of their sight where it can), then out to its peek beside the cover for a burst and back in;
 * over low cover it shoots standing. It reloads in cover. Its cover seen into (they moved round it): it runs to
 * another.</li>
 * <li>Out of sight: it does not go after them. It stays in cover and watches the place they were last seen, where
 * they would come out, for a while.</li>
 * <li>Then it searches round that place, slowly, the cells it cannot see from where it is, nearest first.</li>
 * <li>Heard only (a shot, a blast, a hit): it turns to it, and into cover from it if it was loud; from high cover it
 * looks out the way it came from now and then.</li>
 * <li>Nothing known: it stays where it is.</li>
 * </ul>
 * Decides every few ticks (its look period) and acts every tick. Server thread.
 */
public final class AiSoldier extends AiSoldierBase<AiBot, Vec3> implements AiBrain {
    /** this is its near throw's grenade, and it is down behind its cover for it (AiGrenades: it does not run from it) */
    boolean downFor(Entity g) {
        return g.getId() == downGrenade;
    }

    /**
     * How high it is for its near throw's shield (AiGrenades.shielded): while its arm goes over and the ticks it takes
     * to get down (DOWN_GETS), as high as it will be down (the grenade is far from going off then); then as high as it
     * is (not down after all: 0, it runs as from any)
     */
    double downShield(AiBot bot, long tick) {
        if (tick < throwUntil + DOWN_GETS) return downHeight;
        boolean down = downLying ? bot.prone.lying() : bot.mob.getPose() == Pose.CROUCHING;
        return down ? bot.mob.getBbHeight() : 0;
    }

    /** the stands: why it is not down for its near throw, as words (its pose, a slide or roll, may it lie, its feet, ticks since its arm went over) */
    String downWhy(AiBot bot, long tick) {
        return String.format(java.util.Locale.ROOT, " (%s, %d ticks after the throw, pose %s, dash %d, may lie %s, on its feet %s, mode %s, running from %s)", downLying ? "to lie" : "to crouch",
                tick - throwUntil, bot.mob.getPose(), bot.dash.kind(tick), AiProne.may(bot.mob), bot.mob.onGround(), mode, dodgeFrom == null ? "none" : String.format(java.util.Locale.ROOT, "%.1f %.1f %.1f", dodgeFrom.x, dodgeFrom.y, dodgeFrom.z));
    }

    /** a decision of a moment, for the journal (what: a constant, so nothing is built with the journal off) */
    /** a line of its own in the decision journal (AiSupply) */
    void note(AiBot bot, long tick, String what) {
        event(bot, tick, what);
    }

    void event(AiBot bot, long tick, String what) {
        if (AiThoughts.on()) ((AiThoughts) thoughts).event(bot, tick, what);
    }

    // ------------------------------------------------------------------ grenades

    /** in sight with its legs hidden (behind low cover, a beam over them: only its head and chest show) and still */
    private static boolean sits(TargetMemory.Contact c) {
        return c.parts != 0 && (c.parts & Senses.LEGS) == 0 && c.vx * c.vx + c.vz * c.vz <= SITS * SITS;
    }

    /**
     * A grenade at a target behind cover (lost there, or sitting there in sight): from its cover, the place 8 to 26
     * blocks off, one of its own left, none thrown by it or its squad a short while; thrown if one bursts within 3
     * blocks of the place and none of its own near the burst (AiGrenades.plan). Nearer than 15 blocks, a near throw:
     * only where it can get down (lying if it may, else crouching) all of it behind blocks from the burst, and it stays
     * down till that has gone off. Whether it threw.
     */
    private boolean grenade(AiBot bot, ServerLevel level, Vec3 at, long tick, boolean lost) {
        if (!AiGrenades.on || bot.grenades <= 0 || spot == null || tick < nextTry || tick - lastThrow < THROW_GAP) return false;
        if (mode != Mode.COVER && mode != Mode.PEEK && mode != Mode.HOLD || !bot.mover.arrived() || bot.prone.lying() || bot.gunner.reloading()) return false;
        Mob m = bot.mob;
        // none thrown swimming
        if (AiWater.swims(m)) return false;
        double d = m.position().distanceTo(at);
        if (d < AiGrenades.CLOSE || d > AiGrenades.FAR) return false;
        AiSquads.Squad s = AiSquads.of(bot);
        if (s != null) for (AiBot o : s.bots)
            if (o != bot && o.brain instanceof AiSoldier os && tick - os.lastThrow < SQUAD_THROW_GAP) return false;
        if (!AiGrenades.mayPlan(level, tick)) return false;
        nextTry = tick + TRY_GAP;
        boolean close = d < AiGrenades.NEAR, lie = close && AiProne.may(m);
        double down = !close ? 0 : lie ? AiProne.SIZE.height() : m.getDimensions(Pose.CROUCHING).height();
        AiGrenades.Throw t = AiGrenades.plan(level, m, at, false, down);
        if (t == null) return false;
        planned = t.burst();
        var g = AiGrenades.toss(level, m, t);
        bot.grenades--;
        AiAdapter.keepGrenades(bot);
        lastThrow = tick;
        throwUntil = tick + THROW_TICKS;
        thrown++;
        if (AiGrenades.trace) throwNote = String.format(java.util.Locale.ROOT, "%s throw at %.1f blocks", close ? lie ? "a near (lying)" : "a near (crouched)" : "a", d);
        if (close) {
            downGrenade = g.getId();
            downHeight = down;
            downLying = lie;
            downUntil = tick + AiGrenades.FUSE + DOWN_AFTER;
            closeThrows++;
        }
        AiVoice.say(level, bot, AiVoiceBase.Line.FRAG_OUT, tick);
        bot.gunner.fire(false);
        why = Why.THROW;
        if (close) event(bot, tick, lost ? "a near grenade where they went out of sight, then down" : "a near grenade at one behind cover, then down");
        else event(bot, tick, lost ? "a grenade where they went out of sight" : "a grenade at one behind cover");
        return true;
    }

    /**
     * A grenade thrown into a room before it goes in (AiEntry): counted and timed as any of its throws. Its arm goes
     * over as it steps back (the mover walks on while it stands for the throw).
     */
    Entity threwInto(AiBot bot, ServerLevel level, AiGrenades.Throw t, com.hbm.items.weapon.grenade.ItemGrenadeFilling.EnumGrenadeFilling filling, long tick) {
        planned = t.burst();
        var g = AiGrenades.tossStick(level, bot.mob, t, filling);
        bot.grenades--;
        AiAdapter.keepGrenades(bot);
        lastThrow = tick;
        throwUntil = tick + THROW_TICKS;
        thrown++;
        AiVoice.say(level, bot, AiVoiceBase.Line.FRAG_OUT, tick);
        bot.gunner.fire(false);
        why = Why.THROW;
        event(bot, tick, "a grenade into the room before it goes in");
        return g;
    }

    /**
     * A grenade it knows of to burst within 10 blocks of it (13 once it runs; one of its own side's: 17, 19, and no
     * block keeps that one off): it runs to the nearest place out of its reach or behind a block from it, and stays
     * there till it bursts; then back to the fight, cover sought anew. Behind a block from it already, or with nowhere
     * to run, it fights on where it is. Whether it runs.
     */
    private boolean dodge(AiBot bot, ServerLevel level, long tick) {
        AiGrenades.Danger dg = AiGrenades.any(level) ? AiGrenades.danger(level, bot, dodgeFrom == null ? AiGrenades.DANGER : AiGrenades.DANGER + 3) : null;
        if (dg == null) {
            if (dodgeFrom != null) {
                dodgeFrom = null;
                refugeFrom = null;
                dodgeCell = Long.MIN_VALUE;
                dodgeTried.clear();
                // no cover to go back to: it stops where it ran to, and seeks some (not all who ran at once)
                if (spot == null) bot.mover.stop();
                nextQuery = tick + bot.mob.getRandom().nextInt(10);
            }
            return false;
        }
        Vec3 b = dg.burst();
        // behind a block from it where it is, all of it (not its own side's: AiGrenades.cover): it stays and fights on
        if (dodgeFrom == null && AiGrenades.cover(AiBots.voxels(level), b, bot.mob.getX(), bot.mob.getY(), bot.mob.getZ(), dg.own())) return false;
        boolean first = dodgeFrom == null;
        if (first) {
            dodges++;
            AiVoice.say(level, bot, AiVoiceBase.Line.GRENADE, tick);
            event(bot, tick, "a grenade near: runs from it");
        }
        if (dodgeCell != Long.MIN_VALUE && bot.mover.failed()) {
            dodgeTried.add(dodgeCell);
            dodgeCell = Long.MIN_VALUE;
        }
        // sought again once the burst has gone 2 blocks from where the refuge was sought from, or the refuge is in its
        // reach now (not behind a block from it; its own side's: a block short of where it was sought, not at once), or
        // in another's it knows of (one thrown since it chose it)
        boolean moved = refugeFrom != null && refugeFrom.distanceToSqr(b) > 4 || dodgeCell != Long.MIN_VALUE
                && (!AiGrenades.safe(AiBots.voxels(level), b, dodgeCell, dg.own() ? dg.clear() - 1 : dg.clear(), dg.own())
                        || AiGrenades.othersReach(level, bot.mob, b, dodgeCell));
        dodgeFrom = b;
        if ((dodgeCell == Long.MIN_VALUE || moved) && tick >= nextRefuge && AiGrenades.mayRefuge(level, tick)) {
            nextRefuge = tick + REFUGE_AGAIN;
            refugeFrom = b;
            long cell = AiGrenades.refuge(level, bot.mob, b, dg.clear(), dg.own(), dodgeTried);
            if (cell != Long.MIN_VALUE) {
                dodgeCell = cell;
                if (spot != null) drop(bot);
                bot.mover.goTo(cell, 0.5, RUN);
                mode(Mode.TO_COVER, tick);
            }
        }
        // nowhere to run to (yet): it fights on where it is
        if (dodgeCell == Long.MIN_VALUE) return false;
        bot.gunner.fire(false);
        throwUntil = Long.MIN_VALUE;
        why = Why.GRENADE;
        return true;
    }

    private void hit(AiBot bot, ServerLevel level, TargetMemory.Noise n, long tick) {
        Vec3 from = new Vec3(n.x, n.y + 1.5, n.z);
        watch = from;
        bot.gunner.fire(false);
        bot.gunner.aim(from);
        // turned at once: the next look sees whoever shot
        float yaw = (float) (net.minecraft.util.Mth.atan2(n.z - bot.mob.getZ(), n.x - bot.mob.getX()) * net.minecraft.util.Mth.RAD_TO_DEG) - 90F;
        bot.mob.setYHeadRot(yaw);
        bot.mob.setYRot(yaw);
        why = Why.HIT;
        AiVoice.say(level, bot, AiVoiceBase.Line.HIT, tick);
        event(bot, tick, "hit from out of sight: turns there");
        // hurt by someone (not a blast no one set off): the one it lost did it; it watches, looks out and searches
        // where the shot came from, not where it lost them
        if (bot.memory.wasShot(n.tick)) bot.memory.shotFrom(n.x, n.y, n.z, tick);
        // hit in its cover: whoever shot sees into it, wherever the rough guess of where from puts them (a guess a few
        // blocks off could fall behind a wall and leave it in the cover it was shot in). Other cover if there is any,
        // once in a while (a burst's every hit is no new news), and not while on its way to cover already
        if (spot != null && mode != Mode.TO_COVER && AiChoice.ask(bot, Ask.HIT_MOVE, tick - lastHitMove > HIT_MOVE_GAP, tick)) {
            lastHitMove = tick;
            // asked as if it had none: the query keeps the current place (past the cells it is not to take, with a
            // bonus) and would send it back where it was shot
            CoverQuery.Spot was = spot;
            long s = was.cell();
            spot = null;
            boolean had = !unreachable.add(s);
            CoverQuery.Spot other = query(bot, level, TacticalMap.of(level), List.of(from), true, false);
            if (other != null && other.cell() != s) {
                go(bot, level, other, List.of(from));
                relocations++;
                why = Why.HIT_COVER;
                AiVoice.say(level, bot, AiVoiceBase.Line.MOVING, tick);
                event(bot, tick, "hit in its cover: other cover");
            } else {
                spot = was;
                if (!had) unreachable.remove(s);
            }
        }
        if (spot == null) {
            nextQuery = tick + QUERY_EVERY;
            if (takeCover(bot, level, TacticalMap.of(level), List.of(from), true)) why = Why.HIT_COVER;
        }
    }

    /**
     * Pinned down behind low cover (shots close past it: AiProne.pinned), the place they are known to be in the open:
     * it stays down and holds its gun up over the cover, with no look along it, for bursts at that place (its shots
     * spread three times the gun's: AiGunner.blind). Not into a wall: a block that stops bullets between its gun and
     * there (past its own cover, which the gun is held up over), and it holds fire. aimThere: it aims at that place
     * (a target lost); else its aim stays as it is (a target it follows, in a fight: no new spot each tick for its
     * hand). Whether it fires blind this tick.
     */
    private boolean blindFire(AiBot bot, ServerLevel level, Vec3 at, boolean aimThere, long tick) {
        AiGunner g = bot.gunner;
        if (!blindOn || bot.prone.lying() || !bot.prone.pinned(tick) || g.reloading() || g.loaded() == 0) return false;
        // from where its gun will be: in its raised hand over its head, turned to the place (the bullet starts there)
        float yaw = (float) Math.toDegrees(Math.atan2(at.z - bot.mob.getZ(), at.x - bot.mob.getX())) - 90F;
        Vec3 gun = bot.mob.position().add(AiPoseGeometry.blindMuzzle(AiPose.CROUCH, 0F, yaw, bot.mob.isLeftHanded()));
        // a block over it in the way of its hand: the shot starts at its eye (MixinAiLeanShot), and is checked from there
        Vec3 eye = bot.mob.position().add(0, AiPose.CROUCH_SIZE.eyeHeight(), 0);
        if (!VoxelRay.clear(AiBots.voxels(level), eye.x, eye.y, eye.z, gun.x, gun.y, gun.z, Voxel.MOVE_MASK)) gun = eye;
        if (VoxelRay.blocked(AiBots.voxels(level), gun.x, gun.y, gun.z, at.x, at.y, at.z, Voxel.PROTECT_MASK) >= 0) {
            blindWalled++;
            return false;
        }
        crouch = true;
        g.blind = true;
        if (aimThere) g.aim(at);
        g.fire(burst(bot, tick, false));
        blindTicks++;
        why = Why.BLIND;
        return true;
    }

    /**
     * Shaken (AiConfidence.fallsBack; FM 3-21.8's bounding back): to cover at least BACK_STEP farther from the threat,
     * from cover it has got to, a moment there between two (BACK_GAP); in a squad only while one of the rest covers
     * it and fewer than half are on the move (AiSquads.mayMove): the squad goes back in waves. Whether it went.
     */
    private boolean fallBack(AiBot bot, ServerLevel level, TacticalMap map, TargetMemory.Contact c, Vec3 eye, long tick) {
        // a moment in the cover it fell back to before the next (from when it got there)
        if (backTo != Long.MIN_VALUE && spot != null && spot.cell() == backTo && bot.mover.arrived() && backAt == Long.MIN_VALUE) backAt = tick;
        if (backAt != Long.MIN_VALUE && tick < backAt + BACK_GAP) return false;
        if (!bot.confidence.fallsBack(tick) || tick < nextBack || bot.prone.lying() || mode == Mode.TO_COVER && !bot.mover.arrived()) return false;
        // hit a moment ago where it waits: it goes at once, covered or not (FM 3-21.8: under effective fire, move)
        long shot = bot.memory.shotTick();
        boolean hit = shot != Long.MIN_VALUE && tick - shot < BACK_HIT;
        if (waves && !hit && !AiSquads.mayMove(bot)) return false;
        nextBack = tick + BACK_GAP;
        List<Vec3> all = threats(bot, c, eye);
        Vec3 t = all.get(0);
        CoverQuery.Spot to = query(bot, level, map, all, false, true, null, Math.hypot(bot.mob.getX() - t.x, bot.mob.getZ() - t.z) + BACK_STEP);
        if (to == null || spot != null && to.cell() == spot.cell()) return false;
        // smoke between it and the threat first, one of its squad at a time; it is off at once, the arm going over on the way
        boolean smoked = smoke(bot, level, t, tick);
        go(bot, level, to, all);
        backTo = to.cell();
        fallBacks++;
        if (!smoked) AiVoice.say(level, bot, AiVoiceBase.Line.FALLING_BACK, tick);
        event(bot, tick, smoked ? "shaken: smoke, falls back" : "shaken: falls back");
        why = Why.FALL_BACK;
        return true;
    }

    /** breaking contact (C5): its smoke at the foe in sight (as on a fall back), then on by its order */
    private boolean breakContact(AiBot bot, ServerLevel level, TargetMemory.Contact c, long tick) {
        if (c.state == TargetMemory.State.VISIBLE) smoke(bot, level, new Vec3(c.x, c.y, c.z), tick);
        return ordered(bot, level, tick);
    }

    private static final AiSmokeBase.Staff<AiBot, AiSoldier, Vec3> SMOKE_STAFF = new AiSmokeBase.Staff<>() {
        @Override public boolean on() { return AiSmoke.on; }
        @Override public boolean ready() { return AiSmoke.ready(); }
        @Override public boolean enabled() { return acup.gunfeel.smoke.SmokeClouds.enabled(); }
        @Override public boolean swims(AiBot bot) { return AiWater.swims(bot.mob); }
        @Override public boolean noSmoke(int why) { return AiSoldier.noSmoke(why); }
        @Override public long lastSmoke(AiSoldier s) { return s.lastSmoke; }
        @Override public void lastSmoke(AiSoldier s, long tick) { s.lastSmoke = tick; }
        @Override public long throwUntil(AiSoldier s) { return s.throwUntil; }
        @Override public void throwUntil(AiSoldier s, long tick) { s.throwUntil = tick; }
        @Override public int throwTicks() { return THROW_TICKS; }
        @Override public java.util.@Nullable Collection<AiBot> squad(AiBot bot) {
            AiSquads.Squad s = AiSquads.of(bot);
            return s == null ? null : s.bots;
        }
        @Override public @Nullable AiSoldier soldier(AiBot bot) { return bot.brain instanceof AiSoldier os ? os : null; }
        @Override public boolean mayPlan(Object level, long tick) { return AiGrenades.mayPlan((ServerLevel) level, tick); }
        @Override public @Nullable Object plan(Object level, AiBot bot, Vec3 at) { return AiGrenades.plan((ServerLevel) level, bot.mob, at, true, 0); }
        @Override public @Nullable Object plan(Object level, AiBot bot, Vec3 at, double force) { return AiGrenades.plan((ServerLevel) level, bot.mob, at, true, 0, force); }
        @Override public void toss(Object level, AiBot bot, Object th) { AiSmoke.toss((ServerLevel) level, bot.mob, (AiGrenades.Throw) th); }
        @Override public void toss(Object level, AiBot bot, Object th, double force) { AiSmoke.toss((ServerLevel) level, bot.mob, (AiGrenades.Throw) th, force); }
        @Override public double force(double far) { return AiSmoke.force(far); }
        @Override public void keepSmokes(AiBot bot) { AiAdapter.keepSmokes(bot); }
        @Override public void smoked(AiSoldier s) { s.smoked++; }
        @Override public boolean reloading(AiBot bot) { return bot.gunner.reloading(); }
        @Override public void ceaseFire(AiBot bot) { bot.gunner.fire(false); }
        @Override public void say(Object level, AiBot bot, long tick) { AiVoice.say((ServerLevel) level, bot, AiVoiceBase.Line.SMOKE_OUT, tick); }
        @Override public void event(AiSoldier s, AiBot bot, long tick, String text) { s.event(bot, tick, text); }
        @Override public Vec3 vector(double x, double y, double z) { return new Vec3(x, y, z); }
        @Override public double x(Vec3 v) { return v.x; }
        @Override public double z(Vec3 v) { return v.z; }
    };

    /**
     * A smoke grenade half the way to the threat (AiSmoke), as it falls back: one left, the threat not too near, none by
     * it or its squad a while, the throw bursting within AiGrenades.LAND of the place. Whether it threw.
     */
    private boolean smoke(AiBot bot, ServerLevel level, Vec3 threat, long tick) {
        return AiSmokeBase.smoke(SMOKE_STAFF, this, bot, level, threat, tick);
    }

    /**
     * A smoke grenade onto the far bank of a river its squad crosses (AiCrossing): thrown as hard as the way there needs,
     * if one is left and it may throw now. Whether it threw.
     */
    boolean smokeOver(AiBot bot, ServerLevel level, Vec3 at, long tick) {
        return AiSmokeBase.smokeOver(SMOKE_STAFF, this, bot, level, at, tick);
    }

    /**
     * On its way in its squad's crossing (AiCrossing): to the cell, nothing else; a foe in sight and it not swimming,
     * it fires as it goes; else it looks where it is told.
     */
    void crossing(AiBot bot, long cell, double speed, @Nullable Vec3 look, long tick, String what) {
        moveFiring(bot, cell, speed, look, tick, what, Why.CROSS);
    }

    /** the same for another errand of its side's (why: what it is): AiCrossing's scout, AiBunker's thrower */
    void moveFiring(AiBot bot, long cell, double speed, @Nullable Vec3 look, long tick, String what, Why why) {
        moveFiring(bot, cell, speed, look, tick, what, why, 0.6);
    }

    /** the same, there within this far of the cell's middle (blocks) */
    void moveFiring(AiBot bot, long cell, double speed, @Nullable Vec3 look, long tick, String what, Why why, double near) {
        if (spot != null) drop(bot);
        if (bot.mover.failed() && bot.mover.goalIs(cell)) bot.mover.stop();
        if (!bot.mover.goalIs(cell)) {
            bot.mover.costs(PathSearch.Cost.NONE);
            bot.mover.goTo(cell, near, speed);
            event(bot, tick, what);
        }
        mode(bot.mover.arrived() ? Mode.COVER : Mode.TO_COVER, tick);
        this.why = why;
        TargetMemory.Contact c = bot.memory.focus(bot.mob.getX(), bot.mob.getZ());
        if (c != null && c.state == TargetMemory.State.VISIBLE && !AiWater.swims(bot.mob)) {
            Vec3 at = new Vec3(c.x, c.y + 1.1, c.z);
            watch = at;
            bot.gunner.aim(at);
            // its wave beside it at the edge, before it in the water: none of them in the cone (AiSoldier.COVER_CONE)
            bot.gunner.fire(!(bot.mob.level() instanceof ServerLevel level) || !AiBots.friendInLine(level, bot.mob, AiLean.eye(bot.mob), at, COVER_CONE));
        } else {
            bot.gunner.fire(false);
            if (look != null) {
                watch = look;
                bot.gunner.aim(look);
            }
        }
    }

    /**
     * the cover's fire in its squad's crossing (AiCrossing): where it stands, at the place, a burst of BURST ticks every
     * BURST_EVERY; none while lifted (its own at the place)
     */
    void coverFire(AiBot bot, Vec3 at, long tick, boolean lifted) {
        // its own swimming across the line to the foe: at a burst's start the aim goes aside along the far bank, a few
        // blocks, till the line is clear (fire on the ground about it, not through them)
        if ((tick + bot.mob.getId()) % COVER_EVERY == 0 && bot.mob.level() instanceof ServerLevel level) {
            coverAside = 0;
            Vec3 eye = AiLean.eye(bot.mob);
            double dx = at.x - eye.x, dz = at.z - eye.z, d = Math.hypot(dx, dz);
            if (d > 1e-3)
                for (double k : COVER_ASIDE) {
                    if (!AiBots.friendInLine(level, bot.mob, eye, at.add(-dz / d * k, 0, dx / d * k), COVER_CONE)) {
                        coverAside = k;
                        break;
                    }
                }
            coverDx = d > 1e-3 ? -dz / d : 0;
            coverDz = d > 1e-3 ? dx / d : 0;
        }
        at = at.add(coverDx * coverAside, 0, coverDz * coverAside);
        watch = at;
        bot.gunner.aim(at);
        why = Why.CROSS;
        AiGunner g = bot.gunner;
        if (g.loaded() == 0 && g.ammo.any()) {
            g.fire(false);
            g.reload();
            return;
        }
        // its own gone in at the place: the fire lifted, the gun kept on it
        // and each shot: none of its own in a cone wider than a shot's (a rifle's spread over those at the water's edge,
        // over those swimming low)
        g.fire(!lifted && (tick + bot.mob.getId()) % COVER_EVERY < COVER_BURST && bot.mob.level() instanceof ServerLevel level
                && !AiBots.friendInLine(level, bot.mob, AiLean.eye(bot.mob), at, COVER_CONE));
    }

    private static boolean noSmoke(int why) {
        AiSmoke.skipped[why]++;
        return false;
    }

    // ------------------------------------------------------------------ in a squad

    /**
     * Its squad's flanker, a target out of sight: once a loss, while one of the rest covers it, to cover that hides it
     * from the place the target went out of sight and looks out on it from 45 degrees or more off the line from there
     * to the squad (the side the target does not watch). There it looks out soon (coverCycle), and the fight goes on
     * from there. Whether it went.
     */
    private boolean flank(AiBot bot, ServerLevel level, TargetMemory.Contact c, long tick) {
        // holding back (AiConfidence): no way round the side
        if (c.lostTick == flankLost || tick < nextFlank || !AiSquads.flanks(bot, c.id) || bot.prone.lying() || mode == Mode.SEARCH
                || mode == Mode.TO_COVER && !bot.mover.arrived() || bot.confidence.holdsBack(tick))
            return false;
        Vec3 middle = AiSquads.middle(bot);
        if (middle == null || !AiSquads.mayMove(bot)) return false;
        if (c.lostTick != triedLost) {
            triedLost = c.lostTick;
            tried = 0;
        }
        if (tried >= FLANK_TRIES) return false;
        tried++;
        nextFlank = tick + FLANK_AGAIN;
        flankTries++;
        List<Vec3> from = List.of(new Vec3(c.lostX, c.lostY + 1.5, c.lostZ));
        CoverQuery.Spot to = query(bot, level, TacticalMap.of(level), from, true, true, middle);
        if (to == null || spot != null && to.cell() == spot.cell()) return false;
        flankLost = c.lostTick;
        go(bot, level, to, from);
        quickLook = true;
        // a look out from there, and only then a hunt
        blindLost = Long.MIN_VALUE;
        flanks++;
        why = Why.FLANK;
        AiVoice.say(level, bot, AiVoiceBase.Line.FLANKING, tick);
        event(bot, tick, "its squad's flanker: round the side");
        return true;
    }

    /**
     * One of its squad on the move, a target out of sight a moment ago: from its cover, a burst every few seconds at
     * the bunker's slit they went behind (AiBunker), else at the way out it watches (wayOut, not null; the first burst
     * waits till it is chosen), else at the place they went out of sight; out at a peek it sees that from if it has one,
     * or up over low cover, and back in. The base of fire fires at the slit or where they went, a long burst, reloads less, and steps out
     * beside its cover where that is in the way. The target there keeps its head down, or shows it.
     */
    void suppress(AiBot bot, TargetMemory.Contact c, long tick, @Nullable Vec3 wayOut) {
        CoverQuery.Spot s = spot;
        // gone behind a bunker's slit it sees: at the slit (AiBunker); one watching a way out: at that
        Vec3 slit = bot.mob.level() instanceof ServerLevel sl ? AiBunker.slitFor(sl, bot, c, tick) : null;
        Vec3 lost = slit != null ? slit : wayOut != null ? wayOut : new Vec3(c.lostX, c.lostY + 1.1, c.lostZ);
        watch = lost;
        AiGunner g = bot.gunner;
        g.aim(lost);
        boolean low = s.peek() == s.cell() || !s.hasPeek();
        boolean base = AiSquads.base(bot);
        why = Why.SUPPRESS;
        if (!suppressing) {
            g.fire(false);
            if (mode == Mode.PEEK || mode == Mode.HOLD) mode(Mode.COVER, tick);
            if (!bot.mover.goalIs(s.cell())) bot.mover.goTo(s.cell(), 0.35, WALK);
            // the base of fire fires its magazine down: it reloads when a burst's worth is not left
            boolean reload = g.loaded() >= 0 && g.loaded() < (base ? Math.min(BASE_LEFT, Math.max(1, g.capacity() / 3)) : Math.max(1, g.capacity() / 3))
                    && g.ammo.any();
            if (reload) g.reload();
            crouch = low && bot.mover.arrived();
            // its way out still to be chosen (ExitSpots.mayPick put it off): the burst waits for it, not begun where they went
            // (the base of fire fires where they went, one at a bunker's slit fires at that: no way out for them)
            if (bot.mover.arrived() && !reload && !g.reloading() && g.loaded() != 0 && tick >= nextSuppress && (base || slit != null || !exitPending())) {
                suppressing = true;
                suppressSince = tick;
                // its one burst: a rifleman's usual one, the base of fire's a long one
                burstUntil = base ? tick + BASE_BURST_MIN + bot.mob.getRandom().nextInt(BASE_BURST_MAX - BASE_BURST_MIN) : 0;
                if (base) bursts++;
                suppressions++;
                if (!low) {
                    // a burst for others is no look out of its own: not counted toward other cover (choosePeek)
                    int here = peeksHere, ofCover = coverPeeks, run = longestPeekRun;
                    long last = lastPeek;
                    peekOut(bot, lost);
                    peeksHere = here;
                    coverPeeks = ofCover;
                    longestPeekRun = run;
                    lastPeek = last;
                    mode(Mode.PEEK, tick);
                    peekSince = tick;
                } else if (base && steppedFrom == s.cell() && bot.mob.level() instanceof ServerLevel level) sidestep(bot, level, lost);
                event(bot, tick, "one of its squad on the move: a burst where they went");
            }
            return;
        }
        // out, or up over low cover: one burst at the place, then back in
        boolean there = bot.mover.arrived();
        g.fire(there && bot.prone.upright(tick) && burst(bot, tick, false));
        // its own cover in the way of the burst (high, with no place beside it to fire from): the base of fire steps out
        // beside it, and from then on at once
        if (base && there && g.coverTicks > BASE_BLOCKED && bot.mob.level() instanceof ServerLevel level) {
            g.coverTicks = 0;
            steppedFrom = s.cell();
            burstUntil += BASE_BLOCKED;
            sidestep(bot, level, lost);
            event(bot, tick, "its cover in the way of its burst: a step aside");
        }
        boolean done = there && burstUntil != 0 && tick > burstUntil;
        if (done || tick - suppressSince > PEEK_BLIND + (base ? BASE_BURST_MAX : 40) || g.loaded() == 0) {
            suppressing = false;
            g.fire(false);
            nextSuppress = tick + (base ? BASE_GAP_MIN + bot.mob.getRandom().nextInt(BASE_GAP_MAX - BASE_GAP_MIN)
                    : SUPPRESS_GAP_MIN + bot.mob.getRandom().nextInt(SUPPRESS_GAP_MAX - SUPPRESS_GAP_MIN));
            if (!low || steppedFrom == s.cell()) {
                bot.mover.goTo(s.cell(), 0.35, WALK);
                mode(Mode.COVER, tick);
            }
        }
    }

    // ------------------------------------------------------------------ out of sight

    /** it stays (in cover if it has any) and watches where they were last seen */
    private void hold(AiBot bot, ServerLevel level, TargetMemory.Contact c, long tick) {
        Vec3 lost = new Vec3(c.lostX, c.lostY + 1.1, c.lostZ), look = lookFor(bot, c, tick);
        watch = look;
        bot.gunner.fire(false);
        bot.gunner.aim(look);
        // (and back from beside its cover, where its burst for those on the move took it: suppress)
        if (spot != null && (mode == Mode.PEEK || steppedFrom == spot.cell() && !bot.mover.goalIs(spot.cell()))) bot.mover.goTo(spot.cell(), 0.35, WALK);
        if (spot == null && tick >= nextQuery) {
            nextQuery = tick + QUERY_EVERY * 3;
            takeCover(bot, level, TacticalMap.of(level), List.of(new Vec3(c.lostX, c.lostY + 1.5, c.lostZ)), false);
        }
        mode(Mode.HOLD, tick);
        why = spot != null && !bot.mover.arrived() ? Why.HOLD_RUN : bot.gunner.reloading() ? Why.HOLD_RELOAD : Why.HOLD;
        // no cover to wait in: down on a knee, a smaller mark, where it sees what it watches from there as well
        if (spot == null && kneels(bot, level, look)) {
            crouch = true;
            why = Why.HOLD_KNEEL;
        }
        // pinned down behind low cover while it waits: bursts blind over it where they went, as in coverCycle
        AiGunner g = bot.gunner;
        if (spot != null && bot.mover.arrived() && (spot.peek() == spot.cell() || !spot.hasPeek())
                && !(g.loaded() >= 0 && g.loaded() < Math.max(1, g.capacity() / 3) && g.ammo.any()) && lost.distanceTo(bot.mob.position()) >= BLIND_NEAR
                && blindFire(bot, level, lost, true, tick)) return;
        if (spot != null && bot.mover.arrived() && g.loaded() >= 0 && g.loaded() < g.capacity() && g.ammo.any()) g.reload();
    }

    /** standing still, and down on a knee would not hide the place from it (it sees it from there, or does not standing either) */
    private static boolean kneels(AiBot bot, ServerLevel level, Vec3 look) {
        Mob m = bot.mob;
        if (bot.mover.goal() != Long.MIN_VALUE && !bot.mover.arrived() || AiWater.swims(m) || bot.prone.lying()) return false;
        VoxelRay.Source v = AiBots.voxels(level);
        Vec3 up = m.position().add(0, m.getDimensions(Pose.STANDING).eyeHeight(), 0), down = m.position().add(0, AiPose.CROUCH_SIZE.eyeHeight(), 0);
        boolean seesUp = VoxelRay.clear(v, up.x, up.y, up.z, look.x, look.y, look.z, Voxel.SIGHT);
        return !seesUp || VoxelRay.clear(v, down.x, down.y, down.z, look.x, look.y, look.z, Voxel.SIGHT);
    }

    /**
     * at its place beside the way in till its entry's grenade has burst (Long.MIN_VALUE: where it stands, behind
     * blocks from another's): a foe in sight under fire from there, no step out
     */
    void shelter(AiBot bot, long cell, TargetMemory.@Nullable Contact c, long tick) {
        if (cell == Long.MIN_VALUE) {
            // held where it stands for a moment: its mode and cover kept (a search goes on after the burst)
            if (!bot.mover.idle()) bot.mover.stop();
            why = Why.SHELTER_HOLD;
        } else {
            if (spot != null) drop(bot);
            if (!bot.mover.goalIs(cell)) {
                bot.mover.costs(PathSearch.Cost.NONE);
                bot.mover.goTo(cell, 0.35, RUN);
            }
            mode(bot.mover.arrived() ? Mode.COVER : Mode.TO_COVER, tick);
            why = Why.SHELTER;
        }
        if (c != null && c.state == TargetMemory.State.VISIBLE) {
            Vec3 at = new Vec3(c.x, c.y + 1.1, c.z);
            watch = at;
            bot.gunner.aim(at);
            bot.gunner.fire(true);
        } else bot.gunner.fire(false);
    }

    /** whether this one goes through a building a foe fell in, the foe this one (AiClearing's and AiSquads' counts) */
    static boolean fights(AiBot b, int target) {
        return b.fought != null && b.fought.id == target && b.brain instanceof AiSoldier o && o.why == Why.FOUGHT;
    }

    /**
     * Knows of no one, a foe its squad knew of fell in a building (AiBot.fought): the room it fell in by the room drill
     * (AiEntry: beside the way in, a grenade in where that is safe, in together), then the building's rooms
     * (AiClearing), that building's only; false when that is over (all checked, too long ago) or there is none, and
     * for this tick while the sweep has nothing for it (the rooms left have their two): the place kept.
     */
    private boolean fought(AiBot bot, ServerLevel level, long tick) {
        TargetMemory.Contact c = bot.fought;
        if (c == null) return false;
        // too long ago, or its side's commander gave it a new order since the foe fell (one it had before, it was
        // fighting under: the building gone through first)
        if (tick - c.lostTick > FOUGHT_MAX || AiCommander.has(bot, tick) && AiCommander.givenSince(bot.order, c.lostTick)) {
            bot.fought = null;
            return false;
        }
        Vec3 door = AiEntry.on() ? AiEntry.step(this, bot, level, c, tick) : null;
        long room = door == null && AiClearing.on() ? AiClearing.step(bot, level, c, bot.clearedFor(c), tick) : AiClearing.NONE;
        if (door == null && room == AiClearing.NONE) {
            // over for good with the sweep over (no building, every room checked), or nothing for it this long (the
            // rooms left out of its reach); with no sweep to go by, a moment for the entry's plan, then over
            if (idleOf != c) {
                idleOf = c;
                idleSince = tick;
            }
            if (AiClearing.on() ? AiClearing.over(bot, level, c) || tick - idleSince > FOUGHT_IDLE : tick - c.lostTick > FOUGHT_SETTLE) bot.fought = null;
            return false;
        }
        idleOf = null;
        if (mode != Mode.SEARCH) {
            drop(bot);
            bot.mover.stop();
            searchCell = Long.MIN_VALUE;
        }
        mode(Mode.SEARCH, tick);
        why = Why.FOUGHT;
        bot.gunner.fire(false);
        if (door != null) {
            searchCell = Long.MIN_VALUE;
            watch = door;
            bot.gunner.aim(door);
            return true;
        }
        if (!yields(bot, level, room, tick) && !bot.mover.goalIs(room)) {
            searchSpots++;
            bot.mover.costs(PathSearch.Cost.NONE);
            bot.mover.goTo(room, 0.6, WALK);
        }
        searchCell = room;
        Vec3 way = AiClearing.door(bot, level, c);
        watch = way != null ? way : new Vec3(BlockPos.getX(room) + 0.5, BlockPos.getY(room) + 1.1, BlockPos.getZ(room) + 0.5);
        bot.gunner.aim(watch);
        return true;
    }

    /**
     * Two of a side on their way through one doorway to the rooms beyond (AiClearing's cells, changing as more is seen
     * through it, so the way is made again and never fails) stand pushing at each other before it for good: the one of
     * the two with the greater id steps back off the way a moment, the other goes through. True while it steps back.
     */
    private boolean yields(AiBot bot, ServerLevel level, long room, long tick) {
        Mob m = bot.mob;
        // (not on a sweep's way the tick before: where it stood then, and a step back begun then, tell nothing now)
        if (yieldsAt == Long.MIN_VALUE || tick - yieldsAt > 1) {
            stuckX = Double.NaN;
            yieldUntil = Long.MIN_VALUE;
        }
        yieldsAt = tick;
        if (tick < yieldUntil) {
            if (!bot.mover.goalIs(yieldCell)) {
                bot.mover.costs(PathSearch.Cost.NONE);
                bot.mover.goTo(yieldCell, 0.5, WALK);
            }
            return true;
        }
        double dx = m.getX() - stuckX, dz = m.getZ() - stuckZ;
        if (Double.isNaN(stuckX) || dx * dx + dz * dz > 0.25 || tick - stuckSince > SWEEP_STUCK * 4L) {
            stuckX = m.getX();
            stuckZ = m.getZ();
            stuckSince = tick;
            return false;
        }
        if (tick - stuckSince < SWEEP_STUCK || bot.mover.arrived()) return false;
        AiBot by = null;
        for (AiBot o : AiBots.bots(level))
            if (o != bot && o.mob.isAlive() && o.mob.getId() < m.getId() && AiTeams.own(m, o.mob)
                    && Math.abs(o.mob.getX() - m.getX()) < 1.2 && Math.abs(o.mob.getZ() - m.getZ()) < 1.2 && Math.abs(o.mob.getY() - m.getY()) < 1) {
                by = o;
                break;
            }
        if (by == null) return false;
        // back from the room's cell it went to, away from it
        double gx = BlockPos.getX(room) + 0.5 - m.getX(), gz = BlockPos.getZ(room) + 0.5 - m.getZ(), len = Math.sqrt(gx * gx + gz * gz);
        if (len < 1e-6) return false;
        yieldCell = BlockPos.asLong(net.minecraft.util.Mth.floor(m.getX() - gx / len * SWEEP_BACK), net.minecraft.util.Mth.floor(m.getY() + 0.2), net.minecraft.util.Mth.floor(m.getZ() - gz / len * SWEEP_BACK));
        yieldUntil = tick + SWEEP_YIELD;
        stuckSince = tick;
        sweepYields++;
        bot.mover.costs(PathSearch.Cost.NONE);
        bot.mover.goTo(yieldCell, 0.5, WALK);
        return true;
    }

    /** slowly through the cells round where they were lost that it cannot see, nearest first */
    private void search(AiBot bot, ServerLevel level, TargetMemory.Contact c, long tick) {
        // (before the search's own start, which stops its legs: the way down keeps them going)
        // lost under the ground down a shaft: to its hatch, a grenade down, down one at a time (AiHatch)
        Vec3 shaft = AiHatch.on() ? AiHatch.step(this, bot, level, c, tick) : null;
        if (shaft != null) {
            searchCell = Long.MIN_VALUE;
            watch = shaft;
            bot.gunner.aim(shaft);
            return;
        }
        if (mode != Mode.SEARCH) {
            drop(bot);
            bot.mover.stop();
            searchCell = Long.MIN_VALUE;
            why = Why.SEARCH;
        }
        mode(Mode.SEARCH, tick);
        bot.gunner.fire(false);
        // lost up a shaft over it: up it to its way out first, the search from there (the place is out of reach of
        // the search from its foot: no cell near it was in the map, and none in sight)
        // (looked for every WAY_UP_EVERY ticks: ladders a few blocks round, each up to its top)
        if (tick >= wayUpNext) {
            wayUpNext = tick + WAY_UP_EVERY;
            wayUp = AiHatch.on() ? AiHatch.wayUp(level, bot, c) : Long.MIN_VALUE;
        }
        long up = wayUp;
        // its walk to it failed WayUpTries.TRIES times on this loss: the way up given up, its search from the foot
        if (!wayUpTries.tried(c.id, c.lostTick)) up = Long.MIN_VALUE;
        if (up != Long.MIN_VALUE) {
            // (no way to it found: a while, and again)
            if (wayUpTries.step(tick, bot.mover.goalIs(up), bot.mover.failed(), bot.mob.onClimbable(), bot.mob.getY())) {
                if (bot.mover.goalIs(up)) bot.mover.stop();
                bot.mover.costs(PathSearch.Cost.NONE);
                bot.mover.goTo(up, 0.35, WALK);
            }
            if (wayUpTries.missed) AiHatch.wayUpFailed(bot, level, up, wayUpTries.misses());
            searchCell = Long.MIN_VALUE;
            why = Why.SEARCH;
            watch = new Vec3(BlockPos.getX(up) + 0.5, BlockPos.getY(up) + 1.1, BlockPos.getZ(up) + 0.5);
            bot.gunner.aim(watch);
            return;
        }
        // lost in a room: beside the way in first, a grenade in, and in together (AiEntry)
        Vec3 door = AiEntry.on() ? AiEntry.step(this, bot, level, c, tick) : null;
        // a foe that shot one of its side down a moment ago, near and where it can see: its gun on where the shot came from
        Vec3 shooter = toldAim(bot, level, c, tick);
        if (door != null) {
            searchCell = Long.MIN_VALUE;
            watch = shooter != null ? shooter : door;
            bot.gunner.aim(watch);
            return;
        }
        var cleared = bot.clearedFor(c);
        // lost in a building: room after room, two to a room, a room checked not gone into again (AiClearing)
        long room = AiClearing.on() ? AiClearing.step(bot, level, c, cleared, tick) : AiClearing.NONE;
        if (room != AiClearing.NONE && shooter != null) {
            if (!yields(bot, level, room, tick) && !bot.mover.goalIs(room)) {
                searchSpots++;
                bot.mover.costs(PathSearch.Cost.NONE);
                bot.mover.goTo(room, 0.6, WALK);
            }
            searchCell = room;
            why = Why.SEARCH;
            watch = shooter;
            bot.gunner.aim(watch);
            return;
        }
        if (room != AiClearing.NONE) {
            if (!yields(bot, level, room, tick) && !bot.mover.goalIs(room)) {
                searchSpots++;
                bot.mover.costs(PathSearch.Cost.NONE);
                bot.mover.goTo(room, 0.6, WALK);
            }
            searchCell = room;
            why = Why.SEARCH;
            Vec3 way = AiClearing.door(bot, level, c);
            watch = way != null ? way : new Vec3(BlockPos.getX(room) + 0.5, BlockPos.getY(room) + 1.1, BlockPos.getZ(room) + 0.5);
            bot.gunner.aim(watch);
            return;
        }
        boolean reached = searchCell != Long.MIN_VALUE && (bot.mover.arrived() || bot.mover.failed());
        if (reached) {
            cleared.add(searchCell);
            searchCell = Long.MIN_VALUE;
        }
        if (searchCell == Long.MIN_VALUE && tick >= nextSearchPick) {
            nextSearchPick = tick + 10;
            double r = bot.memory.searchRadius(c, tick);
            long[] spots = SearchSpots.pick(TacticalMap.of(level), AiBots.voxels(level), Vecs.of(bot.mob.getEyePosition()), c.lostX, c.lostY, c.lostZ, c.vx, c.vz, r, 1,
                    cleared, GameRandoms.of(bot.mob.getRandom()), 24);
            if (spots.length > 0) {
                searchCell = spots[0];
                searchSpots++;
                bot.mover.costs(PathSearch.Cost.NONE);
                bot.mover.goTo(searchCell, 0.6, CREEP);
                why = Why.SEARCH;
            } else why = Why.SEARCH_NONE;
        }
        if (shooter != null) {
            watch = shooter;
            bot.gunner.aim(shooter);
        } else if (searchCell != Long.MIN_VALUE) {
            Vec3 at = new Vec3(BlockPos.getX(searchCell) + 0.5, BlockPos.getY(searchCell) + 1.1, BlockPos.getZ(searchCell) + 0.5);
            watch = at;
            bot.gunner.aim(at);
        } else {
            watch = new Vec3(c.lostX, c.lostY + 1.1, c.lostZ);
            bot.gunner.aim(watch);
        }
    }

    /**
     * Where to hold its gun while it goes after a foe that shot one of its side down lately, near it and in its sight
     * (where the shot was heard from, at chest height): it is looked at as it is come on, not the room's cells. Else null.
     */
    private static @Nullable Vec3 toldAim(AiBot bot, ServerLevel level, TargetMemory.Contact c, long tick) {
        if (c.mateDown == Long.MIN_VALUE || tick - c.mateDown > TOLD_AIM) return null;
        Vec3 at = new Vec3(c.lostX, c.lostY + 1.1, c.lostZ), eye = bot.mob.getEyePosition();
        if (eye.distanceToSqr(at) > TOLD_NEAR * TOLD_NEAR) return null;
        var hit = level.clip(new net.minecraft.world.level.ClipContext(eye, at, net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE, bot.mob));
        return hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS ? at : null;
    }

    // ------------------------------------------------------------------ heard only, nothing

    private void alert(AiBot bot, ServerLevel level, TargetMemory.Noise n, long tick) {
        Vec3 at = new Vec3(n.x, n.y + 1.1, n.z);
        watch = at;
        bot.gunner.fire(false);
        bot.gunner.aim(at);
        if (n.tick == checkNoise) {
            investigate(bot, level, n, at, tick);
            return;
        }
        boolean took = false;
        if ((n.loud || n.hurt) && spot == null && tick >= nextQuery) {
            nextQuery = tick + QUERY_EVERY * 2;
            took = takeCover(bot, level, TacticalMap.of(level), List.of(new Vec3(n.x, n.y + 1.5, n.z)), true);
        }
        // in high cover from it: it does not hide for good, it looks out the way it came from now and then
        if (!took && spot != null && spot.hasPeek() && spot.peek() != spot.cell() && (mode != Mode.TO_COVER || bot.mover.arrived())) {
            lookOut(bot, tick);
            return;
        }
        if (mode != Mode.TO_COVER || bot.mover.arrived()) mode(Mode.ALERT, tick);
        // on its way to cover still: the reason it went stays
        if (took) why = n.hurt ? Why.HIT_COVER : Why.NOISE_COVER;
        else if (mode == Mode.ALERT) why = n.hurt ? Why.ALERT_HIT : n.loud ? Why.ALERT_LOUD : Why.ALERT_SOUND;
    }

    /**
     * Heard only, in high cover from it: it hides a while, then looks out from its peek the way the noise came from,
     * gets back in and looks again every few seconds, till it sees someone ({@link #combat} goes on from there, out
     * at its peek or in) or forgets the noise.
     */
    private void lookOut(AiBot bot, long tick) {
        CoverQuery.Spot s = spot;
        if (mode != Mode.COVER && mode != Mode.PEEK) {
            mode(Mode.COVER, tick);
            hideUntil = tick + HIDE_MIN + bot.mob.getRandom().nextInt(HIDE_MAX - HIDE_MIN);
        }
        if (mode == Mode.COVER) {
            why = Why.ALERT_HIDE;
            if (!bot.mover.goalIs(s.cell())) bot.mover.goTo(s.cell(), 0.35, WALK);
            AiGunner g = bot.gunner;
            boolean reload = g.loaded() >= 0 && g.loaded() < g.capacity() && g.ammo.any();
            if (reload) g.reload();
            if (bot.mover.arrived() && !reload && !g.reloading() && AiChoice.ask(bot, Ask.LOOK_NOISE, tick >= hideUntil && tick >= lookAgain, tick)) {
                peekOut(bot, watch != null ? watch : AiLean.eye(bot.mob).add(bot.mob.getLookAngle().scale(16)));
                mode(Mode.PEEK, tick);
                peekSince = tick;
                peekThere = 0;
                burstUntil = 0;
            }
        }
        if (mode == Mode.PEEK) {
            why = Why.ALERT_PEEK;
            boolean there = bot.mover.arrived();
            if (there && peekThere == 0) peekThere = tick;
            if (there && tick - peekThere > PEEK_BLIND || tick - peekSince > PEEK_BLIND + 60) {
                TargetMemory.Noise n = bot.memory.noise();
                // a lean saw nothing: the eye was a quarter block out, and the noise, heard blocks off where it was,
                // may be round the corner still (the end of a wall). It steps out to the peek, its whole eye past the
                // edge, before it gives the look up
                if (n != null && leanSide != 0 && steppedFor != n.tick && peekPick != Long.MIN_VALUE) {
                    steppedFor = n.tick;
                    leanSide = 0;
                    bot.mover.goTo(peekPick, PEEK_AT, WALK);
                    peekSince = tick;
                    peekThere = 0;
                    event(bot, tick, "leaned out, nothing: steps out to look");
                    return;
                }
                // one look a noise: nothing seen, it goes to see where it came from, carefully (a new noise is
                // looked at in turn)
                if (n != null) {
                    checkNoise = n.tick;
                    drop(bot);
                    // the way to its peek, failed or not, is no way to the noise
                    bot.mover.stop();
                    mode(Mode.ALERT, tick);
                    event(bot, tick, "looked out, nothing: goes to see where the noise came from");
                } else {
                    bot.mover.goTo(s.cell(), 0.35, WALK);
                    mode(Mode.COVER, tick);
                }
                hideUntil = tick + HIDE_MIN;
                lookAgain = tick + LOOK_AGAIN_MIN + bot.mob.getRandom().nextInt(LOOK_AGAIN_MAX - LOOK_AGAIN_MIN);
            }
        }
    }

    /** it looked out for a noise and saw nothing: it creeps to where the noise came from, gun up, and there forgets it */
    private void investigate(AiBot bot, ServerLevel level, TargetMemory.Noise n, Vec3 at, long tick) {
        mode(Mode.ALERT, tick);
        why = Why.INVESTIGATE;
        double d = Math.hypot(n.x - bot.mob.getX(), n.z - bot.mob.getZ());
        if (d < CHECKED || bot.mover.failed() || tick - n.tick > CHECK_FOR) {
            bot.memory.quiet();
            checkNoise = Long.MIN_VALUE;
            bot.mover.stop();
            return;
        }
        if (bot.mover.goal() == Long.MIN_VALUE || bot.mover.arrived()) {
            long cell = PathSearch.ground(TacticalMap.of(level), n.x, n.y, n.z, bot.mob.getY());
            if (cell == Long.MIN_VALUE) {
                bot.memory.quiet();
                checkNoise = Long.MIN_VALUE;
                return;
            }
            bot.mover.costs(PathSearch.Cost.NONE);
            bot.mover.goTo(cell, 1.5, CREEP);
        }
    }

    /** to an area its side's commander sent its squad to, and through it (AiCommander); false: no order */
    private boolean ordered(AiBot bot, ServerLevel level, long tick) {
        if (!AiCommander.has(bot, tick)) return false;
        if (mode != Mode.IDLE || why != Why.ORDER) {
            bot.gunner.aim(null);
            drop(bot);
            bot.mover.stop();
            watch = null;
        }
        if (!AiCommander.step(bot, level, tick)) return false;
        mode(Mode.IDLE, tick);
        why = Why.ORDER;
        orderedNow = true;
        return true;
    }

    /** short of the way up a shaft, its walk to it failed (WayUpTries): no hunter of its side (AiSquads) */
    boolean wayUpStuck() {
        return wayUpTries.stuck();
    }

    /**
     * On a ladder with nothing to do (an order or a search over while it climbed, a drill not its own): on the way it
     * went to the ladder's end, off it (left on a rung it hung there, halfway up or down a long shaft, for good). On
     * its feet at a shaft's foot, the rungs over its head: a step aside off the column (it stood there, the next of its
     * own hung on the ladder over it). Whether it goes so
     */
    private boolean offLadderIdle(AiBot bot, long tick) {
        Mob m = bot.mob;
        // (a shaft's rungs over it, two at least: not a vine or a ladder on a wall it stands by)
        boolean foot = m.onGround() && m.level().getBlockState(m.blockPosition().above()).is(net.minecraft.tags.BlockTags.CLIMBABLE)
                && m.level().getBlockState(m.blockPosition().above(2)).is(net.minecraft.tags.BlockTags.CLIMBABLE);
        if (!m.onClimbable() || m.onGround() && !foot) return false;
        if (mode == Mode.IDLE && why == Why.OFF_LADDER && bot.mover.goal() != Long.MIN_VALUE && !bot.mover.failed() && !bot.mover.noWay()) return true;
        if (tick < offLadderNext) return false;
        // an end a step or two off first (at the foot pushed up a rung by its own: not back up the whole shaft), else on
        // the way it went
        long off = AiHatch.offLadder((ServerLevel) m.level(), m, foot ? -1 : 0, OFF_LADDER_NEAR);
        if (off == Long.MIN_VALUE && !foot) off = AiHatch.offLadder((ServerLevel) m.level(), m, climbWay, OFF_LADDER_REACH);
        // (none beside a shaft's floor walled in: its own cell is no way off, it stood there sent to it for good)
        if (foot && off == m.blockPosition().asLong()) off = Long.MIN_VALUE;
        if (off == Long.MIN_VALUE) {
            offLadderNext = tick + OFF_LADDER_AGAIN;
            return false;
        }
        if (mode != Mode.IDLE || why != Why.OFF_LADDER) {
            bot.gunner.fire(false);
            bot.gunner.aim(null);
            drop(bot);
            watch = null;
        }
        mode(Mode.IDLE, tick);
        why = Why.OFF_LADDER;
        bot.mover.costs(PathSearch.Cost.NONE);
        bot.mover.goTo(off, 0.35, WALK);
        offLadderNext = tick + OFF_LADDER_AGAIN;
        return true;
    }

    void idle(AiBot bot, long tick) {
        if (offLadderIdle(bot, tick)) return;
        // after anything but standing or a sentry's look round (an answer to a contact fires with no move out of IDLE: its
        // target shot dead and forgotten, the trigger was left down at that place for the rest of the fight)
        if (mode != Mode.IDLE || why != Why.IDLE && why != Why.SENTRY) {
            bot.gunner.fire(false);
            bot.gunner.aim(null);
            drop(bot);
            bot.mover.stop();
            watch = null;
        }
        mode(Mode.IDLE, tick);
        why = sentry(bot, tick) ? Why.SENTRY : Why.IDLE;
    }

    /** whether it looks round now (not while it walks, lies, swims or has a look set by something else) */
    private boolean sentry(AiBot bot, long tick) {
        Mob m = bot.mob;
        boolean fresh = tick - sentryLast > 1;
        sentryLast = tick;
        // new to idle, or its head turned by something else since (put to face somewhere, knocked round): the way it
        // faces now is the way it watches, and it holds it SENTRY_AFTER ticks first
        if (fresh || Math.abs(net.minecraft.util.Mth.wrapDegrees(m.getYHeadRot() - sentryYaw)) > SENTRY_TURNED) {
            sentryBase = sentryYaw = sentryTo = net.minecraft.util.Mth.wrapDegrees(m.getYHeadRot());
            sentryRest = sentryFrom = tick + SENTRY_AFTER;
        }
        if (bot.mover.goal() != Long.MIN_VALUE && !bot.mover.arrived() || bot.prone.lying() || AiWater.swims(m)
                || bot.gunner.aimPoint() != null) {
            // its base and the yaw it turns from follow the head while something else turns it
            sentryBase = sentryYaw = sentryTo = net.minecraft.util.Mth.wrapDegrees(m.getYHeadRot());
            return false;
        }
        // something in the corner of its eye: it turns to it (the way it faces from now on), not on round away from it
        TargetMemory.Contact glimpse = null;
        for (TargetMemory.Contact c : bot.memory.contacts())
            if (c.state == TargetMemory.State.GLIMPSED) {
                glimpse = c;
                break;
            }
        if (glimpse != null) {
            float to = sentryYaw + net.minecraft.util.Mth.wrapDegrees(
                    (float) Math.toDegrees(Math.atan2(glimpse.glimpseZ - m.getZ(), glimpse.glimpseX - m.getX())) - 90F - sentryYaw);
            float d = to - sentryYaw;
            sentryYaw += Math.abs(d) <= SENTRY_GLIMPSE_TURN ? d : Math.signum(d) * SENTRY_GLIMPSE_TURN;
            sentryBase = sentryTo = sentryYaw;
            sentryRest = Math.max(sentryRest, tick + SENTRY_REST_MIN);
        } else if (tick >= sentryRest) {
            // the yaws kept unwrapped, within SENTRY_ARC of the base: the turn goes the way in front, not through its back
            float d = sentryTo - sentryYaw;
            if (Math.abs(d) <= SENTRY_TURN) {
                sentryYaw = sentryTo;
                sentryRest = tick + SENTRY_REST_MIN + m.getRandom().nextInt(SENTRY_REST_MAX - SENTRY_REST_MIN);
                // the other side of the way it faced
                float side = sentryYaw > sentryBase ? -1F : 1F;
                sentryTo = sentryBase + side * (SENTRY_NEAR + m.getRandom().nextFloat() * (SENTRY_ARC - SENTRY_NEAR));
            } else sentryYaw += Math.signum(d) * SENTRY_TURN;
        }
        // its look held there each tick (with none set the head turns back to its body)
        Vec3 eye = m.getEyePosition(), at = eye.add(Vec3.directionFromRotation(0F, sentryYaw).scale(16));
        m.getLookControl().setLookAt(at.x, at.y, at.z, SENTRY_TURN * 4, 10F);
        return tick >= sentryFrom;
    }

    /** for the debug view: what it does, whom it knows of and how, what it decided and why (AiThoughts), a line each */
    public String describe(AiBot bot) {
        return AiThoughts.describe(this, bot);
    }

    private static final acup.gunfeel.host.BodyControl CONTROL = acup.gunfeel.CoreServices.load(acup.gunfeel.host.BodyControl.class, acup.gunfeel.host.BodyControl.MISSING);

    public AiSoldier() {
        super(AiGrenades.VECTORS, CONTROL, new AiThoughts());
    }

    @Override
    Object serverLevel(AiBot bot) { return bot.mob.level() instanceof ServerLevel level ? level : null; }
    @Override
    TacticalMapBase map(Object level) { return TacticalMap.of(((ServerLevel) level)); }
    @Override
    VoxelRay.Source voxels(Object level) { return AiBots.voxels(((ServerLevel) level)); }
    @Override
    boolean thoughtsOn() { return AiThoughts.on(); }
    @Override
    void thoughtsNote(AiBot bot, long tick) { ((AiThoughts) thoughts).note(this, bot, tick); }
    @Override
    boolean grenadeTrace() { return AiGrenades.trace; }
    @Override
    PathSearch.Cost bunkerAvoid(AiBot bot, Object level, long tick) { return AiBunker.avoid(bot, ((ServerLevel) level), tick); }
    @Override
    PathSearch.Cost hatchAvoid(AiBot bot, Object level, long tick) { return AiHatch.avoid(bot, ((ServerLevel) level), tick); }
    @Override
    boolean supplyStep(AiBot bot, Object level, long tick) { return AiSupply.step(this, bot, ((ServerLevel) level), tick); }
    @Override
    boolean medicStep(AiBot bot, Object level, long tick) { return AiMedic.step(this, bot, ((ServerLevel) level), tick); }
    @Override
    boolean crossingStep(AiBot bot, Object level, long tick) { return AiCrossing.step(this, bot, ((ServerLevel) level), tick); }
    @Override
    boolean bunkerStep(AiBot bot, Object level, long tick) { return AiBunker.step(this, bot, ((ServerLevel) level), tick); }
    @Override
    boolean hatchOnLadder(AiBot bot, Object level, long tick) { return AiHatch.onLadder(this, bot, ((ServerLevel) level), tick); }
    @Override
    boolean entryOn() { return AiEntry.on(); }
    @Override
    Look<Vec3> entryEntering(AiBot bot, Object level, long tick) { return AiEntry.entering(this, bot, (ServerLevel) level, tick); }
    @Override
    boolean entryHolds(AiBot bot, Object level) { return AiEntry.holds(bot, ((ServerLevel) level)); }
    @Override
    boolean bunkerHolds(AiBot bot, Object level) { return AiBunker.holds(bot, ((ServerLevel) level)); }
    @Override
    Long entrySheltered(AiBot bot, Object level) { return AiEntry.sheltered(bot, ((ServerLevel) level)); }
    @Override
    Vec3 entryThrowing(AiBot bot, Object level, long tick) { return AiEntry.throwing(this, bot, ((ServerLevel) level), tick); }
    @Override
    boolean goesRound(AiBot bot, TargetMemory.Contact c, long tick) { return AiCommander.goesRound(bot, c, tick); }
    @Override
    boolean breaksContact(AiBot bot, long tick) { return AiCommander.breaksContact(bot, tick); }
    @Override
    boolean entryRoomed(AiBot bot, Object level, TargetMemory.Contact c, long tick) { return AiEntry.roomed(bot, ((ServerLevel) level), c, tick); }
    @Override
    boolean grenadierStep(AiBot bot, Object level, TargetMemory.Contact c, long tick) { return AiGrenadier.step(this, bot, ((ServerLevel) level), c, tick); }
    @Override
    boolean marksmanStep(AiBot bot, Object level, TargetMemory.Contact c, long tick) { return AiMarksman.step(this, bot, ((ServerLevel) level), c, tick); }
    @Override
    boolean squadSuppresses(AiBot bot, TargetMemory.Contact c, long tick) { return AiSquads.suppresses(bot, c, tick); }
    @Override
    boolean squadMayHunt(AiBot bot, int id) { return AiSquads.mayHunt(bot, id); }
    @Override
    boolean medicWaits(AiBot bot) { return AiMedic.waits(bot); }
    @Override
    long offLadder(Object level, Body m) { return AiHatch.offLadder(((ServerLevel) level), (Mob) EntityBody.entity(m)); }
    @Override
    long bunkerAside(Object level, AiBot bot, long tick) { return AiBunker.aside(((ServerLevel) level), bot, tick); }
    @Override
    boolean ask(AiBot bot, Ask ask, boolean answer, long tick) { return AiChoice.ask(bot, ask, answer, tick); }
    @Override
    int rank(AiBot bot, List<CoverQuery.Spot> found, long tick) { return AiChoice.rank(bot, found, tick); }
    @Override
    void say(Object level, AiBot bot, AiVoiceBase.Line line, long tick) { AiVoice.say(((ServerLevel) level), bot, line, tick); }
    @Override
    boolean leanMay() { return AiLean.may(); }
    @Override
    float leanFrac(Body seen) { return AiLean.frac((net.minecraft.world.entity.LivingEntity) EntityBody.entity(seen)); }
    @Override
    Vec3 leanPoint(Body seen, double up) { return AiLean.point((net.minecraft.world.entity.LivingEntity) EntityBody.entity(seen), up); }
    @Override
    Vec3 leanEye(Body m) { return AiLean.eye(EntityBody.entity(m)); }
    @Override
    Vec3 eyeOffset(byte stance, float side, float yaw, float height) { return AiPoseGeometry.eyeOffset(stance, side, yaw, height); }
    @Override
    long leanBoxes(Object level, Body m, boolean aiming, long put, long tick) { return AiLean.boxes(((ServerLevel) level), (Mob) EntityBody.entity(m), aiming, put, tick); }
    @Override
    long leanDrop(Object level, Body m, long put) { return AiLean.drop(((ServerLevel) level), (Mob) EntityBody.entity(m), put); }
    @Override
    Object pose(Body m) { return AiPose.of((Mob) EntityBody.entity(m)); }
    @Override
    void poseSet(Body m, Object pose) { AiPose.set((Mob) EntityBody.entity(m), (AiPose) pose); }
    @Override
    void gAim(AiGunnerBase g, Vec3 at) { ((AiGunner) g).aim(at); }
    @Override
    Vec3 gAimPoint(AiGunnerBase g) { return ((AiGunner) g).aimPoint(); }
    @Override
    void gTrack(AiGunnerBase g, int id, Vec3 at, double up, double half, long tick) { ((AiGunner) g).track(id, at, up, half, tick); }
    @Override
    void gFire(AiGunnerBase g, boolean on) { ((AiGunner) g).fire(on); }
    @Override
    void gReload(AiGunnerBase g) { ((AiGunner) g).reload(); }
    @Override
    boolean gWantsFire(AiGunnerBase g) { return ((AiGunner) g).wantsFire(); }
    @Override
    boolean underFireOn() { return AiUnderFire.on(); }
    @Override
    boolean contactSits(TargetMemory.Contact c) { return sits(c); }
    @Override
    boolean terrainOn() { return AiTerrain.ON; }
    @Override
    Skyline.Tiles terrainPeek(Object level) { return AiTerrain.peek(((ServerLevel) level)); }
    @Override
    PathSearch.Cost fireLines(Object level, AiBot bot) { return FireLines.of(((ServerLevel) level), bot.mob); }
    @Override
    boolean friendInLine(Object level, Body m, Vec3 from, Vec3 at, double cone) { return AiBots.friendInLine(((ServerLevel) level), (Mob) EntityBody.entity(m), from, at, cone); }
    @Override
    boolean own(Body m, Body o) { return AiTeams.own((net.minecraft.world.entity.LivingEntity) EntityBody.entity(m), (net.minecraft.world.entity.LivingEntity) EntityBody.entity(o)); }
    @Override
    AiSoldierBase<?, Vec3> soldier(AiBotBase bot) { return ((AiBot) bot).brain instanceof AiSoldier s ? s : null; }
    @Override
    boolean grenade(AiBot bot, Object level, Vec3 at, long tick, boolean lost) { return grenade(bot, ((ServerLevel) level), at, tick, lost); }
    @Override
    boolean dodge(AiBot bot, Object level, long tick) { return dodge(bot, ((ServerLevel) level), tick); }
    @Override
    void hit(AiBot bot, Object level, TargetMemory.Noise n, long tick) { hit(bot, ((ServerLevel) level), n, tick); }
    @Override
    boolean blindFire(AiBot bot, Object level, Vec3 at, boolean aimThere, long tick) { return blindFire(bot, ((ServerLevel) level), at, aimThere, tick); }
    @Override
    boolean fallBack(AiBot bot, Object level, TacticalMapBase map, TargetMemory.Contact c, Vec3 eye, long tick) { return fallBack(bot, ((ServerLevel) level), ((TacticalMap) map), c, eye, tick); }
    @Override
    boolean breakContact(AiBot bot, Object level, TargetMemory.Contact c, long tick) { return breakContact(bot, ((ServerLevel) level), c, tick); }
    @Override
    boolean flank(AiBot bot, Object level, TargetMemory.Contact c, long tick) { return flank(bot, ((ServerLevel) level), c, tick); }
    @Override
    void hold(AiBot bot, Object level, TargetMemory.Contact c, long tick) { hold(bot, ((ServerLevel) level), c, tick); }
    @Override
    boolean fought(AiBot bot, Object level, long tick) { return fought(bot, ((ServerLevel) level), tick); }
    @Override
    void search(AiBot bot, Object level, TargetMemory.Contact c, long tick) { search(bot, ((ServerLevel) level), c, tick); }
    @Override
    void alert(AiBot bot, Object level, TargetMemory.Noise n, long tick) { alert(bot, ((ServerLevel) level), n, tick); }
    @Override
    boolean ordered(AiBot bot, Object level, long tick) { return ordered(bot, ((ServerLevel) level), tick); }

    @Override Object poseStance(Object pose, byte stance) { return ((AiPose) pose).withStance(stance); }
    @Override Object poseLean(Object pose, byte lean, long tick) { return ((AiPose) pose).withLean(lean, tick); }
    @Override Object poseArms(Object pose, byte arms) { return ((AiPose) pose).withArms(arms); }
    @Override Object poseAlert(Object pose, byte alert) { return ((AiPose) pose).withAlert(alert); }
    @Override Object poseAction(Object pose, byte action, int tick, short ticks) { return ((AiPose) pose).withAction(action, tick, ticks); }

    @Override double atan2(double y, double x) { return net.minecraft.util.Mth.atan2(y, x); }
}
