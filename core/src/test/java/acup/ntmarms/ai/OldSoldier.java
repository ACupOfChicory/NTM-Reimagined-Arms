package acup.ntmarms.ai;

import java.util.List;
import org.jspecify.annotations.Nullable;
import acup.ntmarms.Vec3d;
import acup.ntmarms.ai.AiThoughtsBase.Why;
import acup.ntmarms.ai.imitation.Ask;
import static acup.ntmarms.ai.SoldierFixture.*;
import acup.ntmarms.ai.SoldierFixture.*;

/**
 * The HEAD bodies with only fixture types and external call names substituted; swimming with nothing to do it makes for
 * the bank (ashoreIdle), as changed on purpose since (AiSoldierWaterTest).
 */
final class OldSoldier extends Soldier {
    OldSoldier(SoldierFixture fixture) { super(fixture); }
    void mode(Mode m, long tick) {
        if (mode != m) {
            mode = m;
            modeSince = tick;
            if (m != Mode.PEEK) leanSide = 0;
        }
    }
    void peekOut(Bot bot, Vector at) {
        Level level;
        long pick = choosePeek(bot, at);
        peekPick = pick;
        long cell = spot.cell();
        leanSide = 0;
        int px = Block.getX(pick) - Block.getX(cell), pz = Block.getZ(pick) - Block.getZ(cell);
        if (leanMay() && !bot.prone.lying() && (px != 0 || pz != 0) && Block.getY(pick) == Block.getY(cell)
                && (level = bot.mob.level()) != null) {
            double l = Math.sqrt(px * px + pz * pz), ox = px / l * AiLeanBase.STEP, oz = pz / l * AiLeanBase.STEP;
            double x = Block.getX(cell) + 0.5 + ox, z = Block.getZ(cell) + 0.5 + oz, fx = at.x - x, fz = at.z - z;
            float yaw = (float) (Math.atan2(fz, fx) * acup.ntmarms.GameMath.RAD_TO_DEG) - 90F;
            byte side = -px * fz + pz * fx > 0 ? AiLeanBase.FULL : (byte) -AiLeanBase.FULL;
            Vector eye = new Vector(x, Block.getY(cell), z)
                    .add(eyeOffset(TestPose.STAND, side / 100F, yaw, bot.mob.getDimensions(Posture.STANDING).eyeHeight()));
            if (clearLine(voxels(level), null, eye, at)) {
                leanSide = side;
                leans++;
                bot.mover.goTo(cell, PEEK_AT, WALK, ox, oz);
                return;
            }
        }
        steps++;
        bot.mover.goTo(pick, PEEK_AT, WALK);
    }
    public Mode mode() {
        return mode;
    }
    public CoverQuery.@Nullable Spot spot() {
        return spot;
    }
    public @Nullable Vector watch() {
        return watch;
    }
    public long searchCell() {
        return searchCell;
    }
    long dodgeCell() {
        return dodgeCell;
    }
    @Nullable Vector dodgeFrom() {
        return dodgeFrom;
    }
    public void tick(Bot bot, long tick) {
        crouch = false;
        bot.gunner.blind = false;
        bot.gunner.low = false;
        orderedNow = false;
        if (!bot.mob.onClimbable() || bot.mob.onGround()) climbWay = 0;
        else if (Math.abs(bot.mob.getDeltaMovement().y) > 0.05) climbWay = bot.mob.getDeltaMovement().y > 0 ? 1 : -1;
        decide(bot, tick);
        if (orderedNow) {
            orderGoal = bot.mover.goal();
            orderAim = bot.gunner.aimPoint();
        } else if (orderGoal != Long.MIN_VALUE || orderAim != null) {
            if (orderGoal != Long.MIN_VALUE && bot.mover.goal() == orderGoal) bot.mover.stop();
            if (orderAim != null && bot.gunner.aimPoint() == orderAim) bot.gunner.aim(null);
            orderGoal = Long.MIN_VALUE;
            orderAim = null;
        }
        if (bot.dash.on(tick)) bot.gunner.fire(false);
        body(bot, tick);
        if (thoughtsOn()) thoughtsNote(bot, tick);
    }
    void crouch(boolean on) {
        crouch = on;
    }
    void body(Bot bot, long tick) {
        Pawn m = bot.mob;
        boolean lying = bot.prone.lying();
        boolean stoop = bot.stoop.want(m, bot.mover, lying, voxels((Level) m.level()), tick);
        boolean low = crouch || stoop || bot.dash.on(tick) || !lying && m.getPose() == Posture.CROUCHING && !m.level().noCollision(m,
                m.getDimensions(Posture.STANDING).makeBoundingBox(m.position()).deflate(1.0E-7));
        Gunner g = bot.gunner;
        boolean reloading = g.reloading();
        if (reloading && !wasReloading) say((Level) m.level(), bot, AiVoiceBase.Line.RELOADING, tick);
        wasReloading = reloading;
        boolean aiming = g.wantsFire() || mode == Mode.PEEK;
        boolean blind = g.blind && low;
        byte dash = bot.dash.kind(tick);
        boolean sign = tick < bot.gestureAt + bot.gestureTicks && !aiming && !blind && !lying;
        TestPose.set(m, TestPose.of(m).withStance(lying ? TestPose.PRONE : low ? TestPose.CROUCH : TestPose.STAND)
                .withLean((byte) (lying || low || mode != Mode.PEEK ? 0 : leanSide), tick)
                .withArms(blind ? TestPose.BLIND : aiming ? TestPose.AIM : tick <= bot.stackUntil && Bot.gestures() ? TestPose.STACK : TestPose.HOLD)
                .withAlert(mode == Mode.IDLE ? TestPose.CALM : TestPose.FIGHT)
                .withAction(dash != TestPose.NONE ? dash : tick < throwUntil ? TestPose.THROW : reloading ? TestPose.RELOAD : sign ? bot.gesture : TestPose.NONE,
                        (int) (dash != TestPose.NONE ? bot.dash.since() : sign && tick >= throwUntil && !reloading ? bot.gestureAt : tick),
                        (short) (dash != TestPose.NONE ? AiDashBase.TICKS : tick < throwUntil ? THROW_TICKS : reloading ? g.reloadTicks() : sign ? bot.gestureTicks : 0)));
        if (!lying) {
            Posture want = low ? Posture.CROUCHING : Posture.STANDING;
            if (m.getPose() != want) m.setPose(want);
        }
        leanBoxes = leanBoxes((Level) m.level(), m, aiming, leanBoxes, tick);
    }
    public void sleep(Bot bot, long tick) {
        Pawn m = bot.mob;
        TestPose.set(m, TestPose.of(m).withLean((byte) 0, tick).withArms(TestPose.HOLD).withAlert(TestPose.CALM));
        leanBoxes = leanDrop((Level) m.level(), m, leanBoxes);
    }
    void decide(Bot bot, long tick) {
        Level level;
        if ((level = bot.mob.level()) == null) return;
        bot.mover.avoid(PathSearch.Cost.sum(bunkerAvoid(bot, level, tick), hatchAvoid(bot, level, tick)));
        if (tick - unreachableSince > 400) {
            unreachable.clear();
            unreachableSince = tick;
        }
        if (spot != null && bot.mover.failed() && bot.mover.goal() == spot.cell()) {
            unreachable.add(spot.cell());
            drop(bot);
            nextQuery = tick;
            event(bot, tick, "cover out of reach: gives it up");
        }
        if (dodge(bot, level, tick)) return;
        if (tick < throwUntil) {
            bot.gunner.fire(false);
            return;
        }
        if (downGrenade != -1) {
            Pawn g = level.getEntity(downGrenade);
            TargetMemory.Noise hn = bot.memory.noise();
            TargetMemory.Contact near = bot.memory.focus(bot.mob.getX(), bot.mob.getZ());
            boolean roused = hn != null && hn.hurt && hn.tick != hitSeen || near != null && near.state == TargetMemory.State.VISIBLE
                    && bot.mob.distanceToSqr(near.x, near.y, near.z) < BLIND_NEAR * BLIND_NEAR;
            if (roused && downUntil - DOWN_AFTER - tick < UP_BEFORE) roused = false;
            if (roused && grenadeTrace()) throwNote += String.format(java.util.Locale.ROOT, "; up %d ticks before its burst (%s)", downUntil - DOWN_AFTER - tick,
                    hn != null && hn.hurt && hn.tick != hitSeen ? "shot" : "one near in sight");
            if (g != null && !g.isRemoved() && tick < downUntil && !roused) {
                bot.gunner.fire(false);
                if (downLying) bot.prone.want();
                else crouch = true;
                return;
            }
            downGrenade = -1;
        }
        if (supplyStep(bot, level, tick)) return;
        if (medicStep(bot, level, tick)) {
            why = Why.MEDIC;
            return;
        }
        if (crossingStep(bot, level, tick)) return;
        if (bunkerStep(bot, level, tick)) return;
        if (hatchOnLadder(bot, level, tick)) return;
        TargetMemory.Contact c = bot.memory.focus(bot.mob.getX(), bot.mob.getZ());
        if (c != null && c.state == TargetMemory.State.VISIBLE) bot.fought = null;
        TargetMemory.Noise n = bot.memory.noise();
        boolean wasSuppressing = suppressing;
        suppressing = false;
        if (entryOn() && (c == null || c.state != TargetMemory.State.VISIBLE)) {
            Look<Vector> look = entryEntering(bot, level, tick);
            if (look != null && look.why() != Why.ENTRY_CORNER && n != null && n.hurt && n.tick != hitSeen) look = null;
            if (look != null && (entryHolds(bot, level) || bunkerHolds(bot, level))) look = null;
            if (look != null) {
                if (spot != null) drop(bot);
                mode(Mode.SEARCH, tick);
                why = look.why();
                watch = look.at();
                bot.gunner.aim(look.at());
                bot.gunner.fire(false);
                return;
            }
        }
        if (n != null && n.hurt && n.tick != hitSeen && (c == null || c.state != TargetMemory.State.VISIBLE)) {
            hitSeen = n.tick;
            hit(bot, level, n, tick);
            return;
        }
        Long shelter = entryOn() ? entrySheltered(bot, level) : null;
        if (shelter != null) {
            shelter(bot, shelter, c, tick);
            return;
        }
        if (entryOn() && entryHolds(bot, level) || bunkerHolds(bot, level)) {
            shelter(bot, Long.MIN_VALUE, c, tick);
            return;
        }
        if (entryOn() && (c == null || c.state != TargetMemory.State.VISIBLE)) {
            Vector door = entryThrowing(bot, level, tick);
            if (door != null) {
                if (spot != null) drop(bot);
                mode(Mode.SEARCH, tick);
                why = Why.SEARCH;
                watch = door;
                bot.gunner.aim(door);
                bot.gunner.fire(false);
                return;
            }
        }
        if (c != null && goesRound(bot, c, tick) && ordered(bot, level, tick)) {
        }
        else if (c != null && breaksContact(bot, tick) && breakContact(bot, level, c, tick)) {
        }
        else if (c != null && c.state == TargetMemory.State.VISIBLE && sits(c) && grenade(bot, level, new Vector(c.x, c.y, c.z), tick, false)) {
        }
        else if (c != null && c.state == TargetMemory.State.VISIBLE) combat(bot, level, c, tick);
        else if (c != null && c.state != TargetMemory.State.VISIBLE && !(entryOn() && entryRoomed(bot, level, c, tick)) && flank(bot, level, c, tick)) {
        }
        else if (c != null && c.state == TargetMemory.State.LOST && tick - c.lostTick >= LOST_FIRST && grenadierStep(bot, level, c, tick))
            why = Why.GRENADIER;
        else if (c != null && c.state == TargetMemory.State.LOST && tick - c.lostTick >= LOST_FIRST
                && grenade(bot, level, new Vector(c.lostX, c.lostY, c.lostZ), tick, true)) {
        }
        else if (c != null && c.state == TargetMemory.State.LOST && pushes(bot, c, tick)) search(bot, level, c, tick);
        else if (c != null && (c.state == TargetMemory.State.LOST || c.state == TargetMemory.State.SEARCH && mode != Mode.SEARCH && AiSquadsBase.baseOfFire(bot))
                && spot != null && (mode == Mode.COVER || mode == Mode.PEEK || mode == Mode.HOLD)
                && (wasSuppressing || squadSuppresses(bot, c, tick))) {
            suppressing = wasSuppressing;
            suppress(bot, c, tick, AiSquadsBase.baseOfFire(bot) || !watchesExit(bot, c, tick) ? null : exit);
        }
        else if (c != null && c.state == TargetMemory.State.LOST && spot != null && c.lostTick != blindLost
                && (mode == Mode.TO_COVER || mode == Mode.COVER || mode == Mode.PEEK)) coverCycle(bot, c, tick);
        else if (c != null && c.state == TargetMemory.State.LOST) hold(bot, level, c, tick);
        else if (c != null && c.state == TargetMemory.State.SEARCH && c.lostTick == flankLost && spot != null && c.lostTick != blindLost
                && (mode == Mode.TO_COVER || mode == Mode.COVER || mode == Mode.PEEK)) coverCycle(bot, c, tick);
        else if (c != null && c.state == TargetMemory.State.SEARCH && (mode == Mode.SEARCH || squadMayHunt(bot, c.id) && !bot.confidence.holdsBack(tick)))
            search(bot, level, c, tick);
        else if (c != null && c.state == TargetMemory.State.SEARCH) {
            if (!bot.confidence.holdsBack(tick) && AiSquadsBase.othersHuntIt(bot, c.id)) bot.memory.waitKeep(c, tick);
            hold(bot, level, c, tick);
        }
        else if (c == null && bot.fought != null && !bot.confidence.holdsBack(tick) && (why == Why.FOUGHT || squadMayHunt(bot, bot.fought.id)) && fought(bot, level, tick)) {
        }
        else if (n != null) alert(bot, level, n, tick);
        else if (ordered(bot, level, tick)) {
        }
        else idle(bot, tick);
    }
    void combat(Bot bot, Level level, TargetMemory.Contact c, long tick) {
        Vector eye = new Vector(c.x, c.y + 1.5, c.z);
        double dist = bot.mob.position().distanceTo(new Vector(c.x, c.y, c.z));
        Pawn le;
        Pawn seen = level.getEntity(c.id);
        Vector chest = seen != null ? seen.position().add(0, seen.getBbHeight() * CHEST, 0) : new Vector(c.x, c.y + 1.1, c.z);
        watch = chest;
        Gunner g = bot.gunner;
        if (seen != null) {
            int parts = c.parts == 0 || !aimParts ? SensesBase.WHOLE : c.parts;
            double half = parts == SensesBase.WHOLE ? AiAim.HALF_HEIGHT : Math.max(PART_HALF_MIN, PART_HALF * seen.getBbHeight());
            if ((le = seen) != null && le.body.living() && leanFrac(le) != 0F)
                g.track(c.id, leanPoint(le, aimAt(parts) * seen.getBbHeight()), 0, half, tick);
            else g.track(c.id, chest, (aimAt(parts) - CHEST) * seen.getBbHeight(), half, tick);
        } else g.aim(chest);
        AiSkill skill = AiSkill.current();
        if (tick - lastCombat > ENGAGE_GAP) {
            engagedTick = tick;
            if (seen != null) say(level, bot, AiVoiceBase.Line.CONTACT, tick);
            boolean onTheWay = spot == null || mode == Mode.TO_COVER && !bot.mover.arrived();
            boolean watched = seen != null && watches(seen, bot.mob);
            answerUntil = onTheWay && (dist <= skill.answerNear() || watched) ? tick + answerTicks(bot, skill) : 0;
        }
        lastCombat = tick;
        if (tick < answerUntil) {
            if (g.blockedTicks > ANSWER_BLOCKED) {
                answerUntil = 0;
                g.blockedTicks = 0;
                g.fire(false);
                if (spot == null) {
                    sidestep(bot, level, chest);
                    nextQuery = tick + QUERY_EVERY;
                    event(bot, tick, "friend in the line of its answer: a step aside");
                } else event(bot, tick, "friend in the line of its answer: on to cover");
                return;
            }
            if (bot.mover.goal() != Long.MIN_VALUE) bot.mover.stop();
            g.fire(true);
            why = Why.ANSWER;
            return;
        }
        MapFake map = map(level);
        if (fallBack(bot, level, map, c, eye, tick)) return;
        if (wounded(bot, level, map, c, eye, tick)) return;
        if (marksmanStep(bot, level, c, tick)) {
            why = Why.MARKSMAN;
            return;
        }
        if (grenadierStep(bot, level, c, tick)) {
            why = Why.GRENADIER;
            return;
        }
        TargetMemory.Noise hurt = bot.memory.noise();
        if (hurt != null && hurt.hurt && hurt.tick != hitSeen) {
            hitSeen = hurt.tick;
            if (spot != null && (mode == Mode.COVER || mode == Mode.PEEK) && tick - lastShift > SHIFT_GAP && !bot.prone.fresh(tick)
                    && !bot.confidence.fallsBack(tick) && !medicWaits(bot) && ask(bot, Ask.SHIFT_ON_HIT, bot.mob.getRandom().nextFloat() < SHIFT_HIT, tick)) shift(bot, tick, "shot at in cover: other cover");
        }
        if (spot != null && mode == Mode.COVER && bot.mover.arrived() && !bot.prone.fresh(tick) && AiSquadsBase.mayMoveNow(bot) && !bot.confidence.fallsBack(tick)
                && (tick < nextBetter || !medicWaits(bot)) && ask(bot, Ask.BETTER_COVER, tick >= nextBetter, tick)) {
            nextBetter = tick + BETTER_MIN + bot.mob.getRandom().nextInt(BETTER_MAX - BETTER_MIN);
            List<Vector> all = threats(bot, c, eye);
            CoverQuery.Spot better = query(bot, level, map, all, false, true);
            if (better != null && better.cell() != spot.cell()) {
                go(bot, level, better, all);
                shifts++;
                lastShift = tick;
                event(bot, tick, "a better place: moves");
                why = Why.BETTER_COVER;
                return;
            }
        }
        if (spot != null && tick >= nextExposedCheck) {
            nextExposedCheck = tick + EXPOSED_EVERY;
            long s = spot.cell();
            double look = spot.height() == 2 ? 1.6 : 0.5;
            if (SensesBase.plain(voxels(level), eye.x, eye.y, eye.z, Block.getX(s) + 0.5, Block.getY(s) + look, Block.getZ(s) + 0.5)) {
                drop(bot);
                relocations++;
                nextQuery = tick;
                event(bot, tick, "cover seen into: gives it up");
            }
        }
        if (spot == null && tick >= nextQuery && !bot.prone.fresh(tick)) {
            nextQuery = tick + QUERY_EVERY + bot.mob.getRandom().nextInt(10);
            if (takeCover(bot, level, map, threats(bot, c, eye), false, true)) why = Why.SEEN_COVER;
        }
        if (spot == null) {
            mode(Mode.COVER, tick);
            if (waterSwims(bot.mob)) {
                if (shore != Long.MIN_VALUE && bot.mover.goal() == shore && (bot.mover.failed() || bot.mover.noWay())) badShore = shore;
                if (shore == Long.MIN_VALUE || shore == badShore || bot.mover.goal() != shore) shore = waterAshore(map, bot.mob, badShore);
                if (shore != Long.MIN_VALUE) {
                    bot.mover.goTo(shore, 0.35, RUN);
                    why = Why.ASHORE;
                    return;
                }
            } else shore = Long.MIN_VALUE;
            if (bot.mob.onClimbable() && !bot.mob.onGround()) {
                long off = offLadder(level, bot.mob);
                if (off != Long.MIN_VALUE) {
                    bot.mover.goTo(off, 0.35, RUN);
                    why = Why.OFF_LADDER;
                    return;
                }
            }
            if (asideCell != Long.MIN_VALUE && bot.mover.goalIs(asideCell) && bot.mover.failed()) {
                asideCell = Long.MIN_VALUE;
                asideAt = tick + ASIDE_EVERY * 5;
            }
            if (!waterSwims(bot.mob) && AiSquadsBase.mayMoveNow(bot) && tick >= asideAt && (asideCell == Long.MIN_VALUE || !bot.mover.goalIs(asideCell))) {
                asideAt = tick + ASIDE_EVERY;
                asideCell = bunkerAside(level, bot, tick);
            }
            if (asideCell != Long.MIN_VALUE && AiSquadsBase.mayMoveNow(bot) && !(bot.mover.goalIs(asideCell) && bot.mover.arrived())) {
                moveFiring(bot, asideCell, RUN, null, tick, "out of a slit's fire to the side", Why.BUNKER);
                return;
            }
            asideCell = Long.MIN_VALUE;
            if (dist >= PRONE_NEVER && (dist >= PRONE_FAR || bot.prone.pinned(tick) || longReload(g) && g.reloading())) bot.prone.want();
            why = dist < PRONE_NEVER ? Why.NO_COVER : dist >= PRONE_FAR ? Why.NO_COVER_FAR : bot.prone.pinned(tick) ? Why.NO_COVER_PINNED : Why.NO_COVER;
            burst(bot, tick, true);
            if (g.blockedTicks > BLOCKED_MOVE || g.coverTicks > BLOCKED_MOVE) {
                String what = g.blockedTicks > BLOCKED_MOVE ? "friend" : "a block that stops bullets";
                g.blockedTicks = 0;
                g.coverTicks = 0;
                sidestep(bot, level, chest);
                event(bot, tick, what + " in the line: a step aside");
            }
            return;
        }
        if (g.coverTicks > BLOCKED_MOVE && (mode == Mode.COVER || mode == Mode.PEEK)) {
            g.coverTicks = 0;
            g.fire(false);
            if (mode == Mode.COVER && spot.hasPeek() && spot.peek() != spot.cell()) {
                peekOut(bot, eye);
                mode(Mode.PEEK, tick);
                peekSince = tick;
                burstUntil = 0;
                why = Why.PEEK_BURST;
                event(bot, tick, "its own cover in the line of fire: out to its peek");
            } else {
                unreachable.add(spot.cell());
                drop(bot);
                shifts++;
                nextQuery = tick;
                event(bot, tick, "its own cover in the line of fire: other cover");
            }
            return;
        }
        if (g.blockedTicks > BLOCKED_MOVE && (mode == Mode.COVER || mode == Mode.PEEK)) {
            g.blockedTicks = 0;
            g.fire(false);
            unreachable.add(spot.cell());
            drop(bot);
            shifts++;
            nextQuery = tick;
            event(bot, tick, "friend in the line too long: other cover");
            return;
        }
        long still = mode == Mode.TO_COVER && !bot.mover.arrived() ? still(bot, tick) : 0;
        if (still > BLOCKED_MOVE && g.blockedTicks > BLOCKED_MOVE && AiSquadsBase.mayMoveNow(bot)
                && bot.mob.getAttributeValue(0) > 0 && !byLadder(bot)) {
            g.blockedTicks = 0;
            g.fire(false);
            unreachable.add(spot.cell());
            drop(bot);
            shifts++;
            nextQuery = tick;
            stillX = Double.NaN;
            event(bot, tick, "friend in the line, stuck on its way to cover: other cover");
            return;
        }
        if (!bot.mover.arrived() && mode == Mode.TO_COVER) {
            boolean near = dist <= skill.answerNear() * NEAR_WALK;
            if (!near) {
                boolean lowCover = spot.peek() == spot.cell() || !spot.hasPeek();
                Block cell = Block.of(spot.cell());
                if (bot.dash.consider(level, bot.mob, spot.cell(), Vector.atBottomCenterOf(cell), lowCover,
                        g.reloading() || tick < throwUntil, tick) != TestPose.NONE)
                    event(bot, tick, "dash: slide or roll");
            }
            bot.stoop.follow(eye);
            bot.mover.goTo(spot.cell(), 0.35, near ? WALK : RUN);
            g.fire(near && burst(bot, tick, false));
            if (near) why = Why.WALK_FIRE;
            return;
        }
        boolean low = spot.peek() == spot.cell() || !spot.hasPeek();
        if (mode == Mode.TO_COVER || mode == Mode.ALERT || mode == Mode.HOLD || mode == Mode.SEARCH || mode == Mode.IDLE) {
            mode(Mode.COVER, tick);
            boolean fresh = tick - engagedTick < FRESH;
            int min = fresh ? FRESH_HIDE_MIN : HIDE_MIN, max = fresh ? FRESH_HIDE_MAX : HIDE_MAX;
            hideUntil = tick + (low ? 0 : min + bot.mob.getRandom().nextInt(max - min));
        }
        if (mode == Mode.COVER) {
            if (!bot.mover.goalIs(spot.cell())) bot.mover.goTo(spot.cell(), 0.35, WALK);
            boolean there = bot.mover.arrived();
            boolean reload = g.loaded() >= 0 && g.loaded() < Math.max(1, g.capacity() / 3) && g.ammo.any();
            if (low && there) {
                if (keptDown(bot, tick)) {
                    g.fire(false);
                    return;
                }
                if ((reload || g.reloading()) && dist >= PRONE_NEVER && longReload(g)) bot.prone.want();
                if (reload || dist < BLIND_NEAR || !blindFire(bot, level, new Vector(c.x, c.y + 1.1, c.z), false, tick)) {
                    g.fire(bot.prone.upright(tick) && !reload && burst(bot, tick, false));
                    if (burstUntil != 0 && burstUntil != lowBurst) {
                        lowBurst = burstUntil;
                        coverPeeks++;
                    }
                    if (burstUntil != 0 && tick > burstUntil && lowAsked != burstUntil) {
                        lowAsked = burstUntil;
                        boolean must = coverPeeks >= FROM_ONE && !AiSquadsBase.coversFallingBack(bot);
                        if (tick - lastShift > SHIFT_GAP && (must || AiSquadsBase.mayMoveNow(bot)) && ask(bot, Ask.SHIFT_AFTER_PEEK, must
                                || coverPeeks >= 2 + bot.mob.getRandom().nextInt(2) && bot.mob.getRandom().nextFloat() < SHIFT_PEEKS, tick)) {
                            lowShifts++;
                            g.fire(false);
                            shift(bot, tick, "fired over one low cover " + coverPeeks + " times: other cover");
                            return;
                        }
                    }
                    boolean clear = g.clearCrouched(level);
                    if (!clear) lowFire = false;
                    else if (burstUntil == 0 || tick > burstUntil) lowFire = true;
                    g.low = lowFire;
                    crouch = lowFire || reload || g.reloading() || burstUntil != 0 && tick > burstUntil && tick < burstUntil + BURST_PAUSE - RISE;
                }
            } else g.fire(false);
            if (reload) g.reload();
            if (there) why = reload || g.reloading() ? (low ? Why.LOW_RELOAD : Why.RELOAD) : g.dry() ? Why.DRY : g.blind ? Why.BLIND : low ? Why.LOW_FIGHT : Why.HIDE;
            if (!low && there && !reload && !g.reloading() && spot.hasPeek() && g.loaded() != 0
                    && ask(bot, Ask.PEEK_FIGHT, tick >= hideUntil || coversNow(bot, tick), tick)) {
                peekOut(bot, eye);
                mode(Mode.PEEK, tick);
                peekSince = tick;
                burstUntil = 0;
                why = Why.PEEK_BURST;
            }
        } else if (mode == Mode.PEEK) {
            why = Why.PEEK_BURST;
            boolean there = bot.mover.arrived();
            boolean fired = there && burst(bot, tick, false);
            g.fire(fired);
            boolean done = there && burstUntil != 0 && tick >= burstUntil;
            if (tick - peekSince > PEEK_BLIND + 40 || g.loaded() == 0 || there && ask(bot, Ask.BACK_IN, done, tick)) {
                g.fire(false);
                bot.mover.goTo(spot.cell(), 0.35, WALK);
                mode(Mode.COVER, tick);
                backIn = tick;
                hideUntil = tick + HIDE_MIN + bot.mob.getRandom().nextInt(HIDE_MAX - HIDE_MIN);
                why = g.loaded() == 0 ? Why.BACK_EMPTY : done ? Why.BACK_DONE : Why.BACK_LONG;
                boolean must = (peeksHere >= FROM_ONE || coverPeeks >= FROM_COVER) && !AiSquadsBase.coversFallingBack(bot);
                if (tick - lastShift > SHIFT_GAP && (must || AiSquadsBase.mayMoveNow(bot)) && ask(bot, Ask.SHIFT_AFTER_PEEK, must
                        || coverPeeks >= 2 + bot.mob.getRandom().nextInt(2) && bot.mob.getRandom().nextFloat() < SHIFT_PEEKS, tick))
                    shift(bot, tick, "looked out of one cover " + coverPeeks + " times: other cover");
            }
        }
    }
    void coverCycle(Bot bot, TargetMemory.Contact c, long tick) {
        CoverQuery.Spot s = spot;
        Vector lost = new Vector(c.lostX, c.lostY + 1.1, c.lostZ), look = lookFor(bot, c, tick);
        watch = look;
        Gunner g = bot.gunner;
        g.fire(false);
        g.aim(look);
        if (mode == Mode.TO_COVER) {
            if (!bot.mover.arrived()) return;
            mode(Mode.COVER, tick);
            int min = quickLook ? FRESH_HIDE_MIN : HIDE_MIN, max = quickLook ? FRESH_HIDE_MAX : HIDE_MAX;
            quickLook = false;
            hideUntil = tick + min + bot.mob.getRandom().nextInt(max - min);
        }
        if (mode == Mode.COVER) {
            if (!bot.mover.goalIs(s.cell())) bot.mover.goTo(s.cell(), 0.35, WALK);
            boolean low = s.peek() == s.cell() || !s.hasPeek();
            if (low && bot.mover.arrived() && keptDown(bot, tick)) return;
            if (low && bot.mover.arrived() && !(g.loaded() >= 0 && g.loaded() < Math.max(1, g.capacity() / 3) && g.ammo.any())
                    && lost.distanceTo(bot.mob.position()) >= BLIND_NEAR && blindFire(bot, (Level) bot.mob.level(), lost, true, tick)) return;
            boolean reload = g.loaded() >= 0 && g.loaded() < g.capacity() && g.ammo.any();
            if (reload) g.reload();
            if (low && bot.mover.arrived() && (reload || g.reloading()) && longReload(g)) bot.prone.want();
            crouch = low && bot.mover.arrived() && (reload || g.reloading() || tick < hideUntil);
            why = reload || g.reloading() ? Why.RELOAD : low ? Why.LOW_HIDE : Why.LOST_HIDE;
            if (bot.mover.arrived() && !reload && !g.reloading() && ask(bot, Ask.LOOK_LOST, tick >= hideUntil, tick)) {
                if (low) {
                    why = Why.LOW_LOOK;
                    if (bot.prone.upright(tick)) blindLost = c.lostTick;
                    return;
                }
                peekOut(bot, look);
                mode(Mode.PEEK, tick);
                peekSince = tick;
                peekThere = 0;
                burstUntil = 0;
                why = Why.PEEK_LOOK;
            }
        } else if (mode == Mode.PEEK) {
            why = Why.PEEK_LOOK;
            boolean there = bot.mover.arrived();
            if (there && peekThere == 0) peekThere = tick;
            if (there && tick - peekThere > PEEK_BLIND || tick - peekSince > PEEK_BLIND + 60) {
                blindLost = c.lostTick;
                bot.mover.goTo(s.cell(), 0.35, WALK);
                mode(Mode.COVER, tick);
                why = Why.BACK_GONE;
            }
        }
    }
    Vector lookFor(Bot bot, TargetMemory.Contact c, long tick) {
        if (c.id != exitId || c.lostTick != exitFor) {
            exitId = c.id;
            exitFor = c.lostTick;
            exitLostX = c.lostX;
            exitLostZ = c.lostZ;
            exitFrom = Long.MIN_VALUE;
            exit = null;
            int squadOn = squadWatches(bot, c);
            Vector eye = watchEye(bot);
            boolean wentSeen = VoxelRay.clear(voxels((Level) bot.mob.level()), eye.x, eye.y, eye.z, c.lostX, c.lostY + 1.1, c.lostZ, Voxel.SIGHT);
            exitWanted = exitShare > 0F && (!wentSeen || squadOn == WATCH_WENT || squadOn != WATCH_EXIT && bot.mob.getRandom().nextFloat() < exitShare);
        }
        long from = spot == null ? WHERE_IT_STANDS : spot.hasPeek() ? spot.peek() : spot.cell();
        if (exitWanted && from != exitFrom && ExitSpots.mayPick(tick)) {
            exitFrom = from;
            Level level = (Level) bot.mob.level();
            long cell = ExitSpots.pick(map(level), voxels(level), OldVectors.of(watchEye(bot)), c.lostX, c.lostY, c.lostZ, c.vx, c.vz,
                    bot.mob.getRandom(), squadExits(bot, c));
            boolean had = exit != null;
            exit = cell == Long.MIN_VALUE ? null : new Vector(Block.getX(cell) + 0.5, Block.getY(cell) + 1.1, Block.getZ(cell) + 0.5);
            if (exit != null && !had) {
                exits++;
                event(bot, tick, "watches where they may come out");
            }
        }
        return exit != null ? exit : new Vector(c.lostX, c.lostY + 1.1, c.lostZ);
    }
    static boolean sameLoss(Soldier os, TargetMemory.Contact c) {
        if (os.exitId == Integer.MIN_VALUE || Math.abs(os.exitFor - c.lostTick) > SAME_LOSS) return false;
        if (os.exitId == c.id) return true;
        double dx = os.exitLostX - c.lostX, dz = os.exitLostZ - c.lostZ;
        return dx * dx + dz * dz <= SAME_PLACE * SAME_PLACE;
    }
    int squadWatches(Bot bot, TargetMemory.Contact c) {
        AiSquadsBase.Squad<Bot> s = AiSquadsBase.squadOf(bot);
        if (s == null) return 0;
        int on = 0;
        for (Bot o : s.bots)
            if (o != bot && o.brain instanceof Soldier os && sameLoss(os, c)) {
                if (!os.exitWanted) return WATCH_WENT;
                on = WATCH_EXIT;
            }
        return on;
    }
    List<Vec3d> squadExits(Bot bot, TargetMemory.Contact c) {
        AiSquadsBase.Squad<Bot> s = AiSquadsBase.squadOf(bot);
        if (s == null) return List.of();
        List<Vec3d> out = new java.util.ArrayList<>(2);
        for (Bot o : s.bots)
            if (o != bot && o.brain instanceof Soldier os && os.exit != null && sameLoss(os, c)) out.add(OldVectors.of(os.exit));
        return out;
    }
    @Nullable Vector exitWatched() {
        return exit;
    }
    boolean exitChosen() {
        return exitWanted;
    }
    boolean exitPending() {
        return exitWanted && exitFrom != (spot == null ? WHERE_IT_STANDS : spot.hasPeek() ? spot.peek() : spot.cell());
    }
    boolean watchesExit(Bot bot, TargetMemory.Contact c, long tick) {
        lookFor(bot, c, tick);
        return exit != null;
    }
    Vector watchEye(Bot bot) {
        Pawn m = bot.mob;
        if (spot == null) return m.getEyePosition();
        Block at = Block.of(spot.hasPeek() ? spot.peek() : spot.cell());
        return Vector.atBottomCenterOf(at).add(0, m.getDimensions(Posture.STANDING).eyeHeight(), 0);
    }
    boolean burst(Bot bot, long tick, boolean anywhere) {
        if (burstUntil == 0 || tick > burstUntil + BURST_PAUSE) {
            burstUntil = tick + BURST_MIN + bot.mob.getRandom().nextInt(BURST_MAX - BURST_MIN);
            bursts++;
        }
        boolean on = tick <= burstUntil;
        if (anywhere) bot.gunner.fire(on);
        return on;
    }
    List<Vector> threats(Bot bot, TargetMemory.Contact fought, Vector eye) {
        List<Vector> out = new java.util.ArrayList<>();
        out.add(eye);
        for (TargetMemory.Contact o : bot.memory.contacts()) {
            if (o == fought || out.size() > MORE) continue;
            if (o.state == TargetMemory.State.VISIBLE) out.add(new Vector(o.x, o.y + 1.5, o.z));
            else if (o.state == TargetMemory.State.LOST) out.add(new Vector(o.lostX, o.lostY + 1.5, o.lostZ));
        }
        return out;
    }
    static double aimAt(int parts) {
        return switch (parts) {
            case SensesBase.HEAD | SensesBase.CHEST -> (HEAD + CHEST) / 2;
            case SensesBase.CHEST | SensesBase.LEGS -> (CHEST + LEGS) / 2;
            case SensesBase.HEAD, SensesBase.HEAD | SensesBase.LEGS -> HEAD;
            case SensesBase.LEGS -> LEGS;
            default -> CHEST;
        };
    }
    boolean keptDown(Bot bot, long tick) {
        if (!underFireOn() || !bot.prone.pinned(tick) || spot.cell() != downCell) {
            downSince = tick;
            downCell = spot.cell();
            return false;
        }
        if (tick - downSince < KEPT_DOWN || tick - lastShift <= SHIFT_GAP || bot.prone.fresh(tick) || bot.confidence.fallsBack(tick)
                || !AiSquadsBase.mayMoveNow(bot) || AiSquadsBase.coversFallingBack(bot)) return false;
        keptDowns++;
        shift(bot, tick, "kept down in one cover: other cover");
        return true;
    }
    static boolean longReload(Gunner g) {
        return g.reloadTicks() >= AiProneBase.LONG_RELOAD;
    }
    long choosePeek(Bot bot, Vector at) {
        Level level;
        long[] all = spot.peeks();
        long[] taken = AiBotsBase.friendsSpots(bot)[1];
        long[] free = new long[all.length];
        int n = 0;
        for (long k : all) {
            boolean held = false;
            for (long t : taken) held |= t == k;
            if (!held) free[n++] = k;
        }
        if (n > 1 && (level = bot.mob.level()) != null) {
            VoxelRay.Source v = voxels(level);
            double eyeH = bot.mob.getDimensions(Posture.STANDING).eyeHeight();
            long[] sees = new long[n];
            int m = 0;
            for (int i = 0; i < n; i++) {
                Vector e = Vector.atBottomCenterOf(Block.of(free[i])).add(0, eyeH, 0);
                if (VoxelRay.clear(v, e.x, e.y, e.z, at.x, at.y, at.z, Voxel.SIGHT)) sees[m++] = free[i];
            }
            if (m > 0) {
                free = sees;
                n = m;
            }
        }
        long pick;
        if (n == 0) pick = spot.peek();
        else if (n == 1) pick = free[0];
        else {
            int i = bot.mob.getRandom().nextInt(n);
            if (free[i] == lastPeek) i = (i + 1 + bot.mob.getRandom().nextInt(n - 1)) % n;
            pick = free[i];
        }
        peeksHere = pick == lastPeek ? peeksHere + 1 : 1;
        coverPeeks++;
        longestPeekRun = Math.max(longestPeekRun, peeksHere);
        lastPeek = pick;
        AiBotsBase.claim(bot, spot.cell(), pick);
        return pick;
    }
    void shift(Bot bot, long tick, String what) {
        unreachable.add(spot.cell());
        drop(bot);
        shifts++;
        lastShift = tick;
        nextQuery = tick;
        event(bot, tick, what);
    }
    boolean pushes(Bot bot, TargetMemory.Contact c, long tick) {
        if (c.lostTick != pushLost) {
            pushLost = c.lostTick;
            pushAt = c.lostTick + PUSH_MIN + bot.mob.getRandom().nextInt(PUSH_MAX - PUSH_MIN + 1);
        }
        if (mode == Mode.SEARCH) return true;
        if (bot.confidence.holdsBack(tick)) return false;
        long at = bot.confidence.presses(tick) ? c.lostTick + (pushAt - c.lostTick) / 2 : pushAt;
        if (!squadMayHunt(bot, c.id) || !AiSquadsBase.mayMoveNow(bot)) return false;
        return ask(bot, Ask.PUSH_NOW, tick >= at && (spot == null || blindLost == c.lostTick), tick);
    }
    boolean watches(Pawn a, Pawn b) {
        Vector v = a.getViewVector(1F), d = leanEye(b).subtract(leanEye(a));
        double len = d.length();
        return len > 1e-3 && v.dot(d) / len >= WATCHED_COS;
    }
    int answerTicks(Bot bot, AiSkill skill) {
        int mean = skill.answerBurst(), spread = Math.max(1, mean / 3);
        return mean - spread + bot.mob.getRandom().nextInt(2 * spread + 1);
    }
    long still(Bot bot, long tick) {
        double dx = bot.mob.getX() - stillX, dz = bot.mob.getZ() - stillZ;
        if (Double.isNaN(stillX) || dx * dx + dz * dz > STILL_REACH * STILL_REACH || tick - lastStillAsk > STILL_GAP) {
            stillX = bot.mob.getX();
            stillZ = bot.mob.getZ();
            stillSince = tick;
        }
        lastStillAsk = tick;
        return tick - stillSince;
    }
    boolean byLadder(Bot bot) {
        Pawn m = bot.mob;
        if (m.onClimbable()) return true;
        Box near = m.getBoundingBox().inflate(LADDER_NEAR, 4, LADDER_NEAR);
        for (Pawn o : m.level().getEntitiesOfClass(Pawn.class, near, o -> o != m && o.isAlive() && o.onClimbable()))
            if (own(m, o)) return true;
        return false;
    }
    void sidestep(Bot bot, Level level, Vector at) {
        double dx = at.x - bot.mob.getX(), dz = at.z - bot.mob.getZ(), len = Math.hypot(dx, dz);
        if (len < 1e-3) return;
        double px = -dz / len, pz = dx / len;
        int side = bot.mob.getRandom().nextBoolean() ? 1 : -1;
        long here = bot.mob.blockPosition().asLong(), fallback = Long.MIN_VALUE;
        double eye = bot.mob.getEyeHeight();
        for (double far : new double[] {1.5, 3}) {
            for (int k = 0; k < 2; k++, side = -side) {
                long cell = PathSearch.snap(map(level), bot.mob.getX() + px * side * far, bot.mob.getY(), bot.mob.getZ() + pz * side * far);
                if (cell == Long.MIN_VALUE || cell == here) continue;
                Vector from = new Vector(Block.getX(cell) + 0.5, Block.getY(cell) + eye, Block.getZ(cell) + 0.5);
                if (!friendInLine(level, bot.mob, from, at, Gunner.CLEAR_CONE)) {
                    bot.mover.goTo(cell, 0.35, WALK);
                    shifts++;
                    return;
                }
                if (fallback == Long.MIN_VALUE) fallback = cell;
            }
        }
        if (fallback != Long.MIN_VALUE) {
            bot.mover.goTo(fallback, 0.35, WALK);
            shifts++;
        }
    }
    boolean takeCover(Bot bot, Level level, MapFake map, List<Vector> threats, boolean lookOut) {
        return takeCover(bot, level, map, threats, lookOut, false);
    }
    boolean takeCover(Bot bot, Level level, MapFake map, List<Vector> threats, boolean lookOut, boolean fight) {
        CoverQuery.Spot found = query(bot, level, map, threats, lookOut, fight);
        if (found == null) return false;
        go(bot, level, found, threats);
        return true;
    }
    CoverQuery.@Nullable Spot query(Bot bot, Level level, MapFake map, List<Vector> threats, boolean lookOut, boolean fight) {
        return query(bot, level, map, threats, lookOut, fight, null);
    }
    CoverQuery.@Nullable Spot query(Bot bot, Level level, MapFake map, List<Vector> threats, boolean lookOut, boolean fight,
            @Nullable Vector flankFrom) {
        return query(bot, level, map, threats, lookOut, fight, flankFrom, 0);
    }
    CoverQuery.@Nullable Spot query(Bot bot, Level level, MapFake map, List<Vector> threats, boolean lookOut, boolean fight,
            @Nullable Vector flankFrom, double back) {
        CoverQuery.Params p = new CoverQuery.Params();
        p.flankFrom = flankFrom == null ? null : OldVectors.of(flankFrom);
        if (flankFrom != null) p.radius = FLANK_RADIUS;
        p.needPeek = lookOut;
        p.current = spot == null ? Long.MIN_VALUE : spot.cell();
        long[][] friends = AiBotsBase.friendsSpots(bot);
        p.friendCovers = friends[0];
        p.friendPeeks = friends[1];
        if (fight) {
            p.fight = true;
            p.peekBonus = CoverQuery.PEEK_FIGHT;
            p.othersSoft = true;
            p.rayBudget = 48;
        }
        p.fightAt = bot.gunner.fightAt() * bot.confidence.range(level.getGameTime());
        if (fight && heights && !threats.isEmpty()) heights(bot, level, threats.get(0), p);
        if (back > 0) {
            p.minFromThreat = back;
            p.fightAt = Math.max(p.fightAt, back + BACK_STEP);
        }
        var held = AiBotsBase.heldByOthers(bot);
        List<CoverQuery.Spot> found = CoverQuery.find(map, voxels(level), OldVectors.of(bot.mob.position()), OldVectors.of(threats), p,
                k -> held.test(k) || unreachable.contains(k), CoverQuery.POOL);
        return found.isEmpty() ? null : found.get(rank(bot, found, level.getGameTime()));
    }
    void heights(Bot bot, Level level, Vector threat, CoverQuery.Params p) {
        p.up = CoverQuery.UP * (AiSquadsBase.baseOfFire(bot) ? 2 : 1);
        boolean slope = Math.abs(threat.y - CoverQuery.EYE - bot.mob.getY()) >= SLOPE;
        Skyline.Tiles t = terrainOn() ? terrainPeek(level) : null;
        if (t != null) {
            p.land = Skyline.of(t);
            int x = bot.mob.getBlockX(), z = bot.mob.getBlockZ();
            TerrainTile tile = t.tile(x, z);
            slope |= tile != null && Math.abs(tile.ground(x, z) - bot.mob.getBlockY()) <= 1 && tile.hi(x, z) - tile.lo(x, z) >= 2;
        }
        if (slope) p.reach = SLOPE_REACH;
    }
    boolean wounded(Bot bot, Level level, MapFake map, TargetMemory.Contact c, Vector eye, long tick) {
        if (tick < nextWounded || bot.prone.lying() || spot != null && (bot.mover.arrived() || mode == Mode.TO_COVER) || !medicWaits(bot)) return false;
        nextWounded = tick + WOUNDED_GAP;
        List<Vector> all = threats(bot, c, eye);
        CoverQuery.Spot to = query(bot, level, map, all, false, true);
        if (to == null || spot != null && to.cell() == spot.cell()) return false;
        go(bot, level, to, all);
        AiMedicBase.toCover++;
        event(bot, tick, "hurt: to cover for the medic");
        why = Why.WOUNDED;
        return true;
    }
    boolean coversNow(Bot bot, long tick) {
        return waves && coverFire && (backIn == Long.MIN_VALUE || tick >= backIn + COVER_FIRE_GAP) && !bot.confidence.fallsBack(tick)
                && AiSquadsBase.coversFallingBack(bot);
    }
    public boolean fallingBack() {
        return backTo != Long.MIN_VALUE && spot != null && spot.cell() == backTo && mode == Mode.TO_COVER;
    }
    void go(Bot bot, Level level, CoverQuery.Spot to, List<Vector> threats) {
        backTo = backAt = Long.MIN_VALUE;
        spot = to;
        quickLook = false;
        peeksHere = 0;
        coverPeeks = 0;
        lastPeek = Long.MIN_VALUE;
        AiBotsBase.claim(bot, spot.cell(), spot.peek());
        Vector t = threats.get(0);
        bot.mover.costs(PathSearch.Cost.sum(new ExposureCost(map(level), t.x, t.y, t.z), fireLines(level, bot.mob)));
        bot.stoop.from(t);
        bot.mover.goTo(spot.cell(), 0.35, RUN);
        mode(Mode.TO_COVER, level.getGameTime());
        covers++;
    }
    void drop(Bot bot) {
        spot = null;
        AiBotsBase.claim(bot, Long.MIN_VALUE, Long.MIN_VALUE);
        bot.mover.costs(PathSearch.Cost.NONE);
        bot.stoop.from(null);
    }

