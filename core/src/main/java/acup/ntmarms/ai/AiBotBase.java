package acup.ntmarms.ai;

import org.jspecify.annotations.Nullable;

import acup.ntmarms.host.Body;
import acup.ntmarms.host.Shell;
import acup.ntmarms.smoke.SmokeCloudSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

/**
 * One AI mob's mind as core sees it (26.2's AiBot): the mob as a {@link Body}, its profile, what it knows
 * ({@link TargetMemory}), its confidence and the plain state its staff, squad and roles keep on it; its mover, gunner
 * and the rest by their core bases. What is still the version's (the mob itself, its brain, role, the staff's order, a
 * role's state) the version's AiBot keeps.
 */
public abstract class AiBotBase {
    /** the mob, for core */
    public final Body body;
    public final AiProfile profile;
    public final TargetMemory memory;
    /** search cells looked into, of the target lost last */
    public final LongOpenHashSet cleared = new LongOpenHashSet();
    private int clearedFor = Integer.MIN_VALUE;
    private long clearedLost = Long.MIN_VALUE;
    public final AiConfidence confidence = new AiConfidence();
    /** a grenadier's lobs; null till it is one in a fight */
    AiGrenadierBase.@Nullable State grenadier;
    /** this bot's shell numbers, needed before its grenadier state exists */
    final Shell grenadeShell = new Shell();
    /** what it is to its squad, worked out for the gun in its hands (the version's AiRoles.of) */
    AiRole role = AiRole.RIFLE;
    /** the role it was given by word (/armsai spawn … role, /armsai kit … role), null: by its gun */
    @Nullable AiRole assigned;
    /** a medic's kits and run (AiMedic); null till it is one */
    AiMedicBase.@Nullable State medic;
    /** a marksman's perch and shots (AiMarksman); null till it is one in a fight */
    AiMarksmanBase.@Nullable State marksman;
    /** a supplier's stock to hand out {magazines, grenades, smoke grenades} (AiSupply), null till it is one */
    int @Nullable [] supply;
    /** the group of enemies it gave up looking for (its members' ids), not again before this tick */
    int @Nullable [] orderFailed;
    long orderFailedUntil = Long.MIN_VALUE;
    /** at red (AiCommander.red) since, as its staff last looked; Long.MIN_VALUE: not */
    long redFrom = Long.MIN_VALUE;
    long supplyAt, supplyNext = Long.MIN_VALUE;
    /** when it was last handed supplies */
    long suppliedAt = Long.MIN_VALUE / 2;
    /** grenades it has left (AiGrenades) */
    public int grenades;
    /**
     * where a foe it (or its squad) knew of fell in a building, for AiSoldier to go in and through its rooms while it
     * knows of no one (a room fought in is cleared all the same: there may be more in it): a place, not a target; null none
     */
    public TargetMemory.@Nullable Contact fought;
    /** smoke grenades it has left (AiSmoke) */
    public int smokes;
    /** when it last called out (AiVoice) */
    public long saidAt = Long.MIN_VALUE / 2;
    /** a sign with its free hand or a hand to a door (AiPose's action), since when and how long; shown while it does nothing else with its hands */
    public byte gesture;
    public long gestureAt = Long.MIN_VALUE / 2;
    public short gestureTicks;
    /** waiting beside a way in (AiEntry) till this tick: its gun held up close (AiPose.STACK) */
    public long stackUntil = Long.MIN_VALUE;

    /** the server setting: AI soldiers point, wave on and halt with a hand as they call out, put a hand to a door, hold the gun close beside a doorway */
    public static final String GESTURES_KEY = "aiGestures";

    static boolean gestures() {
        return acup.ntmarms.ReaimTimes.flag(GESTURES_KEY, true);
    }

    void gesture(byte kind, int ticks, long tick) {
        if (!gestures()) return;
        gesture = kind;
        gestureAt = tick;
        gestureTicks = (short) ticks;
    }

    /** whose it is (a faction's id or its group's, BotPack), null: only of its team, as mobs with no group are */
    public @Nullable String side;
    /** those its side is neutral to that hit it or its mates, by id, each till a tick (AiTeamsBase.wronged); null: none */
    it.unimi.dsi.fastutil.ints.@Nullable Int2LongOpenHashMap grudges;
    /** what it was made by, as kept on the mob; null: with no group (a tag, /armsai spawn fbi) */
    public acup.ntmarms.ai.pack.@Nullable BotMark mark;

