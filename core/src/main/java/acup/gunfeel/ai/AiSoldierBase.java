package acup.gunfeel.ai;

import java.util.List;
import org.jspecify.annotations.Nullable;
import acup.gunfeel.GameMath;
import acup.gunfeel.PosLong;
import acup.gunfeel.Vec3d;
import acup.gunfeel.ai.AiThoughtsBase.Why;
import acup.gunfeel.ai.imitation.Ask;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.BodyControl;
import acup.gunfeel.host.EntityView;
import acup.gunfeel.host.WorldView;
import acup.gunfeel.host.Worlds;

/** A soldier's decisions; the version supplies only operations still tied to its game. */
public abstract class AiSoldierBase<B extends AiBotBase, V> {

    public enum Mode {
        IDLE, ALERT, TO_COVER, COVER, PEEK, HOLD, SEARCH
    }

    // timings, ticks
    static final int QUERY_EVERY = 20, EXPOSED_EVERY = 10, HIDE_MIN = 10, HIDE_MAX = 80, BURST_MIN = 10, BURST_MAX = 25, PEEK_BLIND = 20;

    /** heard only, in cover: ticks between two looks out the way the noise came from */
    static final int LOOK_AGAIN_MIN = 60, LOOK_AGAIN_MAX = 120;

    /**
     * the paces, as the move's speed modifier: it goes twice into the game's push, so over the ground a walk is 0.19
     * blocks a tick, a march (the staff's way to a fight, StaffMove) 0.27, a jog, and a run 0.32, a sprint
     */
    static final double RUN = 1.3, MARCH = 1.2, WALK = 1.0, CREEP = 0.7;

    /** how near a peek's middle it must stand: a peek a block aside from cover sees round it only about there */
    static final double PEEK_AT = 0.1;

    /** where it aims, as parts of the target's height (chest, head, legs), and half a part's height */
    static final double CHEST = 0.6, HEAD = 0.9, LEGS = 0.2, PART_HALF = 0.14;

    /** the least half-height of a part, blocks: a lying target's (0.6 high) parts are not a hair wide */
    static final double PART_HALF_MIN = 0.2;

    /** whether it aims at the part it sees (off only for the stands' "before": the chest always) */
    static boolean aimParts = true;

    Mode mode = Mode.IDLE;

    long modeSince;

    CoverQuery.@Nullable Spot spot;

    long nextQuery, nextExposedCheck, hideUntil, burstUntil, peekSince, nextSearchPick;

    long searchCell = Long.MIN_VALUE;

    /** the fight under way: since when, the last tick a target was in sight; a burst where it stands till answerUntil */
    long engagedTick, lastCombat = Long.MIN_VALUE / 2, answerUntil;

    /** for the debug view: where it watches or goes */
    @Nullable
    V watch;

    // for the stands
    public int covers, relocations, bursts, searchSpots, shifts;

    /** ticks it holds fire with one of its own in the line before it moves */
    static final int BLOCKED_MOVE = 20;

    /** ticks a friend may stand in the line of its answering burst before it steps aside */
    static final int ANSWER_BLOCKED = 5;

    /** ticks between moves to other cover for hits in cover (a burst hits many times) */
    static final int HIT_MOVE_GAP = 40;

    /** lying down: never closer than NEVER blocks to the target; in the open from FAR on (or pinned down) */
    static final double PRONE_NEVER = 10, PRONE_FAR = 30;

    /** no target in sight this long, and one seen is a new fight, ticks */
    static final int ENGAGE_GAP = 100;

    /** a new fight lasts this long for its first hide in cover (a look out soon), ticks */
    static final int FRESH = 200, FRESH_HIDE_MIN = 5, FRESH_HIDE_MAX = 10;

    /** a target that looks within this of it (cosine of 20 degrees) has seen it: answered at any range */
    static final double WATCHED_COS = 0.9397;

    /** on its way to cover with a target in sight this near (times the skill's answerNear) it walks there firing */
    static final double NEAR_WALK = 1.5;

    /** a hit or a shot close past it in a fight: other cover at this chance (not twice within SHIFT_GAP ticks) */
    static final float SHIFT_HIT = 0.7F;

    /** looked out of one cover 2 or 3 times: other cover at this chance; FROM_ONE times from one place, FROM_COVER out of one cover: for sure */
    static final float SHIFT_PEEKS = 0.4F;

    static final int FROM_ONE = 4, FROM_COVER = 5, SHIFT_GAP = 60;

    /** in cover, it looks for a better place every so often, ticks */
    static final int BETTER_MIN = 160, BETTER_MAX = 300;

    /** a target out of sight this long after it has looked for it (or with no cover to look from), it goes for them, ticks */
    static final int PUSH_MIN = 80, PUSH_MAX = 120;

    /** a noise looked into: near enough this many blocks, it is checked; given up after CHECK_FOR ticks */
    static final double CHECKED = 3;

    static final int CHECK_FOR = 600;

    /** other threats a cover is weighed against in a fight, at most */
    static final int MORE = 3;

    /** falling back (AiConfidence.fallsBack): cover at least this much farther from the threat than it is, blocks */
    static final double BACK_STEP = 6;

    /** a moment in each cover it falls back to, firing, before the next; a fall back asked for at most this often, ticks */
    static final int BACK_GAP = 30;

    /** falling back: hit within this many ticks, it goes without waiting for cover */
    static final int BACK_HIT = 20;

    /** cover fire for one of its squad falling back: out again at most this soon after it was back in, ticks */
    static final int COVER_FIRE_GAP = 20;

    /** off only for the stands' "before": falling back, none waits for one of its squad to cover it; none looks out early to cover it */
    static boolean waves = true, coverFire = true;

    /** what it decided last and why (the debug view, the journal): set where it decides, it changes nothing */
    Why why = Why.IDLE;

    /** what the decision journal said of it last */
    final AiThoughtsBase thoughts;

    void mode(Mode m, long tick) {
        if (mode != m) {
            mode = m;
            modeSince = tick;
            if (m != Mode.PEEK) leanSide = 0;
        }
    }

    /** out at its peek: the way it leans round the corner (AiPose lean), 0: a step aside instead */
    byte leanSide;

    /** the peek it looked out from last (its cell; leaned: the one it leaned toward) */
    long peekPick = Long.MIN_VALUE;

    /** the noise (its tick) it stepped out to its peek for after a lean saw nothing */
    long steppedFor = Long.MIN_VALUE;

    /** the tick it last put its own leaned boxes for shots at it (AiLean.boxes) */
    long leanBoxes = Long.MIN_VALUE;

    // for the stands: looks out leaning, and stepping aside
    public int leans, steps;

    /**
     * Out to look or fire round its cover: a step toward the corner and a lean round it, if its eye out there sees the
     * place it looks at (and a leaned head can be shot: AiLean.may); else, as before, a step to its peek.
     */
    void peekOut(B bot, V at) {
        Object level;
        long pick = choosePeek(bot, at);
        peekPick = pick;
        long cell = spot.cell();
        leanSide = 0;
        int px = PosLong.blockX(pick) - PosLong.blockX(cell), pz = PosLong.blockZ(pick) - PosLong.blockZ(cell);
        if (leanMay() && !bot.prone().lying() && (px != 0 || pz != 0) && PosLong.blockY(pick) == PosLong.blockY(cell)
                && (level = serverLevel(bot)) != null) {
            double l = Math.sqrt(px * px + pz * pz), ox = px / l * AiLeanBase.STEP, oz = pz / l * AiLeanBase.STEP;
            double x = PosLong.blockX(cell) + 0.5 + ox, z = PosLong.blockZ(cell) + 0.5 + oz, fx = vectors.x(at) - x, fz = vectors.z(at) - z;
            float yaw = (float) (atan2(fz, fx) * GameMath.RAD_TO_DEG) - 90F;
            // the corner on its right, facing the place (its right: (-fz, fx)), or on its left
            byte side = -px * fz + pz * fx > 0 ? AiLeanBase.FULL : (byte) -AiLeanBase.FULL;
            V eye = add(vectors.make(x, PosLong.blockY(cell), z), eyeOffset(AiPoseBase.STAND, side / 100F, yaw, bot.body.eyeHeight(Stance.STAND)));
            if (SensesBase.clearLine(voxels(level), null, vectors.x(eye), vectors.y(eye), vectors.z(eye), vectors.x(at), vectors.y(at), vectors.z(at))) {
                leanSide = side;
                leans++;
                bot.mover().goTo(cell, PEEK_AT, WALK, ox, oz);
                return;
            }
        }
        steps++;
        bot.mover().goTo(pick, PEEK_AT, WALK);
    }

    public Mode mode() {
        return mode;
    }

    public CoverQuery.@Nullable Spot spot() {
        return spot;
    }

    public @Nullable V watch() {
        return watch;
    }

    /** the cell it searches now (Long.MIN_VALUE: none) */
    public long searchCell() {
        return searchCell;
    }

    /** cover cells it could not get to lately: not offered again for a while */
    final it.unimi.dsi.fastutil.longs.LongOpenHashSet unreachable = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();

    long unreachableSince;

    /** a hit it has turned to already */
    long hitSeen = Long.MIN_VALUE;

    /** the loss (its lostTick) it has looked out for already and not seen them: it waits now */
    long blindLost = Long.MIN_VALUE;

    /**
     * The share of soldiers that watch where a target they lost may come out again rather than where it went (the
     * owner: "half wait where I went, half where I may come out"; each its own chance, so all or none may)
     */
    static final float EXIT_SHARE = 0.5F;

    static float exitShare = EXIT_SHARE;

    /**
     * The loss it chose for (the target and its lostTick), whether it chose the exit, the place it watches from that the
     * exit was found for (its peek or cover cell; WHERE_IT_STANDS without cover), and the exit: null for where they went
     */
    int exitId = Integer.MIN_VALUE;

    long exitFor = Long.MIN_VALUE, exitFrom = Long.MIN_VALUE;

    boolean exitWanted;

    /** where the loss it chose for was (its squad mates match their losses to it: sameLoss) */
    double exitLostX, exitLostZ;

    @Nullable V exit;

    static final long WHERE_IT_STANDS = Long.MIN_VALUE + 1;

    /** exits it chose to watch (the stands) */
    public int exits;

    /** when it may ask for a fall back again; the cover it falls back to (Long.MIN_VALUE: none); falls back so far (the stands) */
    long nextBack, backTo = Long.MIN_VALUE, backAt = Long.MIN_VALUE, backIn = Long.MIN_VALUE;

    /** swimming with no cover: where it gets out, and the last such place it could not get to */
    long shore = Long.MIN_VALUE, badShore = Long.MIN_VALUE;

    public int fallBacks;

    /** its last smoke grenade (AiSmoke), the tick */
    long lastSmoke = Long.MIN_VALUE / 2;

    /** hurt, a medic to come: its next look for cover (AiMedic.waits) */
    long nextWounded;

    static final int WOUNDED_GAP = 40;

    long peekThere;

    /** heard only, in cover: when it looks out again */
    long lookAgain;

    /** the place it looked out from last, and how many times running from that one */
    long lastPeek = Long.MIN_VALUE;

    int peeksHere, coverPeeks;

    /** the burst over low cover last counted as a look out, and the one after which other cover was last thought of */
    long lowBurst, lowAsked;

    /** the stands: times it left low cover after its bursts over it */
    public int lowShifts;

    /** the noise (its tick) it goes to see after a look out found nothing */
    long checkNoise = Long.MIN_VALUE;

    /** the last tick a hit in cover sent it to other cover */
    long lastHitMove = Long.MIN_VALUE / 2;

    long lastShift = Long.MIN_VALUE / 2, nextBetter, pushLost = Long.MIN_VALUE, pushAt;

    // for the stands: the most looks out running from one place
    public int longestPeekRun;

