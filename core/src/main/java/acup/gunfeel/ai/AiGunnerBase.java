package acup.gunfeel.ai;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.CoreServices;
import acup.gunfeel.GameMath;
import acup.gunfeel.ReaimTimes;
import acup.gunfeel.heat.OverheatBase;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.NtmGuns;
import acup.gunfeel.host.ShotLines;
import acup.gunfeel.Vec3d;

/**
 * What an AI mob's gunner knows of the gun in its main hand, read through NTM's guns' port (host.NtmGuns): its rounds,
 * its magazine, its reload, its bullet's speed, the distance it is best at, the cone kept clear for it, the muzzle's
 * offset. AiGunner in 26.2: the aim, the trigger, the keys and the recoil.
 */
public abstract class AiGunnerBase {
    static final NtmGuns GUNS = CoreServices.load(acup.gunfeel.host.NtmGuns.class, NtmGuns.NONE);

    /** the cone kept clear of other AI mobs before a shot (the gun's spread and the aim's error), degrees */
    static final double CLEAR_CONE = 3.0;
    /** the same for an automatic (AUTO_DELAY ticks between shots at most): its burst's kick strays further (the stands: 4 to 9 degrees) */
    static final double AUTO_CONE = 10.0;
    static final int AUTO_DELAY = 3;
    // the gun the cone was worked out for, by its number (Body.held); -1 none yet
    private int coneOf = -1;
    private double cone = CLEAR_CONE;

    private static final acup.gunfeel.host.BodyControl CONTROL = CoreServices.load(acup.gunfeel.host.BodyControl.class,
            acup.gunfeel.host.BodyControl.MISSING);

    final Body body;
    public final AiAmmo ammo;
    /** ammo.settle, made once (no object a tick) for NtmGuns.settle */
    private final java.util.function.IntUnaryOperator settle;
    /** the ticks its last reload took, from the start to ready again (0 before its first) */
    public int lastReload;
    // fire and reload wanted (its mind), the trigger and the reload key down (its hand)
    boolean wantFire, wantReload, held, reloadHeld;
    /** shots let go (trigger pulls), for the stands */
    public int pulls;
    /**
     * the stands: trigger pulls the server's no-shot-while-crawling rule threw away (ProneFire), ticks a held trigger
     * was down crawling (its burst cut)
     */
    public int crawlPulls, crawlHeldTicks;
    // where it aims (the version keeps its own object of it, set with these): the place, none without
    boolean hasAim;
    double aimX, aimY, aimZ;
    /** how far up and down from the aim the part it aims at reaches (the trigger's gate), blocks */
    double halfHeight = AiAim.HALF_HEIGHT;
    /** it runs this tick (AiMover.runs): its body faces its path, it does not shoot */
    boolean runs;
    /** the eye and the hand; whether it follows a target (and which) or looks at a place */
    final AiAim sight = new AiAim();
    boolean tracking;
    int tracked = Integer.MIN_VALUE;
    // for the stands and a grenadier's lob: a perfect hand, at once exactly here, always on target; let go after exactUntil
    boolean hasExact;
    double exactX, exactY, exactZ;
    long exactUntil = Long.MAX_VALUE;
    /** whether it holds fire with another AI mob in the line (off only for the stands' "before") */
    static boolean checkLine = true;
    /**
     * this tick it fires blind, the gun held up over its cover with no look along it (its mind sets it each tick): its
     * bullets spread three times the gun's (MixinAiLeanShot)
     */
    public boolean blind;
    /** for the stands: shots let go blind, and the tick of the last */
    public int blindShots;
    public long lastBlind = Long.MIN_VALUE;
    /**
     * ticks it would have shot but another AI mob was in the line, since its last shot (the pauses of its bursts
     * between kept: a burst shorter than the soldier's patience, and it never stepped aside); ticks of that in all (the
     * stands)
     */
    public int blockedTicks, holds;
    /** ticks it held fire with a block that stops bullets just past its gun (its own cover), so too; such holds (the stands) */
    public int coverTicks, coverHolds;
    /** the counts above go back to none once it has not wanted to fire this long, ticks (a pause of a burst is shorter) */
    static final int HOLD_PAUSE = 40;
    /** the last tick it wanted to fire */
    private long wantedAt = Long.MIN_VALUE / 2;
    /** shots it let go (the stands) */
    public int shots;
    /** the stands: shots let go from a crouch it chose for its clear line, and shots with a block that stops bullets just past the gun (none) */
    public int shotsLow, coverShots;
    /** this tick it fires from a crouch, its line from there clear (AiSoldier sets it; the stands count its shots) */
    public boolean low;
    /** this tick's own cover just past the gun, as the pull was decided */
    boolean covered;
    /** the stands: shots let go lying (with AiGunnerBase's crawlPulls and crawlHeldTicks) */
    public int shotsLying;
    long reloadFrom = -1;
    /** a reload longer than this (ticks) was not seen through: it was not ticked meanwhile */
    static final int MAX_RELOAD = 200;
    /** shots since its last tick (AiShots: once a tick, whatever the projectiles) */
    int fresh;

