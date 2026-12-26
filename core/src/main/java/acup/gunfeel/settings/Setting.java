package acup.gunfeel.settings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

import org.jspecify.annotations.Nullable;

/**
 * One setting a player or a server's owner may change: a row of {@link SettingsTable}. Its values are words as the file
 * spells them; what one means in the mod's own keys (Config's, ReaimTimes') is {@link #keys}. The default sets no key
 * unless the row says so: the mod's own numbers count then, whatever they are.
 */
public final class Setting {
    public enum Kind {
        /** on or off */
        SWITCH,
        /** one of a few words */
        CHOICE,
        /** a number between two others */
        NUMBER
    }

    /** its name in the file, and in the language keys: ntmgunfeel.setting.(id) */
    public final String id;
    public final Kind kind;
    /** the part of the file and the screen it stands in */
    public final String group;
    /** what it says on the screen, in English */
    public final String name;
    /** a sentence or two on what it does, in English */
    public final String about;
    /** the default, as the file spells it */
    public final String def;
    /** a switch's or a choice's words, in the order a slider has them */
    public final List<String> values;
    public final float min, max, step;
    /** the screen shows a number as a percentage of the default, or as "x1.6" */
    public final boolean percent, times;
    /** a choice that goes from less to more: a slider, not a button */
    public final boolean slider;
    /** the code it switches is in the mod; else the row is kept here and shown nowhere */
    public final boolean ready;
    /** the screen shows it; else it is the file's alone, for those who make modpacks */
    public final boolean screen;

    private final Map<String, Map<String, String>> when;
    private final @Nullable String wordKey;
    private final @Nullable Function<Map<String, String>, @Nullable String> old;
    /** the keys of an old file it is read out of besides its own */
    final List<String> oldKeys;

    private Setting(Row r) {
        id = r.id;
        kind = r.kind;
        group = r.group;
        name = r.name;
        about = r.about;
        def = r.def;
        values = Collections.unmodifiableList(new ArrayList<>(r.values));
        min = r.min;
        max = r.max;
        step = r.step;
        percent = r.percent;
        times = r.times;
        slider = r.slider;
        ready = r.ready;
        screen = r.screen;
        when = r.when;
        wordKey = r.wordKey;
        old = r.old;
        oldKeys = r.oldKeys;
        if (!def.equals(parse(def))) throw new IllegalArgumentException(id + ": its default " + def + " is not a value of it");
        for (String v : when.keySet()) if (!values.contains(v)) throw new IllegalArgumentException(id + ": " + v + " is not a value of it");
    }

    // ---- values

    /** the value written so, as the file spells it; null when it is none of this setting's */
    public @Nullable String parse(@Nullable String text) {
        String t = text == null ? "" : text.trim().toLowerCase(Locale.ROOT);
        if (kind == Kind.NUMBER) {
            float f;
            try {
                f = Float.parseFloat(t);
            } catch (NumberFormatException e) {
                return null;
            }
            // Java takes "1f", "0x1p3" and "NaN" for numbers too; nobody means them
            return t.matches("[-+]?[0-9]*\\.?[0-9]+|[0-9]+\\.") && f >= min && f <= max ? number(f) : null;
        }
        if (values.contains(t)) return t;
        Boolean b = bool(t);
        if (b == null) return null;
        if (kind == Kind.SWITCH) return b ? "on" : "off";
        // ours or NTM's: yes and no are understood there too
        return values.equals(OURS) ? b ? "arms" : "ntm" : null;
    }

    static final List<String> SWITCH = Collections.unmodifiableList(java.util.Arrays.asList("off", "on"));
    static final List<String> OURS = Collections.unmodifiableList(java.util.Arrays.asList("arms", "ntm"));

    /** yes and no in every way people write them; null: neither */
    static @Nullable Boolean bool(String text) {
        switch (text.trim().toLowerCase(Locale.ROOT)) {
            case "on": case "true": case "yes": case "1": case "enabled": return true;
            case "off": case "false": case "no": case "0": case "disabled": return false;
            default: return null;
        }
    }

    /** a number as the file has it: no needless zeros ("1.6", "0", "2") */
    static String number(float f) {
        String s = new java.math.BigDecimal(Float.toString(f)).stripTrailingZeros().toPlainString();
        return s.equals("-0") ? "0" : s;
    }

    /** a number as the screen shows it */
    public String shown(String value) {
        if (percent) return Math.round(100F * Float.parseFloat(value) / Float.parseFloat(def)) + "%";
        return times ? "x" + value : value;
    }

    // ---- its words on the screen: language keys

    public String nameKey() {
        return "ntmgunfeel.setting." + id;
    }

    public String aboutKey() {
        return nameKey() + ".about";
    }

    public String groupKey() {
        return "ntmgunfeel.settings.group." + group.toLowerCase(Locale.ROOT).replaceAll("[^a-z]+", "_");
    }

    /** a switch's or a choice's word: on, off, arms, ntm the same everywhere */
    public String valueKey(String value) {
        return "ntmgunfeel.settings.value." + value;
    }