    // ------------------------------------------------------------------ in a squad (AiSquads)
    /** the loss (its lostTick) it went round the side for already; when it looks for flanking cover again */
    long flankLost = Long.MIN_VALUE, nextFlank;

    /** none found: it looks again this many ticks on (it moved, or the others did), FLANK_TRIES times a loss at most */
    static final int FLANK_AGAIN = 40, FLANK_TRIES = 3;

    /** the loss it looked for flanking cover for, and how many times */
    long triedLost = Long.MIN_VALUE;

    int tried;

    /** how far from it flanking cover may be, blocks (round the side is further than cover straight behind it) */
    static final double FLANK_RADIUS = 24;

    /** on its way to flanking cover: a short hide there, then a look out */
    boolean quickLook;

    /** out (or up over low cover) for a burst at the place a target went out of sight, since when; the next one */
    boolean suppressing;

    long suppressSince, nextSuppress;

    /** ticks between two bursts at the place, for those on the move */
    static final int SUPPRESS_GAP_MIN = 40, SUPPRESS_GAP_MAX = 60;

    /**
     * the squad's base of fire (AiRole.BASE): its burst at the place, the gap to its next, ticks (a player's
     * suppression scale falls from full to none in 5 seconds: these keep it up); it reloads with fewer rounds left
     */
    static final int BASE_BURST_MIN = 40, BASE_BURST_MAX = 70, BASE_GAP_MIN = 8, BASE_GAP_MAX = 16, BASE_LEFT = 12;

    /** its cover in the way of its burst this long: a step aside, ticks; the cover it stepped out from */
    static final int BASE_BLOCKED = 8;

    long steppedFrom = Long.MIN_VALUE;

    // for the stands: flanks it went on, bursts at a place it fired for those on the move
    public int flanks, flankTries, suppressions;

    /** the stands: shots fired to keep a target's head down (suppress), and ticks such fire was held for one of its own in the line */
    static int suppressShots, suppressHolds;

    /** the stands count them (AiCheck) */
    static boolean counting;

    /** a grenade: it stands this long while its arm goes over (the pose's throw), ticks */
    static final int THROW_TICKS = 12;

    /** a grenade at most this often, ticks; one of its squad's this long before: none */
    static final int THROW_GAP = 200, SQUAD_THROW_GAP = 100;

    /** a throw tried at most this often (one that fell short of the place: none), ticks */
    static final int TRY_GAP = 40;

    /** thrown at a target lost this long ago at least (gone behind cover, not out for a moment), ticks; at most: till it is no longer lost */
    static final int LOST_FIRST = 20;

    /** thrown at a target in sight with its legs hidden (behind low cover) moving no faster than this, blocks a tick */
    static final double SITS = 0.05;

    long throwUntil = Long.MIN_VALUE, lastThrow = Long.MIN_VALUE / 2, nextTry = Long.MIN_VALUE;

    /** after a near throw: down behind its cover till this grenade (its id) has gone off, this high, at most till then */
    int downGrenade = -1;

    double downHeight;

    boolean downLying;

    long downUntil = Long.MIN_VALUE;

    /** a near throw's grenade gone off this many ticks after its fuze at the latest: up again */
    static final int DOWN_AFTER = 10;

    /** ticks from its arm's end till it is down (the mind asks, the legs lie down after it), and one more */
    static final int DOWN_GETS = 2;

    /**
     * ticks: shot or one near in sight, it gets up only while its grenade is this far from going off (time to run out
     * of the blast's reach from a near throw); later it keeps down till it has
     */
    static final int UP_BEFORE = 40;

    /** the stands: near throws */
    public int closeThrows;

    /** running from a grenade: the burst it runs from (null: it does not), where to */
    @Nullable V dodgeFrom;

    /** the burst its refuge was sought from (the burst is worked out again as the grenade flies, hops off a mob, rolls) */
    @Nullable V refugeFrom;

    long dodgeCell = Long.MIN_VALUE, nextRefuge = Long.MIN_VALUE;

    /** the stands: the cell it runs to from a grenade (Long.MIN_VALUE: none) */
    long dodgeCell() {
        return dodgeCell;
    }

    /** the stands: the burst it runs from (null: none) */
    @Nullable V dodgeFrom() {
        return dodgeFrom;
    }

    /** refuges it could not get to, this run */
    final it.unimi.dsi.fastutil.longs.LongOpenHashSet dodgeTried = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();

    /** a refuge looked for again at most this often, ticks */
    static final int REFUGE_AGAIN = 10;

    // for the stands: grenades it threw, grenades it ran from
    public int thrown, dodges, smoked;

    /** where its last grenade was to burst (the stands) */
    public @Nullable V planned;

    /** the stands: its last throw, near or not, and how it got up from it */
    String throwNote = "-";

    public void tick(B bot, long tick) {
        crouch = false;
        bot.gunner().blind = false;
        bot.gunner().low = false;
        orderedNow = false;
        if (!bot.body.climbing() || bot.body.onGround()) climbWay = 0;
        else if (Math.abs(motionY(bot.body)) > 0.05) climbWay = motionY(bot.body) > 0 ? 1 : -1;
        decide(bot, tick);
        if (orderedNow) {
            orderGoal = bot.mover().goal();
            orderAim = gAimPoint(bot.gunner());
        } else if (orderGoal != Long.MIN_VALUE || orderAim != null) {
            // its order over (done with, given up, held back, or something else to see to): the order's walk and look
            // end with it, unless what it does now set its own
            if (orderGoal != Long.MIN_VALUE && bot.mover().goal() == orderGoal) bot.mover().stop();
            if (orderAim != null && gAimPoint(bot.gunner()) == orderAim) gAim(bot.gunner(), null);
            orderGoal = Long.MIN_VALUE;
            orderAim = null;
        }
        // sliding or rolling: no shot (pose-contract §4)
        if (bot.dash().on(tick)) gFire(bot.gunner(), false);
        body(bot, tick);
        if (thoughtsOn()) thoughtsNote(bot, tick);
    }

    /** it went by its side's order this tick (AiCommander); the walk and the look the order set it last */
    boolean orderedNow;

    long orderGoal = Long.MIN_VALUE;

    @Nullable V orderAim;

    /** this tick it keeps low behind low cover (the decision sets it; standing unless it does) */
    boolean crouch;

    /** down on its knees this tick (AiMarksman between its shots) */
    void crouch(boolean on) {
        crouch = on;
    }

    /** reloading the last tick (a reload begun calls out) */
    boolean wasReloading;

    /** ticks it rises before a burst over low cover */
    static final int RISE = 5;

    /** behind low cover: it fires from down low, its line from there clear */
    boolean lowFire;

    /** the pause between bursts over low cover (burst) */
    static final int BURST_PAUSE = 20;

    /**
     * Its body as decided this tick: down low behind low cover or running low past it (AiStoop), else standing where
     * there is room to (lying is AiProne's); and the pose the clients draw (AiPose), set before the game's pose, so the
     * crouching size (MixinAiProneSize) finds it.
     */
    void body(B bot, long tick) {
        Body m = bot.body;
        boolean lying = bot.prone().lying();
        boolean stoop = bot.stoop().want(m, bot.mover(), lying, voxels(m.level()), tick);
        // down low under something lower than its standing height: it stays low (a player cannot stand up there either)
        boolean low = crouch || stoop || bot.dash().on(tick) || !lying && m.stance() == Stance.CROUCH && !standingFree(world(m.level()), m);
        AiGunnerBase g = bot.gunner();
        boolean reloading = g.reloading();
        if (reloading && !wasReloading) say(m.level(), bot, AiVoiceBase.Line.RELOADING, tick);
        wasReloading = reloading;
        boolean aiming = gWantsFire(g) || mode == Mode.PEEK;
        // held up over its cover with no look along it: the arms the pose layer draws for that (blind fire)
        boolean blind = g.blind && low;
        // a slide or a roll is the action while it lasts, over all else (pose-contract §4)
        byte dash = bot.dash().kind(tick);
        // a sign with the free hand, a hand to a door: only with nothing else for its hands to do (not aiming, a peek
        // too, nor firing blind)
        boolean sign = tick < bot.gestureAt + bot.gestureTicks && !aiming && !blind && !lying;
        poseSet(m, poseAction(poseAlert(poseArms(poseLean(poseStance(pose(m), lying ? AiPoseBase.PRONE : low ? AiPoseBase.CROUCH : AiPoseBase.STAND), (byte) (lying || low || mode != Mode.PEEK ? 0 : leanSide), tick), blind ? AiPoseBase.BLIND : aiming ? AiPoseBase.AIM : tick <= bot.stackUntil && AiBotBase.gestures() ? AiPoseBase.STACK : AiPoseBase.HOLD), mode == Mode.IDLE ? AiPoseBase.CALM : AiPoseBase.FIGHT), dash != AiPoseBase.NONE ? dash : tick < throwUntil ? AiPoseBase.THROW : reloading ? AiPoseBase.RELOAD : sign ? bot.gesture : AiPoseBase.NONE,
                        (int) (dash != AiPoseBase.NONE ? bot.dash().since() : sign && tick >= throwUntil && !reloading ? bot.gestureAt : tick),
                        (short) (dash != AiPoseBase.NONE ? AiDashBase.TICKS : tick < throwUntil ? THROW_TICKS : reloading ? g.reloadTicks() : sign ? bot.gestureTicks : 0)));
        if (!lying) {
            byte want = low ? Stance.CROUCH : Stance.STAND;
            if (m.stance() != want) control.stance(m, want);
        }
        // after the game's pose: the boxes are kept for this pose and size
        leanBoxes = leanBoxes(m.level(), m, aiming, leanBoxes, tick);
    }

    /**
     * No one near: it stops thinking where it stands, and its body is not left leaned out or aiming for as long as it
     * sleeps (the clients would draw it so, and its own boxes for shots would stay leaned). An action ends by itself
     * (the clients play it its ticks); the stance stays the game's pose (lying, crouching).
     */
    public void sleep(B bot, long tick) {
        Body m = bot.body;
        poseSet(m, poseAlert(poseArms(poseLean(pose(m), (byte) 0, tick), AiPoseBase.HOLD), AiPoseBase.CALM));
        leanBoxes = leanDrop(m.level(), m, leanBoxes);
    }