    // the burst: shots so far, the tick of the last, where its sideways wander is
    private int burstShots;
    private long lastShot = Long.MIN_VALUE;
    private float drift;
    // the barrel's heat: waiting for it to cool, and no pull before this tick (a pause cut into a burst)
    private boolean cooling;
    private long heatPauseUntil = Long.MIN_VALUE;
    private static final acup.gunfeel.host.ItemTable ITEMS = CoreServices.load(acup.gunfeel.host.ItemTable.class,
            acup.gunfeel.host.ItemTable.MISSING);
    /** OverheatBase.Gun by ordinal (NtmGuns.heatGun), once: values() makes an array each call */
    private static final OverheatBase.Gun[] HEAT_GUNS = OverheatBase.Gun.values();
    /** its body's random numbers (the game's own generator), and their gaussian for its hand, made once */
    private final acup.gunfeel.GameRandom random;
    private final java.util.function.DoubleSupplier gauss;
    // the eye it turns from (leaned), the upright eye its look control turns the head from, the way it looks
    private final double[] eye = new double[3], upright = new double[3], dir = new double[3];

    /** a gap between shots, ticks, after which a new burst starts (its climb grows again from the first shot) */
    static final int BURST_GAP = 10;

    // the port's numbers, this gunner's own
    private final float[] rec = new float[NtmGuns.R_COUNT], bul = new float[NtmGuns.B_COUNT];
    private final double[] off = new double[3];

    AiGunnerBase(Body body, AiAmmo ammo) {
        this.body = body;
        this.ammo = ammo;
        this.settle = ammo::settle;
        this.random = body.random();
        this.gauss = random::nextGaussian;
    }

    /** where it aims: the place (has false: none) */
    void aimAt(boolean has, double x, double y, double z) {
        hasAim = has;
        aimX = x;
        aimY = y;
        aimZ = z;
    }

    /** a place to look at (not a target it follows; has false: none, it stops aiming) */
    void look(boolean has, double x, double y, double z) {
        if (tracking) {
            tracking = false;
            sight.retarget();
        }
        aimAt(has, x, y, z);
        halfHeight = AiAim.HALF_HEIGHT;
    }

    /** its own skill (AiBotBase.skill), null: the server's */
    @Nullable AiSkill ownSkill;

    /** a shot meets its target this much later than its flight, on average (a bullet moves a tick at a time) */
    static final double LEAVES = 0.5;
    /** the leaned eye track measures the flight from, made once */
    private final double[] trackEye = new double[3];

    /**
     * A target in sight, its chest seen this tick: it aims where it expects the bullet to meet it, from what it saw its
     * skill's lag ago (AiAim), up blocks above the chest (minus: below) at a part of the body halfHeight blocks up and
     * down. The eye follows the chest still; a new part is a new spot, which the hand turns to at its next correction.
     */
    void track(int id, double cx, double cy, double cz, double up, double halfHeight, long tick) {
        AiSkill skill = AiSkill.current(ownSkill);
        if (!tracking || id != tracked) sight.retarget();
        tracking = true;
        tracked = id;
        sight.see(id, cx, cy, cz, tick, skill, body.x(), body.z());
        leanEye(trackEye);
        double dx = trackEye[0] - cx, dy = trackEye[1] - cy, dz = trackEye[2] - cz;
        double flight = LEAVES + Math.sqrt(dx * dx + dy * dy + dz * dz) / bulletSpeed();
        // the game's Vec3.add(0, up, 0): each axis plus its part
        if (sight.lead(tick, skill, flight)) aimAt(true, sight.spotX + 0.0, sight.spotY + up, sight.spotZ + 0.0);
        else aimAt(true, cx + 0.0, cy + up, cz + 0.0);
        this.halfHeight = halfHeight;
    }

    // the tick of the last shot NTM let go (Long.MIN_VALUE: none yet)
    private long shotTick = Long.MIN_VALUE;

    /** the tick NTM last let a shot of its go (AiShots; Long.MIN_VALUE: none yet) */
    long shotTick() {
        return shotTick;
    }

    /** NTM let a shot of its go (AiShots), counted once a tick: whether it is the tick's first */
    boolean shotOnce(long tick) {
        if (tick == shotTick) return false;
        shotTick = tick;
        fresh++;
        return true;
    }

