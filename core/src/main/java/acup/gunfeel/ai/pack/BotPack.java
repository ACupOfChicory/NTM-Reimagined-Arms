package acup.gunfeel.ai.pack;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.jspecify.annotations.Nullable;

import com.google.gson.JsonElement;

import acup.gunfeel.ai.pack.BotFaction.Relation;

/**
 * A modpack author's AI mobs as last read: the tiers, the factions, the groups and the raids by id, and what was wrong in
 * the files. Never changed once made: a reload makes another and puts it in this one's place ({@link #current}). The
 * mobs already in the world keep what they were given; whom a faction fights is asked of the pack there is now.
 */
public final class BotPack {
    public static final BotPack EMPTY = new BotPack(Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), List.of());

    private static volatile BotPack current = EMPTY;

    public final Map<String, BotTier> tiers;
    public final Map<String, BotFaction> factions;
    public final Map<String, BotGroup> groups;
    public final Map<String, BotRaid> raids;
    public final Map<String, BotTakeover> takeovers;
    public final List<PackProblem> problems;
    /** whether any raid is enabled: without one nothing is looked at */
    public final boolean live;
    /** whether any takeover is: without one no mob that appears is looked at */
    public final boolean takes;

    private BotPack(Map<String, BotTier> tiers, Map<String, BotFaction> factions, Map<String, BotGroup> groups, Map<String, BotRaid> raids,
            Map<String, BotTakeover> takeovers, List<PackProblem> problems) {
        this.tiers = tiers;
        this.factions = factions;
        this.groups = groups;
        this.raids = raids;
        this.takeovers = takeovers;
        this.problems = problems;
        this.live = raids.values().stream().anyMatch(BotRaid::enabled);
        this.takes = takeovers.values().stream().anyMatch(BotTakeover::enabled);
    }

    /** the one in force; none read yet: {@link #EMPTY} */
    public static BotPack current() {
        return current;
    }

    public static void set(BotPack pack) {
        current = pack;
    }

    static String namespace(String id) {
        return id.substring(0, id.indexOf(':'));
    }

    // ---- read

    private interface Read<T> {
        T read(String id, PackReader r);
    }

    /** every file read as its record: one that is wrong is told of and left out, with whatever needs it, and the rest stand */
    public static BotPack read(PackFiles files, PackKnown known) {
        List<PackProblem> problems = new ArrayList<>(files.problems);
        Map<String, BotTier> tiers = records(files, PackFiles.Kind.TIER, problems, (id, r) -> BotTier.read(id, r, known));
        Map<String, BotFaction> factions = records(files, PackFiles.Kind.FACTION, problems, BotFaction::read);
        Map<String, BotGroup> groups = records(files, PackFiles.Kind.GROUP, problems, (id, r) -> {
            BotGroup g = BotGroup.read(id, r, known);
            there(r.sink, "tier", g.tier(), tiers, "tier");
            there(r.sink, "faction", g.faction(), factions, "faction");
            for (int i = 0; i < g.members().size(); i++) there(r.sink, "members[" + i + "].tier", g.members().get(i).tier(), tiers, "tier");
            return g;
        });
        Map<String, BotRaid> raids = records(files, PackFiles.Kind.RAID, problems, (id, r) -> {
            BotRaid raid = BotRaid.read(id, r, known);
            for (int i = 0; i < raid.groups().size(); i++) there(r.sink, "groups[" + i + "]", raid.groups().get(i).group(), groups, "group");
            return raid;
        });
        Map<String, BotTakeover> takeovers = records(files, PackFiles.Kind.TAKEOVER, problems, (id, r) -> {
            BotTakeover t = BotTakeover.read(id, r, known);
            if (!t.group().isEmpty()) there(r.sink, "group", t.group(), groups, "group");
            return t;
        });
        for (BotFaction f : factions.values()) for (String who : f.relations().keySet())
            if (!who.equals(BotFaction.PLAYERS) && !who.startsWith(BotFaction.TEAM) && !factions.containsKey(who) && !groups.containsKey(who))
                warn(files, PackFiles.Kind.FACTION, f.id(), problems, "relations", "there is no faction " + who + PackReader.maybe(who, factions.keySet()));
        for (BotRaid raid : raids.values()) for (String next : raid.then().raids())
            if (!raids.containsKey(next)) warn(files, PackFiles.Kind.RAID, raid.id(), problems, "then", "there is no raid " + next + PackReader.maybe(next, raids.keySet()));
        // a mob's own tier must be one: of two that claim it, which?
        Map<String, String> claimed = new TreeMap<>();
        for (BotTier t : tiers.values()) for (String m : t.mobs()) {
            String by = claimed.putIfAbsent(m, t.id());
            if (by != null) warn(files, PackFiles.Kind.TIER, t.id(), problems, "mobs", m + " is of the tier " + by + " already: that one counts");
        }
        return new BotPack(tiers, factions, groups, raids, takeovers, List.copyOf(problems));
    }

    private static void warn(PackFiles files, PackFiles.Kind kind, String id, List<PackProblem> problems, String at, String message) {
        problems.add(new PackProblem(files.files.get(kind).get(id).file(), at, false, message));
    }

    private static <T> Map<String, T> records(PackFiles files, PackFiles.Kind kind, List<PackProblem> problems, Read<T> read) {
        Map<String, T> out = new TreeMap<>();
        for (Map.Entry<String, PackFiles.Source> e : files.files.get(kind).entrySet()) {
            PackReader.Sink sink = new PackReader.Sink(e.getValue().file(), namespace(e.getKey()), problems);
            JsonElement json = PackFiles.parse(sink, e.getValue().text());
            if (json == null) continue;
            PackReader r = new PackReader(sink, "", json.getAsJsonObject());
            Integer format = r.whole("format", 1, 1000000);
            if (format != null && format > 1) {
                sink.error("format", "is of a newer version of the mod: this one reads format 1");
                continue;
            }
            T t = read.read(e.getKey(), r);
            if (!sink.failed) out.put(e.getKey(), t);
        }
        return java.util.Collections.unmodifiableMap(out);
    }

    private static void there(PackReader.Sink sink, String at, @Nullable String id, Map<String, ?> of, String what) {
        if (id != null && !of.containsKey(id)) sink.error(at, "there is no " + what + " " + id + PackReader.maybe(id, of.keySet()) + " (or its own file has a mistake)");
    }

    // ---- asked

    /** the tier of a mob: its line's in the group, else the group's, else its type's own; null: none of them names one */
    public @Nullable BotTier tier(@Nullable BotGroup group, BotGroup.@Nullable Member member, String mob) {
        if (member != null && member.tier() != null) return tiers.get(member.tier());
        if (group != null && group.tier() != null) return tiers.get(group.tier());
        return BotTier.ofMob(tiers.values(), mob);
    }

    /** the first line of the group for this type of mob; null: the group has none */
    public static BotGroup.@Nullable Member member(BotGroup group, String mob) {
        for (BotGroup.Member m : group.members()) if (m.entity().equals(mob)) return m;
        return null;
    }

    /** what a mob of this line is given: the line's fields over its tier's */
    public BotKit kit(@Nullable BotGroup group, BotGroup.@Nullable Member member, String mob) {
        BotTier t = tier(group, member, mob);
        BotKit under = t == null ? BotKit.NONE : t.kit();
        return member == null ? under : member.kit().over(under);
    }

    /** how a side takes a player of this team of the game's (null: of none) */
    public Relation player(String side, @Nullable String team) {
        BotFaction f = factions.get(side);
        if (f == null) return Relation.HOSTILE;
        Relation r = team == null ? null : f.relations().get(BotFaction.TEAM + team);
        return r != null ? r : f.players();
    }

    /**
     * How two AI mobs take each other, by their sides (null: one with none) and their teams of the game's: the same from
     * either end. What either says by name counts, the more hostile of the two; neither names the other: the more
     * hostile of what they say of the rest.
     */
    public Relation between(@Nullable String a, @Nullable String teamA, @Nullable String b, @Nullable String teamB) {
        if (a != null && a.equals(b)) return Relation.ALLY;
        Relation named = Relation.worse(says(a, b, teamB), says(b, a, teamA));
        if (named != null) return named;
        Relation rest = Relation.worse(rest(a), rest(b));
        return rest == null ? Relation.NEUTRAL : rest;
    }

    private @Nullable Relation says(@Nullable String side, @Nullable String other, @Nullable String team) {
        BotFaction f = side == null ? null : factions.get(side);
        if (f == null) return null;
        Relation r = other == null ? null : f.relations().get(other);
        return r != null || team == null ? r : f.relations().get(BotFaction.TEAM + team);
    }

    private @Nullable Relation rest(@Nullable String side) {
        if (side == null) return null;
        BotFaction f = factions.get(side);
        return f == null ? Relation.NEUTRAL : f.others();
    }

    /** "2 tiers, 1 faction, 2 groups, 2 raids (1 off), 1 takeover (1 off)" */
    public String counts() {
        long off = raids.values().stream().filter(r -> !r.enabled()).count(), left = takeovers.values().stream().filter(t -> !t.enabled()).count();
        return count(tiers.values(), "tier") + ", " + count(factions.values(), "faction") + ", " + count(groups.values(), "group") + ", "
                + count(raids.values(), "raid") + (off == 0 ? "" : " (" + off + " off)") + ", "
                + count(takeovers.values(), "takeover") + (left == 0 ? "" : " (" + left + " off)");
    }

    private static String count(Collection<?> of, String what) {
        return of.size() + " " + what + (of.size() == 1 ? "" : "s");
    }
}
