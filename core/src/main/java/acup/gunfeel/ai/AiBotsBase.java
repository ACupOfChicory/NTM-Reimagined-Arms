package acup.gunfeel.ai;

import java.util.Collection;
import java.util.List;
import java.util.function.LongPredicate;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.LevelMap;
import acup.gunfeel.CoreServices;
import acup.gunfeel.GameRandom;
import acup.gunfeel.ReaimTimes;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.BodyControl;
import acup.gunfeel.host.EntityView;
import acup.gunfeel.host.Worlds;
import acup.gunfeel.host.ShotLines;
import acup.gunfeel.smoke.SmokeCloudSet;
import it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;

/**
 * The AI mobs of each level (26.2's AiBots keeps its own besides on each, the level's targets and voxels), by the mob's
 * id, the cover cells they hold and whom they may fight (the level's targets, looked up again once a second). Kept per level (LevelMap: the level is the version's object); what the version
 * keeps on a level may hold the level, so the version forgets it as the level is unloaded (AiBots.forget).
 *
 * <p>The bots go round in the order of their map ({@link Int2ObjectOpenHashMap}, by the ids' hashes and what was put
 * and taken out before): the squads are grown from the first of them free, so the map is the one it was.
 */
final class AiBotsBase {
    /** a level's AI mobs and the cover they hold; the version's own per level extends it */
    static class PerLevelBase<B extends AiBotBase> {
        final Int2ObjectOpenHashMap<B> bots = new Int2ObjectOpenHashMap<>();
        /** cover cells held: cell -> the mob's id */
        final Long2IntOpenHashMap claims = new Long2IntOpenHashMap();
        /** mob id -> its cell */
        final Int2LongOpenHashMap claimOf = new Int2LongOpenHashMap();
        /** mob id -> the cell beside its cover it steps out to (its peek), if it has one */
        final Int2LongOpenHashMap peekOf = new Int2LongOpenHashMap();
        /** whoever its AI mobs may fight, the first {@link #targetCount} ({@link #targets}); kept till looked up again */
        Body[] targets = new Body[16];
        int targetCount;
        /** when they were looked up; MIN_VALUE: look them up at the next asking */
        long targetsTick = Long.MIN_VALUE;
    }

    /** the targets are looked up again after this many ticks */
    static final int TARGETS_TICKS = 20;
    // the version's answers, taken while the targets are looked up (server thread), let go after
    private static Body[] TARGET_PLAYERS = new Body[16], TAGGED = new Body[16];

    /**
     * Whoever an AI mob of the level may fight, looked up again once a second (or when the stands ask, or the clock went
     * back): the players in survival or adventure, the stands' tagged targets, the AI mobs in a team (AiTeams says whom
     * each fights), in that order; l.targets' first l.targetCount. One dead since is kept till the next look (its alive
     * is read by the asker, as before). Whether they were looked up now.
     */
    static boolean targets(PerLevelBase<?> l, Object level, long tick) {
        if (!targetsDue(l, tick)) return false;
        targets(l, tick, Worlds.entities(level));
        return true;
    }

    static boolean targetsDue(PerLevelBase<?> l, long tick) {
        return l.targetsTick == Long.MIN_VALUE || tick < l.targetsTick || tick - l.targetsTick >= TARGETS_TICKS;
    }

    /** the targets looked up now from this view */
    static void targets(PerLevelBase<?> l, long tick, EntityView view) {
        l.targetsTick = tick;
        java.util.Arrays.fill(l.targets, 0, l.targetCount, null);
        l.targetCount = 0;
        int n;
        while ((n = view.players(TARGET_PLAYERS)) < 0) TARGET_PLAYERS = new Body[Math.max(-n, TARGET_PLAYERS.length * 2)];
        for (int i = 0; i < n; i++) {
            Body p = TARGET_PLAYERS[i];
            if (p.alive() && !p.spectator() && !p.creative()) addTarget(l, p);
        }
        java.util.Arrays.fill(TARGET_PLAYERS, 0, n, null);
        while ((n = view.tagged(AiTeamsBase.TARGET_TAG, TAGGED)) < 0) {
            java.util.Arrays.fill(TAGGED, null);
            TAGGED = new Body[Math.max(-n, TAGGED.length * 2)];
        }
        for (int i = 0; i < n; i++) {
            Body e = TAGGED[i];
            if (!e.player() && e.alive()) addTarget(l, e);
        }
        java.util.Arrays.fill(TAGGED, 0, n, null);
        // (a side may fight the AI mobs of no team and no side too: BotPack)
        boolean sides = false;
        for (AiBotBase b : l.bots.values()) sides |= b.side != null;
        for (AiBotBase b : l.bots.values()) if (b.body.alive() && (sides || b.body.team() != null) && !hasTarget(l, b.body)) addTarget(l, b.body);
    }

    private static void addTarget(PerLevelBase<?> l, Body b) {
        if (l.targetCount == l.targets.length) l.targets = java.util.Arrays.copyOf(l.targets, l.targets.length * 2);
        l.targets[l.targetCount++] = b;
    }

    // one body an entity: the same one (as the version's list asked of its entities)
    private static boolean hasTarget(PerLevelBase<?> l, Body b) {
        for (int i = 0; i < l.targetCount; i++) if (l.targets[i] == b) return true;
        return false;
    }

    /** what the version does as its AI mobs wake or rest (wake) */
    interface Rest<B extends AiBotBase> {
        /** between the mobs' ticks: a goal set must not change while it ticks */
        void strip(B b);

        /** no one near any more: it lets go of its gun, stops, and its brain rests */
        void sleep(B b, long tick);
    }

    // the players, taken for one wake (server thread), let go after
    private static Body[] WAKE_PLAYERS = new Body[16];

