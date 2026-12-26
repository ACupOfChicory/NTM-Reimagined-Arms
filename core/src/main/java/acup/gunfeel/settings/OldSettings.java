package acup.gunfeel.settings;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.ModLog;
import acup.gunfeel.SettingsFile;

/**
 * The settings files of the mod before config/ntmgunfeel/ (config/ntm-gunfeel.properties and the rest), read once: the
 * values of the settings that are left go into the new file, a copy of each old file into config/ntmgunfeel/old/(date)/,
 * with a list of what is no setting any more. The old files stay where they are and are not read again: the same file
 * is not carried over twice.
 */
final class OldSettings {
    record Carried(Map<String, String> values, List<SettingsProblem> problems) {
    }

    private final Path config, ours;
    private final String main;
    private final Map<String, Function<String, @Nullable String>> others;
    private final List<String> whole;
    // the mod's own value of an old key, null: there was no such key
    private final Function<String, @Nullable String> code;

    /**
     * {@code main}'s keys are looked through; {@code others}, by the file with the mod's own values of its keys, are of
     * guns: only copied, and what differs named; {@code whole} are of a form of their own: copied and named as they are
     */
    OldSettings(Path config, Path ours, Function<String, @Nullable String> code, String main, Map<String, Function<String, @Nullable String>> others, String... whole) {
        this.config = config;
        this.ours = ours;
        this.code = code;
        this.main = main;
        this.others = others;
        this.whole = Arrays.asList(whole);
    }

    /** what the old files had, for a file that is not there yet; null: there is none, or it is carried over already */
    @Nullable Carried carry(List<Setting> table) {
        Path file = config.resolve(main);
        Map<String, byte[]> found = new LinkedHashMap<>();
        for (String name : names()) {
            try {
                Path f = config.resolve(name);
                if (Files.isRegularFile(f)) found.put(name, Files.readAllBytes(f));
            } catch (IOException | RuntimeException e) {
                ModLog.LOGGER.warn("Could not read {}", name, e);
            }
        }
        found.entrySet().removeIf(e -> copied(e.getKey(), e.getValue()));
        if (found.isEmpty()) return null;
        Map<String, String> old = found.containsKey(main) ? read(found.get(main)) : Collections.emptyMap();
        Map<String, String> values = new LinkedHashMap<>();
        List<String> left = new ArrayList<>();
        for (Setting s : SettingsTable.shown(table)) {
            String v = s.old(old);
            if (v != null && !v.equals(s.def)) values.put(s.id, v);
        }
        for (Map.Entry<String, String> e : old.entrySet()) {
            String was = code.apply(e.getKey());
            if (was != null && same(was, e.getValue()) || told(table, values, e.getKey(), e.getValue())) continue;
            left.add(e.getKey() + " = " + e.getValue() + (was == null ? "" : "   (the mod's own: " + was + ")"));
        }
        int n = left.size();
        List<String> list = new ArrayList<>();
        if (n > 0) {
            list.add(main + ": fixed in the mod now, or not understood");
            for (String l : left) list.add("  " + l);
        }
        for (Map.Entry<String, Function<String, @Nullable String>> o : others.entrySet()) {
            String name = o.getKey();
            if (!found.containsKey(name)) continue;
            Map<String, String> gun = read(found.get(name));
            gun.entrySet().removeIf(e -> {
                String was = o.getValue().apply(e.getKey());
                return was != null && same(was, e.getValue());
            });
            if (gun.isEmpty()) continue;
            n += gun.size();
            list.add(name + ": the guns' own settings are fixed in the mod now");
            for (Map.Entry<String, String> e : gun.entrySet()) list.add("  " + e.getKey() + " = " + e.getValue());
        }
        for (String name : whole) {
            if (!found.containsKey(name)) continue;
            n++;
            list.add(name + ": all of it is fixed in the mod now");
        }
        String where = keep(found, list);
        ModLog.LOGGER.info("Settings of {} carried over: {}", file, values.isEmpty() ? "all at the default" : values);
        List<SettingsProblem> problems = n == 0 ? Collections.emptyList()
                : Collections.singletonList(new SettingsProblem(SettingsProblem.Kind.LEFT, "config/" + main, 0, "", Integer.toString(n), where, ""));
        return new Carried(values, problems);
    }