    void decide(B bot, long tick) {
        Object level;
        if ((level = serverLevel(bot)) == null) return;
        // its ways keep out of the fire of slits its foes are behind (AiBunker), whatever it is doing
        bot.mover().avoid(PathSearch.Cost.sum(bunkerAvoid(bot, level, tick), hatchAvoid(bot, level, tick)));
        if (tick - unreachableSince > 400) {
            unreachable.clear();
            unreachableSince = tick;
        }
        // its cover out of reach, whatever it was doing (on its way, holding, back in from a peek): other cover
        if (spot != null && bot.mover().failed() && bot.mover().goal() == spot.cell()) {
            unreachable.add(spot.cell());
            drop(bot);
            nextQuery = tick;
            event(bot, tick, "cover out of reach: gives it up");
        }
        // a grenade it knows of to burst near it: it runs, whatever it was doing
        if (dodge(bot, level, tick)) return;
        // throwing: it stands while its arm goes over
        if (tick < throwUntil) {
            gFire(bot.gunner(), false);
            return;
        }
        // its near throw: down behind its cover till that has gone off (it lies if it may, else it crouches)
        if (downGrenade != -1) {
            Body g = entities(level).byId(downGrenade);
            // shot, or one of them in sight near: it is up to that (and runs from its grenade as from any) while it can
            TargetMemory.Noise hn = bot.memory.noise();
            TargetMemory.Contact near = bot.memory.focus(bot.body.x(), bot.body.z());
            boolean roused = hn != null && hn.hurt && hn.tick != hitSeen || near != null && near.state == TargetMemory.State.VISIBLE
                    && distanceToSqr(bot.body, near.x, near.y, near.z) < BLIND_NEAR * BLIND_NEAR;
            // too late to run: down it stays
            if (roused && downUntil - DOWN_AFTER - tick < UP_BEFORE) roused = false;
            if (roused && grenadeTrace()) throwNote += String.format(java.util.Locale.ROOT, "; up %d ticks before its burst (%s)", downUntil - DOWN_AFTER - tick,
                    hn != null && hn.hurt && hn.tick != hitSeen ? "shot" : "one near in sight");
            if (g != null && !g.removed() && tick < downUntil && !roused) {
                gFire(bot.gunner(), false);
                if (downLying) bot.prone().want();
                else crouch = true;
                return;
            }
            downGrenade = -1;
        }
        // its squad's supplier on a run to one that is short (AiSupply): nothing else till it has handed over
        if (supplyStep(bot, level, tick)) return;
        // its squad's medic on its way to one hurt, or treating them (AiMedic)
        if (medicStep(bot, level, tick)) {
            why = Why.MEDIC;
            return;
        }
        // a river to cross to a foe: at the water's edge for its wave, or over with it (AiCrossing)
        if (crossingStep(bot, level, tick)) return;
        // its side's thrower at a bunker's slit: beside it, out to throw, back (AiBunker)
        if (bunkerStep(bot, level, tick)) return;
        // on its side's way down a shaft, on the ladder: on down whatever it sees, firing (no cover on a ladder) (AiHatch)
        if (hatchOnLadder(bot, level, tick)) return;
        TargetMemory.Contact c = bot.memory.focus(bot.body.x(), bot.body.z());
        // a new foe in sight: the building fought in before is no more what it goes after
        if (c != null && c.state == TargetMemory.State.VISIBLE) bot.fought = null;
        TargetMemory.Noise n = bot.memory.noise();
        // a burst at the place for those on the move goes on only while the decision below is that again
        boolean wasSuppressing = suppressing;
        suppressing = false;
        // going in, just through the way in: its gun on the dead corner of its side, whatever it heard or was hit by
        // (one of it killed in there: those not in yet hold by the way in, guns on the killer); a foe in sight it fights
        if (entryOn() && (c == null || c.state != TargetMemory.State.VISIBLE)) {
            Look<V> look = entryEntering(bot, level, tick);
            // (a hit is not let go: after its corner it turns to it; holding, or on its killed one's killer, it takes it
            // at once; another entry's grenade out near it, it keeps from that first)
            if (look != null && look.why() != Why.ENTRY_CORNER && n != null && n.hurt && n.tick != hitSeen) look = null;
            if (look != null && (entryHolds(bot, level) || bunkerHolds(bot, level))) look = null;
            if (look != null) {
                if (spot != null) drop(bot);
                mode(Mode.SEARCH, tick);
                why = look.why();
                watch = look.at();
                gAim(bot.gunner(), look.at());
                gFire(bot.gunner(), false);
                return;
            }
        }
        // shot from where it does not look: it turns there, and its cover, seen into from there, is no cover
        if (n != null && n.hurt && n.tick != hitSeen && (c == null || c.state != TargetMemory.State.VISIBLE)) {
            hitSeen = n.tick;
            hit(bot, level, n, tick);
            return;
        }
        // its entry's grenade out, not burst yet: at its place beside the way in, whatever it sees (AiEntry)
        Long shelter = entryOn() ? entrySheltered(bot, level) : null;
        if (shelter != null) {
            shelter(bot, shelter, c, tick);
            return;
        }
        // another of its side's entry's grenade out (or one in through a bunker's slit), it behind blocks from the burst in its
        // reach: it stays where it is (AiEntry, AiBunker)
        if (entryOn() && entryHolds(bot, level) || bunkerHolds(bot, level)) {
            shelter(bot, Long.MIN_VALUE, c, tick);
            return;
        }
        // its entry's thrower, no foe in its sight and not shot at since its throw began: to the opening and the grenade
        // in, whatever it heard or lost sight of (in sight: it fights; shot at: it takes cover as ever) (AiEntry)
        if (entryOn() && (c == null || c.state != TargetMemory.State.VISIBLE)) {
            V door = entryThrowing(bot, level, tick);
            if (door != null) {
                if (spot != null) drop(bot);
                mode(Mode.SEARCH, tick);
                why = Why.SEARCH;
                watch = door;
                gAim(bot.gunner(), door);
                gFire(bot.gunner(), false);
                return;
            }
        }
        // going round for its side's pair, the foe still far: on round by the order, not into a fight from here (C4)
        if (c != null && goesRound(bot, c, tick) && ordered(bot, level, tick)) {
        }
        // pinned down and sent back by its staff (C5, Break contact): a smoke between it and the foe, then back by the order
        else if (c != null && breaksContact(bot, tick) && breakContact(bot, level, c, tick)) {
        }
        // in sight, sitting behind low cover (its legs hidden, still): a grenade over it
        else if (c != null && c.state == TargetMemory.State.VISIBLE && contactSits(c) && grenade(bot, level, vectors.make(c.x, c.y, c.z), tick, false)) {
        }
        else if (c != null && c.state == TargetMemory.State.VISIBLE) combat(bot, level, c, tick);
        // its squad's flanker: round the side of the place they went out of sight, to cover that sees it
        // (not into a room ahead of those that go in together: AiEntry)
        else if (c != null && c.state != TargetMemory.State.VISIBLE && !(entryOn() && entryRoomed(bot, level, c, tick)) && flank(bot, level, c, tick)) {
        }
        // gone behind cover a moment ago: a grenadier's shell where they went (AiGrenadier), else a grenade over it
        else if (c != null && c.state == TargetMemory.State.LOST && tick - c.lostTick >= LOST_FIRST && grenadierStep(bot, level, c, tick))
            why = Why.GRENADIER;
        else if (c != null && c.state == TargetMemory.State.LOST && tick - c.lostTick >= LOST_FIRST
                && grenade(bot, level, vectors.make(c.lostX, c.lostY, c.lostZ), tick, true)) {
        }
        // out of sight a while, looked for already (or no cover to look from): it goes for them
        else if (c != null && c.state == TargetMemory.State.LOST && pushes(bot, c, tick)) search(bot, level, c, tick);
        // one of its squad on the move: it keeps the place they went out of sight under fire, a burst every few seconds;
        // one that watches where they may come out fires at that way out instead (where they went is behind a wall from
        // there: the likely place of the enemy, as an overwatch's fire goes for a bound)
        // (its base of fire goes on while the wait has turned into a search: the one gone round is still on its way)
        else if (c != null && (c.state == TargetMemory.State.LOST || c.state == TargetMemory.State.SEARCH && mode != Mode.SEARCH && AiSquadsBase.baseOfFire(bot))
                && spot != null && (mode == Mode.COVER || mode == Mode.PEEK || mode == Mode.HOLD)
                && (wasSuppressing || squadSuppresses(bot, c, tick))) {
            suppressing = wasSuppressing;
            suppress(bot, c, tick, AiSquadsBase.baseOfFire(bot) || !watchesExit(bot, c, tick) ? null : exit);
        }
        // lost from sight because it went into cover itself: it goes on hiding and looking out where they were
        else if (c != null && c.state == TargetMemory.State.LOST && spot != null && c.lostTick != blindLost
                && (mode == Mode.TO_COVER || mode == Mode.COVER || mode == Mode.PEEK)) coverCycle(bot, c, tick);
        else if (c != null && c.state == TargetMemory.State.LOST) hold(bot, level, c, tick);
        // its flank under way when the wait turned into a search: it gets there and looks out first
        else if (c != null && c.state == TargetMemory.State.SEARCH && c.lostTick == flankLost && spot != null && c.lostTick != blindLost
                && (mode == Mode.TO_COVER || mode == Mode.COVER || mode == Mode.PEEK)) coverCycle(bot, c, tick);
        // two of a squad at most go after one target; the rest watch where it went
        // holding back (AiConfidence): it does not go after it, it watches; one already on its way goes on
        else if (c != null && c.state == TargetMemory.State.SEARCH && (mode == Mode.SEARCH || squadMayHunt(bot, c.id) && !bot.confidence.holdsBack(tick)))
            search(bot, level, c, tick);
        else if (c != null && c.state == TargetMemory.State.SEARCH) {
            // waiting its turn while two of its side search for it: it keeps it in mind meanwhile (not one holding
            // back, nor one kept back for another reason: those forget it as before)
            if (!bot.confidence.holdsBack(tick) && AiSquadsBase.othersHuntIt(bot, c.id)) bot.memory.waitKeep(c, tick);
            hold(bot, level, c, tick);
        }
        // knows of no one, a foe it knew of fallen in a building a moment ago: in and through its rooms (there may be more)
        // (as one going after a lost target: no more than HUNTERS of its side, its base of fire, marksman, grenadier and
        // one holding back stay)
        else if (c == null && bot.fought != null && !bot.confidence.holdsBack(tick) && (why == Why.FOUGHT || squadMayHunt(bot, bot.fought.id)) && fought(bot, level, tick)) {
        }
        else if (n != null) alert(bot, level, n, tick);
        // knows of no one: its side's commander's order, if it has one (AiCommander)
        else if (ordered(bot, level, tick)) {
        }
        else idle(bot, tick);
    }

    // ------------------------------------------------------------------ in sight