    /**
     * A lob (AiGrenadier): turned exactly along the barrel to this point, with no hand's error and no kick, till the
     * tick until; has false lets go of it.
     */
    void lob(boolean has, double x, double y, double z, long until) {
        hasExact = has;
        exactX = x;
        exactY = y;
        exactZ = z;
        exactUntil = has ? until : Long.MAX_VALUE;
    }

    // the head, body and look control to this view; the look control turns the head after the goals, so it is given a
    // place along the view and the hand's error and the kick stay
    void face(float y, float p, AiSkill skill) {
        CONTROL.yHeadRot(body, y);
        CONTROL.xRot(body, p);
        // NTM fires a mob's bullet the way its body faces: the body faces the aim, but while running (the body
        // follows the path then, the head turns within its neck)
        if (!runs && !CONTROL.turned(body)) {
            CONTROL.yRot(body, y);
            CONTROL.yBodyRot(body, y);
            CONTROL.face(body, y);
        }
        // from the upright eye: the look control turns the head from the mob's own place, not a leaned eye's
        body.eye(upright);
        double far;
        if (!hasAim) far = 16;
        else {
            // Vec3.distanceTo, the aim's minus the eye's
            double dx = aimX - upright[0], dy = aimY - upright[1], dz = aimZ - upright[2];
            far = Math.max(1, Math.sqrt(dx * dx + dy * dy + dz * dz));
        }
        acup.gunfeel.GameMath.direction(p, y, dir);
        CONTROL.lookAt(body, upright[0] + dir[0] * far, upright[1] + dir[1] * far, upright[2] + dir[2] * far, skill.turn(), skill.turn());
    }

    /**
     * Turns the mob towards the aim with its hand (AiAim.turn); whether the spot it expects the target at is on the
     * barrel now (the trigger may be down).
     */
    boolean turn(long tick) {
        if (hasExact && tick > exactUntil) lob(false, 0, 0, 0, tick);
        if (!hasAim) return false;
        leanEye(eye);
        AiSkill skill = AiSkill.current(ownSkill);
        float y, p;
        boolean on;
        if (hasExact) {
            y = AiAim.yawTo(eye[0], eye[2], exactX, exactZ);
            p = AiAim.pitchTo(eye[0], eye[1], eye[2], exactX, exactY, exactZ);
            on = true;
        } else {
            double mx = tracking ? sight.moveX : 0, my = tracking ? sight.moveY : 0, mz = tracking ? sight.moveZ : 0;
            sight.turn(tick, skill, eye[0], eye[1], eye[2], body.yHeadRot(), body.xRot(), aimX, aimY, aimZ, mx, my, mz, gauss);
            y = sight.yaw;
            p = sight.pitch;
            // on target as far as it knows: a kick it has not noticed yet left out
            on = AiAim.onTarget(skill, eye[0], eye[1], eye[2], sight.seenYaw, sight.seenPitch, aimX, aimY, aimZ, halfHeight);
        }
        // a rubber slug's confusion swings the aim off (it fires all the same, as it believes it is on)
        float[] off = acup.gunfeel.compat.Feature.RUBBER_SLUG.on() ? rubberDrift() : null;
        if (off != null) {
            y += off[0];
            p = Math.clamp(p + off[1], -90F, 90F);
        }
        face(y, p, skill);
        return on;
    }

    /**
     * Each shot's kick on the view, from NTM's recoil for the gun and the part of it that stays, as on a player's camera
     * (AiRecoil), aiming or not, lying or not; AiAim keeps it.
     */
    void recoil(int shots, long tick) {
        float strength = AiRecoil.strength();
        String id = ITEMS.name(body.held(Body.MAIN_HAND));
        AiRecoil.Kick k = strength <= 0F ? null : AiRecoil.of(id);
        // the burst is counted with no kick too: the barrel's heat cuts it by its shots (heatHolds)
        boolean first = lastShot == Long.MIN_VALUE || tick - lastShot > BURST_GAP;
        lastShot = tick;
        if (first) burstShots = 0;
        if (k == null) {
            burstShots += shots;
            return;
        }
        AiSkill skill = AiSkill.current(ownSkill);
        boolean aiming = GUNS.aiming(body, Body.MAIN_HAND), lying = acup.gunfeel.compat.Feature.PRONE.on() && recoilLying();
        for (int i = 0; i < shots; i++) {
            burstShots++;
            drift = AiRecoil.drift(drift, first && i == 0, (float) random.nextGaussian());
            float[] d = AiRecoil.degrees(k, id, strength, burstShots, drift, aiming, lying, gauss);
            float[] moved = sight.kick(d[0], d[1], d[2], d[3], k.rebound(), skill);
            face(body.yHeadRot() + moved[0], Math.max(-90F, Math.min(90F, body.xRot() + moved[1])), skill);
        }
    }