    /**
     * Which AI mobs think (once a second): those with a player in any mode but spectator (an operator watching in
     * creative too) within r blocks across, or a target that is no AI mob (a stand's tagged one), or all of them while
     * the stands keep them awake. One that was thinking with no one near lets go of its gun and stops; its brain rests.
     */
    static <B extends AiBotBase> void wake(PerLevelBase<B> l, Object level, EntityView view, long tick, double r, boolean awake, Rest<B> rest) {
        int np;
        while ((np = view.players(WAKE_PLAYERS)) < 0) WAKE_PLAYERS = new Body[Math.max(-np, WAKE_PLAYERS.length * 2)];
        Body[] ps = WAKE_PLAYERS;
        try {
            double r2 = r * r;
            for (B b : l.bots.values()) {
                rest.strip(b);
                AiTeamsBase.forgive(b, tick);
                boolean near = awake;
                double bx = b.body.x(), bz = b.body.z();
                for (int i = 0; i < np && !near; i++) {
                    Body p = ps[i];
                    if (p.spectator()) continue;
                    double dx = p.x() - bx, dz = p.z() - bz;
                    if (dx * dx + dz * dz <= r2) near = true;
                }
                if (!near) {
                    if (targetsDue(l, tick)) targets(l, tick, view);
                    for (int i = 0; i < l.targetCount; i++) {
                        Body t = l.targets[i];
                        if (of(level, t) != null) continue;
                        double dx = t.x() - bx, dz = t.z() - bz;
                        if (dx * dx + dz * dz <= r2) {
                            near = true;
                            break;
                        }
                    }
                }
                if (b.active && !near) rest.sleep(b, tick);
                b.active = near;
            }
        } finally {
            java.util.Arrays.fill(ps, 0, np, null);
        }
    }

    /** the stands: look the targets up at the next asking, not within the second */
    static void refreshTargets(PerLevelBase<?> l) {
        l.targetsTick = Long.MIN_VALUE;
    }

    static final LevelMap<PerLevelBase<?>> LEVELS = new LevelMap<>();

    private AiBotsBase() {
    }

    /** the AI mob of this body (one in the registry of its level by its id, that very body), or null */
    static @Nullable AiBotBase of(acup.gunfeel.host.Body e) {
        PerLevelBase<?> l = LEVELS.get(e.level());
        if (l == null) return null;
        AiBotBase bot = l.bots.get(e.id());
        return bot != null && bot.body == e ? bot : null;
    }

    /** the level's AI mobs as they are (no copy): read only, on the server thread, not while one is added or let go */
    static Collection<? extends AiBotBase> bots(Object level) {
        PerLevelBase<?> l = LEVELS.get(level);
        return l == null ? List.of() : l.bots.values();
    }

    /** the server key: the blocks from the nearest player within which AI mobs think (32 to 256) */
    public static final String RADIUS_KEY = "aiRadius";

    /** the AI mob of this body on this level (the version read the level, a server's), or null */
    static @Nullable AiBotBase of(Object level, Body e) {
        PerLevelBase<?> l = LEVELS.get(level);
        if (l == null) return null;
        AiBotBase bot = l.bots.get(e.id());
        return bot != null && bot.body == e ? bot : null;
    }

    static int count(Object level) {
        PerLevelBase<?> l = LEVELS.get(level);
        return l == null ? 0 : l.bots.size();
    }

    /** holds a cover cell (none: Long.MIN_VALUE) and the peek beside it; the one it held before is free */
    static void claim(AiBotBase bot, long cell, long peek) {
        PerLevelBase<?> l = LEVELS.get(bot.serverLevel());
        if (l == null) return;
        int id = bot.body.id();
        l.peekOf.remove(id);
        if (cell != Long.MIN_VALUE && peek != Long.MIN_VALUE && peek != cell) l.peekOf.put(id, peek);
        if (l.claimOf.containsKey(id)) {
            long old = l.claimOf.remove(id);
            if (l.claims.get(old) == id) l.claims.remove(old);
        }
        if (cell != Long.MIN_VALUE) {
            l.claims.put(cell, id);
            l.claimOf.put(id, cell);
        }
    }

    /** the cover cells (first) and peeks (second) that the AI mobs on its side hold, not its own */
    static long[][] friendsSpots(AiBotBase bot) {
        PerLevelBase<?> l = LEVELS.get(bot.serverLevel());
        if (l == null) return new long[][] {{}, {}};
        LongArrayList covers = new LongArrayList(), peeks = new LongArrayList();
        int self = bot.body.id();
        for (var e : l.claimOf.int2LongEntrySet()) {
            int id = e.getIntKey();
            AiBotBase other = id == self ? null : l.bots.get(id);
            if (other == null || !AiTeamsBase.own(bot.body, other.body)) continue;
            covers.add(e.getLongValue());
            if (l.peekOf.containsKey(id)) peeks.add(l.peekOf.get(id));
        }
        return new long[][] {covers.toLongArray(), peeks.toLongArray()};
    }

    /** cells another mob holds */
    static LongPredicate heldByOthers(AiBotBase bot) {
        PerLevelBase<?> l = LEVELS.get(bot.serverLevel());
        int id = bot.body.id();
        return l == null ? k -> false : k -> l.claims.containsKey(k) && l.claims.get(k) != id;
    }

    /** a mob gone: its cover and peek are free */
    static void claimGone(PerLevelBase<?> l, int id) {
        l.peekOf.remove(id);
        if (!l.claimOf.containsKey(id)) return;
        long cell = l.claimOf.remove(id);
        if (l.claims.get(cell) == id) l.claims.remove(cell);
    }

