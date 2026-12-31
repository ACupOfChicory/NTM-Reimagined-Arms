package acup.ntmarms.settings;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.jspecify.annotations.Nullable;

/**
 * A settings file's text: read line by line, so a line that cannot be read costs only itself, and written from the
 * table, each setting under a line of what it does. A value changed in the game changes its own line: the owner's
 * comments, order and spelling stay.
 */
final class SettingsText {
    /** the form of the file: a later mod may have to know which one it reads */
    static final String FORM_KEY = "version", FORM = "1";

    record Read(Map<String, String> values, List<SettingsProblem> problems, List<String> missing) {
    }

    private SettingsText() {
    }

    // ---- reading

    /** a file's text, and the letters it is written back in */
    record Text(String text, Charset letters) {
        /**
         * The bytes as text: UTF-8, UTF-16 with its mark (an old Windows editor's "Unicode"), else one byte a letter:
         * only comments have letters outside ASCII, and written back so they are the bytes they were.
         */
        static Text of(byte[] b) {
            if (b.length >= 2 && (b[0] == (byte) 0xFF && b[1] == (byte) 0xFE || b[0] == (byte) 0xFE && b[1] == (byte) 0xFF))
                return new Text(new String(b, StandardCharsets.UTF_16), StandardCharsets.UTF_8);
            try {
                String s = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(b)).toString();
                return new Text(s.startsWith("\uFEFF") ? s.substring(1) : s, StandardCharsets.UTF_8);
            } catch (CharacterCodingException e) {
                return new Text(new String(b, StandardCharsets.ISO_8859_1), StandardCharsets.ISO_8859_1);
            }
        }

        byte[] bytes() {
            return text.getBytes(letters);
        }
    }

    /** one line's setting: name and value; null: a comment or an empty line; a value of null: no "name = value" */
    record Line(String key, @Nullable String value) {
        static @Nullable Line of(String line) {
            String t = line.trim();
            if (t.isEmpty() || t.startsWith("#") || t.startsWith("!") || t.startsWith("//")) return null;
            int at = t.indexOf('=');
            if (at < 0) at = t.indexOf(':');
            if (at <= 0) return new Line(t, null);
            String v = t.substring(at + 1);
            int note = v.indexOf('#');
            if (note >= 0) v = v.substring(0, note);
            v = v.trim();
            if (v.length() >= 2 && (v.startsWith("\"") && v.endsWith("\"") || v.startsWith("'") && v.endsWith("'"))) v = v.substring(1, v.length() - 1).trim();
            return new Line(t.substring(0, at).trim(), v);
        }
    }

    static String[] lines(String text) {
        return text.split("\r\n|\n|\r", -1);
    }

    /** every setting's value: the file's, the default where it has none or none that fits */
    static Read read(String file, String text, List<Setting> table) {
        Map<String, String> found = new LinkedHashMap<>();
        List<SettingsProblem> problems = new ArrayList<>();
        java.util.Set<String> named = new java.util.HashSet<>();
        String[] lines = lines(text);
        for (int i = 0; i < lines.length; i++) {
            Line l = Line.of(lines[i]);
            if (l == null) continue;
            if (l.value() == null) {
                problems.add(new SettingsProblem(SettingsProblem.Kind.LINE, file, i + 1, "", cut(l.key()), "", ""));
                continue;
            }
            if (l.key().equalsIgnoreCase(FORM_KEY)) continue;
            Setting s = SettingsTable.find(table, l.key());
            if (s == null) {
                problems.add(SettingsProblem.unknown(file, i + 1, cut(l.key()), meant(l.key(), table)));
                continue;
            }
            named.add(s.id);
            String v = s.parse(l.value());
            if (v == null) problems.add(SettingsProblem.value(file, i + 1, s, cut(l.value())));
            // written twice, the last one counts
            found.put(s.id, v == null ? s.def : v);
        }
        Map<String, String> values = new LinkedHashMap<>();
        List<String> missing = new ArrayList<>();
        for (Setting s : SettingsTable.shown(table)) {
            values.put(s.id, found.getOrDefault(s.id, s.def));
            if (!named.contains(s.id)) missing.add(s.id);
        }
        return new Read(values, problems, missing);
    }

    private static String cut(String s) {
        return s.length() <= 60 ? s : s.substring(0, 60) + "...";
    }

    /** the setting whose name is a slip or two away */
    static @Nullable String meant(String key, List<Setting> table) {
        String best = null;
        int least = Math.max(2, key.length() / 4) + 1;
        for (Setting s : SettingsTable.shown(table)) {
            int d = slips(key.toLowerCase(Locale.ROOT), s.id.toLowerCase(Locale.ROOT));
            if (d < least) {
                least = d;
                best = s.id;
            }
        }
        return best;
    }

    // letters to put in, take out or change to make b of a
    static int slips(String a, String b) {
        int[] was = new int[b.length() + 1], now = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) was[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            now[0] = i;
            for (int j = 1; j <= b.length(); j++)
                now[j] = Math.min(Math.min(now[j - 1], was[j]) + 1, was[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
            int[] t = was;
            was = now;
            now = t;
        }
        return was[b.length()];
    }

    // ---- writing

    /** a new file with these values */
    static String write(List<Setting> table, Map<String, String> values, String[] head) {
        StringBuilder b = new StringBuilder();
        for (String h : head) b.append("# ").append(h).append('\n');
        b.append('\n').append("# the form of this file, not a setting\n").append(FORM_KEY).append(" = ").append(FORM).append('\n');
        String group = null;
        for (Setting s : SettingsTable.shown(table)) {
            if (!s.group.equals(group)) b.append("\n\n# ---- ").append(group = s.group).append('\n');
            b.append('\n').append(row(s, values.getOrDefault(s.id, s.def)));
        }
        return b.toString();
    }

    private static String row(Setting s, String value) {
        StringBuilder b = new StringBuilder();
        for (String l : wrap(s.about, 100)) b.append("# ").append(l).append('\n');
        return b.append("# ").append(s.expected()).append(", the default is ").append(s.def).append('\n').append(s.id).append(" = ").append(value).append('\n').toString();
    }

    static List<String> wrap(String text, int width) {
        List<String> out = new ArrayList<>();
        StringBuilder l = new StringBuilder();
        for (String w : text.split(" ")) {
            if (l.length() > 0 && l.length() + 1 + w.length() > width) {
                out.add(l.toString());
                l.setLength(0);
            }
            l.append(l.length() > 0 ? " " : "").append(w);
        }
        if (l.length() > 0) out.add(l.toString());
        return out;
    }

    /** the file with this setting's value changed: in its own line (the last of them), else in a new one at the end */
    static String with(String text, Setting s, String value) {
        String nl = text.contains("\r\n") ? "\r\n" : "\n";
        String[] lines = lines(text);
        for (int i = lines.length - 1; i >= 0; i--) {
            Line l = Line.of(lines[i]);
            if (l == null || l.value() == null || !l.key().equalsIgnoreCase(s.id)) continue;
            int note = lines[i].indexOf('#');
            lines[i] = s.id + " = " + value + (note < 0 ? "" : " " + lines[i].substring(note));
            return String.join(nl, lines);
        }
        return text + (text.isEmpty() || text.endsWith("\n") ? "" : nl) + nl + row(s, value).replace("\n", nl);
    }
}