    /**
     * The barrel's heat holds its fire (Overheat): from AI_WAIT until it is down to AI_RESUME; warmer than AI_SHORT, a burst
     * is cut at the gun's aiBurst shots and the pause after it is longer than a burst's gap (BURST_GAP), the hotter the
     * longer: the next burst starts its climb over.
     */
    boolean heatHolds(long time) {
        int gun = GUNS.heatGun(body, Body.MAIN_HAND);
        if (gun < 0) return false;
        OverheatBase.Gun g = HEAT_GUNS[gun];
        float h = GUNS.heat(body, Body.MAIN_HAND, time);
        if (h >= OverheatBase.AI_WAIT) cooling = true;
        else if (h <= OverheatBase.AI_RESUME) cooling = false;
        if (cooling || time < heatPauseUntil) return true;
        if (h > OverheatBase.AI_SHORT && burstShots >= g.aiBurst && lastShot != Long.MIN_VALUE && time - lastShot <= BURST_GAP) {
            heatPauseUntil = time + heatPause(h);
            return true;
        }
        return false;
    }

    /**
     * Its tick (the game's tick now): turned to the aim, the trigger pulled or not as its mind wants and the world lets
     * it, the reload key, the magazine settled, the shots counted and kicking the view.
     */
    void tick(long time) {
        if (!GUNS.isGun(body, Body.MAIN_HAND)) {
            fresh = 0;
            return;
        }
        boolean aligned = turn(time);

        int state = GUNS.state(body, Body.MAIN_HAND);
        int loaded = loaded();
        letGoReload();
        if (state == NtmGuns.RELOADING) wantReload = false;
        // the holds counted on through the pauses of its bursts: a shot, its aim taken away (idle, ordered) or no fire
        // wanted a while ends them (read before this tick's want: a count from before a sleep starts over)
        boolean holdsOver = !hasAim || time - wantedAt > HOLD_PAUSE;
        if (wantFire) wantedAt = time;
        if (state == NtmGuns.RELOADING && reloadFrom < 0) reloadFrom = time;
        else if (reloadFrom >= 0 && state == NtmGuns.IDLE) {
            // ready again (NTM's reload ends in DRAWING, its end animation); not one it was not ticked through
            if (time - reloadFrom <= MAX_RELOAD) lastReload = (int) (time - reloadFrom);
            reloadFrom = -1;
        }
        // lying, it fires only still: a pull while it crawls would be thrown away (ProneFire), so it waits until it has
        // stopped (its legs keep still meanwhile, steady)
        // stuck at a step, turned to its path a moment (AiMoveControl): its body does not face the aim, no shot
        boolean turned = CONTROL.turned(body);
        // swimming it holds fire: its hands are for the water (AiWater)
        boolean shoot = wantFire && hasAim && aligned && loaded != 0 && !runs && !turned && !proneBlocks() && !swims();
        // a grenadier's shells go only as lobs worked out to burst clear of its own (AiGrenadier), never straight
        if (shoot && !hasExact && lobsOnly()) shoot = false;
        // a hot barrel (acup.gunfeel.heat.Overheat): shorter bursts with longer pauses, and near the top it waits for it to cool
        if (shoot && heatHolds(time)) shoot = false;
        boolean friend = false;
        if (shoot && checkLine) friend = friendInLine();
        traceLine(shoot, friend);
        if (friend) {
            // one of its own between it and the target: it holds fire
            shoot = false;
            holds++;
            countSuppressHold();
        }
        blockedTicks = held(blockedTicks, friend, shoot, holdsOver);
        covered = shoot && ownCover();
        if (covered) {
            // its own cover in front of the gun (it sees over it, the bullet would not go over): it holds fire
            shoot = false;
            coverHolds++;
        }
        coverTicks = held(coverTicks, covered, shoot, holdsOver);
        trigger(shoot, state == NtmGuns.IDLE, loaded);

        int gone = settleMagazine();
        // shots since its last tick, as the gun ticked or as the trigger went down (those NTM worked out; else rounds
        // gone, as one: a gun fires at most once a tick, and a magazine changed by other means is no burst), each
        // kicking the view
        int n = fresh > 0 ? fresh : Math.min(gone, 1);
        fresh = 0;
        shots += n;
        if (n > 0 && blind) {
            blindShots += n;
            lastBlind = time;
        }
        if (n > 0 && body.lying()) shotsLying += n;
        if (n > 0 && low && body.crouching()) shotsLow += n;
        if (n > 0 && covered) coverShots += n;
        if (n > 0 && !hasExact) recoil(n, time);
    }

    /** swimming (AiWater.swims): its hands are for the water */
    abstract boolean swims();