    void combat(B bot, Object level, TargetMemory.Contact c, long tick) {
        V eye = vectors.make(c.x, c.y + 1.5, c.z);
        double dist = vectors.distanceTo(position(bot.body), vectors.make(c.x, c.y, c.z));
        // in sight: its eye follows the target tick by tick (looks for it come every few ticks; once they lose it,
        // this is not run and it aims where it went)
        Body seen = entities(level).byId(c.id);
        V chest = seen != null ? add(position(seen), 0, seen.bbHeight() * CHEST, 0) : vectors.make(c.x, c.y + 1.1, c.z);
        watch = chest;
        AiGunnerBase g = bot.gunner();
        if (seen != null) {
            // at what it saw of them at its last look: the whole body at the chest; else the middle of what shows
            // (head and chest over a low wall, chest and legs under a beam), or the one part; less than the whole
            // body, the trigger waits for that alone
            int parts = c.parts == 0 || !aimParts ? SensesBase.WHOLE : c.parts;
            double half = parts == SensesBase.WHOLE ? AiAim.HALF_HEIGHT : Math.max(PART_HALF_MIN, PART_HALF * seen.bbHeight());
            // one leaning round a corner: the part where the lean has it (its head out past the corner)
            if (seen.living() && leanFrac(seen) != 0F)
                gTrack(g, c.id, leanPoint(seen, aimAt(parts) * seen.bbHeight()), 0, half, tick);
            else gTrack(g, c.id, chest, (aimAt(parts) - CHEST) * seen.bbHeight(), half, tick);
        } else gAim(g, chest);
        // a new fight (nobody in sight a while): a target near, or one that looks at it, it answers with a burst where
        // it stands before it goes for cover, as a soldier answers a contact; far off and unseen, cover first
        AiSkill skill = AiSkill.current();
        if (tick - lastCombat > ENGAGE_GAP) {
            engagedTick = tick;
            if (seen != null) say(level, bot, AiVoiceBase.Line.CONTACT, tick);
            boolean onTheWay = spot == null || mode == Mode.TO_COVER && !bot.mover().arrived();
            boolean watched = seen != null && watches(seen, bot.body);
            answerUntil = onTheWay && (dist <= skill.answerNear() || watched) ? tick + answerTicks(bot, skill) : 0;
        }
        lastCombat = tick;
        if (tick < answerUntil) {
            // one of its own in the line: no burst from here, a step aside at once (as fights here do, later)
            if (g.blockedTicks > ANSWER_BLOCKED) {
                answerUntil = 0;
                g.blockedTicks = 0;
                gFire(g, false);
                // on its way to cover: on to it (out of the line as well); with none, a step aside, and no cover query
                // to take it back before it gets there
                if (spot == null) {
                    sidestep(bot, level, chest);
                    nextQuery = tick + QUERY_EVERY;
                    event(bot, tick, "friend in the line of its answer: a step aside");
                } else event(bot, tick, "friend in the line of its answer: on to cover");
                return;
            }
            if (bot.mover().goal() != Long.MIN_VALUE) bot.mover().stop();
            gFire(g, true);
            why = Why.ANSWER;
            return;
        }
        TacticalMapBase map = map(level);
        // shaken: back to cover farther off, one wave of its squad at a time
        if (fallBack(bot, level, map, c, eye, tick)) return;
        // hurt, a medic of its squad to treat it: to cover where the medic can come, and it waits there (AiMedic)
        if (wounded(bot, level, map, c, eye, tick)) return;
        // a marksman with a target far off: from its perch (AiMarksman)
        if (marksmanStep(bot, level, c, tick)) {
            why = Why.MARKSMAN;
            return;
        }
        // a grenadier: its shells lobbed at them (AiGrenadier)
        if (grenadierStep(bot, level, c, tick)) {
            why = Why.GRENADIER;
            return;
        }
        // hit, or a shot close past it: often other cover
        TargetMemory.Noise hurt = bot.memory.noise();
        if (hurt != null && hurt.hurt && hurt.tick != hitSeen) {
            hitSeen = hurt.tick;
            if (spot != null && (mode == Mode.COVER || mode == Mode.PEEK) && tick - lastShift > SHIFT_GAP && !bot.prone().fresh(tick)
                    && !bot.confidence.fallsBack(tick) && !medicWaits(bot) && ask(bot, Ask.SHIFT_ON_HIT, bot.body.random().nextFloat() < SHIFT_HIT, tick)) shift(bot, tick, "shot at in cover: other cover");
        }
        // in cover a while: a better place, if there is one now
        if (spot != null && mode == Mode.COVER && bot.mover().arrived() && !bot.prone().fresh(tick) && AiSquadsBase.mayMoveNow(bot) && !bot.confidence.fallsBack(tick)
                && (tick < nextBetter || !medicWaits(bot)) && ask(bot, Ask.BETTER_COVER, tick >= nextBetter, tick)) {
            nextBetter = tick + BETTER_MIN + bot.body.random().nextInt(BETTER_MAX - BETTER_MIN);
            List<V> all = threats(bot, c, eye);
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
        // cover seen into: find another
        if (spot != null && tick >= nextExposedCheck) {
            nextExposedCheck = tick + EXPOSED_EVERY;
            long s = spot.cell();
            double look = spot.height() == 2 ? 1.6 : 0.5;
            if (SensesBase.plain(voxels(level), vectors.x(eye), vectors.y(eye), vectors.z(eye), PosLong.blockX(s) + 0.5, PosLong.blockY(s) + look, PosLong.blockZ(s) + 0.5)) {
                drop(bot);
                relocations++;
                nextQuery = tick;
                event(bot, tick, "cover seen into: gives it up");
            }
        }
        // lying down a moment ago (far off, pinned, a long reload): it lies its time out before it runs for cover
        if (spot == null && tick >= nextQuery && !bot.prone().fresh(tick)) {
            nextQuery = tick + QUERY_EVERY + bot.body.random().nextInt(10);
            if (takeCover(bot, level, map, threats(bot, c, eye), false, true)) why = Why.SEEN_COVER;
        }
        if (spot == null) {
            // no cover to be had: fight where it stands (lying, far off or pinned down by shots flying past), a step
            // aside when one of its own is in the line. Swimming it can do neither: out of the water first
            mode(Mode.COVER, tick);
            if (AiWaterBase.swims(bot.body)) {
                // the place it makes for kept while it may get there (another each tick would start the way over)
                if (shore != Long.MIN_VALUE && bot.mover().goal() == shore && (bot.mover().failed() || bot.mover().noWay())) badShore = shore;
                if (shore == Long.MIN_VALUE || shore == badShore || bot.mover().goal() != shore) shore = AiWaterBase.ashore(map, bot.body, badShore);
                if (shore != Long.MIN_VALUE) {
                    bot.mover().goTo(shore, 0.35, RUN);
                    why = Why.ASHORE;
                    return;
                }
            } else shore = Long.MIN_VALUE;
            // on a ladder (up a shaft, its head out of a hatch) it neither fights nor hides: off it first
            if (bot.body.climbing() && !bot.body.onGround()) {
                long off = offLadder(level, bot.body);
                if (off != Long.MIN_VALUE) {
                    bot.mover().goTo(off, 0.35, RUN);
                    why = Why.OFF_LADDER;
                    return;
                }
            }
            // in the fire of a bunker's slit with nothing to hide behind: out of its wedge to the side
            if (asideCell != Long.MIN_VALUE && bot.mover().goalIs(asideCell) && bot.mover().failed()) {
                asideCell = Long.MIN_VALUE;
                asideAt = tick + ASIDE_EVERY * 5;
            }
            if (!AiWaterBase.swims(bot.body) && AiSquadsBase.mayMoveNow(bot) && tick >= asideAt && (asideCell == Long.MIN_VALUE || !bot.mover().goalIs(asideCell))) {
                asideAt = tick + ASIDE_EVERY;
                asideCell = bunkerAside(level, bot, tick);
            }
            if (asideCell != Long.MIN_VALUE && AiSquadsBase.mayMoveNow(bot) && !(bot.mover().goalIs(asideCell) && bot.mover().arrived())) {
                moveFiring(bot, asideCell, RUN, null, tick, "out of a slit's fire to the side", Why.BUNKER);
                return;
            }
            asideCell = Long.MIN_VALUE;
            if (dist >= PRONE_NEVER && (dist >= PRONE_FAR || bot.prone().pinned(tick) || longReload(g) && g.reloading())) bot.prone().want();
            why = dist < PRONE_NEVER ? Why.NO_COVER : dist >= PRONE_FAR ? Why.NO_COVER_FAR : bot.prone().pinned(tick) ? Why.NO_COVER_PINNED : Why.NO_COVER;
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
        // its own cover in the way of its shots (it sees over it, a bullet would not go over) too long: out to its
        // peek if it has one, else other cover
        if (g.coverTicks > BLOCKED_MOVE && (mode == Mode.COVER || mode == Mode.PEEK)) {
            g.coverTicks = 0;
            gFire(g, false);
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
        // one of its own in the line too long: other cover
        if (g.blockedTicks > BLOCKED_MOVE && (mode == Mode.COVER || mode == Mode.PEEK)) {
            g.blockedTicks = 0;
            gFire(g, false);
            unreachable.add(spot.cell());
            drop(bot);
            shifts++;
            nextQuery = tick;
            event(bot, tick, "friend in the line too long: other cover");
            return;
        }
        // on its way to cover it got nowhere a while (the way shut, stuck at a step) and one of its own keeps it from
        // firing all that time: other cover, as from cover (the stands: two foes side by side a block from a squad,
        // each holding fire for the other 1600 ticks)
        long still = mode == Mode.TO_COVER && !bot.mover().arrived() ? still(bot, tick) : 0;
        if (still > BLOCKED_MOVE && g.blockedTicks > BLOCKED_MOVE && AiSquadsBase.mayMoveNow(bot)
                && bot.body.speed() > 0 && !byLadder(bot)) {
            g.blockedTicks = 0;
            gFire(g, false);
            unreachable.add(spot.cell());
            drop(bot);
            shifts++;
            nextQuery = tick;
            stillX = Double.NaN;
            event(bot, tick, "friend in the line, stuck on its way to cover: other cover");
            return;
        }
        if (!bot.mover().arrived() && mode == Mode.TO_COVER) {
            // on its way: near, in sight, it walks there firing (as a player backs off shooting); else it runs, holding fire
            boolean near = dist <= skill.answerNear() * NEAR_WALK;
            // the last blocks at a run: a slide into low cover; a shot close past it on the way: a roll
            if (!near) {
                boolean lowCover = spot.peek() == spot.cell() || !spot.hasPeek();
                long cell = spot.cell();
                if (bot.dash().consider(world(level), bot.body, spot.cell(), PosLong.blockX(cell) + 0.5, PosLong.blockY(cell), PosLong.blockZ(cell) + 0.5, lowCover,
                        g.reloading() || tick < throwUntil, tick) != AiPoseBase.NONE)
                    event(bot, tick, "dash: slide or roll");
            }
            bot.stoop().followEye(vec(eye));
            bot.mover().goTo(spot.cell(), 0.35, near ? WALK : RUN);
            gFire(g, near && burst(bot, tick, false));
            if (near) why = Why.WALK_FIRE;
            return;
        }
        // over low cover it shoots standing; so it does from high cover with no peek, as it sees them from there
        boolean low = spot.peek() == spot.cell() || !spot.hasPeek();
        if (mode == Mode.TO_COVER || mode == Mode.ALERT || mode == Mode.HOLD || mode == Mode.SEARCH || mode == Mode.IDLE) {
            mode(Mode.COVER, tick);
            // the first hide of a new fight is short: it looks out again soon
            boolean fresh = tick - engagedTick < FRESH;
            int min = fresh ? FRESH_HIDE_MIN : HIDE_MIN, max = fresh ? FRESH_HIDE_MAX : HIDE_MAX;
            hideUntil = tick + (low ? 0 : min + bot.body.random().nextInt(max - min));
        }
        if (mode == Mode.COVER) {
            if (!bot.mover().goalIs(spot.cell())) bot.mover().goTo(spot.cell(), 0.35, WALK);
            boolean there = bot.mover().arrived();
            boolean reload = g.loaded() >= 0 && g.loaded() < Math.max(1, g.capacity() / 3) && g.ammo.any();
            if (low && there) {
                if (keptDown(bot, tick)) {
                    gFire(g, false);
                    return;
                }
                // behind low cover it fires standing, and goes down only for a long reload
                if ((reload || g.reloading()) && dist >= PRONE_NEVER && longReload(g)) bot.prone().want();
                // pinned down there: it does not rise into the fire, it fires blind over the cover where they were seen
                if (reload || dist < BLIND_NEAR || !blindFire(bot, level, vectors.make(c.x, c.y + 1.1, c.z), false, tick)) {
                    gFire(g, bot.prone().upright(tick) && !reload && burst(bot, tick, false));
                    // each burst over low cover is a look out of it: after two or three now and then other cover, after
                    // FROM_ONE for sure, as from one place to peek from (low cover is one place) (else one behind low cover never left it but hit)
                    if (burstUntil != 0 && burstUntil != lowBurst) {
                        lowBurst = burstUntil;
                        coverPeeks++;
                    }
                    if (burstUntil != 0 && tick > burstUntil && lowAsked != burstUntil) {
                        lowAsked = burstUntil;
                        boolean must = coverPeeks >= FROM_ONE && !AiSquadsBase.coversFallingBack(bot);
                        if (tick - lastShift > SHIFT_GAP && (must || AiSquadsBase.mayMoveNow(bot)) && ask(bot, Ask.SHIFT_AFTER_PEEK, must
                                || coverPeeks >= 2 + bot.body.random().nextInt(2) && bot.body.random().nextFloat() < SHIFT_PEEKS, tick)) {
                            lowShifts++;
                            gFire(g, false);
                            shift(bot, tick, "fired over one low cover " + coverPeeks + " times: other cover");
                            return;
                        }
                    }
                    // where its line of fire from down low is clear (the cover lower than its gun, a gap, none in
                    // the way) it fires down low, a smaller mark: it takes that between bursts, not halfway through
                    // one, and leaves it the tick the line is shut
                    boolean clear = g.clearCrouched(level);
                    if (!clear) lowFire = false;
                    else if (burstUntil == 0 || tick > burstUntil) lowFire = true;
                    g.low = lowFire;
                    // else between bursts and through a short reload it keeps low, and rises a moment before the next
                    // burst
                    crouch = lowFire || reload || g.reloading() || burstUntil != 0 && tick > burstUntil && tick < burstUntil + BURST_PAUSE - RISE;
                }
            } else gFire(g, false);
            if (reload) gReload(g);
            // on its way in: the reason it is coming in stays
            if (there) why = reload || g.reloading() ? (low ? Why.LOW_RELOAD : Why.RELOAD) : g.dry() ? Why.DRY : g.blind ? Why.BLIND : low ? Why.LOW_FIGHT : Why.HIDE;
            // out to fire before its time when one of its squad falls back (cover fire for it), a moment after it was
            // back in; not one falling back itself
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
            boolean there = bot.mover().arrived();
            boolean fired = there && burst(bot, tick, false);
            gFire(g, fired);
            boolean done = there && burstUntil != 0 && tick >= burstUntil;
            if (tick - peekSince > PEEK_BLIND + 40 || g.loaded() == 0 || there && ask(bot, Ask.BACK_IN, done, tick)) {
                gFire(g, false);
                bot.mover().goTo(spot.cell(), 0.35, WALK);
                mode(Mode.COVER, tick);
                backIn = tick;
                hideUntil = tick + HIDE_MIN + bot.body.random().nextInt(HIDE_MAX - HIDE_MIN);
                why = g.loaded() == 0 ? Why.BACK_EMPTY : done ? Why.BACK_DONE : Why.BACK_LONG;
                // looked out of one cover two or three times: now and then other cover; from one place FROM_ONE
                // times, or out of one cover FROM_COVER times: other cover for sure
                // one it must make (too many looks out of one place) it makes in a squad too; one it may, only covered
                // (not while it covers one of its squad falling back: it stays for it)
                boolean must = (peeksHere >= FROM_ONE || coverPeeks >= FROM_COVER) && !AiSquadsBase.coversFallingBack(bot);
                if (tick - lastShift > SHIFT_GAP && (must || AiSquadsBase.mayMoveNow(bot)) && ask(bot, Ask.SHIFT_AFTER_PEEK, must
                        || coverPeeks >= 2 + bot.body.random().nextInt(2) && bot.body.random().nextFloat() < SHIFT_PEEKS, tick))
                    shift(bot, tick, "looked out of one cover " + coverPeeks + " times: other cover");
            }
        }
    }

    /**
     * In cover from a target it cannot see now: it hides a while (reloading), then looks out from its peek where the
     * target was last seen. Seen there, the fight goes on ({@link #combat}); not seen, it gets back in and waits
     * ({@link #hold}). Over low cover it sees over it standing: not seen means gone.
     */
    void coverCycle(B bot, TargetMemory.Contact c, long tick) {
        CoverQuery.Spot s = spot;
        V lost = vectors.make(c.lostX, c.lostY + 1.1, c.lostZ), look = lookFor(bot, c, tick);
        watch = look;
        AiGunnerBase g = bot.gunner();
        gFire(g, false);
        gAim(g, look);
        if (mode == Mode.TO_COVER) {
            if (!bot.mover().arrived()) return;
            mode(Mode.COVER, tick);
            // at flanking cover it looks out soon: the look round the side is what it came for
            int min = quickLook ? FRESH_HIDE_MIN : HIDE_MIN, max = quickLook ? FRESH_HIDE_MAX : HIDE_MAX;
            quickLook = false;
            hideUntil = tick + min + bot.body.random().nextInt(max - min);
        }
        if (mode == Mode.COVER) {
            if (!bot.mover().goalIs(s.cell())) bot.mover().goTo(s.cell(), 0.35, WALK);
            boolean low = s.peek() == s.cell() || !s.hasPeek();
            // pinned down behind low cover: no look over it into the fire, a burst blind over it where they went (a
            // reload only when a third or less is left, as in a fight: not after its first blind shot)
            if (low && bot.mover().arrived() && keptDown(bot, tick)) return;
            if (low && bot.mover().arrived() && !(g.loaded() >= 0 && g.loaded() < Math.max(1, g.capacity() / 3) && g.ammo.any())
                    && vectors.distanceTo(lost, position(bot.body)) >= BLIND_NEAR && blindFire(bot, serverLevel(bot), lost, true, tick)) return;
            boolean reload = g.loaded() >= 0 && g.loaded() < g.capacity() && g.ammo.any();
            if (reload) gReload(g);
            // behind low cover it lies only for a long reload, keeps low while it waits, and stands to look
            if (low && bot.mover().arrived() && (reload || g.reloading()) && longReload(g)) bot.prone().want();
            crouch = low && bot.mover().arrived() && (reload || g.reloading() || tick < hideUntil);
            why = reload || g.reloading() ? Why.RELOAD : low ? Why.LOW_HIDE : Why.LOST_HIDE;
            if (bot.mover().arrived() && !reload && !g.reloading() && ask(bot, Ask.LOOK_LOST, tick >= hideUntil, tick)) {
                if (low) {
                    why = Why.LOW_LOOK;
                    if (bot.prone().upright(tick)) blindLost = c.lostTick;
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
            boolean there = bot.mover().arrived();
            if (there && peekThere == 0) peekThere = tick;
            if (there && tick - peekThere > PEEK_BLIND || tick - peekSince > PEEK_BLIND + 60) {
                // looked out where they were, and they are not there: back in, to wait for them
                blindLost = c.lostTick;
                bot.mover().goTo(s.cell(), 0.35, WALK);
                mode(Mode.COVER, tick);
                why = Why.BACK_GONE;
            }
        }
    }

    /**
     * Where it watches for a target it lost: where they may come out again (ExitSpots), its choice once a loss at
     * {@link #exitShare}, or where they went. The exit is found anew when the place it watches from changes (other
     * cover for the same loss), a few mobs a tick (ExitSpots.mayPick: the rest ask again the next tick).
     */
    V lookFor(B bot, TargetMemory.Contact c, long tick) {
        if (c.id != exitId || c.lostTick != exitFor) {
            exitId = c.id;
            exitFor = c.lostTick;
            exitLostX = c.lostX;
            exitLostZ = c.lostZ;
            exitFrom = Long.MIN_VALUE;
            exit = null;
            // its squad covers the corners between them: one of them on where they went, the rest each on another way out;
            // where they went hidden from where it watches (a wall between): no use watching a wall, it watches a way out
            int squadOn = squadWatches(bot, c);
            V eye = watchEye(bot);
            boolean wentSeen = VoxelRay.clear(voxels(serverLevel(bot)), vectors.x(eye), vectors.y(eye), vectors.z(eye), c.lostX, c.lostY + 1.1, c.lostZ, Voxel.SIGHT);
            exitWanted = exitShare > 0F && (!wentSeen || squadOn == WATCH_WENT || squadOn != WATCH_EXIT && bot.body.random().nextFloat() < exitShare);
        }
        long from = spot == null ? WHERE_IT_STANDS : spot.hasPeek() ? spot.peek() : spot.cell();
        if (exitWanted && from != exitFrom && ExitSpots.mayPick(tick)) {
            exitFrom = from;
            Object level = serverLevel(bot);
            long cell = ExitSpots.pick(map(level), voxels(level), vec(watchEye(bot)), c.lostX, c.lostY, c.lostZ, c.vx, c.vz,
                    bot.body.random(), squadExits(bot, c));
            boolean had = exit != null;
            exit = cell == Long.MIN_VALUE ? null : vectors.make(PosLong.blockX(cell) + 0.5, PosLong.blockY(cell) + 1.1, PosLong.blockZ(cell) + 0.5);
            if (exit != null && !had) {
                exits++;
                event(bot, tick, "watches where they may come out");
            }
        }
        return exit != null ? exit : vectors.make(c.lostX, c.lostY + 1.1, c.lostZ);
    }

    /** what the rest of its squad watches for the same loss: WATCH_WENT one of them where it went, else WATCH_EXIT one a way out, else 0 */
    static final int WATCH_WENT = 1, WATCH_EXIT = 2;

    /** a squad mate's loss this near in time, of the same target or of one lost this near it, is the same loss: ticks, blocks */
    static final int SAME_LOSS = 60;

    static final double SAME_PLACE = 8;

    /** a squad mate chose for the same loss (foes gone behind the same wall together count as one) */
    static boolean sameLoss(AiSoldierBase<?, ?> os, TargetMemory.Contact c) {
        if (os.exitId == Integer.MIN_VALUE || Math.abs(os.exitFor - c.lostTick) > SAME_LOSS) return false;
        if (os.exitId == c.id) return true;
        double dx = os.exitLostX - c.lostX, dz = os.exitLostZ - c.lostZ;
        return dx * dx + dz * dz <= SAME_PLACE * SAME_PLACE;
    }

    int squadWatches(B bot, TargetMemory.Contact c) {
        AiSoldierBase<?, V> os;
        AiSquadsBase.Squad<B> s = AiSquadsBase.squadOf(bot);
        if (s == null) return 0;
        int on = 0;
        for (B o : s.bots)
            if (o != bot && (os = soldier(o)) != null && sameLoss(os, c)) {
                if (!os.exitWanted) return WATCH_WENT;
                on = WATCH_EXIT;
            }
        return on;
    }

    /** the ways out its squad mates watch for the same loss */
    List<Vec3d> squadExits(B bot, TargetMemory.Contact c) {
        AiSoldierBase<?, V> os;
        AiSquadsBase.Squad<B> s = AiSquadsBase.squadOf(bot);
        if (s == null) return List.of();
        List<Vec3d> out = new java.util.ArrayList<>(2);
        for (B o : s.bots)
            if (o != bot && (os = soldier(o)) != null && os.exit != null && sameLoss(os, c)) out.add(vec(os.exit));
        return out;
    }

    /** the stands: the way out it watches for its loss (null: none, or where they went), and whether it chose one */
    @Nullable V exitWatched() {
        return exit;
    }

    boolean exitChosen() {
        return exitWanted;
    }

    /** it will watch a way out, not yet found from where it watches now (ExitSpots.mayPick: next tick) */
    boolean exitPending() {
        return exitWanted && exitFrom != (spot == null ? WHERE_IT_STANDS : spot.hasPeek() ? spot.peek() : spot.cell());
    }

    /** it watches where a target it lost may come out (its choice for this loss made now if not yet) */
    boolean watchesExit(B bot, TargetMemory.Contact c, long tick) {
        lookFor(bot, c, tick);
        return exit != null;
    }

    /** the eye it will watch from: out at its peek (or up over its low cover), else where it stands */
    V watchEye(B bot) {
        Body m = bot.body;
        if (spot == null) return eye(m);
        long at = spot.hasPeek() ? spot.peek() : spot.cell();
        return add(bottom(at), 0, m.eyeHeight(Stance.STAND), 0);
    }

    /** fires in bursts with pauses; whether to hold the trigger now */
    boolean burst(B bot, long tick, boolean anywhere) {
        if (burstUntil == 0 || tick > burstUntil + BURST_PAUSE) {
            burstUntil = tick + BURST_MIN + bot.body.random().nextInt(BURST_MAX - BURST_MIN);
            bursts++;
        }
        boolean on = tick <= burstUntil;
        if (anywhere) gFire(bot.gunner(), on);
        return on;
    }

    /** the threats in a fight: the one it fights first, then the others it sees or lost a moment ago (at most MORE) */
    List<V> threats(B bot, TargetMemory.Contact fought, V eye) {
        List<V> out = new java.util.ArrayList<>();
        out.add(eye);
        for (TargetMemory.Contact o : bot.memory.contacts()) {
            if (o == fought || out.size() > MORE) continue;
            if (o.state == TargetMemory.State.VISIBLE) out.add(vectors.make(o.x, o.y + 1.5, o.z));
            else if (o.state == TargetMemory.State.LOST) out.add(vectors.make(o.lostX, o.lostY + 1.5, o.lostZ));
        }
        return out;
    }

    /** where on a target it aims, as a part of its height, for the parts of it seen (Senses bits) */
    static double aimAt(int parts) {
        return switch (parts) {
            case SensesBase.HEAD | SensesBase.CHEST -> (HEAD + CHEST) / 2;
            case SensesBase.CHEST | SensesBase.LEGS -> (CHEST + LEGS) / 2;
            case SensesBase.HEAD, SensesBase.HEAD | SensesBase.LEGS -> HEAD;
            case SensesBase.LEGS -> LEGS;
            default -> CHEST;
        };
    }

    /** whether it fires blind when pinned down behind low cover (off only for the stands' "before") */
    static boolean blindOn = true;

    /** nearer than this, blocks, it rises and aims: blind fire is for a foe it cannot look at, not one at arm's length */
    static final double BLIND_NEAR = 6;

    // for the stands: ticks it fired blind, and ticks it held it back for a wall between it and there
    public int blindTicks, blindWalled;

    /** pinned down behind one low cover this long, ticks: it leaves it for other cover */
    static final int KEPT_DOWN = 100;

    long downSince, downCell = Long.MIN_VALUE;

    /** the stands: times it left cover it was kept down in */
    public int keptDowns;

    /**
     * Kept pinned down behind this low cover KEPT_DOWN ticks (the scale holds it down as long as the fire lasts:
     * AiUnderFire): they have its place, it goes for other cover, as after a hit. Whether it left.
     */
    boolean keptDown(B bot, long tick) {
        if (!underFireOn() || !bot.prone().pinned(tick) || spot.cell() != downCell) {
            downSince = tick;
            downCell = spot.cell();
            return false;
        }
        if (tick - downSince < KEPT_DOWN || tick - lastShift <= SHIFT_GAP || bot.prone().fresh(tick) || bot.confidence.fallsBack(tick)
                || !AiSquadsBase.mayMoveNow(bot) || AiSquadsBase.coversFallingBack(bot)) return false;
        keptDowns++;
        shift(bot, tick, "kept down in one cover: other cover");
        return true;
    }

    /** a reload of its gun is one to lie down for */
    static boolean longReload(AiGunnerBase g) {
        return g.reloadTicks() >= AiProneBase.LONG_RELOAD;
    }

    /**
     * Where it looks out from this time: one of its cover's places to shoot from that none of its own side holds,
     * another than last time where it can; held as its own.
     */
    long choosePeek(B bot, V at) {
        Object level;
        long[] all = spot.peeks();
        long[] taken = AiBotsBase.friendsSpots(bot)[1];
        long[] free = new long[all.length];
        int n = 0;
        for (long k : all) {
            boolean held = false;
            for (long t : taken) held |= t == k;
            if (!held) free[n++] = k;
        }
        // of those, the ones it sees the place from (a way out found from one peek may be hidden from another)
        if (n > 1 && (level = serverLevel(bot)) != null) {
            VoxelRay.Source v = voxels(level);
            double eyeH = bot.body.eyeHeight(Stance.STAND);
            long[] sees = new long[n];
            int m = 0;
            for (int i = 0; i < n; i++) {
                V e = add(bottom(free[i]), 0, eyeH, 0);
                if (VoxelRay.clear(v, vectors.x(e), vectors.y(e), vectors.z(e), vectors.x(at), vectors.y(at), vectors.z(at), Voxel.SIGHT)) sees[m++] = free[i];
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
            // another than last time
            int i = bot.body.random().nextInt(n);
            if (free[i] == lastPeek) i = (i + 1 + bot.body.random().nextInt(n - 1)) % n;
            pick = free[i];
        }
        peeksHere = pick == lastPeek ? peeksHere + 1 : 1;
        coverPeeks++;
        longestPeekRun = Math.max(longestPeekRun, peeksHere);
        lastPeek = pick;
        AiBotsBase.claim(bot, spot.cell(), pick);
        return pick;
    }

    /** leaves its cover for other cover (not this one again for a while) */
    void shift(B bot, long tick, String what) {
        unreachable.add(spot.cell());
        drop(bot);
        shifts++;
        lastShift = tick;
        nextQuery = tick;
        event(bot, tick, what);
    }

    /**
     * A target lost: once it has looked out for them and not seen them (or has no cover to look from), out of sight
     * PUSH_MIN to PUSH_MAX ticks, it goes for them where they were last seen.
     */
    boolean pushes(B bot, TargetMemory.Contact c, long tick) {
        if (c.lostTick != pushLost) {
            pushLost = c.lostTick;
            pushAt = c.lostTick + PUSH_MIN + bot.body.random().nextInt(PUSH_MAX - PUSH_MIN + 1);
        }
        if (mode == Mode.SEARCH) return true;
        // holding back (AiConfidence): it waits for them; pressing on: it goes in half the time
        if (bot.confidence.holdsBack(tick)) return false;
        long at = bot.confidence.presses(tick) ? c.lostTick + (pushAt - c.lostTick) / 2 : pushAt;
        // in a squad: two at most go after it, and only while one of the rest covers them
        if (!squadMayHunt(bot, c.id) || !AiSquadsBase.mayMoveNow(bot)) return false;
        return ask(bot, Ask.PUSH_NOW, tick >= at && (spot == null || blindLost == c.lostTick), tick);
    }

    /** whether a looks at b: b's eyes within 20 degrees of where a's eyes point */
    boolean watches(Body a, Body b) {
        V v = view(a, 1F), d = subtract(leanEye(b), leanEye(a));
        double len = length(d);
        return len > 1e-3 && dot(v, d) / len >= WATCHED_COS;
    }

    /** the answering burst's ticks: about the skill's, a third either way */
    int answerTicks(B bot, AiSkill skill) {
        int mean = skill.answerBurst(), spread = Math.max(1, mean / 3);
        return mean - spread + bot.body.random().nextInt(2 * spread + 1);
    }

    /** where it last moved from, and when: how long it has kept within STILL_REACH of there (still) */
    double stillX = Double.NaN, stillZ;

    long stillSince, lastStillAsk;

    /** a mob that keeps within this of where it was, blocks across, gets nowhere */
    static final double STILL_REACH = 0.5;

    /** a gap this long between asks (ticks) starts the count over: a new way to cover */
    static final int STILL_GAP = 10;

    /** ticks it has kept within STILL_REACH of one place, asked each tick on its way (a gap of STILL_GAP starts it over) */
    long still(B bot, long tick) {
        double dx = bot.body.x() - stillX, dz = bot.body.z() - stillZ;
        if (Double.isNaN(stillX) || dx * dx + dz * dz > STILL_REACH * STILL_REACH || tick - lastStillAsk > STILL_GAP) {
            stillX = bot.body.x();
            stillZ = bot.body.z();
            stillSince = tick;
        }
        lastStillAsk = tick;
        return tick - stillSince;
    }

    /** one of its own on a ladder this near, blocks across: a shaft its side goes up or down */
    static final double LADDER_NEAR = 2.5;

    /**
     * on a ladder, or by one of its own on one: at a shaft's foot or top with its side climbing it, the one in its
     * line is on the ladder, and it waits its turn (taken off to other cover, it lost its foe and stayed below)
     */
    boolean byLadder(B bot) {
        Body m = bot.body;
        if (m.climbing()) return true;
        m.box(ladderBox);
        EntityView view = entities(m.level());
        int n = view.near(EntityView.MOB, ladderBox[0] - LADDER_NEAR, ladderBox[1] - 4, ladderBox[2] - LADDER_NEAR,
                ladderBox[3] + LADDER_NEAR, ladderBox[4] + 4, ladderBox[5] + LADDER_NEAR, ladderBodies);
        if (n < 0) {
            ladderBodies = new Body[-n];
            n = view.near(EntityView.MOB, ladderBox[0] - LADDER_NEAR, ladderBox[1] - 4, ladderBox[2] - LADDER_NEAR,
                    ladderBox[3] + LADDER_NEAR, ladderBox[4] + 4, ladderBox[5] + LADDER_NEAR, ladderBodies);
        }
        int selected = 0;
        for (int i = 0; i < n; i++) {
            Body o = ladderBodies[i];
            if (o != m && o.alive() && o.climbing()) ladderBodies[selected++] = o;
        }
        boolean found = false;
        for (int i = 0; i < selected && !found; i++) found = own(m, ladderBodies[i]);
        // none of them kept past the tick
        java.util.Arrays.fill(ladderBodies, 0, n, null);
        return found;
    }

    /** a step and a half to the left or right of the line to at, to a cell the map has */
    void sidestep(B bot, Object level, V at) {
        double dx = vectors.x(at) - bot.body.x(), dz = vectors.z(at) - bot.body.z(), len = Math.hypot(dx, dz);
        if (len < 1e-3) return;
        double px = -dz / len, pz = dx / len;
        int side = bot.body.random().nextBoolean() ? 1 : -1;
        long here = PosLong.block(bot.body.blockX(), bot.body.blockY(), bot.body.blockZ()), fallback = Long.MIN_VALUE;
        double eye = bot.body.eyeHeight();
        // a step or two to a side, the first from which no one of its own is in the line (a step the wrong way, or too
        // short, left it in the line, and it stepped back and forth)
        for (double far : new double[] {1.5, 3}) {
            for (int k = 0; k < 2; k++, side = -side) {
                long cell = PathSearch.snap(map(level), bot.body.x() + px * side * far, bot.body.y(), bot.body.z() + pz * side * far);
                if (cell == Long.MIN_VALUE || cell == here) continue;
                V from = vectors.make(PosLong.blockX(cell) + 0.5, PosLong.blockY(cell) + eye, PosLong.blockZ(cell) + 0.5);
                if (!friendInLine(level, bot.body, from, at, AiGunnerBase.CLEAR_CONE)) {
                    bot.mover().goTo(cell, 0.35, WALK);
                    shifts++;
                    return;
                }
                if (fallback == Long.MIN_VALUE) fallback = cell;
            }
        }
        if (fallback != Long.MIN_VALUE) {
            bot.mover().goTo(fallback, 0.35, WALK);
            shifts++;
        }
    }

    /** a cover query against the threats; goes to the best spot found */
    boolean takeCover(B bot, Object level, TacticalMapBase map, List<V> threats, boolean lookOut) {
        return takeCover(bot, level, map, threats, lookOut, false);
    }

    /** fight: from a target it sees, a place it can shoot from counts for more */
    boolean takeCover(B bot, Object level, TacticalMapBase map, List<V> threats, boolean lookOut, boolean fight) {
        CoverQuery.Spot found = query(bot, level, map, threats, lookOut, fight);
        if (found == null) return false;
        go(bot, level, found, threats);
        return true;
    }

    CoverQuery.@Nullable Spot query(B bot, Object level, TacticalMapBase map, List<V> threats, boolean lookOut, boolean fight) {
        return query(bot, level, map, threats, lookOut, fight, null);
    }

    /** flankFrom: its squad's middle, for cover off to the side of the threat from it (AiSquads); null: any */
    CoverQuery.@Nullable Spot query(B bot, Object level, TacticalMapBase map, List<V> threats, boolean lookOut, boolean fight,
            @Nullable V flankFrom) {
        return query(bot, level, map, threats, lookOut, fight, flankFrom, 0);
    }

    /** back: falling back, no nearer the threat than this, blocks (0: as ever) */
    CoverQuery.@Nullable Spot query(B bot, Object level, TacticalMapBase map, List<V> threats, boolean lookOut, boolean fight,
            @Nullable V flankFrom, double back) {
        CoverQuery.Params p = new CoverQuery.Params();
        p.flankFrom = flankFrom == null ? null : vec(flankFrom);
        if (flankFrom != null) p.radius = FLANK_RADIUS;
        // from what it only heard: cover it can look out of (low, or high with a peek); none such, it stays and watches
        p.needPeek = lookOut;
        p.current = spot == null ? Long.MIN_VALUE : spot.cell();
        // apart from its own side: not by their cover, not out of their peek
        long[][] friends = AiBotsBase.friendsSpots(bot);
        p.friendCovers = friends[0];
        p.friendPeeks = friends[1];
        if (fight) {
            p.fight = true;
            p.peekBonus = CoverQuery.PEEK_FIGHT;
            p.othersSoft = true;
            // rays for the other threats and the places to shoot from
            p.rayBudget = 48;
        }
        // as far from the threat as its gun is best at: nearer pressing on, farther holding back (AiConfidence)
        p.fightAt = bot.gunner().fightAt() * bot.confidence.range(world(level).gameTime());
        if (fight && heights && !threats.isEmpty()) heights(bot, level, threats.get(0), p);
        if (back > 0) {
            p.minFromThreat = back;
            p.fightAt = Math.max(p.fightAt, back + BACK_STEP);
        }
        var held = AiBotsBase.heldByOthers(bot);
        List<CoverQuery.Spot> found = CoverQuery.find(map, voxels(level), vec(position(bot.body)), vecs(threats), p,
                k -> held.test(k) || unreachable.contains(k), CoverQuery.POOL);
        // the pool is found whatever is asked for; which of it: the formula's best, or the imitation's pick (AiChoice)
        return found.isEmpty() ? null : found.get(rank(bot, found, world(level).gameTime()));
    }

    /** off only for the stands' "before": cover weighed with no thought of height or the skyline */
    static boolean heights = true;

    /** the threat this much over or under it, or its ground a slope: cover looked for this far up and down (CoverQuery.OVER) */
    static final double SLOPE = 3;

    static final int SLOPE_REACH = 8;

    /**
     * Height in the choice of cover: higher over the threat counts for more (twice for its squad's base of fire), a head
     * against the sky to it costs (Skyline); on a slope, or with the threat well over or under it, cover is looked for
     * twice as far up and down (down not onto the threat's level: CoverQuery.OVER).
     */
    void heights(B bot, Object level, V threat, CoverQuery.Params p) {
        p.up = CoverQuery.UP * (AiSquadsBase.baseOfFire(bot) ? 2 : 1);
        boolean slope = Math.abs(vectors.y(threat) - CoverQuery.EYE - bot.body.y()) >= SLOPE;
        Skyline.Tiles t = terrainOn() ? terrainPeek(level) : null;
        if (t != null) {
            p.land = Skyline.of(t);
            int x = bot.body.blockX(), z = bot.body.blockZ();
            TerrainTile tile = t.tile(x, z);
            // on the land's top (not under a roof or in a cave, which the layers do not see), its coarse cell a slope
            slope |= tile != null && Math.abs(tile.ground(x, z) - bot.body.blockY()) <= 1 && tile.hi(x, z) - tile.lo(x, z) >= 2;
        }
        if (slope) p.reach = SLOPE_REACH;
    }

    /**
     * Hurt with a medic of its squad to come (AiMedic.waits), fighting (it sees them), and out of cover, nor on its way
     * to one: to cover now,
     * whoever else of its squad moves (no waves), a look again WOUNDED_GAP later. Whether it went.
     */
    boolean wounded(B bot, Object level, TacticalMapBase map, TargetMemory.Contact c, V eye, long tick) {
        // a look again when it is not where its cover is (a peek's step out too): other cover, if the query finds one
        // (it shifts no other way while it waits; on the stand that was the better of the two)
        if (tick < nextWounded || bot.prone().lying() || spot != null && (bot.mover().arrived() || mode == Mode.TO_COVER) || !medicWaits(bot)) return false;
        nextWounded = tick + WOUNDED_GAP;
        List<V> all = threats(bot, c, eye);
        // cover it fights from as any other (out of their sight there, a peek to fire): hurt, not out of the fight
        CoverQuery.Spot to = query(bot, level, map, all, false, true);
        if (to == null || spot != null && to.cell() == spot.cell()) return false;
        go(bot, level, to, all);
        AiMedicBase.toCover++;
        event(bot, tick, "hurt: to cover for the medic");
        why = Why.WOUNDED;
        return true;
    }

    /** AiBunker.aside: the cell out of a slit's wedge it makes for, and when it looks for one next */
    long asideCell = Long.MIN_VALUE, asideAt;

    static final int ASIDE_EVERY = 20;

    /** the cover's bursts in a crossing: this long, ticks, every so many */
    static final int COVER_BURST = 12, COVER_EVERY = 40;

    /** the cone the cover's fire keeps clear of its own, degrees (wider than a shot's: a rifle's and a machine gun's spread) */
    static final double COVER_CONE = 8;

    /** where along the far bank, blocks aside of the foe, the cover's aim may go to keep its own out of the line */
    static final double[] COVER_ASIDE = {0, 2, -2, 4, -4, 6, -6};

    double coverAside, coverDx, coverDz;

    /** it looks out early now to cover one of its squad falling back */
    boolean coversNow(B bot, long tick) {
        return waves && coverFire && (backIn == Long.MIN_VALUE || tick >= backIn + COVER_FIRE_GAP) && !bot.confidence.fallsBack(tick)
                && AiSquadsBase.coversFallingBack(bot);
    }

    /** on its way back to cover farther off (the stands) */
    public boolean fallingBack() {
        return backTo != Long.MIN_VALUE && spot != null && spot.cell() == backTo && mode == Mode.TO_COVER;
    }

    /** to this cover, running, out of the threat's sight and its own side's lines of fire where it can */
    void go(B bot, Object level, CoverQuery.Spot to, List<V> threats) {
        backTo = backAt = Long.MIN_VALUE;
        spot = to;
        quickLook = false;
        peeksHere = 0;
        coverPeeks = 0;
        lastPeek = Long.MIN_VALUE;
        AiBotsBase.claim(bot, spot.cell(), spot.peek());
        V t = threats.get(0);
        bot.mover().costs(PathSearch.Cost.sum(new ExposureCost(map(level), vectors.x(t), vectors.y(t), vectors.z(t)), fireLines(level, bot)));
        bot.stoop().fromEye(vec(t));
        bot.mover().goTo(spot.cell(), 0.35, RUN);
        mode(Mode.TO_COVER, world(level).gameTime());
        covers++;
    }

    void drop(B bot) {
        spot = null;
        AiBotsBase.claim(bot, Long.MIN_VALUE, Long.MIN_VALUE);
        bot.mover().costs(PathSearch.Cost.NONE);
        bot.stoop().fromEye(null);
    }

    /** a building a foe fell in is gone through this long after at most, ticks */
    static final int FOUGHT_MAX = 1200;

    /** on the way to a room's cell this long without getting anywhere, one of its own by it: the one of the two stepping back, ticks */
    static final int SWEEP_STUCK = 40, SWEEP_YIELD = 30;

    static final double SWEEP_BACK = 2;

    /** where it last got to on a sweep's way and when; stepping back to yieldCell till yieldUntil */
    double stuckX = Double.NaN, stuckZ;

    long stuckSince, yieldUntil = Long.MIN_VALUE, yieldCell, yieldsAt = Long.MIN_VALUE;

    /** the stands: steps back to let one of its own through a doorway on a sweep (yields) */
    public static int sweepYields;

    /** a building fought in with no entry there yet this soon after (no sweeps, AiClearing off): looked at again, not given up */
    static final int FOUGHT_SETTLE = 40;

    /** a building fought in whose sweep has had nothing for it this long on end: given up, ticks (the rooms left out of its reach) */
    static final int FOUGHT_IDLE = 200;

    /** the place fought in it had nothing to do at since idleSince (AiBot.fought), else null */
    TargetMemory.@Nullable Contact idleOf;

    long idleSince;

    /** a foe known by one of its side it shot down (TargetMemory.Contact.mateDown) is looked for gun first this long, ticks, this near, blocks */
    static final int TOLD_AIM = 100;

    static final double TOLD_NEAR = 10;

    /** the way up a shaft a foe was lost up (AiHatch.wayUp), looked for again from wayUpNext on */
    long wayUp = Long.MIN_VALUE, wayUpNext;

    static final int WAY_UP_EVERY = 20;

    /** its walks to the way up that failed, for the loss it goes after now */
    final WayUpTries wayUpTries = new WayUpTries();

    /** the way it last went on a ladder: up 1, down -1, 0 none (on the ground) */
    int climbWay;

    /** off a ladder idle: how far up or down its end is looked for, blocks; again after none or a failed walk, ticks */
    static final int OFF_LADDER_REACH = 96, OFF_LADDER_AGAIN = 40, OFF_LADDER_NEAR = 3;

    long offLadderNext;

    /**
     * A sentry's look round: idle, its head held the way it faced, from SENTRY_AFTER ticks on turned SENTRY_TURN degrees
     * a tick at most to one side of that way, SENTRY_NEAR to SENTRY_ARC off, a rest there, then to the other side, and so
     * on (one come up quietly from beside is seen; the way it faced stays in its view, 140 degrees across); never round
     * through its back. A glimpse of someone (in sight, not yet noticed): it turns its head to them and stops there
     */
    static final int SENTRY_AFTER = 60, SENTRY_REST_MIN = 40, SENTRY_REST_MAX = 120;

    static final float SENTRY_TURN = 1.5F, SENTRY_ARC = 60F, SENTRY_NEAR = 30F;

    /** a glimpse (in sight, not yet noticed): the look round stops, the head turns to it this fast, degrees a tick */
    static final float SENTRY_GLIMPSE_TURN = 4F;

    /** its head this far off the way the look round holds it: something else turned it, degrees */
    static final float SENTRY_TURNED = 10F;

    long sentryLast = Long.MIN_VALUE, sentryRest, sentryFrom;

    float sentryBase, sentryYaw, sentryTo;
    final AiGrenadesBase.Vectors<V> vectors;
    final BodyControl control;
    final double[] stanceBox = new double[6], scratch = new double[3], ladderBox = new double[6];
    Body[] ladderBodies = new Body[16];

    AiSoldierBase(AiGrenadesBase.Vectors<V> vectors, BodyControl control, AiThoughtsBase thoughts) {
        this.vectors = vectors;
        this.control = control;
        this.thoughts = thoughts;
    }

    interface Look<V> {
        V at();
        Why why();
    }

    WorldView world(Object level) { return Worlds.of(level); }
    EntityView entities(Object level) { return Worlds.entities(level); }

    boolean standingFree(WorldView level, Body m) {
        control.stanceBox(m, Stance.STAND, stanceBox);
        return level.free(m, stanceBox[0] - (-1.0E-7), stanceBox[1] - (-1.0E-7), stanceBox[2] - (-1.0E-7),
                stanceBox[3] + (-1.0E-7), stanceBox[4] + (-1.0E-7), stanceBox[5] + (-1.0E-7));
    }

    V position(Body m) { return vectors.make(m.x(), m.y(), m.z()); }
    V eye(Body m) { m.eye(scratch); return vectors.make(scratch[0], scratch[1], scratch[2]); }
    V view(Body m, float partial) { m.view(partial, scratch); return vectors.make(scratch[0], scratch[1], scratch[2]); }
    double motionY(Body m) { m.motion(scratch); return scratch[1]; }
    V bottom(long cell) { return vectors.make(PosLong.blockX(cell) + 0.5, PosLong.blockY(cell), PosLong.blockZ(cell) + 0.5); }
    V add(V a, double x, double y, double z) { return vectors.make(vectors.x(a) + x, vectors.y(a) + y, vectors.z(a) + z); }
    V add(V a, V b) { return add(a, vectors.x(b), vectors.y(b), vectors.z(b)); }
    V subtract(V a, V b) { return vectors.make(vectors.x(a) - vectors.x(b), vectors.y(a) - vectors.y(b), vectors.z(a) - vectors.z(b)); }
    double dot(V a, V b) { return vectors.x(a) * vectors.x(b) + vectors.y(a) * vectors.y(b) + vectors.z(a) * vectors.z(b); }
    double length(V a) { return Math.sqrt(vectors.x(a) * vectors.x(a) + vectors.y(a) * vectors.y(a) + vectors.z(a) * vectors.z(a)); }
    Vec3d vec(V v) { return new Vec3d(vectors.x(v), vectors.y(v), vectors.z(v)); }
    List<Vec3d> vecs(List<V> list) {
        List<Vec3d> out = new java.util.ArrayList<>(list.size());
        for (V v : list) out.add(vec(v));
        return out;
    }
    double distanceToSqr(Body m, double x, double y, double z) {
        double dx = m.x() - x, dy = m.y() - y, dz = m.z() - z;
        return dx * dx + dy * dy + dz * dz;
    }

    /** 26.2: bot.mob.level() instanceof ServerLevel level ? level : null. */
    abstract Object serverLevel(B bot);

    /** 26.2: TacticalMap.of(level). */
    abstract TacticalMapBase map(Object level);

    /** 26.2: AiBots.voxels(level). */
    abstract VoxelRay.Source voxels(Object level);

    /** 26.2: AiThoughts.on(). */
    abstract boolean thoughtsOn();

    /** 26.2: ((AiThoughts) thoughts).note(this, bot, tick). */
    abstract void thoughtsNote(B bot, long tick);

    /** 26.2: AiGrenades.trace. */
    abstract boolean grenadeTrace();

    /** 26.2: AiBunker.avoid(bot, level, tick). */
    abstract PathSearch.Cost bunkerAvoid(B bot, Object level, long tick);

    /** 26.2: AiHatch.avoid(bot, level, tick). */
    abstract PathSearch.Cost hatchAvoid(B bot, Object level, long tick);

    /** 26.2: AiSupply.step(this, bot, level, tick). */
    abstract boolean supplyStep(B bot, Object level, long tick);

    /** 26.2: AiMedic.step(this, bot, level, tick). */
    abstract boolean medicStep(B bot, Object level, long tick);

    /** 26.2: AiCrossing.step(this, bot, level, tick). */
    abstract boolean crossingStep(B bot, Object level, long tick);

    /** 26.2: AiBunker.step(this, bot, level, tick). */
    abstract boolean bunkerStep(B bot, Object level, long tick);

    /** 26.2: AiHatch.onLadder(this, bot, level, tick). */
    abstract boolean hatchOnLadder(B bot, Object level, long tick);

    /** 26.2: AiEntry.on(). */
    abstract boolean entryOn();

    /** 26.2: AiEntry.entering(this, bot, level, tick). */
    abstract Look<V> entryEntering(B bot, Object level, long tick);

    /** 26.2: AiEntry.holds(bot, level). */
    abstract boolean entryHolds(B bot, Object level);

    /** 26.2: AiBunker.holds(bot, level). */
    abstract boolean bunkerHolds(B bot, Object level);

    /** 26.2: AiEntry.sheltered(bot, level). */
    abstract Long entrySheltered(B bot, Object level);

    /** 26.2: AiEntry.throwing(this, bot, level, tick). */
    abstract V entryThrowing(B bot, Object level, long tick);

    /** 26.2: AiCommander.goesRound(bot, c, tick). */
    abstract boolean goesRound(B bot, TargetMemory.Contact c, long tick);

    /** 26.2: AiCommander.breaksContact(bot, tick). */
    abstract boolean breaksContact(B bot, long tick);

    /** 26.2: AiEntry.roomed(bot, level, c, tick). */
    abstract boolean entryRoomed(B bot, Object level, TargetMemory.Contact c, long tick);

    /** 26.2: AiGrenadier.step(this, bot, level, c, tick). */
    abstract boolean grenadierStep(B bot, Object level, TargetMemory.Contact c, long tick);

    /** 26.2: AiMarksman.step(this, bot, level, c, tick). */
    abstract boolean marksmanStep(B bot, Object level, TargetMemory.Contact c, long tick);

    /** 26.2: AiSquads.suppresses(bot, c, tick). */
    abstract boolean squadSuppresses(B bot, TargetMemory.Contact c, long tick);

    /** 26.2: AiSquads.mayHunt(bot, id). */
    abstract boolean squadMayHunt(B bot, int id);

    /** 26.2: AiMedic.waits(bot). */
    abstract boolean medicWaits(B bot);

    /** 26.2: AiHatch.offLadder(level, (Mob) EntityBody.entity(m)). */
    abstract long offLadder(Object level, Body m);

    /** 26.2: AiBunker.aside(level, bot, tick). */
    abstract long bunkerAside(Object level, B bot, long tick);

    /** 26.2: AiChoice.ask(bot, ask, answer, tick). */
    abstract boolean ask(B bot, Ask ask, boolean answer, long tick);

    /** 26.2: AiChoice.rank(bot, found, tick). */
    abstract int rank(B bot, List<CoverQuery.Spot> found, long tick);

    /** 26.2: AiVoice.say(level, bot, line, tick). */
    abstract void say(Object level, B bot, AiVoiceBase.Line line, long tick);

    /** 26.2: AiLean.may(). */
    abstract boolean leanMay();

    /** 26.2: AiLean.frac((net.minecraft.world.entity.LivingEntity) EntityBody.entity(seen)). */
    abstract float leanFrac(Body seen);

    /** 26.2: AiLean.point((net.minecraft.world.entity.LivingEntity) EntityBody.entity(seen), up). */
    abstract V leanPoint(Body seen, double up);

    /** 26.2: AiLean.eye(EntityBody.entity(m)). */
    abstract V leanEye(Body m);

    /** 26.2: AiPoseGeometry.eyeOffset(stance, side, yaw, height). */
    abstract V eyeOffset(byte stance, float side, float yaw, float height);

    /** 26.2: AiLean.boxes(level, (Mob) EntityBody.entity(m), aiming, put, tick). */
    abstract long leanBoxes(Object level, Body m, boolean aiming, long put, long tick);

    /** 26.2: AiLean.drop(level, (Mob) EntityBody.entity(m), put). */
    abstract long leanDrop(Object level, Body m, long put);

    /** 26.2: AiPose.of((Mob) EntityBody.entity(m)). */
    abstract Object pose(Body m);

    /** 26.2: AiPose.set((Mob) EntityBody.entity(m), pose). */
    abstract void poseSet(Body m, Object pose);

    /** 26.2: ((AiGunner) g).aim(at). */
    abstract void gAim(AiGunnerBase g, V at);

    /** 26.2: ((AiGunner) g).aimPoint(). */
    abstract V gAimPoint(AiGunnerBase g);

    /** 26.2: ((AiGunner) g).track(id, at, up, half, tick). */
    abstract void gTrack(AiGunnerBase g, int id, V at, double up, double half, long tick);

    /** 26.2: ((AiGunner) g).fire(on). */
    abstract void gFire(AiGunnerBase g, boolean on);

    /** 26.2: ((AiGunner) g).reload(). */
    abstract void gReload(AiGunnerBase g);

    /** 26.2: ((AiGunner) g).wantsFire(). */
    abstract boolean gWantsFire(AiGunnerBase g);

    /** 26.2: AiUnderFire.on(). */
    abstract boolean underFireOn();

    /** 26.2: sits(c). */
    abstract boolean contactSits(TargetMemory.Contact c);

    /** 26.2: AiTerrain.ON. */
    abstract boolean terrainOn();

    /** 26.2: AiTerrain.peek(level). */
    abstract Skyline.Tiles terrainPeek(Object level);

    /** 26.2: FireLines.of(level, bot.mob). */
    abstract PathSearch.Cost fireLines(Object level, B bot);

    /** 26.2: AiBots.friendInLine(level, (Mob) EntityBody.entity(m), from, at, cone). */
    abstract boolean friendInLine(Object level, Body m, V from, V at, double cone);

    /** 26.2: AiTeams.own(EntityBody.entity(m), EntityBody.entity(o)). */
    abstract boolean own(Body m, Body o);

    /** 26.2: ((AiBot) bot).brain instanceof AiSoldier s ? s : null. */
    abstract AiSoldierBase<?, V> soldier(AiBotBase bot);

    /** 26.2: event(B bot, long tick, String what). */
    abstract void event(B bot, long tick, String what);

    /** 26.2: grenade(B bot, Object level, V at, long tick, boolean lost). */
    abstract boolean grenade(B bot, Object level, V at, long tick, boolean lost);

    /** 26.2: dodge(B bot, Object level, long tick). */
    abstract boolean dodge(B bot, Object level, long tick);

    /** 26.2: hit(B bot, Object level, TargetMemory.Noise n, long tick). */
    abstract void hit(B bot, Object level, TargetMemory.Noise n, long tick);

    /** 26.2: blindFire(B bot, Object level, V at, boolean aimThere, long tick). */
    abstract boolean blindFire(B bot, Object level, V at, boolean aimThere, long tick);

    /** 26.2: fallBack(B bot, Object level, TacticalMapBase map, TargetMemory.Contact c, V eye, long tick). */
    abstract boolean fallBack(B bot, Object level, TacticalMapBase map, TargetMemory.Contact c, V eye, long tick);

    /** 26.2: breakContact(B bot, Object level, TargetMemory.Contact c, long tick). */
    abstract boolean breakContact(B bot, Object level, TargetMemory.Contact c, long tick);

    /** 26.2: moveFiring(B bot, long cell, double speed, @Nullable V look, long tick, String what, Why why). */
    abstract void moveFiring(B bot, long cell, double speed, @Nullable V look, long tick, String what, Why why);

    /** 26.2: moveFiring(B bot, long cell, double speed, @Nullable V look, long tick, String what, Why why, double near). */
    abstract void moveFiring(B bot, long cell, double speed, @Nullable V look, long tick, String what, Why why, double near);

    /** 26.2: flank(B bot, Object level, TargetMemory.Contact c, long tick). */
    abstract boolean flank(B bot, Object level, TargetMemory.Contact c, long tick);

    /** 26.2: suppress(B bot, TargetMemory.Contact c, long tick, @Nullable V wayOut). */
    abstract void suppress(B bot, TargetMemory.Contact c, long tick, @Nullable V wayOut);

    /** 26.2: hold(B bot, Object level, TargetMemory.Contact c, long tick). */
    abstract void hold(B bot, Object level, TargetMemory.Contact c, long tick);

    /** 26.2: shelter(B bot, long cell, TargetMemory.@Nullable Contact c, long tick). */
    abstract void shelter(B bot, long cell, TargetMemory.@Nullable Contact c, long tick);

    /** 26.2: fought(B bot, Object level, long tick). */
    abstract boolean fought(B bot, Object level, long tick);

    /** 26.2: search(B bot, Object level, TargetMemory.Contact c, long tick). */
    abstract void search(B bot, Object level, TargetMemory.Contact c, long tick);

    /** 26.2: alert(B bot, Object level, TargetMemory.Noise n, long tick). */
    abstract void alert(B bot, Object level, TargetMemory.Noise n, long tick);

    /** 26.2: ordered(B bot, Object level, long tick). */
    abstract boolean ordered(B bot, Object level, long tick);

    /** 26.2: idle(B bot, long tick). */
    abstract void idle(B bot, long tick);

    /** 26.2: AiPose.withStance(stance). */
    abstract Object poseStance(Object pose, byte stance);
    /** 26.2: AiPose.withLean(lean, tick). */
    abstract Object poseLean(Object pose, byte lean, long tick);
    /** 26.2: AiPose.withArms(arms). */
    abstract Object poseArms(Object pose, byte arms);
    /** 26.2: AiPose.withAlert(alert). */
    abstract Object poseAlert(Object pose, byte alert);
    /** 26.2: AiPose.withAction(action, tick, ticks). */
    abstract Object poseAction(Object pose, byte action, int tick, short ticks);

    /** 26.2: Mth.atan2(y, x). */
    abstract double atan2(double y, double x);
}