    boolean downFor(Object g) {
        return grenadeId(g) == downGrenade;
    }
    double downShield(Bot bot, long tick) {
        if (tick < throwUntil + DOWN_GETS) return downHeight;
        boolean down = downLying ? bot.prone.lying() : bot.mob.getPose() == Posture.CROUCHING;
        return down ? bot.mob.getBbHeight() : 0;
    }
    String downWhy(Bot bot, long tick) {
        return String.format(java.util.Locale.ROOT, " (%s, %d ticks after the throw, pose %s, dash %d, may lie %s, on its feet %s, mode %s, running from %s)", downLying ? "to lie" : "to crouch",
                tick - throwUntil, poseName(bot.mob.body), bot.dash.kind(tick), proneMay(bot.mob), bot.mob.onGround(), mode, dodgeFrom == null ? "none" : String.format(java.util.Locale.ROOT, "%.1f %.1f %.1f", dodgeFrom.x, dodgeFrom.y, dodgeFrom.z));
    }
    void note(Bot bot, long tick, String what) {
        event(bot, tick, what);
    }
    static boolean sits(TargetMemory.Contact c) {
        return c.parts != 0 && (c.parts & SensesBase.LEGS) == 0 && c.vx * c.vx + c.vz * c.vz <= SITS * SITS;
    }
    boolean grenade(Bot bot, Object level, Vector at, long tick, boolean lost) {
        if (!grenadesOn() || bot.grenades <= 0 || spot == null || tick < nextTry || tick - lastThrow < THROW_GAP) return false;
        if (mode != Mode.COVER && mode != Mode.PEEK && mode != Mode.HOLD || !bot.mover.arrived() || bot.prone.lying() || bot.gunner.reloading()) return false;
        Pawn m = bot.mob;
        if (waterSwims(m)) return false;
        double d = m.position().distanceTo(at);
        if (d < AiGrenadesBase.CLOSE || d > AiGrenadesBase.FAR) return false;
        AiSquadsBase.Squad<Bot> s = AiSquadsBase.squadOf(bot);
        if (s != null) for (Bot o : s.bots)
            if (o != bot && o.brain instanceof Soldier os && tick - os.lastThrow < SQUAD_THROW_GAP) return false;
        if (!AiGrenadesBase.mayPlan(level, tick)) return false;
        nextTry = tick + TRY_GAP;
        boolean close = d < AiGrenadesBase.NEAR, lie = close && proneMay(m);
        double down = !close ? 0 : lie ? Stance.PRONE_HEIGHT : m.getDimensions(Posture.CROUCHING).height();
        AiGrenadesBase.Throw<Vector> t = grenadePlan(level, m, at, false, down);
        if (t == null) return false;
        planned = t.burst();
        var g = grenadeToss(level, m, t);
        bot.grenades--;
        keepGrenades(bot);
        lastThrow = tick;
        throwUntil = tick + THROW_TICKS;
        thrown++;
        if (grenadeTrace()) throwNote = String.format(java.util.Locale.ROOT, "%s throw at %.1f blocks", close ? lie ? "a near (lying)" : "a near (crouched)" : "a", d);
        if (close) {
            downGrenade = grenadeId(g);
            downHeight = down;
            downLying = lie;
            downUntil = tick + AiGrenadesBase.FUSE + DOWN_AFTER;
            closeThrows++;
        }
        say(level, bot, AiVoiceBase.Line.FRAG_OUT, tick);
        bot.gunner.fire(false);
        why = Why.THROW;
        if (close) event(bot, tick, lost ? "a near grenade where they went out of sight, then down" : "a near grenade at one behind cover, then down");
        else event(bot, tick, lost ? "a grenade where they went out of sight" : "a grenade at one behind cover");
        return true;
    }
    boolean dodge(Bot bot, Object level, long tick) {
        Object dg = AiGrenadesBase.any(level) ? grenadeDanger(level, bot, dodgeFrom == null ? AiGrenadesBase.DANGER : AiGrenadesBase.DANGER + 3) : null;
        if (dg == null) {
            if (dodgeFrom != null) {
                dodgeFrom = null;
                refugeFrom = null;
                dodgeCell = Long.MIN_VALUE;
                dodgeTried.clear();
                if (spot == null) bot.mover.stop();
                nextQuery = tick + bot.mob.getRandom().nextInt(10);
            }
            return false;
        }
        Vector b = dangerBurst(dg);
        if (dodgeFrom == null && AiGrenadesBase.cover(voxels(level), b.x, b.y, b.z, bot.mob.getX(), bot.mob.getY(), bot.mob.getZ(), dangerOwn(dg))) return false;
        boolean first = dodgeFrom == null;
        if (first) {
            dodges++;
            say(level, bot, AiVoiceBase.Line.GRENADE, tick);
            event(bot, tick, "a grenade near: runs from it");
        }
        if (dodgeCell != Long.MIN_VALUE && bot.mover.failed()) {
            dodgeTried.add(dodgeCell);
            dodgeCell = Long.MIN_VALUE;
        }
        boolean moved = refugeFrom != null && refugeFrom.distanceToSqr(b) > 4 || dodgeCell != Long.MIN_VALUE
                && (!AiGrenadesBase.safe(voxels(level), b.x, b.y, b.z, dodgeCell, dangerOwn(dg) ? dangerClear(dg) - 1 : dangerClear(dg), dangerOwn(dg))
                        || grenadeOthersReach(level, bot.mob, b, dodgeCell));
        dodgeFrom = b;
        if ((dodgeCell == Long.MIN_VALUE || moved) && tick >= nextRefuge && AiGrenadesBase.mayRefuge(level, tick)) {
            nextRefuge = tick + REFUGE_AGAIN;
            refugeFrom = b;
            long cell = grenadeRefuge(level, bot.mob, b, dangerClear(dg), dangerOwn(dg), dodgeTried);
            if (cell != Long.MIN_VALUE) {
                dodgeCell = cell;
                if (spot != null) drop(bot);
                bot.mover.goTo(cell, 0.5, RUN);
                mode(Mode.TO_COVER, tick);
            }
        }
        if (dodgeCell == Long.MIN_VALUE) return false;
        bot.gunner.fire(false);
        throwUntil = Long.MIN_VALUE;
        why = Why.GRENADE;
        return true;
    }
    void hit(Bot bot, Object level, TargetMemory.Noise n, long tick) {
        Vector from = new Vector(n.x, n.y + 1.5, n.z);
        watch = from;
        bot.gunner.fire(false);
        bot.gunner.aim(from);
        float yaw = (float) (Math.atan2(n.z - bot.mob.getZ(), n.x - bot.mob.getX()) * acup.ntmarms.GameMath.RAD_TO_DEG) - 90F;
        bot.mob.setYHeadRot(yaw);
        bot.mob.setYRot(yaw);
        why = Why.HIT;
        say(level, bot, AiVoiceBase.Line.HIT, tick);
        event(bot, tick, "hit from out of sight: turns there");
        if (bot.memory.wasShot(n.tick)) bot.memory.shotFrom(n.x, n.y, n.z, tick);
        if (spot != null && mode != Mode.TO_COVER && ask(bot, Ask.HIT_MOVE, tick - lastHitMove > HIT_MOVE_GAP, tick)) {
            lastHitMove = tick;
            CoverQuery.Spot was = spot;
            long s = was.cell();
            spot = null;
            boolean had = !unreachable.add(s);
            CoverQuery.Spot other = query(bot, level, map(level), List.of(from), true, false);
            if (other != null && other.cell() != s) {
                go(bot, level, other, List.of(from));
                relocations++;
                why = Why.HIT_COVER;
                say(level, bot, AiVoiceBase.Line.MOVING, tick);
                event(bot, tick, "hit in its cover: other cover");
            } else {
                spot = was;
                if (!had) unreachable.remove(s);
            }
        }
        if (spot == null) {
            nextQuery = tick + QUERY_EVERY;
            if (takeCover(bot, level, map(level), List.of(from), true)) why = Why.HIT_COVER;
        }
    }
    boolean blindFire(Bot bot, Object level, Vector at, boolean aimThere, long tick) {
        Gunner g = bot.gunner;
        if (!blindOn || bot.prone.lying() || !bot.prone.pinned(tick) || g.reloading() || g.loaded() == 0) return false;
        float yaw = (float) Math.toDegrees(Math.atan2(at.z - bot.mob.getZ(), at.x - bot.mob.getX())) - 90F;
        Vector gun = bot.mob.position().add(blindMuzzle(TestPose.CROUCH, 0F, yaw, bot.mob.isLeftHanded()));
        Vector eye = bot.mob.position().add(0, crouchEyeHeight(), 0);
        if (!VoxelRay.clear(voxels(level), eye.x, eye.y, eye.z, gun.x, gun.y, gun.z, Voxel.MOVE_MASK)) gun = eye;
        if (VoxelRay.blocked(voxels(level), gun.x, gun.y, gun.z, at.x, at.y, at.z, Voxel.PROTECT_MASK) >= 0) {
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
    boolean fallBack(Bot bot, Object level, MapFake map, TargetMemory.Contact c, Vector eye, long tick) {
        if (backTo != Long.MIN_VALUE && spot != null && spot.cell() == backTo && bot.mover.arrived() && backAt == Long.MIN_VALUE) backAt = tick;
        if (backAt != Long.MIN_VALUE && tick < backAt + BACK_GAP) return false;
        if (!bot.confidence.fallsBack(tick) || tick < nextBack || bot.prone.lying() || mode == Mode.TO_COVER && !bot.mover.arrived()) return false;
        long shot = bot.memory.shotTick();
        boolean hit = shot != Long.MIN_VALUE && tick - shot < BACK_HIT;
        if (waves && !hit && !AiSquadsBase.mayMoveNow(bot)) return false;
        nextBack = tick + BACK_GAP;
        List<Vector> all = threats(bot, c, eye);
        Vector t = all.get(0);
        CoverQuery.Spot to = query(bot, level, map, all, false, true, null, Math.hypot(bot.mob.getX() - t.x, bot.mob.getZ() - t.z) + BACK_STEP);
        if (to == null || spot != null && to.cell() == spot.cell()) return false;
        boolean smoked = smoke(bot, level, t, tick);
        go(bot, level, to, all);
        backTo = to.cell();
        fallBacks++;
        if (!smoked) say(level, bot, AiVoiceBase.Line.FALLING_BACK, tick);
        event(bot, tick, smoked ? "shaken: smoke, falls back" : "shaken: falls back");
        why = Why.FALL_BACK;
        return true;
    }
    boolean breakContact(Bot bot, Object level, TargetMemory.Contact c, long tick) {
        if (c.state == TargetMemory.State.VISIBLE) smoke(bot, level, new Vector(c.x, c.y, c.z), tick);
        return ordered(bot, level, tick);
    }
    void crossing(Bot bot, long cell, double speed, @Nullable Vector look, long tick, String what) {
        moveFiring(bot, cell, speed, look, tick, what, Why.CROSS);
    }
    void moveFiring(Bot bot, long cell, double speed, @Nullable Vector look, long tick, String what, Why why) {
        moveFiring(bot, cell, speed, look, tick, what, why, 0.6);
    }
    void moveFiring(Bot bot, long cell, double speed, @Nullable Vector look, long tick, String what, Why why, double near) {
        Object level;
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
        if (c != null && c.state == TargetMemory.State.VISIBLE && !waterSwims(bot.mob)) {
            Vector at = new Vector(c.x, c.y + 1.1, c.z);
            watch = at;
            bot.gunner.aim(at);
            bot.gunner.fire(!((level = bot.mob.level()) != null) || !friendInLine(level, bot.mob, leanEye(bot.mob), at, COVER_CONE));
        } else {
            bot.gunner.fire(false);
            if (look != null) {
                watch = look;
                bot.gunner.aim(look);
            }
        }
    }
    void coverFire(Bot bot, Vector at, long tick, boolean lifted) {
        Object level;
        if ((tick + bot.mob.getId()) % COVER_EVERY == 0 && (level = bot.mob.level()) != null) {
            coverAside = 0;
            Vector eye = leanEye(bot.mob);
            double dx = at.x - eye.x, dz = at.z - eye.z, d = Math.hypot(dx, dz);
            if (d > 1e-3)
                for (double k : COVER_ASIDE) {
                    if (!friendInLine(level, bot.mob, eye, at.add(-dz / d * k, 0, dx / d * k), COVER_CONE)) {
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
        Gunner g = bot.gunner;
        if (g.loaded() == 0 && g.ammo.any()) {
            g.fire(false);
            g.reload();
            return;
        }
        g.fire(!lifted && (tick + bot.mob.getId()) % COVER_EVERY < COVER_BURST && (level = bot.mob.level()) != null
                && !friendInLine(level, bot.mob, leanEye(bot.mob), at, COVER_CONE));
    }
    boolean flank(Bot bot, Object level, TargetMemory.Contact c, long tick) {
        if (c.lostTick == flankLost || tick < nextFlank || !squadFlanks(bot, c.id) || bot.prone.lying() || mode == Mode.SEARCH
                || mode == Mode.TO_COVER && !bot.mover.arrived() || bot.confidence.holdsBack(tick))
            return false;
        Vector middle = squadMiddle(bot);
        if (middle == null || !AiSquadsBase.mayMoveNow(bot)) return false;
        if (c.lostTick != triedLost) {
            triedLost = c.lostTick;
            tried = 0;
        }
        if (tried >= FLANK_TRIES) return false;
        tried++;
        nextFlank = tick + FLANK_AGAIN;
        flankTries++;
        List<Vector> from = List.of(new Vector(c.lostX, c.lostY + 1.5, c.lostZ));
        CoverQuery.Spot to = query(bot, level, map(level), from, true, true, middle);
        if (to == null || spot != null && to.cell() == spot.cell()) return false;
        flankLost = c.lostTick;
        go(bot, level, to, from);
        quickLook = true;
        blindLost = Long.MIN_VALUE;
        flanks++;
        why = Why.FLANK;
        say(level, bot, AiVoiceBase.Line.FLANKING, tick);
        event(bot, tick, "its squad's flanker: round the side");
        return true;
    }
    void suppress(Bot bot, TargetMemory.Contact c, long tick, @Nullable Vector wayOut) {
        Object sl;
        Object level;
        CoverQuery.Spot s = spot;
        Vector slit = (sl = bot.mob.level()) != null ? bunkerSlitFor(sl, bot, c, tick) : null;
        Vector lost = slit != null ? slit : wayOut != null ? wayOut : new Vector(c.lostX, c.lostY + 1.1, c.lostZ);
        watch = lost;
        Gunner g = bot.gunner;
        g.aim(lost);
        boolean low = s.peek() == s.cell() || !s.hasPeek();
        boolean base = AiSquadsBase.baseOfFire(bot);
        why = Why.SUPPRESS;
        if (!suppressing) {
            g.fire(false);
            if (mode == Mode.PEEK || mode == Mode.HOLD) mode(Mode.COVER, tick);
            if (!bot.mover.goalIs(s.cell())) bot.mover.goTo(s.cell(), 0.35, WALK);
            boolean reload = g.loaded() >= 0 && g.loaded() < (base ? Math.min(BASE_LEFT, Math.max(1, g.capacity() / 3)) : Math.max(1, g.capacity() / 3))
                    && g.ammo.any();
            if (reload) g.reload();
            crouch = low && bot.mover.arrived();
            if (bot.mover.arrived() && !reload && !g.reloading() && g.loaded() != 0 && tick >= nextSuppress && (base || slit != null || !exitPending())) {
                suppressing = true;
                suppressSince = tick;
                burstUntil = base ? tick + BASE_BURST_MIN + bot.mob.getRandom().nextInt(BASE_BURST_MAX - BASE_BURST_MIN) : 0;
                if (base) bursts++;
                suppressions++;
                if (!low) {
                    int here = peeksHere, ofCover = coverPeeks, run = longestPeekRun;
                    long last = lastPeek;
                    peekOut(bot, lost);
                    peeksHere = here;
                    coverPeeks = ofCover;
                    longestPeekRun = run;
                    lastPeek = last;
                    mode(Mode.PEEK, tick);
                    peekSince = tick;
                } else if (base && steppedFrom == s.cell() && (level = bot.mob.level()) != null) sidestep(bot, level, lost);
                event(bot, tick, "one of its squad on the move: a burst where they went");
            }
            return;
        }
        boolean there = bot.mover.arrived();
        g.fire(there && bot.prone.upright(tick) && burst(bot, tick, false));
        if (base && there && g.coverTicks > BASE_BLOCKED && (level = bot.mob.level()) != null) {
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
    void hold(Bot bot, Object level, TargetMemory.Contact c, long tick) {
        Vector lost = new Vector(c.lostX, c.lostY + 1.1, c.lostZ), look = lookFor(bot, c, tick);
        watch = look;
        bot.gunner.fire(false);
        bot.gunner.aim(look);
        if (spot != null && (mode == Mode.PEEK || steppedFrom == spot.cell() && !bot.mover.goalIs(spot.cell()))) bot.mover.goTo(spot.cell(), 0.35, WALK);
        if (spot == null && tick >= nextQuery) {
            nextQuery = tick + QUERY_EVERY * 3;
            takeCover(bot, level, map(level), List.of(new Vector(c.lostX, c.lostY + 1.5, c.lostZ)), false);
        }
        mode(Mode.HOLD, tick);
        why = spot != null && !bot.mover.arrived() ? Why.HOLD_RUN : bot.gunner.reloading() ? Why.HOLD_RELOAD : Why.HOLD;
        if (spot == null && kneels(bot, level, look)) {
            crouch = true;
            why = Why.HOLD_KNEEL;
        }
        Gunner g = bot.gunner;
        if (spot != null && bot.mover.arrived() && (spot.peek() == spot.cell() || !spot.hasPeek())
                && !(g.loaded() >= 0 && g.loaded() < Math.max(1, g.capacity() / 3) && g.ammo.any()) && lost.distanceTo(bot.mob.position()) >= BLIND_NEAR
                && blindFire(bot, level, lost, true, tick)) return;
        if (spot != null && bot.mover.arrived() && g.loaded() >= 0 && g.loaded() < g.capacity() && g.ammo.any()) g.reload();
    }
    boolean kneels(Bot bot, Object level, Vector look) {
        Pawn m = bot.mob;
        if (bot.mover.goal() != Long.MIN_VALUE && !bot.mover.arrived() || waterSwims(m) || bot.prone.lying()) return false;
        VoxelRay.Source v = voxels(level);
        Vector up = m.position().add(0, m.getDimensions(Posture.STANDING).eyeHeight(), 0), down = m.position().add(0, crouchEyeHeight(), 0);
        boolean seesUp = VoxelRay.clear(v, up.x, up.y, up.z, look.x, look.y, look.z, Voxel.SIGHT);
        return !seesUp || VoxelRay.clear(v, down.x, down.y, down.z, look.x, look.y, look.z, Voxel.SIGHT);
    }
    void shelter(Bot bot, long cell, TargetMemory.@Nullable Contact c, long tick) {
        if (cell == Long.MIN_VALUE) {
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
            Vector at = new Vector(c.x, c.y + 1.1, c.z);
            watch = at;
            bot.gunner.aim(at);
            bot.gunner.fire(true);
        } else bot.gunner.fire(false);
    }
    static boolean fights(AiBotBase b, int target, Object brain) {
        return b.fought != null && b.fought.id == target && brain instanceof AiSoldierBase<?, ?> o && o.why == Why.FOUGHT;
    }
    boolean fought(Bot bot, Object level, long tick) {
        TargetMemory.Contact c = bot.fought;
        if (c == null) return false;
        if (tick - c.lostTick > FOUGHT_MAX || commanderHas(bot, tick) && commanderGivenSince(bot, c.lostTick)) {
            bot.fought = null;
            return false;
        }
        Vector door = entryOn() ? entryStep( bot, level, c, tick) : null;
        long room = door == null && clearingOn() ? clearingStep(bot, level, c, bot.clearedFor(c), tick) : AiClearingBase.NONE;
        if (door == null && room == AiClearingBase.NONE) {
            if (idleOf != c) {
                idleOf = c;
                idleSince = tick;
            }
            if (clearingOn() ? AiClearingBase.over(bot, level, c) || tick - idleSince > FOUGHT_IDLE : tick - c.lostTick > FOUGHT_SETTLE) bot.fought = null;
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
        Vector way = AiClearingBase.door(bot, level, c);
        watch = way != null ? way : new Vector(Block.getX(room) + 0.5, Block.getY(room) + 1.1, Block.getZ(room) + 0.5);
        bot.gunner.aim(watch);
        return true;
    }
    boolean yields(Bot bot, Object level, long room, long tick) {
        Pawn m = bot.mob;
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
        Bot by = null;
        for (Bot o : oldBots(level))
            if (o != bot && o.mob.isAlive() && o.mob.getId() < m.getId() && own(m, o.mob)
                    && Math.abs(o.mob.getX() - m.getX()) < 1.2 && Math.abs(o.mob.getZ() - m.getZ()) < 1.2 && Math.abs(o.mob.getY() - m.getY()) < 1) {
                by = o;
                break;
            }
        if (by == null) return false;
        double gx = Block.getX(room) + 0.5 - m.getX(), gz = Block.getZ(room) + 0.5 - m.getZ(), len = Math.sqrt(gx * gx + gz * gz);
        if (len < 1e-6) return false;
        yieldCell = Block.asLong(acup.ntmarms.GameMath.floor(m.getX() - gx / len * SWEEP_BACK), acup.ntmarms.GameMath.floor(m.getY() + 0.2), acup.ntmarms.GameMath.floor(m.getZ() - gz / len * SWEEP_BACK));
        yieldUntil = tick + SWEEP_YIELD;
        stuckSince = tick;
        sweepYields++;
        bot.mover.costs(PathSearch.Cost.NONE);
        bot.mover.goTo(yieldCell, 0.5, WALK);
        return true;
    }
    void search(Bot bot, Object level, TargetMemory.Contact c, long tick) {
        Vector shaft = hatchOn() ? hatchStep( bot, level, c, tick) : null;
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
        if (tick >= wayUpNext) {
            wayUpNext = tick + WAY_UP_EVERY;
            wayUp = hatchOn() ? hatchWayUp(level, bot, c) : Long.MIN_VALUE;
        }
        long up = wayUp;
        if (!wayUpTries.tried(c.id, c.lostTick)) up = Long.MIN_VALUE;
        if (up != Long.MIN_VALUE) {
            if (wayUpTries.step(tick, bot.mover.goalIs(up), bot.mover.failed(), bot.mob.onClimbable(), bot.mob.getY())) {
                if (bot.mover.goalIs(up)) bot.mover.stop();
                bot.mover.costs(PathSearch.Cost.NONE);
                bot.mover.goTo(up, 0.35, WALK);
            }
            if (wayUpTries.missed) hatchWayUpFailed(bot, level, up, wayUpTries.misses());
            searchCell = Long.MIN_VALUE;
            why = Why.SEARCH;
            watch = new Vector(Block.getX(up) + 0.5, Block.getY(up) + 1.1, Block.getZ(up) + 0.5);
            bot.gunner.aim(watch);
            return;
        }
        Vector door = entryOn() ? entryStep( bot, level, c, tick) : null;
        Vector shooter = toldAim(bot, level, c, tick);
        if (door != null) {
            searchCell = Long.MIN_VALUE;
            watch = shooter != null ? shooter : door;
            bot.gunner.aim(watch);
            return;
        }
        var cleared = bot.clearedFor(c);
        long room = clearingOn() ? clearingStep(bot, level, c, cleared, tick) : AiClearingBase.NONE;
        if (room != AiClearingBase.NONE && shooter != null) {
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
        if (room != AiClearingBase.NONE) {
            if (!yields(bot, level, room, tick) && !bot.mover.goalIs(room)) {
                searchSpots++;
                bot.mover.costs(PathSearch.Cost.NONE);
                bot.mover.goTo(room, 0.6, WALK);
            }
            searchCell = room;
            why = Why.SEARCH;
            Vector way = AiClearingBase.door(bot, level, c);
            watch = way != null ? way : new Vector(Block.getX(room) + 0.5, Block.getY(room) + 1.1, Block.getZ(room) + 0.5);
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
            long[] spots = SearchSpots.pick(map(level), voxels(level), OldVectors.of(bot.mob.getEyePosition()), c.lostX, c.lostY, c.lostZ, c.vx, c.vz, r, 1,
                    cleared, bot.mob.getRandom(), 24);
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
            Vector at = new Vector(Block.getX(searchCell) + 0.5, Block.getY(searchCell) + 1.1, Block.getZ(searchCell) + 0.5);
            watch = at;
            bot.gunner.aim(at);
        } else {
            watch = new Vector(c.lostX, c.lostY + 1.1, c.lostZ);
            bot.gunner.aim(watch);
        }
    }
    @Nullable Vector toldAim(Bot bot, Object level, TargetMemory.Contact c, long tick) {
        if (c.mateDown == Long.MIN_VALUE || tick - c.mateDown > TOLD_AIM) return null;
        Vector at = new Vector(c.lostX, c.lostY + 1.1, c.lostZ), eye = bot.mob.getEyePosition();
        if (eye.distanceToSqr(at) > TOLD_NEAR * TOLD_NEAR) return null;
        return clipMiss(level, eye, at, bot) ? at : null;
    }
    void alert(Bot bot, Object level, TargetMemory.Noise n, long tick) {
        Vector at = new Vector(n.x, n.y + 1.1, n.z);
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
            took = takeCover(bot, level, map(level), List.of(new Vector(n.x, n.y + 1.5, n.z)), true);
        }
        if (!took && spot != null && spot.hasPeek() && spot.peek() != spot.cell() && (mode != Mode.TO_COVER || bot.mover.arrived())) {
            lookOut(bot, tick);
            return;
        }
        if (mode != Mode.TO_COVER || bot.mover.arrived()) mode(Mode.ALERT, tick);
        if (took) why = n.hurt ? Why.HIT_COVER : Why.NOISE_COVER;
        else if (mode == Mode.ALERT) why = n.hurt ? Why.ALERT_HIT : n.loud ? Why.ALERT_LOUD : Why.ALERT_SOUND;
    }
    void lookOut(Bot bot, long tick) {
        CoverQuery.Spot s = spot;
        if (mode != Mode.COVER && mode != Mode.PEEK) {
            mode(Mode.COVER, tick);
            hideUntil = tick + HIDE_MIN + bot.mob.getRandom().nextInt(HIDE_MAX - HIDE_MIN);
        }
        if (mode == Mode.COVER) {
            why = Why.ALERT_HIDE;
            if (!bot.mover.goalIs(s.cell())) bot.mover.goTo(s.cell(), 0.35, WALK);
            Gunner g = bot.gunner;
            boolean reload = g.loaded() >= 0 && g.loaded() < g.capacity() && g.ammo.any();
            if (reload) g.reload();
            if (bot.mover.arrived() && !reload && !g.reloading() && ask(bot, Ask.LOOK_NOISE, tick >= hideUntil && tick >= lookAgain, tick)) {
                peekOut(bot, watch != null ? watch : leanEye(bot.mob).add(bot.mob.getLookAngle().scale(16)));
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
                if (n != null && leanSide != 0 && steppedFor != n.tick && peekPick != Long.MIN_VALUE) {
                    steppedFor = n.tick;
                    leanSide = 0;
                    bot.mover.goTo(peekPick, PEEK_AT, WALK);
                    peekSince = tick;
                    peekThere = 0;
                    event(bot, tick, "leaned out, nothing: steps out to look");
                    return;
                }
                if (n != null) {
                    checkNoise = n.tick;
                    drop(bot);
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
    void investigate(Bot bot, Object level, TargetMemory.Noise n, Vector at, long tick) {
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
            long cell = PathSearch.ground(map(level), n.x, n.y, n.z, bot.mob.getY());
            if (cell == Long.MIN_VALUE) {
                bot.memory.quiet();
                checkNoise = Long.MIN_VALUE;
                return;
            }
            bot.mover.costs(PathSearch.Cost.NONE);
            bot.mover.goTo(cell, 1.5, CREEP);
        }
    }
    boolean ordered(Bot bot, Object level, long tick) {
        if (!commanderHas(bot, tick)) return false;
        if (mode != Mode.IDLE || why != Why.ORDER) {
            bot.gunner.aim(null);
            drop(bot);
            bot.mover.stop();
            watch = null;
        }
        if (!commanderStep(bot, level, tick)) return false;
        mode(Mode.IDLE, tick);
        why = Why.ORDER;
        orderedNow = true;
        return true;
    }
    boolean wayUpStuck() {
        return wayUpTries.stuck();
    }
    boolean offLadderIdle(Bot bot, long tick) {
        Pawn m = bot.mob;
        boolean foot = m.onGround() && climbableAbove(m.body, 1)
                && climbableAbove(m.body, 2);
        if (!m.onClimbable() || m.onGround() && !foot) return false;
        if (mode == Mode.IDLE && why == Why.OFF_LADDER && bot.mover.goal() != Long.MIN_VALUE && !bot.mover.failed() && !bot.mover.noWay()) return true;
        if (tick < offLadderNext) return false;
        long off = offLadder((Object) m.level(), m, foot ? -1 : 0, OFF_LADDER_NEAR);
        if (off == Long.MIN_VALUE && !foot) off = offLadder((Object) m.level(), m, climbWay, OFF_LADDER_REACH);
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
    private boolean ashoreIdle(Bot bot) {
        boolean going = why == Why.ASHORE;
        if (waterSwims(bot.mob)) {
            if (!going) bot.mover.costs(PathSearch.Cost.NONE);
            if (shore != Long.MIN_VALUE && bot.mover.goal() == shore && (bot.mover.failed() || bot.mover.noWay())) badShore = shore;
            if (shore == Long.MIN_VALUE || shore == badShore || bot.mover.goal() != shore) shore = waterAshore(map(bot.mob.level()), bot.mob, badShore);
            if (shore != Long.MIN_VALUE) {
                bot.mover.goTo(shore, 0.35, WALK);
                why = Why.ASHORE;
                return true;
            }
        } else if (going && bot.mob.body.inWater() && bot.mover.goalIs(shore) && !bot.mover.arrived() && !bot.mover.failed()) return true;
        else shore = Long.MIN_VALUE;
        if (going) bot.mover.stop();
        return false;
    }

    void idle(Bot bot, long tick) {
        if (offLadderIdle(bot, tick)) return;
        if (mode != Mode.IDLE || why != Why.IDLE && why != Why.SENTRY && why != Why.ASHORE) {
            bot.gunner.fire(false);
            bot.gunner.aim(null);
            drop(bot);
            bot.mover.stop();
            watch = null;
        }
        mode(Mode.IDLE, tick);
        if (ashoreIdle(bot)) return;
        why = sentry(bot, tick) ? Why.SENTRY : Why.IDLE;
    }
    boolean sentry(Bot bot, long tick) {
        Pawn m = bot.mob;
        boolean fresh = tick - sentryLast > 1;
        sentryLast = tick;
        if (fresh || Math.abs(acup.ntmarms.GameMath.wrapDegrees(m.getYHeadRot() - sentryYaw)) > SENTRY_TURNED) {
            sentryBase = sentryYaw = sentryTo = acup.ntmarms.GameMath.wrapDegrees(m.getYHeadRot());
            sentryRest = sentryFrom = tick + SENTRY_AFTER;
        }
        if (bot.mover.goal() != Long.MIN_VALUE && !bot.mover.arrived() || bot.prone.lying() || waterSwims(m)
                || bot.gunner.aimPoint() != null) {
            sentryBase = sentryYaw = sentryTo = acup.ntmarms.GameMath.wrapDegrees(m.getYHeadRot());
            return false;
        }
        TargetMemory.Contact glimpse = null;
        for (TargetMemory.Contact c : bot.memory.contacts())
            if (c.state == TargetMemory.State.GLIMPSED) {
                glimpse = c;
                break;
            }
        if (glimpse != null) {
            float to = sentryYaw + acup.ntmarms.GameMath.wrapDegrees(
                    (float) Math.toDegrees(Math.atan2(glimpse.glimpseZ - m.getZ(), glimpse.glimpseX - m.getX())) - 90F - sentryYaw);
            float d = to - sentryYaw;
            sentryYaw += Math.abs(d) <= SENTRY_GLIMPSE_TURN ? d : Math.signum(d) * SENTRY_GLIMPSE_TURN;
            sentryBase = sentryTo = sentryYaw;
            sentryRest = Math.max(sentryRest, tick + SENTRY_REST_MIN);
        } else if (tick >= sentryRest) {
            float d = sentryTo - sentryYaw;
            if (Math.abs(d) <= SENTRY_TURN) {
                sentryYaw = sentryTo;
                sentryRest = tick + SENTRY_REST_MIN + m.getRandom().nextInt(SENTRY_REST_MAX - SENTRY_REST_MIN);
                float side = sentryYaw > sentryBase ? -1F : 1F;
                sentryTo = sentryBase + side * (SENTRY_NEAR + m.getRandom().nextFloat() * (SENTRY_ARC - SENTRY_NEAR));
            } else sentryYaw += Math.signum(d) * SENTRY_TURN;
        }
        Vector eye = m.getEyePosition(), at = eye.add(Vector.directionFromRotation(0F, sentryYaw).scale(16));
        lookAt(m, at.x, at.y, at.z, SENTRY_TURN * 4, 10F);
        return tick >= sentryFrom;
    }
}