    /** a player within aiRadius: it thinks; else it stands still */
    boolean active = true;

    /** holding its place in its squad's bounds (C3): the tick it last held, and since when it holds (AiHold) */
    long holdAt = Long.MIN_VALUE, holdSince = Long.MIN_VALUE;

    /** the body: the version's one for the mob (EntityBody.of on 26.2) */
    protected AiBotBase(Body body, AiProfile profile) {
        this.body = body;
        this.profile = profile;
        this.memory = new TargetMemory(profile);
        this.eyes = profile;
    }

    /**
     * Foes it knows nothing of yet that one look takes in, in turn from look to look (those it knows of, at most
     * {@link TargetMemory#MAX_CONTACTS}, it looks at every time): a person does not watch fifty at once, and fifty foes
     * a look, three rays each, cost a hundred AI mobs 4 ms a tick (KT5). Fewer foes than this, nothing changes.
     */
    public static final int SCAN = 12;
    /** where in the list of targets the next look's foes it knows nothing of start (each mob its own place: the version sets its id) */
    protected int scanFrom;

    /** one looked for as it goes in (the version's AiEntry.primed), asked once a look that has targets; null: none */
    protected AiEntryBase.@Nullable Primed primed(long tick) {
        return null;
    }

    /**
     * A tick of its senses: a look around now and then (each profile's period, on its own tick of it by its id) at the
     * first n of targets, the memory's clock always. How many of those it expected it noticed anew (perceive), 0 without
     * a look.
     */
    public int sense(VoxelRay.Source voxels, @Nullable SmokeCloudSet<?> smoke, AiLeanBase.Staff lean, Body[] targets, int n, long tick) {
        int noticed = (tick + body.id()) % profile.period() == 0 ? perceive(voxels, smoke, lean, targets, n, tick) : 0;
        memory.update(tick);
        return noticed;
    }

    /**
     * A look around at the first n of targets (whoever its side may fight, AiBotsBase.targets): the foes it knows of
     * and up to {@link #SCAN} it does not, each through its eyes (SensesBase.look, lean: the leaning mobs' poses);
     * how many of those looked for (primed) it saw anew.
     */
    public int perceive(VoxelRay.Source voxels, @Nullable SmokeCloudSet<?> smoke, AiLeanBase.Staff lean, Body[] targets, int n, long tick) {
        memory.look();
        int start = n == 0 ? 0 : Math.floorMod(scanFrom, n), scanned = 0, noticed = 0;
        double range = eyes().viewRange();
        AiEntryBase.Primed primed = n == 0 ? null : primed(tick);
        for (int k = 0; k < n; k++) {
            Body t = targets[(start + k) % n];
            if (t == body || !t.alive() || !AiTeamsBase.enemy(body, t)) continue;
            if (memory.contact(t.id()) == null) {
                // one out of its sight's reach is no look (and takes no place among the twelve)
                if (scanned == SCAN) continue;
                double dx = t.x() - body.x(), dy = t.y() - body.y(), dz = t.z() - body.z();
                if (dx * dx + dy * dy + dz * dz > range * range) continue;
                // the next look's new ones start after the last one this look took
                if (++scanned == SCAN) scanFrom = start + k + 1;
            }
            boolean focus = t.id() == memory.focusId;
            boolean looked = primed != null && primed.in(t);
            int notice = SensesBase.look(voxels, smoke, lean, body, t, eyes(), focus, looked);
            TargetMemory.Contact was = looked ? memory.contact(t.id()) : null;
            // (one it knew of is noticed again in half the time: one looked for, its least kept even so)
            if (looked && notice >= 0 && was != null && was.state != TargetMemory.State.GLIMPSED) notice = Math.max(notice, 2 * SensesBase.PRIMED_MIN);
            // of one it does not aim at it saw one part, not which ones: all of it, as far as aiming goes (the chest,
            // with the wide band), till it deals with them and sees them whole
            if (notice >= 0) {
                boolean before = was != null && was.state == TargetMemory.State.VISIBLE;
                TargetMemory.Contact c = memory.seen(t.id(), t.x(), t.y(), t.z(), tick, notice);
                c.parts = focus ? SensesBase.parts : SensesBase.WHOLE;
                if (looked && !before && c.state == TargetMemory.State.VISIBLE) noticed++;
            }
        }
        memory.endLook(tick);
        return noticed;
    }

    public boolean active() {
        return active;
    }

