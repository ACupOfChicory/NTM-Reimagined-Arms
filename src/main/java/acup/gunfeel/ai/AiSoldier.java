package acup.gunfeel.ai;

import java.util.List;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.GameRandoms;
import acup.gunfeel.Vec3d;
import acup.gunfeel.Vecs;
import acup.gunfeel.ai.AiThoughts.Why;
import acup.gunfeel.ai.imitation.AiChoice;
import acup.gunfeel.ai.imitation.Ask;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.AABB;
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
public final class AiSoldier implements AiBrain {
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
    Vec3 watch;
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
    private final AiThoughts thoughts = new AiThoughts();

    private void mode(Mode m, long tick) {
        if (mode != m) {
            mode = m;
            modeSince = tick;
            if (m != Mode.PEEK) leanSide = 0;
        }
    }

    /** out at its peek: the way it leans round the corner (AiPose lean), 0: a step aside instead */
    private byte leanSide;
    /** the peek it looked out from last (its cell; leaned: the one it leaned toward) */
    private long peekPick = Long.MIN_VALUE;
    /** the noise (its tick) it stepped out to its peek for after a lean saw nothing */
    private long steppedFor = Long.MIN_VALUE;
    /** the tick it last put its own leaned boxes for shots at it (AiLean.boxes) */
    private long leanBoxes = Long.MIN_VALUE;
    // for the stands: looks out leaning, and stepping aside
    public int leans, steps;