    /** the blocks from the nearest player within which AI mobs think */
    public static double radius() {
        return radius(acup.gunfeel.ReaimTimes.number(RADIUS_KEY, 128F));
    }

    /** the setting kept within 32 to 256 */
    static double radius(float setting) {
        return Math.max(32, Math.min(256, setting));
    }

    /** the stands: the wider line of X1227 (one close beside, the look's and the body's lines, an automatic's cone); off: the aim's line alone */
    public static boolean wideLine = true;

    /**
     * Whether a shot keeps its own clear where they will be (X1511: the stands' entry, one running across the line 0.25
     * to 0.46 blocks a tick, hit a tick after the check let the shot go) and from its gun's muzzle (AiGunner.muzzle);
     * off: where they stand, from the eye (the stands' "before", -PaiLeadLineOff)
     */
    public static boolean leadLine = !Boolean.getBoolean("ntmgunfeel.aiLeadLineOff");

    // ---- the line of fire kept clear of its own (N05a: AiBots.friendInLine, past, beside, near) ----

    static final ShotLines LINES = acup.gunfeel.CoreServices.load(ShotLines.class, ShotLines.NONE);

    /** a step one of its own takes a tick, counted at most (blocks): a teleport is no step */
    public static final double LEAD_STEP = 1;
    /** ticks from the check to the bullet's first move (the stands: the trigger goes down at the check, the bullet moves the next tick) */
    public static final double LEAD_FIRE = 1;
    /** how far a shot's line is kept clear at most, blocks */
    public static final double PAST = 48;
    /** the voxel bit of protection 2 and up (Voxel.hard): a block that stops a bullet */
    public static final int STOPS = 1 << (Voxel.PROTECT_SHIFT + 1);
    /** one of its own this near the eye, blocks across, and not behind it: a shot hits it (the bullet starts a block ahead, to the gun hand) */
    public static final double BESIDE = 1.8, BEHIND_DEGREES = 160;
    /** near the shooter the cone is this much wider, blocks, out to NEAR_LINE (a held trigger fires once more after one steps in) */
    public static final double NEAR_MARGIN = 0.4, NEAR_LINE = 4;
    /** past NEAR_LINE the near margin fades out by this far, blocks (leadLine) */
    public static final double NEAR_FADE = 6;

    // the server's tick thread alone: the shooter's look, a box, the players
    private static final double[] LOOK = new double[3], BOX = new double[6];
    private static Body[][] PLAYERS = {new Body[8]};

    /**
     * One of its own (AiTeamsBase.own: an AI mob it does not fight, a player of its team) in the line from from to to,
     * or a little past it: its box, grown by the cone's width where it stands (plus 0.3), crosses the line. The line of
     * fire a shot keeps clear; wideLine and leadLine its switches (the stands turn them off).
     */
    public static boolean friendInLine(Object level, Body shooter, double fromX, double fromY, double fromZ, double toX, double toY, double toZ,
            double coneDegrees) {
        return friendInLine(LINES, level, shooter, fromX, fromY, fromZ, toX, toY, toZ, coneDegrees);
    }