    /** a grenadier's gun in hand fires only lobs (AiGrenadier.lobsOnly) */
    abstract boolean lobsOnly();


    /** the stands' trace of the line checked (AiBots.friendTrace): a shot wanted this tick, a friend found in its line */
    abstract void traceLine(boolean shoot, boolean friend);

    /** the stands' count of a hold for a friend while it suppresses (AiSoldier.suppressHolds) */
    abstract void countSuppressHold();


    /** it lies (Prone.lying), asked only with the prone feature on (Feature.PRONE) */
    abstract boolean recoilLying();

    /** the eye it aims from, leaned as it leans (AiLean.eye) */
    abstract void leanEye(double[] out);

    /** a rubber slug's confusion now, {yaw, pitch} degrees (null: none), asked only with the rubber slug on (Feature.RUBBER_SLUG) */
    abstract float @Nullable [] rubberDrift();

    /** the cone kept clear for the gun it holds */
    double clearCone() {
        int item = body.held(Body.MAIN_HAND);
        if (item == coneOf) return cone;
        coneOf = item;
        cone = CLEAR_CONE;
        boolean gun = GUNS.isGun(body, Body.MAIN_HAND);
        try {
            if (gun && delay() <= AUTO_DELAY) cone = AUTO_CONE;
        } catch (RuntimeException e) {
            cone = CLEAR_CONE;
        }
        return cone;
    }

    private float delay() {
        GUNS.receiver(body, Body.MAIN_HAND, 1 << NtmGuns.R_DELAY_AFTER_FIRE, rec);
        return rec[NtmGuns.R_DELAY_AFTER_FIRE];
    }

    /** rounds in the gun, -1 without a gun whose rounds are counted */
    public int loaded() {
        return GUNS.loaded(body, Body.MAIN_HAND);
    }

    /** how fast its gun's bullets fly, blocks a tick: NTM's speed, and faster by bulletSpeed as MixinBulletServer makes it */
    double bulletSpeed() {
        try {
            if (GUNS.bullet(body, Body.MAIN_HAND, bul) && bul[NtmGuns.B_VELOCITY] > 0F) {
                float v = bul[NtmGuns.B_VELOCITY];
                return v >= 5F ? v * ReaimTimes.number("bulletSpeed", 1.6F) : v;
            }
        } catch (RuntimeException e) {
            // a magazine that wants an inventory: NTM's usual speed
        }
        return 16;
    }

    // the gun the lead's speed was worked out for (Body.held), -1 none yet
    private int leadOf = -1;
    private long leadAt = Long.MIN_VALUE;
    private double leadSpeed = 16;

    /** bulletSpeed for the line kept clear of its own (AiBots.leadLine), worked out again when its gun changes or a second on */
    double leadSpeed(long tick) {
        int item = body.held(Body.MAIN_HAND);
        if (item != leadOf || tick - leadAt > LEAD_AGAIN || tick < leadAt) {
            leadOf = item;
            leadAt = tick;
            leadSpeed = Math.max(1, bulletSpeed());
        }
        return leadSpeed;
    }

    /** ticks a gun's bullet speed is kept for the line's lead (a server setting may change it) */
    private static final int LEAD_AGAIN = 20;

    /** the distance it would rather fight at with no gun to go by, blocks */
    static final double FIGHT_AT = 20;

    /**
     * The distance its gun is best at, blocks: where its shot strays about half a block (a body's half width) from
     * NTM's spread unaimed (the gun's, the round's, the hip's), 8 to 40; a shotgun's pellets 12 at most; a heavy single
     * shot that fires slowly (a marksman's rifle) 32 at least.
     */
    public double fightAt() {
        try {
            if (!GUNS.bullet(body, Body.MAIN_HAND, bul)) return FIGHT_AT;
            GUNS.receiver(body, Body.MAIN_HAND, 1 << NtmGuns.R_INNATE_SPREAD | 1 << NtmGuns.R_AMMO_SPREAD | 1 << NtmGuns.R_HIPFIRE_SPREAD, rec);
            double spread = rec[NtmGuns.R_INNATE_SPREAD] + bul[NtmGuns.B_SPREAD] * rec[NtmGuns.R_AMMO_SPREAD] + rec[NtmGuns.R_HIPFIRE_SPREAD];
            double at = spread <= 1e-4 ? 40 : Math.max(8, Math.min(40, 0.5 / spread));
            // buckshot, not a Duplex round's two bullets (a rifle's)
            if (bul[NtmGuns.B_PROJECTILES_MAX] > 1 && (bul[NtmGuns.B_DUPLEX] == 0F || !acup.gunfeel.compat.Feature.DUPLEX.on())) return Math.min(at, 12);
            GUNS.receiver(body, Body.MAIN_HAND, 1 << NtmGuns.R_BASE_DAMAGE, rec);
            if (rec[NtmGuns.R_BASE_DAMAGE] * bul[NtmGuns.B_DAMAGE_MULT] >= 25 && delay() >= 20) return Math.max(at, 32);
            return at;
        } catch (RuntimeException e) {
            return FIGHT_AT;
        }
    }