    /** what may stand there: "on or off", "arms or ntm", "0 to 4" */
    public String expected() {
        if (kind == Kind.NUMBER) return number(min) + " to " + number(max);
        if (kind == Kind.SWITCH) return "on or off";
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < values.size(); i++) b.append(i == 0 ? "" : i == values.size() - 1 ? " or " : ", ").append(values.get(i));
        return b.toString();
    }

    // ---- a slider's places

    public int steps() {
        return kind == Kind.NUMBER ? Math.round((max - min) / step) : values.size() - 1;
    }

    /** the value at a slider's place, 0 to {@link #steps} */
    public String at(int place) {
        int i = Math.max(0, Math.min(steps(), place));
        return kind == Kind.NUMBER ? number(Math.round((min + i * step) * 1000F) / 1000F) : values.get(i);
    }

    /** the place nearest a value */
    public int place(String value) {
        if (kind != Kind.NUMBER) return Math.max(0, values.indexOf(value));
        return Math.max(0, Math.min(steps(), Math.round((Float.parseFloat(value) - min) / step)));
    }

    // ---- the mod's own keys

    /** what a value of it (as {@link #parse} gives it) sets of the mod's own keys */
    public Map<String, String> keys(String value) {
        if (wordKey != null) return value.equals(def) ? Collections.emptyMap() : Collections.singletonMap(wordKey, value);
        Map<String, String> m = when.get(value);
        return m == null ? Collections.emptyMap() : m;
    }

    /** the first of the mod's keys it sets: the one its old value was under */
    public @Nullable String key() {
        if (wordKey != null) return wordKey;
        for (Map<String, String> m : when.values()) for (String k : m.keySet()) return k;
        return null;
    }

    /**
     * its value by the mod's own keys as an old file had them; null: the file said nothing of it, or nothing this
     * setting can say
     */
    @Nullable String old(Map<String, String> file) {
        if (old != null) {
            String v = old.apply(file);
            return v == null ? null : parse(v);
        }
        String was = key() == null ? null : file.get(key());
        return was == null ? null : was(was);
    }

    /** its value for a text of its key ({@link #key}); null: none fits */
    public @Nullable String was(String text) {
        if (wordKey != null) return parse(text);
        String t = text.trim();
        // the value whose own keys say this
        for (Map.Entry<String, Map<String, String>> e : when.entrySet()) {
            String says = e.getValue().get(key());
            if (says == null) continue;
            Boolean a = bool(says), b = bool(t);
            if (says.equalsIgnoreCase(t) || a != null && a.equals(b)) return e.getKey();
        }
        return parse(t) == null ? null : other();
    }

    // the value that sets nothing: what any other text of the key means
    private String other() {
        for (String v : values) if (!when.containsKey(v)) return v;
        return def;
    }

    @Override
    public String toString() {
        return id;
    }

    // ---- a row as the table writes it

    static final class Row {
        private final String id, group, name;
        private String about = "";
        private Kind kind = Kind.SWITCH;
        private String def = "on";
        private List<String> values = SWITCH;
        private float min, max, step = 1F;
        private boolean percent, times, slider, ready = true, screen = true;
        private final Map<String, Map<String, String>> when = new LinkedHashMap<>();
        private @Nullable String wordKey;
        private @Nullable Function<Map<String, String>, @Nullable String> old;
        private List<String> oldKeys = Collections.emptyList();

        Row(String group, String id, String name) {
            this.group = group;
            this.id = id;
            this.name = name;
        }

        Row on() {
            def = "on";
            return this;
        }

        Row off() {
            def = "off";
            return this;
        }

        /** the mod's way or NTM's, the mod's by default */
        Row ours() {
            return choice("arms", "arms", "ntm");
        }

        Row choice(String def, String... values) {
            kind = Kind.CHOICE;
            this.def = def;
            this.values = java.util.Arrays.asList(values);
            return this;
        }

        Row number(float def, float min, float max, float step) {
            kind = Kind.NUMBER;
            this.def = Setting.number(def);
            this.values = Collections.emptyList();
            this.min = min;
            this.max = max;
            this.step = step;
            return this;
        }

        Row percent() {
            percent = true;
            return this;
        }

        Row times() {
            times = true;
            return this;
        }

        Row slider() {
            slider = true;
            return this;
        }

        Row about(String text) {
            about = text;
            return this;
        }

        /** the value goes into this key as it is */
        Row as(String key) {
            wordKey = key;
            return this;
        }

        /** with this value the mod's keys are these: key, value, key, value */
        Row when(String value, String... keys) {
            Map<String, String> m = new LinkedHashMap<>();
            for (int i = 0; i < keys.length; i += 2) m.put(keys[i], keys[i + 1]);
            when.put(value, Collections.unmodifiableMap(m));
            return this;
        }

        /** its value is read out of these keys of an old file, its own alone does not tell; null: they say nothing of it */
        Row old(Function<Map<String, String>, @Nullable String> old, String... keys) {
            this.old = old;
            this.oldKeys = java.util.Arrays.asList(keys);
            return this;
        }

        /** its code is not in the mod yet */
        Row later() {
            ready = false;
            return this;
        }

        /** in the file and not on the screen */
        Row fileOnly() {
            screen = false;
            return this;
        }

        Setting row() {
            return new Setting(this);
        }
    }
}
