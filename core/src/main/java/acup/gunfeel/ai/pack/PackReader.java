package acup.gunfeel.ai.pack;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.Function;

import org.jspecify.annotations.Nullable;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * One JSON object of an author's file, read field by field: each mistake becomes a {@link PackProblem} with its place and
 * what was expected, and reading goes on, so one look at the chat shows every mistake of the file. A field nobody asked
 * for is told of by {@link #done} with the nearest name that is known; names that begin with _ are the author's notes.
 */
final class PackReader {
    /** what all readers of one record share: its file, its problems, whether it is to be dropped */
    static final class Sink {
        final String file;
        /** the record's own namespace: that of an id written without one, where such ids are the author's own */
        final String namespace;
        final List<PackProblem> problems;
        boolean failed;

        Sink(String file, String namespace, List<PackProblem> problems) {
            this.file = file;
            this.namespace = namespace;
            this.problems = problems;
        }

        void error(String at, String message) {
            failed = true;
            problems.add(new PackProblem(file, at, true, message));
        }

        void warn(String at, String message) {
            problems.add(new PackProblem(file, at, false, message));
        }
    }

    final Sink sink;
    private final String path;
    private final JsonObject json;
    private final TreeSet<String> known = new TreeSet<>();

    PackReader(Sink sink, String path, JsonObject json) {
        this.sink = sink;
        this.path = path;
        this.json = json;
    }

    String at(String key) {
        return path.isEmpty() ? key : path + "." + key;
    }

    void error(String key, String message) {
        sink.error(at(key), message);
    }

    /** the field, or null where it is not there (or null) */
    @Nullable JsonElement get(String key) {
        known.add(key);
        JsonElement e = json.get(key);
        return e == null || e.isJsonNull() ? null : e;
    }

    /** its fields as they are written (keySet is not there in the gson of 1.12.2) */
    static List<String> keys(JsonObject o) {
        return o.entrySet().stream().map(Map.Entry::getKey).toList();
    }

    boolean has(String key) {
        return get(key) != null;
    }

    /** the fields as they are written but the author's notes, for an object whose names the reader looks up himself */
    List<String> names() {
        known.addAll(keys(json));
        return keys(json).stream().filter(k -> !k.startsWith("_")).toList();
    }

    @Nullable String string(String key, String what) {
        JsonElement e = get(key);
        if (e == null) return null;
        if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isString()) return e.getAsString();
        error(key, "expected " + what + ", got " + shown(e));
        return null;
    }

    @Nullable String required(String key, String what) {
        if (!has(key)) {
            error(key, "is missing: expected " + what);
            return null;
        }
        return string(key, what);
    }

    /** an id as the game writes them (mypack:undead); a name alone is of this namespace (null: the record's own) */
    @Nullable String id(String key, String what, @Nullable String namespace) {
        String s = string(key, what);
        return s == null ? null : id(sink, at(key), s, what, namespace);
    }

    static @Nullable String id(Sink sink, String at, String s, String what, @Nullable String namespace) {
        String ns = namespace == null ? sink.namespace : namespace, full = s.indexOf(':') < 0 ? ns + ":" + s : s;
        if (full.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) return full;
        sink.error(at, "expected " + what + " as an id like " + ns + ":name (small letters, digits, _ - . /), got \"" + s + "\"");
        return null;
    }

    /** as {@link #id}, or #mypack:name for a tag of them */
    static @Nullable String tagged(Sink sink, String at, String s, String what, @Nullable String namespace) {
        if (!s.startsWith("#")) return id(sink, at, s, what, namespace);
        String id = id(sink, at, s.substring(1), what, namespace);
        return id == null ? null : "#" + id;
    }

    @Nullable Boolean truth(String key) {
        JsonElement e = get(key);
        if (e == null) return null;
        if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isBoolean()) return e.getAsBoolean();
        error(key, "expected true or false, got " + shown(e));
        return null;
    }

    boolean flag(String key, boolean fallback) {
        Boolean b = truth(key);
        return b == null ? fallback : b;
    }

    @Nullable Double number(String key, double least, double most) {
        JsonElement e = get(key);
        return e == null ? null : number(at(key), e, least, most);
    }

    double number(String key, double least, double most, double fallback) {
        Double d = number(key, least, most);
        return d == null ? fallback : d;
    }

    private @Nullable Double number(String at, JsonElement e, double least, double most) {
        String wanted = "expected a number " + new Range(least, most);
        if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) {
            sink.error(at, wanted + ", got " + shown(e));
            return null;
        }
        double v = e.getAsDouble();
        if (v >= least && v <= most) return v;
        sink.error(at, wanted + ", got " + shown(e));
        return null;
    }

    @Nullable Integer whole(String key, int least, int most) {
        Double d = number(key, least, most);
        if (d == null) return null;
        if (d != Math.rint(d)) {
            error(key, "expected a whole number " + new Range(least, most) + ", got " + shown(get(key)));
            return null;
        }
        return d.intValue();
    }

    /** a number, or { "min": …, "max": … } with either left out */
    @Nullable Range range(String key, double least, double most) {
        JsonElement e = get(key);
        return e == null ? null : range(at(key), e, least, most, false);
    }

    /** around: a time of day, whose min may be the later */
    @Nullable Range range(String at, JsonElement e, double least, double most, boolean around) {
        if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber()) {
            Double d = number(at, e, least, most);
            return d == null ? null : new Range(d, d);
        }
        if (!e.isJsonObject()) {
            sink.error(at, "expected a number or { \"min\": …, \"max\": … }, got " + shown(e));
            return null;
        }
        PackReader r = new PackReader(sink, at, e.getAsJsonObject());
        boolean was = sink.failed;
        sink.failed = false;
        Double min = r.number("min", least, most), max = r.number("max", least, most);
        boolean bad = sink.failed;
        sink.failed |= was;
        r.done(true);
        if (bad) return null;
        if (min == null && max == null) {
            sink.error(at, "expected \"min\", \"max\" or both");
            return null;
        }
        double lo = min == null ? Double.NEGATIVE_INFINITY : min, hi = max == null ? Double.POSITIVE_INFINITY : max;
        if (lo > hi && !around) {
            sink.error(at, "min " + Range.number(lo) + " is more than max " + Range.number(hi));
            return null;
        }
        return new Range(lo, hi);
    }

    @Nullable PackReader object(String key, String what) {
        JsonElement e = get(key);
        if (e == null) return null;
        if (e.isJsonObject()) return new PackReader(sink, at(key), e.getAsJsonObject());
        error(key, "expected " + what + ", got " + shown(e));
        return null;
    }

    /** a list, or one thing alone (a list of one); each read by read (null: a mistake told there); null: no such field */
    <T> @Nullable List<T> list(String key, Item<T> read) {
        JsonElement e = get(key);
        if (e == null) return null;
        List<T> out = new ArrayList<>();
        if (!e.isJsonArray()) {
            T t = read.read(at(key), e);
            if (t != null) out.add(t);
            return out;
        }
        JsonArray a = e.getAsJsonArray();
        for (int i = 0; i < a.size(); i++) {
            T t = read.read(at(key) + "[" + i + "]", a.get(i));
            if (t != null) out.add(t);
        }
        return out;
    }

    interface Item<T> {
        @Nullable T read(String at, JsonElement e);
    }

    /** strings of a list, or one alone */
    @Nullable List<String> strings(String key, String what) {
        return list(key, (at, e) -> {
            if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isString()) return e.getAsString();
            sink.error(at, "expected " + what + ", got " + shown(e));
            return null;
        });
    }

    /** ids of a list, or one alone; tags: #mypack:name may stand for a tag */
    @Nullable List<String> ids(String key, String what, @Nullable String namespace, boolean tags) {
        return list(key, (at, e) -> {
            if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isString()) {
                sink.error(at, "expected " + what + ", got " + shown(e));
                return null;
            }
            return tags ? tagged(sink, at, e.getAsString(), what, namespace) : id(sink, at, e.getAsString(), what, namespace);
        });
    }

    /** one of these words, by the function that knows them (null: no such) */
    <T> @Nullable T word(String key, Collection<String> words, Function<String, @Nullable T> of) {
        String s = string(key, "one of " + String.join(", ", words));
        if (s == null) return null;
        T t = of.apply(s.toLowerCase(Locale.ROOT));
        if (t == null) error(key, "expected one of " + String.join(", ", words) + ", got \"" + s + "\"" + maybe(s, words));
        return t;
    }

    /** the fields nobody asked for: a warning each, an error where one left out would change what the record means */
    void done(boolean error) {
        for (String k : keys(json)) {
            if (known.contains(k) || k.startsWith("_") || k.equals("neoforge:conditions") || path.isEmpty() && k.equals("format")) continue;
            String message = "unknown field" + maybe(k, known);
            if (error) error(k, message + "; the fields here: " + String.join(", ", known));
            else sink.warn(at(k), message + ", left out");
        }
    }

    static String maybe(String typed, Collection<String> words) {
        String near = nearest(typed, words);
        return near == null ? "" : " (did you mean \"" + near + "\"?)";
    }

    /** the word nearest to what was typed, null when none is near */
    static @Nullable String nearest(String typed, Collection<String> words) {
        String best = null;
        int least = Math.max(1, typed.length() / 3) + 1;
        for (String w : words) {
            int d = apart(typed.toLowerCase(Locale.ROOT), w.toLowerCase(Locale.ROOT));
            if (d < least) {
                least = d;
                best = w;
            }
        }
        return best;
    }

    /** letters put in, taken out, changed or swapped with the next to get from a to b */
    static int apart(String a, String b) {
        int[][] d = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) d[i][0] = i;
        for (int j = 0; j <= b.length(); j++) d[0][j] = j;
        for (int i = 1; i <= a.length(); i++)
            for (int j = 1; j <= b.length(); j++) {
                int change = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                d[i][j] = Math.min(Math.min(d[i - 1][j], d[i][j - 1]) + 1, d[i - 1][j - 1] + change);
                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
            }
        return d[a.length()][b.length()];
    }

    static String shown(@Nullable JsonElement e) {
        if (e == null) return "nothing";
        String s = e.toString();
        return s.length() <= 40 ? s : s.substring(0, 40) + "…";
    }
}
