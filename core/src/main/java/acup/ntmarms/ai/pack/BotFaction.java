package acup.ntmarms.ai.pack;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.jspecify.annotations.Nullable;

/**
 * bot_faction: whom a side fights. The names in relations: {@link #PLAYERS}, another faction's id, or "team:red" for a
 * team of the game's own (/team).
 *
 * @param fallback whoever relations does not name; null: the file does not say (players are fought, the rest left alone)
 */
public record BotFaction(String id, String name, Map<String, Relation> relations, @Nullable Relation fallback) {
    public static final String PLAYERS = "players", TEAM = "team:";

    /** from friend to foe: of two sides that say otherwise of each other, the later counts */
    public enum Relation {
        /** fought beside: kept out of the line of fire, a hit from one is no threat */
        ALLY,
        /** left alone till it draws blood */
        NEUTRAL,
        HOSTILE;

        static final List<String> WORDS = List.of("ally", "neutral", "hostile");

        static @Nullable Relation of(String word) {
            return WORDS.contains(word) ? valueOf(word.toUpperCase(Locale.ROOT)) : null;
        }

        static @Nullable Relation worse(@Nullable Relation a, @Nullable Relation b) {
            return a == null ? b : b == null || a.compareTo(b) > 0 ? a : b;
        }
    }

    static BotFaction read(String id, PackReader r) {
        String name = r.string("name", "a name");
        Map<String, Relation> relations = new LinkedHashMap<>();
        PackReader of = r.object("relations", "{ \"players\": \"hostile\", … }");
        if (of != null) for (String who : of.names()) {
            Relation rel = of.word(who, Relation.WORDS, Relation::of);
            String key = who.equals(PLAYERS) || who.startsWith(TEAM) ? who
                    : PackReader.id(r.sink, of.at(who), who, "\"players\", \"team:<name>\" or a faction", BotPack.namespace(id));
            if (rel != null && key != null) relations.put(key, rel);
        }
        Relation fallback = r.word("default_relation", Relation.WORDS, Relation::of);
        r.done(false);
        return new BotFaction(id, name == null ? id : name, Map.copyOf(relations), fallback);
    }

    /** what it says of players in no team it names */
    Relation players() {
        Relation r = relations.get(PLAYERS);
        return r != null ? r : fallback != null ? fallback : Relation.HOSTILE;
    }

    Relation others() {
        return fallback != null ? fallback : Relation.NEUTRAL;
    }
}
