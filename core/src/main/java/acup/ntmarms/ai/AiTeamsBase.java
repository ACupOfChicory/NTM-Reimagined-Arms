package acup.ntmarms.ai;

import java.util.Objects;

import org.jspecify.annotations.Nullable;

import acup.ntmarms.ai.pack.BotFaction.Relation;
import acup.ntmarms.ai.pack.BotPack;
import acup.ntmarms.host.Body;

/**
 * Who an AI mob fights, by the game's own teams (/team): one in a team fights the players and the AI mobs of the
 * other teams, and players with no team; one with no team fights every player, as before teams. AI mobs with no team
 * are nobody's enemy and fight no AI mob. Neither fights its own: they are kept out of its line of fire, and a hit from
 * one is no threat. The stands' tagged targets are everyone's enemy.
 *
 * <p>Over Bodies (26.2's AiTeams hands its entities' in): teams by name, which is the team itself (a name is one team
 * of the scoreboard, and an entity's team is the scoreboard's own of that name), so compared by equals. A body is one
 * of the AI mobs where the level's registry (AiBotsBase) has a bot by its id with this very Body: the version keeps one
 * Body on each entity (26.2: EntityBody.of, a field of the entity's mixin), so == on Bodies is == on entities.
 *
 * <p>Where one of the two is an AI mob with a side (its group's, an author's files: BotPack) the sides' relations say it
 * instead, but for two of one team of the game's, who are friends still. Neutral: left alone, and kept out of the line of
 * fire, till it draws blood ({@link #wronged}).
 */
public final class AiTeamsBase {
    /** the stands' targets: everyone's enemy */
    public static final String TARGET_TAG = "armsai_target";

    private AiTeamsBase() {
    }

    /** whether the AI mob fights t */
    public static boolean enemy(Body mob, Body t) {
        if (t == mob) return false;
        @Nullable Relation r = relation(mob, t);
        if (r != null) return !t.player() && t.tagged(TARGET_TAG) || r == Relation.HOSTILE || r == Relation.NEUTRAL && grudge(mob, t);
        @Nullable String mine = mob.team();
        if (t.player()) return mine == null || !mine.equals(t.team());
        if (t.tagged(TARGET_TAG)) return true;
        if (AiBotsBase.of(t) == null) return false;
        @Nullable String theirs = t.team();
        return mine != null && theirs != null && !theirs.equals(mine);
    }

    /** whether a shot of the AI mob's must not go through o: an AI mob it does not fight, or a player of its team */
    public static boolean own(Body mob, Body o) {
        if (o == mob) return false;
        if (relation(mob, o) != null) return !enemy(mob, o);
        if (o.player()) return mob.team() != null && Objects.equals(o.team(), mob.team());
        return AiBotsBase.of(o) != null && !enemy(mob, o);
    }

    /** whether o fights beside the AI mob: its own (own), but not one its side is only neutral to; such a one it mourns and heals */
    public static boolean mate(Body mob, Body o) {
        if (o == mob) return false;
        @Nullable Relation r = relation(mob, o);
        return r == null ? own(mob, o) : r == Relation.ALLY;
    }

    /** how the two take each other by their sides; null: neither is an AI mob with a side, and the teams of the game's alone say */
    private static @Nullable Relation relation(Body a, Body b) {
        if (a.player()) return b.player() ? null : relation(b, a);
        AiBotBase mine = AiBotsBase.of(a), theirs = b.player() ? null : AiBotsBase.of(b);
        if (mine == null || !b.player() && theirs == null || mine.side == null && (theirs == null || theirs.side == null)) return null;
        @Nullable String team = a.team(), other = b.team();
        if (team != null && team.equals(other)) return Relation.ALLY;
        BotPack pack = BotPack.current();
        return theirs == null ? pack.player(mine.side, other) : pack.between(mine.side, team, theirs.side, other);
    }

    /** ticks a side fights one it is neutral to after its last hit, and how near its mates learn of it */
    static final int GRUDGE = 1200;
    static final double GRUDGE_NEAR = 48;

    private static boolean grudge(Body mob, Body t) {
        AiBotBase b = AiBotsBase.of(mob);
        return b != null && b.grudges != null && b.grudges.containsKey(t.id());
    }

    /** the AI mob is hit by one its side leaves alone: it and those of its side about fight that one for a while */
    static void wronged(AiBotBase b, Body by, long tick) {
        if (relation(b.body, by) != Relation.NEUTRAL) return;
        for (AiBotBase o : AiBotsBase.bots(b.body.level())) {
            if (o != b && (b.side == null || !b.side.equals(o.side))) continue;
            double dx = o.body.x() - b.body.x(), dy = o.body.y() - b.body.y(), dz = o.body.z() - b.body.z();
            if (dx * dx + dy * dy + dz * dz > GRUDGE_NEAR * GRUDGE_NEAR) continue;
            if (o.grudges == null) o.grudges = new it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap();
            o.grudges.put(by.id(), tick + GRUDGE);
        }
    }

    /** once a second: grudges grown old are dropped, and the one held against is looked for no more */
    static void forgive(AiBotBase b, long tick) {
        if (b.grudges == null) return;
        for (var it = b.grudges.int2LongEntrySet().iterator(); it.hasNext();) {
            var g = it.next();
            if (g.getLongValue() > tick && g.getLongValue() <= tick + GRUDGE) continue;
            b.memory.forget(g.getIntKey());
            it.remove();
        }
        if (b.grudges.isEmpty()) b.grudges = null;
    }
}