    public int capacity() {
        return GUNS.capacity(body, Body.MAIN_HAND);
    }

    /**
     * How long a reload of its gun takes, ticks: as long as its last one took, else NTM's start and end of a reload
     * (and the cocking an empty gun adds); a gun that loads round by round takes longer, and its first reload shows it.
     */
    public int reloadTicks() {
        if (lastReload > 0) return lastReload;
        if (!GUNS.isGun(body, Body.MAIN_HAND)) return 0;
        try {
            GUNS.receiver(body, Body.MAIN_HAND, 1 << NtmGuns.R_RELOAD_BEGIN | 1 << NtmGuns.R_RELOAD_END, rec);
            int t = (int) rec[NtmGuns.R_RELOAD_BEGIN] + (int) rec[NtmGuns.R_RELOAD_END];
            if (loaded() > 0) return t;
            GUNS.receiver(body, Body.MAIN_HAND, 1 << NtmGuns.R_COCK_ON_EMPTY_PRE | 1 << NtmGuns.R_COCK_ON_EMPTY_POST, rec);
            return t + (int) rec[NtmGuns.R_COCK_ON_EMPTY_PRE] + (int) rec[NtmGuns.R_COCK_ON_EMPTY_POST];
        } catch (RuntimeException e) {
            return 0;
        }
    }

    public boolean reloading() {
        return GUNS.isGun(body, Body.MAIN_HAND) && GUNS.state(body, Body.MAIN_HAND) == NtmGuns.RELOADING;
    }

    /** fills the gun from nothing, not from the reserve (a mob that comes in loaded) */
    public void loadFree() {
        int n = GUNS.fill(body, Body.MAIN_HAND);
        if (n == NtmGuns.NO_ROUNDS) return;
        ammo.lastLoaded = n;
    }

    /** let go of every key: the mob stops shooting at once */
    public void release() {
        wantFire = false;
        if (!GUNS.isGun(body, Body.MAIN_HAND)) return;
        if (held) GUNS.key(body, Body.MAIN_HAND, NtmGuns.PRIMARY, false);
        if (reloadHeld) GUNS.key(body, Body.MAIN_HAND, NtmGuns.RELOAD, false);
        held = reloadHeld = false;
    }

    /**
     * Every key its gun has down let go, whoever pressed it, with no shot of a gun that fires as its trigger comes up:
     * it fell, or came back into the level (its chunk unloaded in a fight). NTM keeps the keys in the gun's item and the
     * gun is ticked in a mob's hand whether its mind holds them or not: a trigger left down fires on.
     */
    public void dropKeys() {
        dropKeys(GUNS);
    }

    void dropKeys(NtmGuns guns) {
        wantFire = wantReload = held = reloadHeld = false;
        if (guns.isGun(body, Body.MAIN_HAND)) guns.letGo(body, Body.MAIN_HAND);
    }

    /** the game tick its gun was last ticked in (Long.MIN_VALUE: none yet) */
    private long clocked = Long.MIN_VALUE;

    /**
     * Its gun is to be ticked now (the game's tick): whether it may be, once a tick. For a version whose game does not
     * tick what a mob holds (1.21.1: AiGunClock) and where something else may: NTM's own goal, another mod.
     */
    public boolean clock(long tick) {
        if (tick == clocked) return false;
        clocked = tick;
        return true;
    }

    /** its tick (AiGunner.tick), first: the reload key down since the last tick let go */
    void letGoReload() {
        if (reloadHeld) {
            GUNS.key(body, Body.MAIN_HAND, NtmGuns.RELOAD, false);
            reloadHeld = false;
        }
    }

    /**
     * its tick, once it knows whether to shoot: the trigger pulled, let go, or let go to be pulled again (a gun that
     * fires once a pull, ready again), then the reload key down for an idle gun empty or told to (with rounds to load
     * and room for them)
     */
    void trigger(boolean shoot, boolean idle, int loaded) {
        if (shoot) {
            if (!held) {
                if (proneBlocks()) crawlPulls++;
                GUNS.key(body, Body.MAIN_HAND, NtmGuns.PRIMARY, true);
                held = true;
                pulls++;
            } else if (idle) {
                // a gun that fires once a pull is ready again: let go, pull again next tick
                GUNS.key(body, Body.MAIN_HAND, NtmGuns.PRIMARY, false);
                held = false;
            }
        } else if (held) {
            GUNS.key(body, Body.MAIN_HAND, NtmGuns.PRIMARY, false);
            held = false;
        }
        if (held && proneBlocks()) crawlHeldTicks++;
        if (!held && idle && (wantReload || loaded == 0) && ammo.any()
                && loaded >= 0 && loaded < capacity()) {
            GUNS.key(body, Body.MAIN_HAND, NtmGuns.RELOAD, true);
            reloadHeld = true;
        }
    }

