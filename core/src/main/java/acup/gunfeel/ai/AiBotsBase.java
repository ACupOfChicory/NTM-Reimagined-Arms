package acup.gunfeel.ai;

import java.util.Collection;
import java.util.List;
import java.util.function.LongPredicate;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.LevelMap;
import acup.gunfeel.host.Body;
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
     * fire a shot keeps clear. wideLine, leadLine: 26.2's AiBots flags (the stands turn them off).
     */
    public static boolean friendInLine(Object level, Body shooter, double fromX, double fromY, double fromZ, double toX, double toY, double toZ,
            double coneDegrees, boolean wideLine, boolean leadLine) {
        return friendInLine(LINES, level, shooter, fromX, fromY, fromZ, toX, toY, toZ, coneDegrees, wideLine, leadLine);
    }

    static boolean friendInLine(ShotLines lines, Object level, Body shooter, double fromX, double fromY, double fromZ, double toX, double toY, double toZ,
            double coneDegrees, boolean wideLine, boolean leadLine) {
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
}
