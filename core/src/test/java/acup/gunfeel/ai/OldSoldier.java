package acup.gunfeel.ai;

import java.util.List;
import org.jspecify.annotations.Nullable;
import acup.gunfeel.Vec3d;
import acup.gunfeel.ai.AiThoughtsBase.Why;
import acup.gunfeel.ai.imitation.Ask;
import static acup.gunfeel.ai.SoldierFixture.*;
import acup.gunfeel.ai.SoldierFixture.*;

/** The HEAD bodies with only fixture types and external call names substituted. */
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
            float yaw = (float) (Math.atan2(fz, fx) * acup.gunfeel.GameMath.RAD_TO_DEG) - 90F;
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
        else if (c != null && c.state == TargetMemory.State.VISIBLE && contactSits(c) && grenade(bot, level, new Vector(c.x, c.y, c.z), tick, false)) {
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
}