    /**
     * its tick, last: the magazine's rounds kept as its ammo has them (AiAmmo.settle), and the rounds gone since the last
     * tick (0 when it is no magazine of single rounds)
     */
    int settleMagazine() {
        int gone = 0;
        int before = ammo.lastLoaded;
        int now = GUNS.settle(body, Body.MAIN_HAND, settle);
        if (now != NtmGuns.NO_ROUNDS && before > 0 && now < before) gone = before - Math.max(0, now);
        return gone;
    }

    /** a pull now would be thrown away: it lies and crawls (ProneFire.blocks on its mob and the stack in its hand) */
    abstract boolean proneBlocks();

    /** nothing in the gun and nothing to reload with */
    public boolean dry() {
        return loaded() == 0 && !ammo.any();
    }

    /**
     * A count of ticks it held fire for one reason, after this tick: one more while it holds (the first, the holds
     * over before); none once it shot, or the holds are over (its aim taken away, no fire wanted for HOLD_PAUSE); else
     * as it was (a pause of its burst keeps it).
     */
    static int held(int count, boolean holds, boolean shot, boolean over) {
        return holds ? (over ? 1 : count + 1) : shot || over ? 0 : count;
    }

    // the gun and aim the offset was read for (the receiver's, as EntityBulletBaseMK4 takes it: aside, up, forward)
    private int offsetOf = -1;
    private boolean offsetAiming;
    private @Nullable Vec3d offset;

    /**
     * The receiver's projectile offset (scoped when it aims) as EntityBulletBaseMK4 takes it, aside, up, forward (NTM's
     * Vec3 the other way round); null with none. Read again when the gun or the aim changes; the hand must hold a gun.
     */
    @Nullable Vec3d offset(boolean aiming) {
        int item = body.held(Body.MAIN_HAND);
        if (item != offsetOf || aiming != offsetAiming) {
            offsetOf = item;
            offsetAiming = aiming;
            offset = null;
            try {
                if (GUNS.muzzle(body, Body.MAIN_HAND, aiming, off)) offset = new Vec3d(off[2], off[1], off[0]);
            } catch (RuntimeException e) {
                offset = null;
            }
        }
        return offset;
    }

    /** the pause after a burst cut by the heat, ticks: just over a burst's gap when warm, three seconds near the top */
    static int heatPause(float h) {
        return BURST_GAP + 5 + Math.round(45 * OverheatBase.ramp(h, OverheatBase.AI_SHORT, OverheatBase.AI_WAIT));
    }

    // ---- the line of fire it keeps clear and its own cover (N05b: 26.2's AiGunner) ----

    /** a block that stops bullets this near along the line of fire is its own cover, not the target's: no shot */
    public static final double MUZZLE_CLEAR = 2.5;
    /** the line of fire starts this far under its eyes (NTM fires from the eyes, a gun's own offset off them) */
    public static final double MUZZLE_DROP = 0.1;

    /** the level of the tick under way (26.2: AiGunner.tick(level)), for what it asks of the world; its own, not shared */
    @Nullable Object tickLevel;

    // the server's tick thread alone: the line's eye, its start, the look
    private final double[] lineEye = new double[3], lineFrom = new double[3], lineLook = new double[3];

    /**
     * One of its own in the line to the aim, in the line it looks along now (a burst's kick, a turn not done) or in
     * the one its body faces (the bullet's), each in a cone as wide as the gun strays: an automatic's wider
     * (AiBotsBase.friendInLine; the last two with X1227's wider line only).
     */
    boolean friendInLine() {
        return friendInLine(GUNS, AiBotsBase.LINES);
    }