    static boolean friendInLine(ShotLines lines, Object level, Body shooter, double fromX, double fromY, double fromZ, double toX, double toY, double toZ,
            double coneDegrees) {
        boolean wideLine = AiBotsBase.wideLine, leadLine = AiBotsBase.leadLine;
        PerLevelBase<?> l = LEVELS.get(level);
        if (l == null) return false;
        double dx = toX - fromX, dy = toY - fromY, dz = toZ - fromZ;
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-3) return false;
        double r = 1 / len;
        double ux = dx * r, uy = dy * r, uz = dz * r;
        shooter.view(1F, LOOK);
        double lookX = LOOK[0], lookZ = LOOK[2];
        // a shot goes on past where it is aimed (a place it fires at, a miss) until a block stops it: glass, a door, a
        // thin board it goes through (NTM's bullets pierce them), what stops bullets (protection 2 and up) or its reach
        // stops the line
        len = Math.max(len, past(lines, level, fromX, fromY, fromZ, ux, uy, uz));
        double s = len + 1;
        lines.begin(fromX, fromY, fromZ, fromX + ux * s, fromY + uy * s, fromZ + uz * s);
        double tan = Math.tan(Math.toRadians(coneDegrees));
        // its bullets' speed: one of its own is kept clear where it will be when the bullet gets there (leadLine)
        AiBotBase sb = of(level, shooter);
        AiGunnerBase lead = leadLine && sb != null ? sb.gunner() : null;
        for (AiBotBase b : l.bots.values()) {
            Body m = b.body;
            if (m == shooter || m.removed() || !m.alive() || !AiTeamsBase.own(shooter, m)) continue;
            if (lines.crosses(m, ux, uy, uz, len, tan, wideLine, leadLine, lead) || wideLine && beside(m, fromX, fromY, fromZ, lookX, lookZ)) return true;
        }
        if (shooter.team() != null || sb != null && sb.side != null) {
            int n = lines.players(level, PLAYERS);
            Body[] ps = PLAYERS[0];
            boolean hit = false;
            for (int i = 0; i < n; i++) {
                Body p = ps[i];
                if (!p.spectator() && p.alive() && AiTeamsBase.own(shooter, p)
                        && (lines.crosses(p, ux, uy, uz, len, tan, wideLine, leadLine, lead) || wideLine && beside(p, fromX, fromY, fromZ, lookX, lookZ))) {
                    hit = true;
                    break;
                }
            }
            // the players let go: a level left keeps none of its own here
            java.util.Arrays.fill(ps, 0, n, null);
            if (hit) return true;
        }
        return false;
    }

    /** how far along u from `from` a bullet goes before a block stops it, PAST at most */
    public static double past(Object level, double fromX, double fromY, double fromZ, double ux, double uy, double uz) {
        return past(LINES, level, fromX, fromY, fromZ, ux, uy, uz);
    }

    static double past(ShotLines lines, Object level, double fromX, double fromY, double fromZ, double ux, double uy, double uz) {
        double t = VoxelRay.blocked(lines.voxels(level), fromX, fromY, fromZ, fromX + ux * PAST, fromY + uy * PAST, fromZ + uz * PAST, STOPS);
        return t < 0 ? PAST : t * PAST;
    }

    /** the near margin at t blocks along the line: NEAR_MARGIN out to NEAR_LINE, then (leadLine) less and less out to NEAR_FADE, not cut off at once */
    public static double near(double t, boolean leadLine) {
        if (t < NEAR_LINE) return NEAR_MARGIN;
        if (!leadLine || t >= NEAR_FADE) return 0;
        return NEAR_MARGIN * (NEAR_FADE - t) / (NEAR_FADE - NEAR_LINE);
    }

    // whether the body stands close beside the shooter's eye, anywhere but right behind it (the stands: 0.5 to 1.3
    // blocks off, 40 to 125 degrees off the look, hit by the bullet's first tick); its box's centre as the game's
    // getCenter (Mth.lerp(0.5, min, max))
    static boolean beside(Body m, double fromX, double fromY, double fromZ, double lookX, double lookZ) {
        m.box(BOX);
        double cx = BOX[0] + 0.5 * (BOX[3] - BOX[0]), cy = BOX[1] + 0.5 * (BOX[4] - BOX[1]), cz = BOX[2] + 0.5 * (BOX[5] - BOX[2]);
        double dx = cx - fromX, dz = cz - fromZ, h = Math.hypot(dx, dz);
        if (h >= BESIDE || Math.abs(cy - fromY) > 2.5) return false;
        double lh = Math.hypot(lookX, lookZ);
        // closer than a block: hit whichever side of it
        if (h < 1 || lh < 1e-3) return true;
        return Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, (dx * lookX + dz * lookZ) / (h * lh))))) < BEHIND_DEGREES;
    }

    // ------------------------------------------------------------------ hearing

    /** a sound this near an AI mob is its own (its steps, its shots), blocks */
    public static final double OWN_SOUND = 1.5;
    /** a sound this near a player (by its chest: y + 1) is the player's, blocks */
    public static final double UNSEEN_SOUND = 2.0;
    /** a sound that carries this far is a loud one (a shot, a blast), blocks */
    public static final double LOUD = 24;
    /** a shot's sound this near one in flight (it lands, it ricochets) is its shooter's, blocks */
    public static final double SHOT_SOUND = 3;


    /** the stands: a sound that reached the AI, its name given only while they watch */
    public interface SoundTrace {
        void seen(Object level, String name, double x, double y, double z, float volume, double range, boolean loud, boolean ofMob, boolean ofPlayer);
    }

    /** the stands' watcher of sounds (26.2's AiBots.soundTrace through it), or null */
    public static @Nullable SoundTrace soundTrace;

    /** the bench: time spent finding whether a creature nobody fights made a sound, ns */
    public static long bystanderNanos;

    // the server's tick thread alone: the players and the entities by a sound, let go after each sound
    private static Body[][] EARS = {new Body[8]}, BY = {new Body[16]};

    /** the level's AI mobs: any (the version asks before it works out a sound's reach) */
    public static boolean anyBots(Object level) {
        PerLevelBase<?> l = LEVELS.get(level);
        return l != null && !l.bots.isEmpty();
    }

    /**
     * A sound (not music, weather, a voice: the version leaves those out) heard by the AI mobs within its range times
     * their hearing: made by one of them, it is heard by those that fight it; by a player, it is no news to the AI mobs
     * of its team; by a creative or spectating player, by a creature nobody fights (creature: the game's neutral and
     * hostile sounds), not at all. A shot landing is its shooter's. name: for the stands' watcher, null when none.
     */
    public static void sound(Object level, double x, double y, double z, float volume, double range, boolean creature, @Nullable String name) {
        PerLevelBase<?> l = LEVELS.get(level);
        if (l == null || l.bots.isEmpty()) return;
        sound(l, Worlds.entities(level), TIME, level, x, y, z, volume, range, creature, name);
    }

    /** the level's game time (the world's) */
    private static final java.util.function.ToLongFunction<Object> TIME = level -> Worlds.of(level).gameTime();

    static void sound(PerLevelBase<?> l, EntityView view, java.util.function.ToLongFunction<Object> time, Object level, double x, double y, double z, float volume,
            double range, boolean creature, @Nullable String name) {
        Body[] ps = EARS[0];
        int np = view.players(ps);
        if (np < 0) {
            EARS[0] = ps = new Body[-np * 2];
            np = view.players(ps);
        }
        try {
            sound(l, view, time, ps, np, level, x, y, z, volume, range, creature, name);
        } finally {
            java.util.Arrays.fill(ps, 0, np, null);
        }
    }

    private static void sound(PerLevelBase<?> l, EntityView view, java.util.function.ToLongFunction<Object> time, Body[] ps, int np, Object level, double x,
            double y, double z, float volume, double range, boolean creature, @Nullable String name) {
        // a player in creative or spectator is not seen, nor heard: the sounds about them (steps, shots) go unheard, but
        // where a player in the fight stands as near: that one's (a spectator looks on from the very place of the one
        // it watches)
        boolean unseen = false, fights = false;
        for (int i = 0; i < np; i++) {
            Body p = ps[i];
            double dx = p.x() - x, dy = p.y() + 1 - y, dz = p.z() - z;
            if (dx * dx + dy * dy + dz * dz >= UNSEEN_SOUND * UNSEEN_SOUND) continue;
            if (p.creative() || p.spectator()) unseen = true;
            else if (p.alive()) fights = true;
        }
        if (unseen && !fights) return;
        // an AI mob's own sound (its steps, its shots): heard only by those that fight it
        AiBotBase from = null;
        for (AiBotBase b : l.bots.values()) {
            double dx = b.body.x() - x, dy = b.body.y() - y, dz = b.body.z() - z;
            if (dx * dx + dy * dy + dz * dz < OWN_SOUND * OWN_SOUND) {
                from = b;
                break;
            }
        }
        // a player's own sound (steps, shots): no news to the AI mobs of its team
        Body fromPlayer = null;
        if (from == null) for (int i = 0; i < np; i++) {
            Body p = ps[i];
            if (p.creative() || p.spectator() || !p.alive()) continue;
            double dx = p.x() - x, dy = p.y() + 1 - y, dz = p.z() - z;
            if (dx * dx + dy * dy + dz * dz < UNSEEN_SOUND * UNSEEN_SOUND) {
                fromPlayer = p;
                break;
            }
        }
        // a shot landing (no mob or player by it): the one who fired it made it; a creative or spectating player's
        // goes unheard, an AI mob's is heard by those that fight it, a player's is no news to its team
        if (from == null && fromPlayer == null) {
            Body shooter = null;
            double best = SHOT_SOUND * SHOT_SOUND;
            Body[] near = BY[0];
            int n = view.near(EntityView.PROJECTILE, x - SHOT_SOUND, y - SHOT_SOUND, z - SHOT_SOUND, x + SHOT_SOUND, y + SHOT_SOUND, z + SHOT_SOUND, near);
            if (n < 0) {
                BY[0] = near = new Body[-n * 2];
                n = view.near(EntityView.PROJECTILE, x - SHOT_SOUND, y - SHOT_SOUND, z - SHOT_SOUND, x + SHOT_SOUND, y + SHOT_SOUND, z + SHOT_SOUND, near);
            }
            try {
                for (int i = 0; i < n; i++) {
                    Body pr = near[i];
                    double dx = pr.x() - x, dy = pr.y() - y, dz = pr.z() - z;
                    double d = dx * dx + dy * dy + dz * dz;
                    // the owner read twice where it is taken, as the game's getOwner was (it may look its owner up)
                    if (pr.owner() != null && d < best) {
                        best = d;
                        shooter = pr.owner();
                    }
                }
            } finally {
                java.util.Arrays.fill(near, 0, n, null);
            }
            if (shooter != null && shooter.player() && (shooter.creative() || shooter.spectator())) return;
            if (shooter != null && shooter.player()) fromPlayer = shooter;
            // (an AI mob is a mob: another's number is no AI mob's)
            else if (shooter != null) from = l.bots.get(shooter.id());
        }
        // made by a creature nobody fights (a cow's call, a chicken's steps, a zombie's groan: a creature's sound, not
        // a blast's or a block's): no news. Heard, they turned to each, all the time, by a farm (stand: up to 30
        // degrees a tick, 4 a tick on average)
        if (from == null && fromPlayer == null && creature) {
            long t0 = System.nanoTime();
            boolean by = bystander(view, level, x, y, z);
            bystanderNanos += System.nanoTime() - t0;
            if (by) return;
        }
        long tick = time.applyAsLong(level);
        boolean loud = range >= LOUD;
        SoundTrace trace = soundTrace;
        if (name != null && trace != null) trace.seen(level, name, x, y, z, volume, range, loud, from != null, fromPlayer != null);
        for (AiBotBase b : l.bots.values()) {
            if (from != null && !AiTeamsBase.enemy(b.body, from.body)) continue;
            if (fromPlayer != null && AiTeamsBase.own(b.body, fromPlayer)) continue;
            double reach = range * b.profile.hearing();
            double dx = b.body.x() - x, dy = b.body.y() - y, dz = b.body.z() - z;
            double d2 = dx * dx + dy * dy + dz * dz;
            if (d2 > reach * reach) continue;
            hear(b, x, y, z, Math.sqrt(d2), tick, loud, false, 0.08, 1);
        }
    }

    /** a living thing by the sound (OWN_SOUND) that is no player, no AI mob and no stand's target: it made it */
    private static boolean bystander(EntityView view, Object level, double x, double y, double z) {
        double r = OWN_SOUND;
        Body[] near = BY[0];
        int n = view.near(EntityView.LIVING, x - r, y - r, z - r, x + r, y + r, z + r, near);
        if (n < 0) {
            BY[0] = near = new Body[-n * 2];
            n = view.near(EntityView.LIVING, x - r, y - r, z - r, x + r, y + r, z + r, near);
        }
        try {
            for (int i = 0; i < n; i++) {
                Body e = near[i];
                if (e.player() || of(level, e) != null || e.tagged(AiTeamsBase.TARGET_TAG)) continue;
                double dx = e.x() - x, dy = e.y() - y, dz = e.z() - z;
                if (dx * dx + dy * dy + dz * dz < r * r) return true;
            }
            return false;
        } finally {
            java.util.Arrays.fill(near, 0, n, null);
        }
    }

    /** the stands: AI mobs' ticks, and of those the ones pinned down */
    public static long botTicks, pinnedTicks;

    /** the game's part of an AI mob's tick (tickBot) */
    public interface Ticks<B extends AiBotBase> {
        /** 26.2: TacticalMap.of(level) */
        TacticalMapBase map(Object level);
        /** 26.2: the map's want round the mob (WANT_RADIUS, 8 up and down), the terrain's too while it is on */
        void want(Object level, TacticalMapBase map, B bot);
        /** 26.2: the level's LiveVoxels, kept with its PerLevel */
        VoxelRay.Source voxels(PerLevelBase<B> l);
        /** 26.2: SmokeClouds.get(level) */
        @Nullable SmokeCloudSet<?> smoke(Object level);
        /** 26.2: AiLean.STAFF */
        AiLeanBase.Staff lean();
        /** 26.2: its brain's tick, if it has one */
        void think(B bot, long tick);
        /** 26.2: Wiring.world(level) */
        acup.gunfeel.host.WorldView world(Object level);
        /** 26.2: bot.gunner.steady() */
        boolean steady(B bot);
        /** 26.2: AiCrossing.dry(bot, underFire) */
        boolean dry(B bot, boolean underFire);
        /** 26.2: AiAdapter.keep(bot): its ammo kept on the mob */
        void keepAmmo(B bot);
    }

    /**
     * An AI mob's tick, with the mob AI's feature on (26.2's AiBots.tickBot0, after its checks): the map wanted round it now and then; senses and
     * memory; a shot that flies close past it is one at it, heard as a hit from where it was fired; its brain, its legs
     * and its gun.
     */
    public static <B extends AiBotBase> void tickBot(Ticks<B> staff, PerLevelBase<B> l, B bot, Object level, long tick) {
        if (!acup.gunfeel.compat.Feature.MOB_AI.on()) return;
        TacticalMapBase map = staff.map(level);
        if ((tick + bot.body.id()) % 40 == 0) staff.want(level, map, bot);
        targets(l, level, tick);
        AiEntryBase.primedNoticed += bot.sense(staff.voxels(l), staff.smoke(level), staff.lean(), l.targets, l.targetCount, tick);
        AiProneBase prone = bot.prone();
        Body shooter = prone.watchShots(tick);
        if (shooter != null) bot.dash().nearMiss(tick);
        boolean pinned = prone.pinned(tick);
        botTicks++;
        if (pinned) pinnedTicks++;
        bot.confidence.tick(pinned, prone.suppressed(), tick);
        if (shooter != null) hear(bot, shooter.x(), shooter.y(), shooter.z(), distance(shooter, bot.body), tick, true, true, 0.15, 2);
        staff.think(bot, tick);
        AiMoverBase mover = bot.mover();
        prone.tick(staff.world(level), mover, tick, bot.brain() != null && bot.stoop().down, bot.dash());
        mover.hold(staff.steady(bot));
        // under fire none begins a swim; in its squad's crossing of a river, none but those sent over (AiCrossing)
        mover.dry(staff.dry(bot, AiWaterBase.underFire(bot, tick)));
        mover.tick(map, tick);
        AiDoorsBase.ahead(level, bot.body);
        AiGunnerBase gunner = bot.gunner();
        int reserve = gunner.ammo.reserve();
        // a slide's or a roll's step is under a run's, and it still goes on its way, not facing them
        gunner.runs = mover.runs() || bot.dash().on(tick);
        gunner.tickLevel = level;
        gunner.tick(tick);
        if (gunner.ammo.reserve() != reserve) staff.keepAmmo(bot);
    }

    /** the game's Entity.distanceTo: a's place less b's, each made a float, squared and summed in that order, the float's root */
    static float distance(Body a, Body b) {
        float x = (float) (a.x() - b.x()), y = (float) (a.y() - b.y()), z = (float) (a.z() - b.z());
        return (float) Math.sqrt(x * x + y * y + z * z);
    }

    /** error: the ear's error as a part of the distance (at least min blocks), across */
    public static void hear(AiBotBase b, double x, double y, double z, double distance, long tick, boolean loud, boolean hurt, double error, double min) {
        double sigma = Math.max(min, error * distance);
        GameRandom rng = b.body.random();
        double px = x + rng.nextGaussian() * sigma, py = y + rng.nextGaussian() * Math.min(sigma, 2), pz = z + rng.nextGaussian() * sigma;
        // from where one it knows of went out of sight: it is there still (two of the ear's errors: most such sounds)
        if (heardKeeps()) b.memory.echo(px, py, pz, tick, 2 * sigma);
        b.memory.heard(x, y, z, px, py, pz, tick, loud, hurt);
    }

    /** the stands: false to have a sound from where a target was lost not keep it known (TargetMemory.echo) */
    public static boolean heardKeeps = true;
    public static final String HEARD_KEEPS_KEY = "aiHeardKeeps";

    public static boolean heardKeeps() {
        return heardKeeps && ReaimTimes.flag(HEARD_KEEPS_KEY, true);
    }

    // ------------------------------------------------------------------ hurt, landed, down

    /** the version's part in what follows one down (26.2: AiSupply, AiMedic, AiCommander; where it fell: AiRooms) */
    public interface Events {
        /** a supplier down: its stock stays where it fell (26.2: AiSupply.fell) */
        void supplyFell(Object level, AiBotBase fallen, long tick);

        /** 26.2: AiMedic.fell */
        void medicFell(AiBotBase fallen);

        /** its side's commander: where the side loses soldiers (26.2: AiCommander.died) */
        void commanderDied(Object level, AiBotBase fallen, long tick);

        /** where the foe fell, if under a roof in a building (a place to go through, counted by the version), else null */
        TargetMemory.@Nullable Contact fought(Object level, Body victim, long tick);
    }

    static final BodyControl CONTROL = CoreServices.load(BodyControl.class, BodyControl.MISSING);

    /** one that fights: an AI mob, a player, a stand's target (not a cow) */
    public static boolean fighter(Body e) {
        return of(e) != null || e.player() || e.tagged(AiTeamsBase.TARGET_TAG);
    }

    /**
     * A hit on an AI mob, b; from: who hit it (the game's DamageSource.getEntity), or null; direct: the game names what
     * flew; sourceAt: the game knows where it went off, sx sy sz. One from its own (from living: an AI mob it does not
     * fight, a player of its team) is no threat: true, nothing done. Else hurt by someone or something that went off
     * (not by fire or a fall) it is less sure of itself, and it hears roughly where the hit came from.
     */
    public static boolean hurt(AiBotBase b, @Nullable Body from, boolean direct, boolean sourceAt, double sx, double sy, double sz, float amount) {
        Body mob = b.body;
        if (from != null && from.living() && from != mob && AiTeamsBase.own(mob, from)) {
            if (amount > 0) AiTeamsBase.wronged(b, from, Worlds.of(mob.level()).gameTime());
            if (AiTeamsBase.own(mob, from)) return true;
        }
        long tick = Worlds.of(mob.level()).gameTime();
        // hurt by someone or something that went off, not by fire or a fall
        if (from != null || direct || sourceAt) b.confidence.hurt(amount / Math.max(1F, mob.maxHealth()), tick);
        double ax, ay, az;
        if (from != null) {
            ax = from.x();
            ay = from.y();
            az = from.z();
        } else if (sourceAt) {
            ax = sx;
            ay = sy;
            az = sz;
        } else return false;
        // (the game's Vec3.distanceTo)
        double dx = mob.x() - ax, dy = mob.y() - ay, dz = mob.z() - az;
        hear(b, ax, ay, az, Math.sqrt(dx * dx + dy * dy + dz * dz), tick, true, true, 0.15, 2);
        // hurt by someone (a bullet, a beam, an arrow, a punch, their grenade): heard where they stand, and they may be
        // a target it lost; a blast no one set off is heard where it went off, and is not them
        b.memory.shot(from != null ? tick : Long.MIN_VALUE);
        return false;
    }

    /** any living thing hurt (by: the game's DamageSource.getEntity): an AI mob that hit a fighter not of its own side is the surer for it */
    public static void landed(Body victim, @Nullable Body by, float amount) {
        if (amount <= 0 || by == null || by == victim || !fighter(victim) || AiTeamsBase.own(by, victim)) return;
        // (the game's "a Mob" before: none but a mob is an AI mob)
        AiBotBase b = of(by);
        if (b == null) return;
        long tick = Worlds.of(by.level()).gameTime();
        b.confidence.hit(tick);
    }

    /**
     * Any living thing down: the AI mobs near it of its side lose heart, those it fought take it (an AI mob, a player
     * or a stand's target down near them, not of their side: AiConfidence); a foe they had in sight they and their
     * squad forget (downTold), the foe that shot one of a side down is known to those of it that saw or heard it fall
     * (mateDown).
     */
    public static void died(Body victim, Events ev) {
        died(victim, ev, CONTROL);
    }

    static void died(Body victim, Events ev, BodyControl control) {
        Object level = victim.level();
        PerLevelBase<?> l = LEVELS.get(level);
        if (l == null) return;
        if (!fighter(victim)) return;
        long tick = Worlds.of(level).gameTime();
        AiBotBase fallen = of(level, victim);
        // its gun fires no more: ticked on in its hand, its trigger held down in a burst, till the body is gone
        if (fallen != null) fallen.gunner().dropKeys();
        // a supplier down: its stock stays where it fell (AiSupply)
        if (fallen != null) ev.supplyFell(level, fallen, tick);
        if (fallen != null) ev.medicFell(fallen);
        // its side's commander: where the side loses soldiers (AiCommander)
        if (fallen != null) ev.commanderDied(level, fallen, tick);
        double r2 = AiConfidence.NEAR * AiConfidence.NEAR;
        AiBotBase nearest = null;
        double best = Double.MAX_VALUE;
        for (AiBotBase b : l.bots.values()) {
            Body m = b.body;
            if (m == victim || !m.alive()) continue;
            // (the game's Entity.distanceToSqr)
            double dx = m.x() - victim.x(), dy = m.y() - victim.y(), dz = m.z() - victim.z();
            double d2 = dx * dx + dy * dy + dz * dz;
            if (d2 > r2) continue;
            boolean own = AiTeamsBase.mate(m, victim);
            // one its side is only neutral to: no loss and no gain
            if (!own && AiTeamsBase.own(m, victim)) continue;
            b.confidence.add(own ? -AiConfidence.FRIEND_DOWN : AiConfidence.FOE_DOWN, tick);
            if (own && d2 < best) {
                best = d2;
                nearest = b;
            }
        }
        // the nearest of its side calls it out
        if (nearest != null) AiVoiceBase.say(level, nearest, AiVoiceBase.Line.MAN_DOWN, tick);
        if (downTold()) told(level, l, victim, tick, ev);
        if (mateDown()) mateDown(l, victim, tick, control);
    }

    /** the server setting: one of a side shot down, those of it that saw or heard it fall know of the foe that did it, heard where it shot from */
    public static final String MATE_DOWN_KEY = "aiMateDownHeard";
    /** off only for the stands' "before" */
    public static boolean mateDown = true;
    /** a fall seen this far off at most, blocks (in sight), or heard this near (round a corner, through a door) */
    /** foes fallen in a building that those who knew of them went through after (the stands) */
    public static int foughtPlaces;
    /** off only for the stands' "before": a foe fallen in a building is forgotten, its building not gone through */
    public static boolean foughtOn = true;

    /** a fallen foe's building is gone through: on, with the entry or the clearing (clearingOn: the version's AiClearing.on()) on */
    public static boolean foughtWanted(boolean clearingOn) {
        return foughtOn && (AiEntryBase.entryOn() || clearingOn);
    }

    /** foughtPlace, counted for the stands when there is one */
    public static TargetMemory.@Nullable Contact fought(CellSource map, int id, double x, double y, double z, long tick) {
        TargetMemory.Contact c = foughtPlace(map, id, x, y, z, tick);
        if (c != null) foughtPlaces++;
        return c;
    }

    /**
     * Where a foe fell (feet at x y z), if under a roof in a building (AiRooms, not a trench in the open): a place for
     * those who knew of it to go through, as a contact searched for; else null. map: the level's (TacticalMap).
     */
    static TargetMemory.@Nullable Contact foughtPlace(CellSource map, int id, double x, double y, double z, long tick) {
        // (the cell as AiEntry and AiClearing read it)
        long cell = acup.gunfeel.PosLong.block(acup.gunfeel.GameMath.floor(x), acup.gunfeel.GameMath.floor(y + 0.2), acup.gunfeel.GameMath.floor(z));
        AiRooms.Plan plan = AiRooms.of(map, cell);
        if (plan == null || plan.room(cell) < 0) return null;
        TargetMemory.Contact c = new TargetMemory.Contact(id);
        c.place = true;
        c.state = TargetMemory.State.SEARCH;
        c.x = c.lostX = x;
        c.y = c.lostY = y;
        c.z = c.lostZ = z;
        c.seenTick = c.lostTick = c.placedTick = tick;
        return c;
    }

    static final double MATE_SEEN = 16, MATE_HEARD = 8;
    /** the stands: those told of a foe so */
    public static int matesDownHeard;

    static boolean mateDown() {
        return mateDown && ReaimTimes.flag(MATE_DOWN_KEY, true);
    }

    /** the game's Entity.distanceTo: its differences, squares and root in floats */
    static float distanceTo(Body a, Body b) {
        float dx = (float) (a.x() - b.x()), dy = (float) (a.y() - b.y()), dz = (float) (a.z() - b.z());
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /**
     * One of a side shot down by a foe (the mob that hit it last, else whom the game credits): each AI mob of its side
     * that saw it fall (in sight within MATE_SEEN) or heard it (within MATE_HEARD) knows of that foe now, out of sight,
     * where the shot was heard from: where it stands, with the ear's error (hear). Not where it can see through walls
     * from: a sound's place, as a hurt one hears its own shooter. One already in its sight is left so.
     */
    private static void mateDown(PerLevelBase<?> l, Body victim, long tick, BodyControl control) {
        Body by = victim.lastHurtBy();
        if (by == null || !AiTeamsBase.enemy(victim, by)) by = victim.killCredit();
        if (by == null || by == victim || !by.alive() || !AiTeamsBase.enemy(victim, by)) return;
        for (AiBotBase b : l.bots.values()) {
            Body m = b.body;
            if (m == victim || m == by || !m.alive() || !AiTeamsBase.mate(m, victim) || !AiTeamsBase.enemy(m, by)) continue;
            double d = distanceTo(m, victim);
            if (d > MATE_SEEN || d > MATE_HEARD && !control.sees(m, victim)) continue;
            double sigma = Math.max(2, 0.15 * distanceTo(m, by));
            GameRandom rng = m.random();
            b.memory.shotMate(by.id(), by.x() + rng.nextGaussian() * sigma, by.y() + rng.nextGaussian() * Math.min(sigma, 2),
                    by.z() + rng.nextGaussian() * sigma, tick);
            matesDownHeard++;
        }
    }

    /** the server setting: a foe seen to fall is no more gone after, by the one that saw it nor by its squad */
    public static final String DOWN_KEY = "aiDownTold";
    /** off only for the stands' "before" */
    public static boolean downTold = true;
    /** the stands: foes seen to fall, and the squad mates told so that knew of the foe */
    public static int seenDown, toldDown;

    static boolean downTold() {
        return downTold && ReaimTimes.flag(DOWN_KEY, true);
    }

    /** a building fought in is gone through by those this near where the foe fell, blocks (not the squad's far end) */
    static final double FOUGHT_NEAR = 32;

    /**
     * A foe down that an AI mob had in sight: it forgets it (it does not wait for it where it fell, nor search for it),
     * and so does the rest of its squad (it tells them). One that did not see it fall and is in no such squad goes on
     * as before: a target out of sight, lost where it was last seen. Fallen in a building: those that knew of it go in
     * and through its rooms after all (AiBotBase.fought).
     */
    private static void told(Object level, PerLevelBase<?> l, Body victim, long tick, Events ev) {
        int id = victim.id();
        TargetMemory.Contact place = null;
        for (AiBotBase b : l.bots.values()) {
            if (b.body == victim || !b.body.alive() || AiTeamsBase.own(b.body, victim)) continue;
            TargetMemory.Contact c = b.memory.contact(id);
            if (c == null || c.state != TargetMemory.State.VISIBLE) continue;
            seenDown++;
            b.memory.forget(id);
            if (place == null) place = ev.fought(level, victim, tick);
            if (place != null && near(b, victim)) b.fought = place;
            AiSquadsBase.Squad<AiBotBase> s = AiSquadsBase.squadOf(b);
            if (s == null) continue;
            for (AiBotBase o : s.bots)
                if (o != b && o.memory.contact(id) != null) {
                    toldDown++;
                    o.memory.forget(id);
                    if (place != null && near(o, victim)) o.fought = place;
                }
        }
    }

    // (the game's Entity.distanceToSqr)
    private static boolean near(AiBotBase b, Body victim) {
        double dx = b.body.x() - victim.x(), dy = b.body.y() - victim.y(), dz = b.body.z() - victim.z();
        return dx * dx + dy * dy + dz * dz <= FOUGHT_NEAR * FOUGHT_NEAR;
    }
}
