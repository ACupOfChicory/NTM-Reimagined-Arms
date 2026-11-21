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
import acup.gunfeel.host.EntityView;
import acup.gunfeel.host.Worlds;
import acup.gunfeel.host.ShotLines;
import it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;

/**
 * The AI mobs of each level (26.2's AiBots keeps its own besides on each, the level's targets and voxels), by the mob's
 * id, and the cover cells they hold. Kept per level (LevelMap: the level is the version's object); what the version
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
        /** the level's entities as core reads them, made the first time a sound asks (it goes with the registry) */
        @Nullable EntityView entities;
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
        AiBotBase sb = leadLine ? of(level, shooter) : null;
        AiGunnerBase lead = sb != null ? sb.gunner() : null;
        for (AiBotBase b : l.bots.values()) {
            Body m = b.body;
            if (m == shooter || m.removed() || !m.alive() || !AiTeamsBase.own(shooter, m)) continue;
            if (lines.crosses(m, ux, uy, uz, len, tan, wideLine, leadLine, lead) || wideLine && beside(m, fromX, fromY, fromZ, lookX, lookZ)) return true;
        }
        if (shooter.team() != null) {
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

    static final acup.gunfeel.host.EntityViews ENTITIES = CoreServices.load(acup.gunfeel.host.EntityViews.class, acup.gunfeel.host.EntityViews.MISSING);

    /** the stands: a sound that reached the AI, its name given only while they watch */
    public interface SoundTrace {
        void seen(Object level, String name, double x, double y, double z, float volume, double range, boolean loud, boolean ofMob, boolean ofPlayer);
    }

    /** the stands' watcher of sounds (26.2's AiBots.soundTrace through it), or null */
    public static @Nullable SoundTrace soundTrace;

    /** the bench: time spent finding whether a creature nobody fights made a sound, ns */
    public static long bystanderNanos;

    /** the stands' check of N07a: each hearing's inputs, then the draws it took, or null */
    public interface HearTrace {
        void hear(AiBotBase b, double x, double y, double z, double distance, long tick, boolean loud, boolean hurt, double error, double min);

        GameRandom drawn(GameRandom rng);

        void heard(AiBotBase b, boolean keeps);
    }

    public static @Nullable HearTrace hearTrace;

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
        EntityView view = l.entities;
        if (view == null) l.entities = view = ENTITIES.of(level);
        sound(l, view, TIME, level, x, y, z, volume, range, creature, name);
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
        // a player in creative or spectator is not seen, nor heard: the sounds about them (steps, shots) go unheard
        for (int i = 0; i < np; i++) {
            Body p = ps[i];
            if (!p.creative() && !p.spectator()) continue;
            double dx = p.x() - x, dy = p.y() + 1 - y, dz = p.z() - z;
            if (dx * dx + dy * dy + dz * dz < UNSEEN_SOUND * UNSEEN_SOUND) return;
        }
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
            if (p.spectator() || !p.alive()) continue;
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

    /** error: the ear's error as a part of the distance (at least min blocks), across */
    public static void hear(AiBotBase b, double x, double y, double z, double distance, long tick, boolean loud, boolean hurt, double error, double min) {
        double sigma = Math.max(min, error * distance);
        HearTrace trace = hearTrace;
        GameRandom rng = b.body.random();
        if (trace != null) {
            trace.hear(b, x, y, z, distance, tick, loud, hurt, error, min);
            rng = trace.drawn(rng);
        }
        double px = x + rng.nextGaussian() * sigma, py = y + rng.nextGaussian() * Math.min(sigma, 2), pz = z + rng.nextGaussian() * sigma;
        // from where one it knows of went out of sight: it is there still (two of the ear's errors: most such sounds)
        boolean keeps = heardKeeps();
        if (keeps) b.memory.echo(px, py, pz, tick, 2 * sigma);
        b.memory.heard(x, y, z, px, py, pz, tick, loud, hurt);
        if (trace != null) trace.heard(b, keeps);
    }

    /** the stands: false to have a sound from where a target was lost not keep it known (TargetMemory.echo) */
    public static boolean heardKeeps = true;
    public static final String HEARD_KEEPS_KEY = "aiHeardKeeps";

    public static boolean heardKeeps() {
        return heardKeeps && ReaimTimes.flag(HEARD_KEEPS_KEY, true);
    }
}
