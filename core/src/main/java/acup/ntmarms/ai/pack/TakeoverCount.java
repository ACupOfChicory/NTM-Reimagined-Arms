package acup.ntmarms.ai.pack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.jspecify.annotations.Nullable;

/** What became of the mobs an author's takeovers met since the server started. Server thread. */
public final class TakeoverCount {
    /** by takeover: how many were taken ("") and left, by why */
    private final Map<String, Map<String, Integer>> told = new TreeMap<>();

    public void clear() {
        told.clear();
    }

    /** a mob met; why: it was left as it was, null: taken. What is kept on the mob of it, in words */
    public String met(BotTakeover by, @Nullable String why) {
        // (numbers of the moment left out: one line a reason)
        told.computeIfAbsent(by.id(), k -> new TreeMap<>()).merge(why == null ? "" : why.startsWith("there was no room") ? "there was no room" : why, 1, Integer::sum);
        return by.id() + ": " + (why == null ? "taken" : why);
    }

    /** "took 5, left 3 as they were (there was no room: 2, …)" */
    public String told(BotTakeover t) {
        Map<String, Integer> of = told.getOrDefault(t.id(), Map.of());
        int left = 0;
        List<String> why = new ArrayList<>();
        for (Map.Entry<String, Integer> e : of.entrySet()) if (!e.getKey().isEmpty()) {
            left += e.getValue();
            why.add(e.getKey() + ": " + e.getValue());
        }
        return "took " + of.getOrDefault("", 0) + (left == 0 ? "" : ", left " + left + " as they were (" + String.join(", ", why) + ")");
    }

    public int took(BotTakeover t) {
        return told.getOrDefault(t.id(), Map.of()).getOrDefault("", 0);
    }
}