    /**
     * Out to look or fire round its cover: a step toward the corner and a lean round it, if its eye out there sees the
     * place it looks at (and a leaned head can be shot: AiLean.may); else, as before, a step to its peek.
     */
    private void peekOut(AiBot bot, Vec3 at) {
        long pick = choosePeek(bot, at);
        peekPick = pick;
        long cell = spot.cell();
        leanSide = 0;
        int px = BlockPos.getX(pick) - BlockPos.getX(cell), pz = BlockPos.getZ(pick) - BlockPos.getZ(cell);
        if (AiLean.may() && !bot.prone.lying() && (px != 0 || pz != 0) && BlockPos.getY(pick) == BlockPos.getY(cell)
                && bot.mob.level() instanceof ServerLevel level) {
            double l = Math.sqrt(px * px + pz * pz), ox = px / l * AiLean.STEP, oz = pz / l * AiLean.STEP;
            double x = BlockPos.getX(cell) + 0.5 + ox, z = BlockPos.getZ(cell) + 0.5 + oz, fx = at.x - x, fz = at.z - z;
            float yaw = (float) (net.minecraft.util.Mth.atan2(fz, fx) * net.minecraft.util.Mth.RAD_TO_DEG) - 90F;
            // the corner on its right, facing the place (its right: (-fz, fx)), or on its left
            byte side = -px * fz + pz * fx > 0 ? AiLean.FULL : (byte) -AiLean.FULL;
            Vec3 eye = new Vec3(x, BlockPos.getY(cell), z)
                    .add(AiPoseGeometry.eyeOffset(AiPose.STAND, side / 100F, yaw, bot.mob.getDimensions(Pose.STANDING).eyeHeight()));
            if (Senses.clearLine(AiBots.voxels(level), null, eye, at)) {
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

    public @Nullable Vec3 watch() {
        return watch;
    }

    /** the cell it searches now (Long.MIN_VALUE: none) */
    public long searchCell() {
        return searchCell;
    }

    /** cover cells it could not get to lately: not offered again for a while */
    private final it.unimi.dsi.fastutil.longs.LongOpenHashSet unreachable = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
    private long unreachableSince;
    /** a hit it has turned to already */
    private long hitSeen = Long.MIN_VALUE;
    /** the loss (its lostTick) it has looked out for already and not seen them: it waits now */
    private long blindLost = Long.MIN_VALUE;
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
    private int exitId = Integer.MIN_VALUE;
    private long exitFor = Long.MIN_VALUE, exitFrom = Long.MIN_VALUE;
    private boolean exitWanted;
    /** where the loss it chose for was (its squad mates match their losses to it: sameLoss) */
    private double exitLostX, exitLostZ;
    private @Nullable Vec3 exit;
    private static final long WHERE_IT_STANDS = Long.MIN_VALUE + 1;
    /** exits it chose to watch (the stands) */
    public int exits;
    /** when it may ask for a fall back again; the cover it falls back to (Long.MIN_VALUE: none); falls back so far (the stands) */
    private long nextBack, backTo = Long.MIN_VALUE, backAt = Long.MIN_VALUE, backIn = Long.MIN_VALUE;
    /** swimming with no cover: where it gets out, and the last such place it could not get to */
    private long shore = Long.MIN_VALUE, badShore = Long.MIN_VALUE;
    public int fallBacks;
    /** its last smoke grenade (AiSmoke), the tick */
    private long lastSmoke = Long.MIN_VALUE / 2;
    /** hurt, a medic to come: its next look for cover (AiMedic.waits) */
    private long nextWounded;
    static final int WOUNDED_GAP = 40;
    private long peekThere;
    /** heard only, in cover: when it looks out again */
    private long lookAgain;
    /** the place it looked out from last, and how many times running from that one */
    private long lastPeek = Long.MIN_VALUE;
    private int peeksHere, coverPeeks;
    /** the burst over low cover last counted as a look out, and the one after which other cover was last thought of */
    private long lowBurst, lowAsked;
    /** the stands: times it left low cover after its bursts over it */
    public int lowShifts;
    /** the noise (its tick) it goes to see after a look out found nothing */
    private long checkNoise = Long.MIN_VALUE;
    /** the last tick a hit in cover sent it to other cover */
    private long lastHitMove = Long.MIN_VALUE / 2;
    private long lastShift = Long.MIN_VALUE / 2, nextBetter, pushLost = Long.MIN_VALUE, pushAt;
    // for the stands: the most looks out running from one place
    public int longestPeekRun;

    // ------------------------------------------------------------------ in a squad (AiSquads)
    /** the loss (its lostTick) it went round the side for already; when it looks for flanking cover again */
    private long flankLost = Long.MIN_VALUE, nextFlank;
    /** none found: it looks again this many ticks on (it moved, or the others did), FLANK_TRIES times a loss at most */
    static final int FLANK_AGAIN = 40, FLANK_TRIES = 3;
    /** the loss it looked for flanking cover for, and how many times */
    private long triedLost = Long.MIN_VALUE;
    private int tried;
    /** how far from it flanking cover may be, blocks (round the side is further than cover straight behind it) */
    static final double FLANK_RADIUS = 24;
    /** on its way to flanking cover: a short hide there, then a look out */
    private boolean quickLook;
    /** out (or up over low cover) for a burst at the place a target went out of sight, since when; the next one */
    private boolean suppressing;
    private long suppressSince, nextSuppress;
    /** ticks between two bursts at the place, for those on the move */
    static final int SUPPRESS_GAP_MIN = 40, SUPPRESS_GAP_MAX = 60;
    /**
     * the squad's base of fire (AiRole.BASE): its burst at the place, the gap to its next, ticks (a player's
     * suppression scale falls from full to none in 5 seconds: these keep it up); it reloads with fewer rounds left
     */
    static final int BASE_BURST_MIN = 40, BASE_BURST_MAX = 70, BASE_GAP_MIN = 8, BASE_GAP_MAX = 16, BASE_LEFT = 12;
    /** its cover in the way of its burst this long: a step aside, ticks; the cover it stepped out from */
    static final int BASE_BLOCKED = 8;
    private long steppedFrom = Long.MIN_VALUE;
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
    private long throwUntil = Long.MIN_VALUE, lastThrow = Long.MIN_VALUE / 2, nextTry = Long.MIN_VALUE;
    /** after a near throw: down behind its cover till this grenade (its id) has gone off, this high, at most till then */
    private int downGrenade = -1;
    private double downHeight;
    private boolean downLying;
    private long downUntil = Long.MIN_VALUE;
    /** a near throw's grenade gone off this many ticks after its fuze at the latest: up again */
    static final int DOWN_AFTER = 10;
    /** ticks from its arm's end till it is down (the mind asks, the legs lie down after it), and one more */
    static final int DOWN_GETS = 2;
    /**
     * ticks: shot or one near in sight, it gets up only while its grenade is this far from going off (time to run out
     * of the blast's reach from a near throw); later it keeps down till it has
     */
    static final int UP_BEFORE = 40;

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

    /** the stands: near throws */
    public int closeThrows;
    /** running from a grenade: the burst it runs from (null: it does not), where to */
    private @Nullable Vec3 dodgeFrom;
    /** the burst its refuge was sought from (the burst is worked out again as the grenade flies, hops off a mob, rolls) */
    private @Nullable Vec3 refugeFrom;
    private long dodgeCell = Long.MIN_VALUE, nextRefuge = Long.MIN_VALUE;

    /** the stands: the cell it runs to from a grenade (Long.MIN_VALUE: none) */
    long dodgeCell() {
        return dodgeCell;
    }

    /** the stands: the burst it runs from (null: none) */
    @Nullable Vec3 dodgeFrom() {
        return dodgeFrom;
    }
    /** refuges it could not get to, this run */
    private final it.unimi.dsi.fastutil.longs.LongOpenHashSet dodgeTried = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
    /** a refuge looked for again at most this often, ticks */
    static final int REFUGE_AGAIN = 10;
    // for the stands: grenades it threw, grenades it ran from
    public int thrown, dodges, smoked;
    /** where its last grenade was to burst (the stands) */
    public @Nullable Vec3 planned;
    /** the stands: its last throw, near or not, and how it got up from it */
    String throwNote = "-";

    @Override
    public void tick(AiBot bot, long tick) {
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
            // its order over (done with, given up, held back, or something else to see to): the order's walk and look
            // end with it, unless what it does now set its own
            if (orderGoal != Long.MIN_VALUE && bot.mover.goal() == orderGoal) bot.mover.stop();
            if (orderAim != null && bot.gunner.aimPoint() == orderAim) bot.gunner.aim(null);
            orderGoal = Long.MIN_VALUE;
            orderAim = null;
        }
        // sliding or rolling: no shot (pose-contract §4)
        if (bot.dash.on(tick)) bot.gunner.fire(false);
        body(bot, tick);
        if (AiThoughts.on()) thoughts.note(this, bot, tick);
    }

    /** it went by its side's order this tick (AiCommander); the walk and the look the order set it last */
    private boolean orderedNow;
    private long orderGoal = Long.MIN_VALUE;
    private @Nullable Vec3 orderAim;

    /** this tick it keeps low behind low cover (the decision sets it; standing unless it does) */
    private boolean crouch;

    /** down on its knees this tick (AiMarksman between its shots) */
    void crouch(boolean on) {
        crouch = on;
    }
    /** reloading the last tick (a reload begun calls out) */
    private boolean wasReloading;
    /** ticks it rises before a burst over low cover */
    static final int RISE = 5;
    /** behind low cover: it fires from down low, its line from there clear */
    private boolean lowFire;
    /** the pause between bursts over low cover (burst) */
    static final int BURST_PAUSE = 20;

    /**
     * Its body as decided this tick: down low behind low cover or running low past it (AiStoop), else standing where
     * there is room to (lying is AiProne's); and the pose the clients draw (AiPose), set before the game's pose, so the
     * crouching size (MixinAiProneSize) finds it.
     */
    private void body(AiBot bot, long tick) {
        Mob m = bot.mob;
        boolean lying = bot.prone.lying();
        boolean stoop = bot.stoop.want(m, bot.mover, lying, AiBots.voxels((ServerLevel) m.level()), tick);
        // down low under something lower than its standing height: it stays low (a player cannot stand up there either)
        boolean low = crouch || stoop || bot.dash.on(tick) || !lying && m.getPose() == Pose.CROUCHING && !m.level().noCollision(m,
                m.getDimensions(Pose.STANDING).makeBoundingBox(m.position()).deflate(1.0E-7));
        AiGunner g = bot.gunner;
        boolean reloading = g.reloading();
        if (reloading && !wasReloading) AiVoice.say((ServerLevel) m.level(), bot, AiVoiceBase.Line.RELOADING, tick);
        wasReloading = reloading;
        boolean aiming = g.wantsFire() || mode == Mode.PEEK;
        // held up over its cover with no look along it: the arms the pose layer draws for that (blind fire)
        boolean blind = g.blind && low;
        // a slide or a roll is the action while it lasts, over all else (pose-contract §4)
        byte dash = bot.dash.kind(tick);
        // a sign with the free hand, a hand to a door: only with nothing else for its hands to do (not aiming, a peek
        // too, nor firing blind)
        boolean sign = tick < bot.gestureAt + bot.gestureTicks && !aiming && !blind && !lying;
        AiPose.set(m, AiPose.of(m).withStance(lying ? AiPose.PRONE : low ? AiPose.CROUCH : AiPose.STAND)
                .withLean((byte) (lying || low || mode != Mode.PEEK ? 0 : leanSide), tick)
                .withArms(blind ? AiPose.BLIND : aiming ? AiPose.AIM : tick <= bot.stackUntil && AiBot.gestures() ? AiPose.STACK : AiPose.HOLD)
                .withAlert(mode == Mode.IDLE ? AiPose.CALM : AiPose.FIGHT)
                .withAction(dash != AiPose.NONE ? dash : tick < throwUntil ? AiPose.THROW : reloading ? AiPose.RELOAD : sign ? bot.gesture : AiPose.NONE,
                        (int) (dash != AiPose.NONE ? bot.dash.since() : sign && tick >= throwUntil && !reloading ? bot.gestureAt : tick),
                        (short) (dash != AiPose.NONE ? AiDash.TICKS : tick < throwUntil ? THROW_TICKS : reloading ? g.reloadTicks() : sign ? bot.gestureTicks : 0)));
        if (!lying) {
            Pose want = low ? Pose.CROUCHING : Pose.STANDING;
            if (m.getPose() != want) m.setPose(want);
        }
        // after the game's pose: the boxes are kept for this pose and size
        leanBoxes = AiLean.boxes((ServerLevel) m.level(), m, aiming, leanBoxes, tick);
    }

    /**
     * No one near: it stops thinking where it stands, and its body is not left leaned out or aiming for as long as it
     * sleeps (the clients would draw it so, and its own boxes for shots would stay leaned). An action ends by itself
     * (the clients play it its ticks); the stance stays the game's pose (lying, crouching).
     */
    @Override
    public void sleep(AiBot bot, long tick) {
        Mob m = bot.mob;
        AiPose.set(m, AiPose.of(m).withLean((byte) 0, tick).withArms(AiPose.HOLD).withAlert(AiPose.CALM));
        leanBoxes = AiLean.drop((ServerLevel) m.level(), m, leanBoxes);
    }

    /** a decision of a moment, for the journal (what: a constant, so nothing is built with the journal off) */
    /** a line of its own in the decision journal (AiSupply) */
    void note(AiBot bot, long tick, String what) {
        event(bot, tick, what);
    }

    private void event(AiBot bot, long tick, String what) {
        if (AiThoughts.on()) thoughts.event(bot, tick, what);
    }

    private void decide(AiBot bot, long tick) {
        if (!(bot.mob.level() instanceof ServerLevel level)) return;
        // its ways keep out of the fire of slits its foes are behind (AiBunker), whatever it is doing
        bot.mover.avoid(PathSearch.Cost.sum(AiBunker.avoid(bot, level, tick), AiHatch.avoid(bot, level, tick)));
        if (tick - unreachableSince > 400) {
            unreachable.clear();
            unreachableSince = tick;
        }
        // its cover out of reach, whatever it was doing (on its way, holding, back in from a peek): other cover
        if (spot != null && bot.mover.failed() && bot.mover.goal() == spot.cell()) {
            unreachable.add(spot.cell());
            drop(bot);
            nextQuery = tick;
            event(bot, tick, "cover out of reach: gives it up");
        }
        // a grenade it knows of to burst near it: it runs, whatever it was doing
        if (dodge(bot, level, tick)) return;
        // throwing: it stands while its arm goes over
        if (tick < throwUntil) {
            bot.gunner.fire(false);
            return;
        }
        // its near throw: down behind its cover till that has gone off (it lies if it may, else it crouches)
        if (downGrenade != -1) {
            Entity g = level.getEntity(downGrenade);
            // shot, or one of them in sight near: it is up to that (and runs from its grenade as from any) while it can
            TargetMemory.Noise hn = bot.memory.noise();
            TargetMemory.Contact near = bot.memory.focus(bot.mob.getX(), bot.mob.getZ());
            boolean roused = hn != null && hn.hurt && hn.tick != hitSeen || near != null && near.state == TargetMemory.State.VISIBLE
                    && bot.mob.distanceToSqr(near.x, near.y, near.z) < BLIND_NEAR * BLIND_NEAR;
            // too late to run: down it stays
            if (roused && downUntil - DOWN_AFTER - tick < UP_BEFORE) roused = false;
            if (roused && AiGrenades.trace) throwNote += String.format(java.util.Locale.ROOT, "; up %d ticks before its burst (%s)", downUntil - DOWN_AFTER - tick,
                    hn != null && hn.hurt && hn.tick != hitSeen ? "shot" : "one near in sight");
            if (g != null && !g.isRemoved() && tick < downUntil && !roused) {
                bot.gunner.fire(false);
                if (downLying) bot.prone.want();
                else crouch = true;
                return;
            }
            downGrenade = -1;
        }
        // its squad's supplier on a run to one that is short (AiSupply): nothing else till it has handed over
        if (AiSupply.step(this, bot, level, tick)) return;
        // its squad's medic on its way to one hurt, or treating them (AiMedic)
        if (AiMedic.step(this, bot, level, tick)) {
            why = Why.MEDIC;
            return;
        }
        // a river to cross to a foe: at the water's edge for its wave, or over with it (AiCrossing)
        if (AiCrossing.step(this, bot, level, tick)) return;
        // its side's thrower at a bunker's slit: beside it, out to throw, back (AiBunker)
        if (AiBunker.step(this, bot, level, tick)) return;
        // on its side's way down a shaft, on the ladder: on down whatever it sees, firing (no cover on a ladder) (AiHatch)
        if (AiHatch.onLadder(this, bot, level, tick)) return;
        TargetMemory.Contact c = bot.memory.focus(bot.mob.getX(), bot.mob.getZ());
        // a new foe in sight: the building fought in before is no more what it goes after
        if (c != null && c.state == TargetMemory.State.VISIBLE) bot.fought = null;
        TargetMemory.Noise n = bot.memory.noise();
        // a burst at the place for those on the move goes on only while the decision below is that again
        boolean wasSuppressing = suppressing;
        suppressing = false;
        // going in, just through the way in: its gun on the dead corner of its side, whatever it heard or was hit by
        // (one of it killed in there: those not in yet hold by the way in, guns on the killer); a foe in sight it fights
        if (AiEntry.on() && (c == null || c.state != TargetMemory.State.VISIBLE)) {
            AiEntry.Look look = AiEntry.entering(this, bot, level, tick);
            // (a hit is not let go: after its corner it turns to it; holding, or on its killed one's killer, it takes it
            // at once; another entry's grenade out near it, it keeps from that first)
            if (look != null && look.why() != Why.ENTRY_CORNER && n != null && n.hurt && n.tick != hitSeen) look = null;
            if (look != null && (AiEntry.holds(bot, level) || AiBunker.holds(bot, level))) look = null;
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
        // shot from where it does not look: it turns there, and its cover, seen into from there, is no cover
        if (n != null && n.hurt && n.tick != hitSeen && (c == null || c.state != TargetMemory.State.VISIBLE)) {
            hitSeen = n.tick;
            hit(bot, level, n, tick);
            return;
        }
        // its entry's grenade out, not burst yet: at its place beside the way in, whatever it sees (AiEntry)
        Long shelter = AiEntry.on() ? AiEntry.sheltered(bot, level) : null;
        if (shelter != null) {
            shelter(bot, shelter, c, tick);
            return;
        }
        // another of its side's entry's grenade out (or one in through a bunker's slit), it behind blocks from the burst in its
        // reach: it stays where it is (AiEntry, AiBunker)
        if (AiEntry.on() && AiEntry.holds(bot, level) || AiBunker.holds(bot, level)) {
            shelter(bot, Long.MIN_VALUE, c, tick);
            return;
        }
        // its entry's thrower, no foe in its sight and not shot at since its throw began: to the opening and the grenade
        // in, whatever it heard or lost sight of (in sight: it fights; shot at: it takes cover as ever) (AiEntry)
        if (AiEntry.on() && (c == null || c.state != TargetMemory.State.VISIBLE)) {
            Vec3 door = AiEntry.throwing(this, bot, level, tick);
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
        // going round for its side's pair, the foe still far: on round by the order, not into a fight from here (C4)
        if (c != null && AiCommander.goesRound(bot, c, tick) && ordered(bot, level, tick)) {
        }
        // pinned down and sent back by its staff (C5, Break contact): a smoke between it and the foe, then back by the order
        else if (c != null && AiCommander.breaksContact(bot, tick) && breakContact(bot, level, c, tick)) {
        }
        // in sight, sitting behind low cover (its legs hidden, still): a grenade over it
        else if (c != null && c.state == TargetMemory.State.VISIBLE && sits(c) && grenade(bot, level, new Vec3(c.x, c.y, c.z), tick, false)) {
        }
        else if (c != null && c.state == TargetMemory.State.VISIBLE) combat(bot, level, c, tick);
        // its squad's flanker: round the side of the place they went out of sight, to cover that sees it
        // (not into a room ahead of those that go in together: AiEntry)
        else if (c != null && c.state != TargetMemory.State.VISIBLE && !(AiEntry.on() && AiEntry.roomed(bot, level, c, tick)) && flank(bot, level, c, tick)) {
        }
        // gone behind cover a moment ago: a grenadier's shell where they went (AiGrenadier), else a grenade over it
        else if (c != null && c.state == TargetMemory.State.LOST && tick - c.lostTick >= LOST_FIRST && AiGrenadier.step(this, bot, level, c, tick))
            why = Why.GRENADIER;
        else if (c != null && c.state == TargetMemory.State.LOST && tick - c.lostTick >= LOST_FIRST
                && grenade(bot, level, new Vec3(c.lostX, c.lostY, c.lostZ), tick, true)) {
        }
        // out of sight a while, looked for already (or no cover to look from): it goes for them
        else if (c != null && c.state == TargetMemory.State.LOST && pushes(bot, c, tick)) search(bot, level, c, tick);
        // one of its squad on the move: it keeps the place they went out of sight under fire, a burst every few seconds;
        // one that watches where they may come out fires at that way out instead (where they went is behind a wall from
        // there: the likely place of the enemy, as an overwatch's fire goes for a bound)
        // (its base of fire goes on while the wait has turned into a search: the one gone round is still on its way)
        else if (c != null && (c.state == TargetMemory.State.LOST || c.state == TargetMemory.State.SEARCH && mode != Mode.SEARCH && AiSquads.base(bot))
                && spot != null && (mode == Mode.COVER || mode == Mode.PEEK || mode == Mode.HOLD)
                && (wasSuppressing || AiSquads.suppresses(bot, c, tick))) {
            suppressing = wasSuppressing;
            suppress(bot, c, tick, AiSquads.base(bot) || !watchesExit(bot, c, tick) ? null : exit);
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
        else if (c != null && c.state == TargetMemory.State.SEARCH && (mode == Mode.SEARCH || AiSquads.mayHunt(bot, c.id) && !bot.confidence.holdsBack(tick)))
            search(bot, level, c, tick);
        else if (c != null && c.state == TargetMemory.State.SEARCH) {
            // waiting its turn while two of its side search for it: it keeps it in mind meanwhile (not one holding
            // back, nor one kept back for another reason: those forget it as before)
            if (!bot.confidence.holdsBack(tick) && AiSquads.othersHunt(bot, c.id)) bot.memory.waitKeep(c, tick);
            hold(bot, level, c, tick);
        }
        // knows of no one, a foe it knew of fallen in a building a moment ago: in and through its rooms (there may be more)
        // (as one going after a lost target: no more than HUNTERS of its side, its base of fire, marksman, grenadier and
        // one holding back stay)
        else if (c == null && bot.fought != null && !bot.confidence.holdsBack(tick) && (why == Why.FOUGHT || AiSquads.mayHunt(bot, bot.fought.id)) && fought(bot, level, tick)) {
        }
        else if (n != null) alert(bot, level, n, tick);
        // knows of no one: its side's commander's order, if it has one (AiCommander)
        else if (ordered(bot, level, tick)) {
        }
        else idle(bot, tick);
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

    // ------------------------------------------------------------------ in sight

    private void combat(AiBot bot, ServerLevel level, TargetMemory.Contact c, long tick) {
        Vec3 eye = new Vec3(c.x, c.y + 1.5, c.z);
        double dist = bot.mob.position().distanceTo(new Vec3(c.x, c.y, c.z));
        // in sight: its eye follows the target tick by tick (looks for it come every few ticks; once they lose it,
        // this is not run and it aims where it went)
        Entity seen = level.getEntity(c.id);
        Vec3 chest = seen != null ? seen.position().add(0, seen.getBbHeight() * CHEST, 0) : new Vec3(c.x, c.y + 1.1, c.z);
        watch = chest;
        AiGunner g = bot.gunner;
        if (seen != null) {
            // at what it saw of them at its last look: the whole body at the chest; else the middle of what shows
            // (head and chest over a low wall, chest and legs under a beam), or the one part; less than the whole
            // body, the trigger waits for that alone
            int parts = c.parts == 0 || !aimParts ? Senses.WHOLE : c.parts;
            double half = parts == Senses.WHOLE ? AiAim.HALF_HEIGHT : Math.max(PART_HALF_MIN, PART_HALF * seen.getBbHeight());
            // one leaning round a corner: the part where the lean has it (its head out past the corner)
            if (seen instanceof net.minecraft.world.entity.LivingEntity le && AiLean.frac(le) != 0F)
                g.track(c.id, AiLean.point(le, aimAt(parts) * seen.getBbHeight()), 0, half, tick);
            else g.track(c.id, chest, (aimAt(parts) - CHEST) * seen.getBbHeight(), half, tick);
        } else g.aim(chest);
        // a new fight (nobody in sight a while): a target near, or one that looks at it, it answers with a burst where
        // it stands before it goes for cover, as a soldier answers a contact; far off and unseen, cover first
        AiSkill skill = AiSkill.current();
        if (tick - lastCombat > ENGAGE_GAP) {
            engagedTick = tick;
            if (seen != null) AiVoice.say(level, bot, AiVoiceBase.Line.CONTACT, tick);
            boolean onTheWay = spot == null || mode == Mode.TO_COVER && !bot.mover.arrived();
            boolean watched = seen != null && watches(seen, bot.mob);
            answerUntil = onTheWay && (dist <= skill.answerNear() || watched) ? tick + answerTicks(bot, skill) : 0;
        }
        lastCombat = tick;
        if (tick < answerUntil) {
            // one of its own in the line: no burst from here, a step aside at once (as fights here do, later)
            if (g.blockedTicks > ANSWER_BLOCKED) {
                answerUntil = 0;
                g.blockedTicks = 0;
                g.fire(false);
                // on its way to cover: on to it (out of the line as well); with none, a step aside, and no cover query
                // to take it back before it gets there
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
        TacticalMap map = TacticalMap.of(level);
        // shaken: back to cover farther off, one wave of its squad at a time
        if (fallBack(bot, level, map, c, eye, tick)) return;
        // hurt, a medic of its squad to treat it: to cover where the medic can come, and it waits there (AiMedic)
        if (wounded(bot, level, map, c, eye, tick)) return;
        // a marksman with a target far off: from its perch (AiMarksman)
        if (AiMarksman.step(this, bot, level, c, tick)) {
            why = Why.MARKSMAN;
            return;
        }
        // a grenadier: its shells lobbed at them (AiGrenadier)
        if (AiGrenadier.step(this, bot, level, c, tick)) {
            why = Why.GRENADIER;
            return;
        }
        // hit, or a shot close past it: often other cover
        TargetMemory.Noise hurt = bot.memory.noise();
        if (hurt != null && hurt.hurt && hurt.tick != hitSeen) {
            hitSeen = hurt.tick;
            if (spot != null && (mode == Mode.COVER || mode == Mode.PEEK) && tick - lastShift > SHIFT_GAP && !bot.prone.fresh(tick)
                    && !bot.confidence.fallsBack(tick) && !AiMedic.waits(bot) && AiChoice.ask(bot, Ask.SHIFT_ON_HIT, bot.mob.getRandom().nextFloat() < SHIFT_HIT, tick)) shift(bot, tick, "shot at in cover: other cover");
        }
        // in cover a while: a better place, if there is one now
        if (spot != null && mode == Mode.COVER && bot.mover.arrived() && !bot.prone.fresh(tick) && AiSquads.mayMove(bot) && !bot.confidence.fallsBack(tick)
                && (tick < nextBetter || !AiMedic.waits(bot)) && AiChoice.ask(bot, Ask.BETTER_COVER, tick >= nextBetter, tick)) {
            nextBetter = tick + BETTER_MIN + bot.mob.getRandom().nextInt(BETTER_MAX - BETTER_MIN);
            List<Vec3> all = threats(bot, c, eye);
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
            if (Senses.plain(AiBots.voxels(level), eye.x, eye.y, eye.z, BlockPos.getX(s) + 0.5, BlockPos.getY(s) + look, BlockPos.getZ(s) + 0.5)) {
                drop(bot);
                relocations++;
                nextQuery = tick;
                event(bot, tick, "cover seen into: gives it up");
            }
        }
        // lying down a moment ago (far off, pinned, a long reload): it lies its time out before it runs for cover
        if (spot == null && tick >= nextQuery && !bot.prone.fresh(tick)) {
            nextQuery = tick + QUERY_EVERY + bot.mob.getRandom().nextInt(10);
            if (takeCover(bot, level, map, threats(bot, c, eye), false, true)) why = Why.SEEN_COVER;
        }
        if (spot == null) {
            // no cover to be had: fight where it stands (lying, far off or pinned down by shots flying past), a step
            // aside when one of its own is in the line. Swimming it can do neither: out of the water first
            mode(Mode.COVER, tick);
            if (AiWater.swims(bot.mob)) {
                // the place it makes for kept while it may get there (another each tick would start the way over)
                if (shore != Long.MIN_VALUE && bot.mover.goal() == shore && (bot.mover.failed() || bot.mover.noWay())) badShore = shore;
                if (shore == Long.MIN_VALUE || shore == badShore || bot.mover.goal() != shore) shore = AiWater.ashore(map, bot.mob, badShore);
                if (shore != Long.MIN_VALUE) {
                    bot.mover.goTo(shore, 0.35, RUN);
                    why = Why.ASHORE;
                    return;
                }
            } else shore = Long.MIN_VALUE;
            // on a ladder (up a shaft, its head out of a hatch) it neither fights nor hides: off it first
            if (bot.mob.onClimbable() && !bot.mob.onGround()) {
                long off = AiHatch.offLadder(level, bot.mob);
                if (off != Long.MIN_VALUE) {
                    bot.mover.goTo(off, 0.35, RUN);
                    why = Why.OFF_LADDER;
                    return;
                }
            }
            // in the fire of a bunker's slit with nothing to hide behind: out of its wedge to the side
            if (asideCell != Long.MIN_VALUE && bot.mover.goalIs(asideCell) && bot.mover.failed()) {
                asideCell = Long.MIN_VALUE;
                asideAt = tick + ASIDE_EVERY * 5;
            }
            if (!AiWater.swims(bot.mob) && AiSquads.mayMove(bot) && tick >= asideAt && (asideCell == Long.MIN_VALUE || !bot.mover.goalIs(asideCell))) {
                asideAt = tick + ASIDE_EVERY;
                asideCell = AiBunker.aside(level, bot, tick);
            }
            if (asideCell != Long.MIN_VALUE && AiSquads.mayMove(bot) && !(bot.mover.goalIs(asideCell) && bot.mover.arrived())) {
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
        // its own cover in the way of its shots (it sees over it, a bullet would not go over) too long: out to its
        // peek if it has one, else other cover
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
        // one of its own in the line too long: other cover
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
        // on its way to cover it got nowhere a while (the way shut, stuck at a step) and one of its own keeps it from
        // firing all that time: other cover, as from cover (the stands: two foes side by side a block from a squad,
        // each holding fire for the other 1600 ticks)
        long still = mode == Mode.TO_COVER && !bot.mover.arrived() ? still(bot, tick) : 0;
        if (still > BLOCKED_MOVE && g.blockedTicks > BLOCKED_MOVE && AiSquads.mayMove(bot)
                && bot.mob.getAttributeValue(Attributes.MOVEMENT_SPEED) > 0 && !byLadder(bot)) {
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
            // on its way: near, in sight, it walks there firing (as a player backs off shooting); else it runs, holding fire
            boolean near = dist <= skill.answerNear() * NEAR_WALK;
            // the last blocks at a run: a slide into low cover; a shot close past it on the way: a roll
            if (!near) {
                boolean lowCover = spot.peek() == spot.cell() || !spot.hasPeek();
                net.minecraft.core.BlockPos cell = net.minecraft.core.BlockPos.of(spot.cell());
                if (bot.dash.consider(level, bot.mob, spot.cell(), net.minecraft.world.phys.Vec3.atBottomCenterOf(cell), lowCover,
                        g.reloading() || tick < throwUntil, tick) != AiPose.NONE)
                    event(bot, tick, "dash: slide or roll");
            }
            bot.stoop.follow(eye);
            bot.mover.goTo(spot.cell(), 0.35, near ? WALK : RUN);
            g.fire(near && burst(bot, tick, false));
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
                // behind low cover it fires standing, and goes down only for a long reload
                if ((reload || g.reloading()) && dist >= PRONE_NEVER && longReload(g)) bot.prone.want();
                // pinned down there: it does not rise into the fire, it fires blind over the cover where they were seen
                if (reload || dist < BLIND_NEAR || !blindFire(bot, level, new Vec3(c.x, c.y + 1.1, c.z), false, tick)) {
                    g.fire(bot.prone.upright(tick) && !reload && burst(bot, tick, false));
                    // each burst over low cover is a look out of it: after two or three now and then other cover, after
                    // FROM_ONE for sure, as from one place to peek from (low cover is one place) (else one behind low cover never left it but hit)
                    if (burstUntil != 0 && burstUntil != lowBurst) {
                        lowBurst = burstUntil;
                        coverPeeks++;
                    }
                    if (burstUntil != 0 && tick > burstUntil && lowAsked != burstUntil) {
                        lowAsked = burstUntil;
                        boolean must = coverPeeks >= FROM_ONE && !AiSquads.coversFallBack(bot);
                        if (tick - lastShift > SHIFT_GAP && (must || AiSquads.mayMove(bot)) && AiChoice.ask(bot, Ask.SHIFT_AFTER_PEEK, must
                                || coverPeeks >= 2 + bot.mob.getRandom().nextInt(2) && bot.mob.getRandom().nextFloat() < SHIFT_PEEKS, tick)) {
                            lowShifts++;
                            g.fire(false);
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
            } else g.fire(false);
            if (reload) g.reload();
            // on its way in: the reason it is coming in stays
            if (there) why = reload || g.reloading() ? (low ? Why.LOW_RELOAD : Why.RELOAD) : g.dry() ? Why.DRY : g.blind ? Why.BLIND : low ? Why.LOW_FIGHT : Why.HIDE;
            // out to fire before its time when one of its squad falls back (cover fire for it), a moment after it was
            // back in; not one falling back itself
            if (!low && there && !reload && !g.reloading() && spot.hasPeek() && g.loaded() != 0
                    && AiChoice.ask(bot, Ask.PEEK_FIGHT, tick >= hideUntil || coversNow(bot, tick), tick)) {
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
            if (tick - peekSince > PEEK_BLIND + 40 || g.loaded() == 0 || there && AiChoice.ask(bot, Ask.BACK_IN, done, tick)) {
                g.fire(false);
                bot.mover.goTo(spot.cell(), 0.35, WALK);
                mode(Mode.COVER, tick);
                backIn = tick;
                hideUntil = tick + HIDE_MIN + bot.mob.getRandom().nextInt(HIDE_MAX - HIDE_MIN);
                why = g.loaded() == 0 ? Why.BACK_EMPTY : done ? Why.BACK_DONE : Why.BACK_LONG;
                // looked out of one cover two or three times: now and then other cover; from one place FROM_ONE
                // times, or out of one cover FROM_COVER times: other cover for sure
                // one it must make (too many looks out of one place) it makes in a squad too; one it may, only covered
                // (not while it covers one of its squad falling back: it stays for it)
                boolean must = (peeksHere >= FROM_ONE || coverPeeks >= FROM_COVER) && !AiSquads.coversFallBack(bot);
                if (tick - lastShift > SHIFT_GAP && (must || AiSquads.mayMove(bot)) && AiChoice.ask(bot, Ask.SHIFT_AFTER_PEEK, must
                        || coverPeeks >= 2 + bot.mob.getRandom().nextInt(2) && bot.mob.getRandom().nextFloat() < SHIFT_PEEKS, tick))
                    shift(bot, tick, "looked out of one cover " + coverPeeks + " times: other cover");
            }
        }
    }

    /**
     * In cover from a target it cannot see now: it hides a while (reloading), then looks out from its peek where the
     * target was last seen. Seen there, the fight goes on ({@link #combat}); not seen, it gets back in and waits
     * ({@link #hold}). Over low cover it sees over it standing: not seen means gone.
     */
    private void coverCycle(AiBot bot, TargetMemory.Contact c, long tick) {
        CoverQuery.Spot s = spot;
        Vec3 lost = new Vec3(c.lostX, c.lostY + 1.1, c.lostZ), look = lookFor(bot, c, tick);
        watch = look;
        AiGunner g = bot.gunner;
        g.fire(false);
        g.aim(look);
        if (mode == Mode.TO_COVER) {
            if (!bot.mover.arrived()) return;
            mode(Mode.COVER, tick);
            // at flanking cover it looks out soon: the look round the side is what it came for
            int min = quickLook ? FRESH_HIDE_MIN : HIDE_MIN, max = quickLook ? FRESH_HIDE_MAX : HIDE_MAX;
            quickLook = false;
            hideUntil = tick + min + bot.mob.getRandom().nextInt(max - min);
        }
        if (mode == Mode.COVER) {
            if (!bot.mover.goalIs(s.cell())) bot.mover.goTo(s.cell(), 0.35, WALK);
            boolean low = s.peek() == s.cell() || !s.hasPeek();
            // pinned down behind low cover: no look over it into the fire, a burst blind over it where they went (a
            // reload only when a third or less is left, as in a fight: not after its first blind shot)
            if (low && bot.mover.arrived() && keptDown(bot, tick)) return;
            if (low && bot.mover.arrived() && !(g.loaded() >= 0 && g.loaded() < Math.max(1, g.capacity() / 3) && g.ammo.any())
                    && lost.distanceTo(bot.mob.position()) >= BLIND_NEAR && blindFire(bot, (ServerLevel) bot.mob.level(), lost, true, tick)) return;
            boolean reload = g.loaded() >= 0 && g.loaded() < g.capacity() && g.ammo.any();
            if (reload) g.reload();
            // behind low cover it lies only for a long reload, keeps low while it waits, and stands to look
            if (low && bot.mover.arrived() && (reload || g.reloading()) && longReload(g)) bot.prone.want();
            crouch = low && bot.mover.arrived() && (reload || g.reloading() || tick < hideUntil);
            why = reload || g.reloading() ? Why.RELOAD : low ? Why.LOW_HIDE : Why.LOST_HIDE;
            if (bot.mover.arrived() && !reload && !g.reloading() && AiChoice.ask(bot, Ask.LOOK_LOST, tick >= hideUntil, tick)) {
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
                // looked out where they were, and they are not there: back in, to wait for them
                blindLost = c.lostTick;
                bot.mover.goTo(s.cell(), 0.35, WALK);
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
    private Vec3 lookFor(AiBot bot, TargetMemory.Contact c, long tick) {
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
            Vec3 eye = watchEye(bot);
            boolean wentSeen = VoxelRay.clear(AiBots.voxels((ServerLevel) bot.mob.level()), eye.x, eye.y, eye.z, c.lostX, c.lostY + 1.1, c.lostZ, Voxel.SIGHT);
            exitWanted = exitShare > 0F && (!wentSeen || squadOn == WATCH_WENT || squadOn != WATCH_EXIT && bot.mob.getRandom().nextFloat() < exitShare);
        }
        long from = spot == null ? WHERE_IT_STANDS : spot.hasPeek() ? spot.peek() : spot.cell();
        if (exitWanted && from != exitFrom && ExitSpots.mayPick(tick)) {
            exitFrom = from;
            ServerLevel level = (ServerLevel) bot.mob.level();
            long cell = ExitSpots.pick(TacticalMap.of(level), AiBots.voxels(level), Vecs.of(watchEye(bot)), c.lostX, c.lostY, c.lostZ, c.vx, c.vz,
                    GameRandoms.of(bot.mob.getRandom()), squadExits(bot, c));
            boolean had = exit != null;
            exit = cell == Long.MIN_VALUE ? null : new Vec3(BlockPos.getX(cell) + 0.5, BlockPos.getY(cell) + 1.1, BlockPos.getZ(cell) + 0.5);
            if (exit != null && !had) {
                exits++;
                event(bot, tick, "watches where they may come out");
            }
        }
        return exit != null ? exit : new Vec3(c.lostX, c.lostY + 1.1, c.lostZ);
    }

    /** what the rest of its squad watches for the same loss: WATCH_WENT one of them where it went, else WATCH_EXIT one a way out, else 0 */
    static final int WATCH_WENT = 1, WATCH_EXIT = 2;
    /** a squad mate's loss this near in time, of the same target or of one lost this near it, is the same loss: ticks, blocks */
    static final int SAME_LOSS = 60;
    static final double SAME_PLACE = 8;

    /** a squad mate chose for the same loss (foes gone behind the same wall together count as one) */
    private static boolean sameLoss(AiSoldier os, TargetMemory.Contact c) {
        if (os.exitId == Integer.MIN_VALUE || Math.abs(os.exitFor - c.lostTick) > SAME_LOSS) return false;
        if (os.exitId == c.id) return true;
        double dx = os.exitLostX - c.lostX, dz = os.exitLostZ - c.lostZ;
        return dx * dx + dz * dz <= SAME_PLACE * SAME_PLACE;
    }

    private static int squadWatches(AiBot bot, TargetMemory.Contact c) {
        AiSquads.Squad s = AiSquads.of(bot);
        if (s == null) return 0;
        int on = 0;
        for (AiBot o : s.bots)
            if (o != bot && o.brain instanceof AiSoldier os && sameLoss(os, c)) {
                if (!os.exitWanted) return WATCH_WENT;
                on = WATCH_EXIT;
            }
        return on;
    }

    /** the ways out its squad mates watch for the same loss */
    private static List<Vec3d> squadExits(AiBot bot, TargetMemory.Contact c) {
        AiSquads.Squad s = AiSquads.of(bot);
        if (s == null) return List.of();
        List<Vec3d> out = new java.util.ArrayList<>(2);
        for (AiBot o : s.bots)
            if (o != bot && o.brain instanceof AiSoldier os && os.exit != null && sameLoss(os, c)) out.add(Vecs.of(os.exit));
        return out;
    }

    /** the stands: the way out it watches for its loss (null: none, or where they went), and whether it chose one */
    @Nullable Vec3 exitWatched() {
        return exit;
    }

    boolean exitChosen() {
        return exitWanted;
    }

    /** it will watch a way out, not yet found from where it watches now (ExitSpots.mayPick: next tick) */
    private boolean exitPending() {
        return exitWanted && exitFrom != (spot == null ? WHERE_IT_STANDS : spot.hasPeek() ? spot.peek() : spot.cell());
    }

    /** it watches where a target it lost may come out (its choice for this loss made now if not yet) */
    private boolean watchesExit(AiBot bot, TargetMemory.Contact c, long tick) {
        lookFor(bot, c, tick);
        return exit != null;
    }

    /** the eye it will watch from: out at its peek (or up over its low cover), else where it stands */
    private Vec3 watchEye(AiBot bot) {
        Mob m = bot.mob;
        if (spot == null) return m.getEyePosition();
        BlockPos at = BlockPos.of(spot.hasPeek() ? spot.peek() : spot.cell());
        return Vec3.atBottomCenterOf(at).add(0, m.getDimensions(Pose.STANDING).eyeHeight(), 0);
    }

    /** fires in bursts with pauses; whether to hold the trigger now */
    private boolean burst(AiBot bot, long tick, boolean anywhere) {
        if (burstUntil == 0 || tick > burstUntil + BURST_PAUSE) {
            burstUntil = tick + BURST_MIN + bot.mob.getRandom().nextInt(BURST_MAX - BURST_MIN);
            bursts++;
        }
        boolean on = tick <= burstUntil;
        if (anywhere) bot.gunner.fire(on);
        return on;
    }

    /** the threats in a fight: the one it fights first, then the others it sees or lost a moment ago (at most MORE) */
    private static List<Vec3> threats(AiBot bot, TargetMemory.Contact fought, Vec3 eye) {
        List<Vec3> out = new java.util.ArrayList<>();
        out.add(eye);
        for (TargetMemory.Contact o : bot.memory.contacts()) {
            if (o == fought || out.size() > MORE) continue;
            if (o.state == TargetMemory.State.VISIBLE) out.add(new Vec3(o.x, o.y + 1.5, o.z));
            else if (o.state == TargetMemory.State.LOST) out.add(new Vec3(o.lostX, o.lostY + 1.5, o.lostZ));
        }
        return out;
    }

    /** where on a target it aims, as a part of its height, for the parts of it seen (Senses bits) */
    static double aimAt(int parts) {
        return switch (parts) {
            case Senses.HEAD | Senses.CHEST -> (HEAD + CHEST) / 2;
            case Senses.CHEST | Senses.LEGS -> (CHEST + LEGS) / 2;
            case Senses.HEAD, Senses.HEAD | Senses.LEGS -> HEAD;
            case Senses.LEGS -> LEGS;
            default -> CHEST;
        };
    }

    /** whether it fires blind when pinned down behind low cover (off only for the stands' "before") */
    static boolean blindOn = true;
    /** nearer than this, blocks, it rises and aims: blind fire is for a foe it cannot look at, not one at arm's length */
    static final double BLIND_NEAR = 6;
    // for the stands: ticks it fired blind, and ticks it held it back for a wall between it and there
    public int blindTicks, blindWalled;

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

    /** pinned down behind one low cover this long, ticks: it leaves it for other cover */
    static final int KEPT_DOWN = 100;
    private long downSince, downCell = Long.MIN_VALUE;
    /** the stands: times it left cover it was kept down in */
    public int keptDowns;

    /**
     * Kept pinned down behind this low cover KEPT_DOWN ticks (the scale holds it down as long as the fire lasts:
     * AiUnderFire): they have its place, it goes for other cover, as after a hit. Whether it left.
     */
    private boolean keptDown(AiBot bot, long tick) {
        if (!AiUnderFire.on() || !bot.prone.pinned(tick) || spot.cell() != downCell) {
            downSince = tick;
            downCell = spot.cell();
            return false;
        }
        if (tick - downSince < KEPT_DOWN || tick - lastShift <= SHIFT_GAP || bot.prone.fresh(tick) || bot.confidence.fallsBack(tick)
                || !AiSquads.mayMove(bot) || AiSquads.coversFallBack(bot)) return false;
        keptDowns++;
        shift(bot, tick, "kept down in one cover: other cover");
        return true;
    }

    /** a reload of its gun is one to lie down for */
    static boolean longReload(AiGunner g) {
        return g.reloadTicks() >= AiProne.LONG_RELOAD;
    }

    /**
     * Where it looks out from this time: one of its cover's places to shoot from that none of its own side holds,
     * another than last time where it can; held as its own.
     */
    private long choosePeek(AiBot bot, Vec3 at) {
        long[] all = spot.peeks();
        long[] taken = AiBots.friendsSpots(bot)[1];
        long[] free = new long[all.length];
        int n = 0;
        for (long k : all) {
            boolean held = false;
            for (long t : taken) held |= t == k;
            if (!held) free[n++] = k;
        }
        // of those, the ones it sees the place from (a way out found from one peek may be hidden from another)
        if (n > 1 && bot.mob.level() instanceof ServerLevel level) {
            VoxelRay.Source v = AiBots.voxels(level);
            double eyeH = bot.mob.getDimensions(Pose.STANDING).eyeHeight();
            long[] sees = new long[n];
            int m = 0;
            for (int i = 0; i < n; i++) {
                Vec3 e = Vec3.atBottomCenterOf(BlockPos.of(free[i])).add(0, eyeH, 0);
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
            // another than last time
            int i = bot.mob.getRandom().nextInt(n);
            if (free[i] == lastPeek) i = (i + 1 + bot.mob.getRandom().nextInt(n - 1)) % n;
            pick = free[i];
        }
        peeksHere = pick == lastPeek ? peeksHere + 1 : 1;
        coverPeeks++;
        longestPeekRun = Math.max(longestPeekRun, peeksHere);
        lastPeek = pick;
        AiBots.claim(bot, spot.cell(), pick);
        return pick;
    }

    /** leaves its cover for other cover (not this one again for a while) */
    private void shift(AiBot bot, long tick, String what) {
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
    private boolean pushes(AiBot bot, TargetMemory.Contact c, long tick) {
        if (c.lostTick != pushLost) {
            pushLost = c.lostTick;
            pushAt = c.lostTick + PUSH_MIN + bot.mob.getRandom().nextInt(PUSH_MAX - PUSH_MIN + 1);
        }
        if (mode == Mode.SEARCH) return true;
        // holding back (AiConfidence): it waits for them; pressing on: it goes in half the time
        if (bot.confidence.holdsBack(tick)) return false;
        long at = bot.confidence.presses(tick) ? c.lostTick + (pushAt - c.lostTick) / 2 : pushAt;
        // in a squad: two at most go after it, and only while one of the rest covers them
        if (!AiSquads.mayHunt(bot, c.id) || !AiSquads.mayMove(bot)) return false;
        return AiChoice.ask(bot, Ask.PUSH_NOW, tick >= at && (spot == null || blindLost == c.lostTick), tick);
    }

    /** whether a looks at b: b's eyes within 20 degrees of where a's eyes point */
    static boolean watches(Entity a, Entity b) {
        Vec3 v = a.getViewVector(1F), d = AiLean.eye(b).subtract(AiLean.eye(a));
        double len = d.length();
        return len > 1e-3 && v.dot(d) / len >= WATCHED_COS;
    }

    /** the answering burst's ticks: about the skill's, a third either way */
    private static int answerTicks(AiBot bot, AiSkill skill) {
        int mean = skill.answerBurst(), spread = Math.max(1, mean / 3);
        return mean - spread + bot.mob.getRandom().nextInt(2 * spread + 1);
    }

    /** where it last moved from, and when: how long it has kept within STILL_REACH of there (still) */
    private double stillX = Double.NaN, stillZ;
    private long stillSince, lastStillAsk;
    /** a mob that keeps within this of where it was, blocks across, gets nowhere */
    static final double STILL_REACH = 0.5;
    /** a gap this long between asks (ticks) starts the count over: a new way to cover */
    static final int STILL_GAP = 10;

    /** ticks it has kept within STILL_REACH of one place, asked each tick on its way (a gap of STILL_GAP starts it over) */
    private long still(AiBot bot, long tick) {
        double dx = bot.mob.getX() - stillX, dz = bot.mob.getZ() - stillZ;
        if (Double.isNaN(stillX) || dx * dx + dz * dz > STILL_REACH * STILL_REACH || tick - lastStillAsk > STILL_GAP) {
            stillX = bot.mob.getX();
            stillZ = bot.mob.getZ();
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
    private static boolean byLadder(AiBot bot) {
        Mob m = bot.mob;
        if (m.onClimbable()) return true;
        AABB near = m.getBoundingBox().inflate(LADDER_NEAR, 4, LADDER_NEAR);
        for (Mob o : m.level().getEntitiesOfClass(Mob.class, near, o -> o != m && o.isAlive() && o.onClimbable()))
            if (AiTeams.own(m, o)) return true;
        return false;
    }
    /** a step and a half to the left or right of the line to at, to a cell the map has */
    private void sidestep(AiBot bot, ServerLevel level, Vec3 at) {
        double dx = at.x - bot.mob.getX(), dz = at.z - bot.mob.getZ(), len = Math.hypot(dx, dz);
        if (len < 1e-3) return;
        double px = -dz / len, pz = dx / len;
        int side = bot.mob.getRandom().nextBoolean() ? 1 : -1;
        long here = bot.mob.blockPosition().asLong(), fallback = Long.MIN_VALUE;
        double eye = bot.mob.getEyeHeight();
        // a step or two to a side, the first from which no one of its own is in the line (a step the wrong way, or too
        // short, left it in the line, and it stepped back and forth)
        for (double far : new double[] {1.5, 3}) {
            for (int k = 0; k < 2; k++, side = -side) {
                long cell = PathSearch.snap(TacticalMap.of(level), bot.mob.getX() + px * side * far, bot.mob.getY(), bot.mob.getZ() + pz * side * far);
                if (cell == Long.MIN_VALUE || cell == here) continue;
                Vec3 from = new Vec3(BlockPos.getX(cell) + 0.5, BlockPos.getY(cell) + eye, BlockPos.getZ(cell) + 0.5);
                if (!AiBots.friendInLine(level, bot.mob, from, at, AiGunner.CLEAR_CONE)) {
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

    /** a cover query against the threats; goes to the best spot found */
    private boolean takeCover(AiBot bot, ServerLevel level, TacticalMap map, List<Vec3> threats, boolean lookOut) {
        return takeCover(bot, level, map, threats, lookOut, false);
    }

    /** fight: from a target it sees, a place it can shoot from counts for more */
    private boolean takeCover(AiBot bot, ServerLevel level, TacticalMap map, List<Vec3> threats, boolean lookOut, boolean fight) {
        CoverQuery.Spot found = query(bot, level, map, threats, lookOut, fight);
        if (found == null) return false;
        go(bot, level, found, threats);
        return true;
    }

    private CoverQuery.@Nullable Spot query(AiBot bot, ServerLevel level, TacticalMap map, List<Vec3> threats, boolean lookOut, boolean fight) {
        return query(bot, level, map, threats, lookOut, fight, null);
    }

    /** flankFrom: its squad's middle, for cover off to the side of the threat from it (AiSquads); null: any */
    private CoverQuery.@Nullable Spot query(AiBot bot, ServerLevel level, TacticalMap map, List<Vec3> threats, boolean lookOut, boolean fight,
            @Nullable Vec3 flankFrom) {
        return query(bot, level, map, threats, lookOut, fight, flankFrom, 0);
    }

    /** back: falling back, no nearer the threat than this, blocks (0: as ever) */
    private CoverQuery.@Nullable Spot query(AiBot bot, ServerLevel level, TacticalMap map, List<Vec3> threats, boolean lookOut, boolean fight,
            @Nullable Vec3 flankFrom, double back) {
        CoverQuery.Params p = new CoverQuery.Params();
        p.flankFrom = flankFrom == null ? null : Vecs.of(flankFrom);
        if (flankFrom != null) p.radius = FLANK_RADIUS;
        // from what it only heard: cover it can look out of (low, or high with a peek); none such, it stays and watches
        p.needPeek = lookOut;
        p.current = spot == null ? Long.MIN_VALUE : spot.cell();
        // apart from its own side: not by their cover, not out of their peek
        long[][] friends = AiBots.friendsSpots(bot);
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
        p.fightAt = bot.gunner.fightAt() * bot.confidence.range(level.getGameTime());
        if (fight && heights && !threats.isEmpty()) heights(bot, level, threats.get(0), p);
        if (back > 0) {
            p.minFromThreat = back;
            p.fightAt = Math.max(p.fightAt, back + BACK_STEP);
        }
        var held = AiBots.heldByOthers(bot);
        List<CoverQuery.Spot> found = CoverQuery.find(map, AiBots.voxels(level), Vecs.of(bot.mob.position()), Vecs.of(threats), p,
                k -> held.test(k) || unreachable.contains(k), CoverQuery.POOL);
        // the pool is found whatever is asked for; which of it: the formula's best, or the imitation's pick (AiChoice)
        return found.isEmpty() ? null : found.get(AiChoice.rank(bot, found, level.getGameTime()));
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
    private static void heights(AiBot bot, ServerLevel level, Vec3 threat, CoverQuery.Params p) {
        p.up = CoverQuery.UP * (AiSquads.base(bot) ? 2 : 1);
        boolean slope = Math.abs(threat.y - CoverQuery.EYE - bot.mob.getY()) >= SLOPE;
        AiTerrain t = AiTerrain.ON ? AiTerrain.peek(level) : null;
        if (t != null) {
            p.land = Skyline.of(t);
            int x = bot.mob.getBlockX(), z = bot.mob.getBlockZ();
            TerrainTile tile = t.tile(x, z);
            // on the land's top (not under a roof or in a cave, which the layers do not see), its coarse cell a slope
            slope |= tile != null && Math.abs(tile.ground(x, z) - bot.mob.getBlockY()) <= 1 && tile.hi(x, z) - tile.lo(x, z) >= 2;
        }
        if (slope) p.reach = SLOPE_REACH;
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

    /**
     * Hurt with a medic of its squad to come (AiMedic.waits), fighting (it sees them), and out of cover, nor on its way
     * to one: to cover now,
     * whoever else of its squad moves (no waves), a look again WOUNDED_GAP later. Whether it went.
     */
    private boolean wounded(AiBot bot, ServerLevel level, TacticalMap map, TargetMemory.Contact c, Vec3 eye, long tick) {
        // a look again when it is not where its cover is (a peek's step out too): other cover, if the query finds one
        // (it shifts no other way while it waits; on the stand that was the better of the two)
        if (tick < nextWounded || bot.prone.lying() || spot != null && (bot.mover.arrived() || mode == Mode.TO_COVER) || !AiMedic.waits(bot)) return false;
        nextWounded = tick + WOUNDED_GAP;
        List<Vec3> all = threats(bot, c, eye);
        // cover it fights from as any other (out of their sight there, a peek to fire): hurt, not out of the fight
        CoverQuery.Spot to = query(bot, level, map, all, false, true);
        if (to == null || spot != null && to.cell() == spot.cell()) return false;
        go(bot, level, to, all);
        AiMedic.toCover++;
        event(bot, tick, "hurt: to cover for the medic");
        why = Why.WOUNDED;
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

    /** AiBunker.aside: the cell out of a slit's wedge it makes for, and when it looks for one next */
    private long asideCell = Long.MIN_VALUE, asideAt;
    static final int ASIDE_EVERY = 20;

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

    /** the cover's bursts in a crossing: this long, ticks, every so many */
    static final int COVER_BURST = 12, COVER_EVERY = 40;
    /** the cone the cover's fire keeps clear of its own, degrees (wider than a shot's: a rifle's and a machine gun's spread) */
    static final double COVER_CONE = 8;
    /** where along the far bank, blocks aside of the foe, the cover's aim may go to keep its own out of the line */
    private static final double[] COVER_ASIDE = {0, 2, -2, 4, -4, 6, -6};
    private double coverAside, coverDx, coverDz;

    private static boolean noSmoke(int why) {
        AiSmoke.skipped[why]++;
        return false;
    }

    /** it looks out early now to cover one of its squad falling back */
    private boolean coversNow(AiBot bot, long tick) {
        return waves && coverFire && (backIn == Long.MIN_VALUE || tick >= backIn + COVER_FIRE_GAP) && !bot.confidence.fallsBack(tick)
                && AiSquads.coversFallBack(bot);
    }

    /** on its way back to cover farther off (the stands) */
    public boolean fallingBack() {
        return backTo != Long.MIN_VALUE && spot != null && spot.cell() == backTo && mode == Mode.TO_COVER;
    }

    /** to this cover, running, out of the threat's sight and its own side's lines of fire where it can */
    private void go(AiBot bot, ServerLevel level, CoverQuery.Spot to, List<Vec3> threats) {
        backTo = backAt = Long.MIN_VALUE;
        spot = to;
        quickLook = false;
        peeksHere = 0;
        coverPeeks = 0;
        lastPeek = Long.MIN_VALUE;
        AiBots.claim(bot, spot.cell(), spot.peek());
        Vec3 t = threats.get(0);
        bot.mover.costs(PathSearch.Cost.sum(new ExposureCost(TacticalMap.of(level), t.x, t.y, t.z), FireLines.of(level, bot.mob)));
        bot.stoop.from(t);
        bot.mover.goTo(spot.cell(), 0.35, RUN);
        mode(Mode.TO_COVER, level.getGameTime());
        covers++;
    }

    private void drop(AiBot bot) {
        spot = null;
        AiBots.claim(bot, Long.MIN_VALUE);
        bot.mover.costs(PathSearch.Cost.NONE);
        bot.stoop.from(null);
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
    private void suppress(AiBot bot, TargetMemory.Contact c, long tick, @Nullable Vec3 wayOut) {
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
    private void shelter(AiBot bot, long cell, TargetMemory.@Nullable Contact c, long tick) {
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

    /** a building a foe fell in is gone through this long after at most, ticks */
    static final int FOUGHT_MAX = 1200;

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

    /** on the way to a room's cell this long without getting anywhere, one of its own by it: the one of the two stepping back, ticks */
    static final int SWEEP_STUCK = 40, SWEEP_YIELD = 30;
    static final double SWEEP_BACK = 2;
    /** where it last got to on a sweep's way and when; stepping back to yieldCell till yieldUntil */
    private double stuckX = Double.NaN, stuckZ;
    private long stuckSince, yieldUntil = Long.MIN_VALUE, yieldCell, yieldsAt = Long.MIN_VALUE;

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

    /** the stands: steps back to let one of its own through a doorway on a sweep (yields) */
    public static int sweepYields;

    /** a building fought in with no entry there yet this soon after (no sweeps, AiClearing off): looked at again, not given up */
    static final int FOUGHT_SETTLE = 40;
    /** a building fought in whose sweep has had nothing for it this long on end: given up, ticks (the rooms left out of its reach) */
    static final int FOUGHT_IDLE = 200;
    /** the place fought in it had nothing to do at since idleSince (AiBot.fought), else null */
    private TargetMemory.@Nullable Contact idleOf;
    private long idleSince;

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

    /** a foe known by one of its side it shot down (TargetMemory.Contact.mateDown) is looked for gun first this long, ticks, this near, blocks */
    static final int TOLD_AIM = 100;
    static final double TOLD_NEAR = 10;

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

    /** the way up a shaft a foe was lost up (AiHatch.wayUp), looked for again from wayUpNext on */
    private long wayUp = Long.MIN_VALUE, wayUpNext;
    static final int WAY_UP_EVERY = 20;
    /** its walks to the way up that failed, for the loss it goes after now */
    private final WayUpTries wayUpTries = new WayUpTries();

    /** short of the way up a shaft, its walk to it failed (WayUpTries): no hunter of its side (AiSquads) */
    boolean wayUpStuck() {
        return wayUpTries.stuck();
    }
    /** the way it last went on a ladder: up 1, down -1, 0 none (on the ground) */
    private int climbWay;
    /** off a ladder idle: how far up or down its end is looked for, blocks; again after none or a failed walk, ticks */
    static final int OFF_LADDER_REACH = 96, OFF_LADDER_AGAIN = 40, OFF_LADDER_NEAR = 3;
    private long offLadderNext;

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

    private void idle(AiBot bot, long tick) {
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
    private long sentryLast = Long.MIN_VALUE, sentryRest, sentryFrom;
    private float sentryBase, sentryYaw, sentryTo;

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
}