    private @Nullable AiSkill eyesFor;
    private AiProfile eyes;

    /** its profile as its eyes notice with it: the skill (aiSkill) moves the time to notice from a regular's */
    AiProfile eyes() {
        AiSkill skill = skill();
        if (skill != eyesFor) {
            eyesFor = skill;
            eyes = profile.withReaction(Math.max(1, profile.reaction() + skill.notice() - AiSkill.REGULAR.notice()));
        }
        return eyes;
    }

    /** how well it shoots: its own skill (its tier's, BotTier), else the server's (aiSkill) */
    public AiSkill skill() {
        return AiSkill.current(ownSkill);
    }

    private @Nullable AiSkill ownSkill;

    /** a skill of its own from now on; null: the server's */
    public void skill(@Nullable AiSkill own) {
        ownSkill = own;
        AiGunnerBase gun = gunner();
        if (gun != null) gun.ownSkill = own;
    }

    /** the cleared set belongs to one loss of one target: a new loss starts it over */
    public LongOpenHashSet clearedFor(TargetMemory.Contact c) {
        if (c.id != clearedFor || c.lostTick != clearedLost) {
            cleared.clear();
            clearedFor = c.id;
            clearedLost = c.lostTick;
        }
        return cleared;
    }

    /** what it is to its squad: the role given by word, else the one its gun makes it (the version's AiRoles.of) */
    public abstract AiRole role();

    /** what it does with what it knows (the version's AiBot.brain); null: it only senses, or none by default */
    public @Nullable AiBrainBase<?> brain() {
        return null;
    }

    /** it fights as a soldier (its brain the version's AiSoldier) */
    public boolean soldier() {
        return brain() instanceof AiSoldierBase;
    }

    /** a soldier on its way to cover or after a target (TO_COVER, SEARCH); its mode asked once */
    public boolean onTheMove() {
        if (!(brain() instanceof AiSoldierBase<?, ?> s)) return false;
        AiSoldierBase.Mode m = s.mode();
        return m == AiSoldierBase.Mode.TO_COVER || m == AiSoldierBase.Mode.SEARCH;
    }

    /** a soldier in its cover, out at its peek or holding (COVER, PEEK, HOLD), with a spot; its mode asked once */
    public boolean inCover() {
        if (!(brain() instanceof AiSoldierBase<?, ?> s)) return false;
        AiSoldierBase.Mode m = s.mode();
        return (m == AiSoldierBase.Mode.COVER || m == AiSoldierBase.Mode.PEEK || m == AiSoldierBase.Mode.HOLD) && s.spot() != null;
    }

    /** a soldier searching for a lost target itself (SEARCH), not one short of the way up a shaft (wayUpStuck) */
    public boolean searching() {
        return brain() instanceof AiSoldierBase<?, ?> o && o.mode() == AiSoldierBase.Mode.SEARCH && !o.wayUpStuck();
    }

    /** a soldier going through the building this target fell in (AiSoldierBase.fights) */
    public boolean fightsFallen(int target) {
        return AiSoldierBase.fights(this, target, brain());
    }

    /** a soldier falling back now (AiSoldierBase.fallingBack) */
    public boolean fallingBack() {
        return brain() instanceof AiSoldierBase<?, ?> o && o.fallingBack();
    }

    /** a marksman that fights from perches (AiMarksman.is) */
    public abstract boolean marksman();

    /** a marksman with a perch it goes to or fires from (AiMarksman.perched) */
    public abstract boolean perched();

    /** a marksman at its perch (AiMarksman.there) */
    public abstract boolean atPerch();

    /** a grenadier that lobs (AiGrenadier.is) */
    public abstract boolean grenadier();

    /** its level, the version's object, where it is a server's; null elsewhere */
    public abstract @Nullable Object serverLevel();

    /** its level for core where it is a server's (Wiring.world on 26.2); null elsewhere */
    public abstract acup.ntmarms.host.@Nullable WorldView world();

    /** where it goes (the version's AiMover) */
    public abstract AiMoverBase mover();

    /** its gun (the version's AiGunner) */
    public abstract AiGunnerBase gunner();

    /** lying down (the version's AiProne) */
    public abstract AiProneBase prone();

    /** running low past low cover (the version's AiStoop) */
    public abstract AiStoopBase stoop();

    /** a slide into cover, a roll under fire (the version's AiDash) */
    public abstract AiDashBase dash();
}