    boolean friendInLine(NtmGuns guns, ShotLines lines) {
        Object level = tickLevel;
        leanEye(lineEye);
        double ex = lineEye[0], ey = lineEye[1], ez = lineEye[2];
        double cone = AiBotsBase.wideLine ? clearCone() : CLEAR_CONE;
        // Vec3.distanceTo, the eye's from the aim's
        double ax = ex - aimX, ay = ey - aimY, az = ez - aimZ;
        double far = Math.max(2, Math.sqrt(ax * ax + ay * ay + az * az));
        // NTM sends the bullet along the body's turn (getYRot), not the head's
        double yaw = Math.toRadians(body.yRot()), pitch = Math.toRadians(body.xRot());
        double bx = -Math.sin(yaw) * Math.cos(pitch), by = -Math.sin(pitch), bz = Math.cos(yaw) * Math.cos(pitch);
        // the bullet leaves NTM's gun at its muzzle, off the eye to the side and down, and flies along the body's
        // line from there (AiBotsBase.leadLine)
        if (AiBotsBase.leadLine) muzzle(guns, lineEye, lineFrom);
        else {
            lineFrom[0] = ex;
            lineFrom[1] = ey;
            lineFrom[2] = ez;
        }
        double fx = lineFrom[0], fy = lineFrom[1], fz = lineFrom[2];
        if (AiBotsBase.friendInLine(lines, level, body, ex, ey, ez, aimX, aimY, aimZ, cone)) return true;
        if (!AiBotsBase.wideLine) return false;
        body.view(1F, lineLook);
        double lx = lineLook[0] * far, ly = lineLook[1] * far, lz = lineLook[2] * far;
        if (AiBotsBase.friendInLine(lines, level, body, fx, fy, fz, fx + lx, fy + ly, fz + lz, cone)) return true;
        double sx = bx * far, sy = by * far, sz = bz * far;
        return AiBotsBase.friendInLine(lines, level, body, fx, fy, fz, fx + sx, fy + sy, fz + sz, cone);
    }

    /**
     * Where its gun's bullet starts, into out: the eye and the receiver's projectile offset (scoped when it aims),
     * turned with the body as EntityBulletBaseMK4 turns it (Vec3.xRot by the pitch, then yRot by the yaw); the eye
     * with no gun or no offset.
     */
    void muzzle(double[] eye, double[] out) {
        muzzle(GUNS, eye, out);
    }

    void muzzle(NtmGuns guns, double[] eye, double[] out) {
        out[0] = eye[0];
        out[1] = eye[1];
        out[2] = eye[2];
        if (!guns.isGun(body, Body.MAIN_HAND)) return;
        Vec3d o = offset(guns.aiming(body, Body.MAIN_HAND));
        if (o == null) return;
        turn(o.x(), o.y(), o.z(), (float) Math.toRadians(-body.xRot()), (float) Math.toRadians(-body.yRot()), out);
        out[0] = eye[0] + out[0];
        out[1] = eye[1] + out[1];
        out[2] = eye[2] + out[2];
    }

    /** (x, y, z).xRot(pitch).yRot(yaw), as the game's Vec3 turns it (Mth's sine table, its order of sums), into out */
    static void turn(double x, double y, double z, float pitch, float yaw, double[] out) {
        float c = GameMath.cos(pitch), s = GameMath.sin(pitch);
        double x1 = x, y1 = y * c + z * s, z1 = z * c - y * s;
        c = GameMath.cos(yaw);
        s = GameMath.sin(yaw);
        out[0] = x1 * c + z1 * s;
        out[1] = y1;
        out[2] = z1 * c - x1 * s;
    }

    /** a block that stops bullets within MUZZLE_CLEAR of the gun along the line to the aim (its own cover) */
    boolean ownCover() {
        return ownCover(AiBotsBase.LINES);
    }

    boolean ownCover(ShotLines lines) {
        leanEye(lineEye);
        // Vec3.add(0, -MUZZLE_DROP, 0)
        double fx = lineEye[0] + 0.0, fy = lineEye[1] + -MUZZLE_DROP, fz = lineEye[2] + 0.0;
        double dx = aimX - fx, dy = aimY - fy, dz = aimZ - fz;
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-3) return false;
        double t = VoxelRay.blocked(lines.voxels(tickLevel), fx, fy, fz, aimX, aimY, aimZ, Voxel.PROTECT_MASK);
        return t >= 0 && t * len < MUZZLE_CLEAR;
    }

    /**
     * From a crouch where it stands, its line of fire to the aim is clear of every block that stops bullets: it may
     * fire down low (over cover lower than its gun, through a gap, in the open), not into its cover.
     */
    boolean clearCrouched(Object level) {
        return clearCrouched(AiBotsBase.LINES, level);
    }

    boolean clearCrouched(ShotLines lines, Object level) {
        if (!hasAim) return false;
        // Vec3.add(0, CROUCH_SIZE.eyeHeight() - MUZZLE_DROP, 0)
        double fx = body.x() + 0.0, fy = body.y() + (Stance.CROUCH_EYE - MUZZLE_DROP), fz = body.z() + 0.0;
        return VoxelRay.blocked(lines.voxels(level), fx, fy, fz, aimX, aimY, aimZ, Voxel.PROTECT_MASK) < 0;
    }
}