    private List<String> names() {
        List<String> out = new ArrayList<>();
        out.add(main);
        out.addAll(others.keySet());
        out.addAll(whole);
        return out;
    }

    // a setting's new value says what this old key said
    private boolean told(List<Setting> table, Map<String, String> values, String key, String value) {
        for (Setting s : SettingsTable.shown(table)) {
            String v = values.get(s.id);
            if (v == null) continue;
            String says = s.keys(v).get(key);
            if (says != null && same(says, value) || s.oldKeys.contains(key)) return true;
        }
        return false;
    }

    static boolean same(String a, String b) {
        a = a.trim();
        b = b.trim();
        if (a.equalsIgnoreCase(b)) return true;
        Boolean x = Setting.bool(a), y = Setting.bool(b);
        if (x != null && x.equals(y)) return true;
        // numbers, one or several; those left out at the end are 0
        String[] p = a.split(","), q = b.split(",");
        try {
            for (int i = 0; i < Math.max(p.length, q.length); i++)
                if ((i < p.length ? Float.parseFloat(p[i]) : 0F) != (i < q.length ? Float.parseFloat(q[i]) : 0F)) return false;
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /** an old file's keys, in order of name: the format of Properties, a line that does not read costing only itself */
    static Map<String, String> read(byte[] bytes) {
        String text = SettingsText.Text.of(bytes).text();
        Properties p = new Properties();
        try {
            p.load(new StringReader(text));
        } catch (IOException | RuntimeException e) {
            // a broken \\u of one line (a Windows path in it, say): each line for itself
            p.clear();
            for (String line : SettingsText.lines(text)) try {
                p.load(new StringReader(line));
            } catch (IOException | RuntimeException bad) {
                ModLog.LOGGER.warn("Not understood in an old settings file: {}", line);
            }
        }
        Map<String, String> out = new TreeMap<>();
        for (String k : p.stringPropertyNames()) out.put(k, p.getProperty(k).trim());
        return out;
    }

    // ---- the copies

    private Path kept() {
        return ours.resolve("old");
    }

    private boolean copied(String name, byte[] bytes) {
        if (!Files.isDirectory(kept())) return false;
        try (Stream<Path> days = Files.list(kept())) {
            for (Path day : (Iterable<Path>) days::iterator) {
                Path f = day.resolve(name);
                if (Files.isRegularFile(f) && Arrays.equals(Files.readAllBytes(f), bytes)) return true;
            }
        } catch (IOException | RuntimeException e) {
            ModLog.LOGGER.warn("Could not look through {}", kept(), e);
        }
        return false;
    }

    // the copies and the list; where the list is, for people
    private String keep(Map<String, byte[]> files, List<String> list) {
        String day = LocalDate.now().toString(), dir = day;
        try {
            // another day's folder, or a second one of today, when a file of that name is there
            for (int i = 2; taken(dir, files); i++) dir = day + "-" + i;
            Path to = Files.createDirectories(kept().resolve(dir));
            for (Map.Entry<String, byte[]> e : files.entrySet()) SettingsFile.write(to.resolve(e.getKey()), e.getValue());
            if (!list.isEmpty()) SettingsFile.write(to.resolve(listName()), (String.join("\n", list) + "\n").getBytes(StandardCharsets.UTF_8));
        } catch (IOException | RuntimeException e) {
            ModLog.LOGGER.warn("Could not keep a copy of the old settings in {}; they are still in {}", kept(), config, e);
        }
        return "config/" + ours.getFileName() + "/old/" + dir + "/" + listName();
    }

    private String listName() {
        return "not-carried-" + main.replace(".properties", ".txt");
    }

    private boolean taken(String dir, Map<String, byte[]> files) {
        for (String name : files.keySet()) if (Files.exists(kept().resolve(dir).resolve(name))) return true;
        return false;
    }
}
