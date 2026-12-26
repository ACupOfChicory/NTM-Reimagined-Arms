package acup.gunfeel.settings;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.ModLog;
import acup.gunfeel.SettingsFile;

/**
 * One settings file in force: read when it changes, made when it is not there, one value of it changed by the screen or
 * a command. What it holds counts even when the disk does not take it. Any thread may ask; it asks nothing back of the
 * code that uses it, so it may be asked under a lock.
 */
public final class SettingsStore {
    private final List<Setting> table;
    /** its name for people: config/ntmgunfeel/player.properties */
    public final String name;
    private final String fileName;
    private final String[] head;

    private @Nullable Path file;
    private Map<String, String> values = new LinkedHashMap<>();
    private List<SettingsProblem> problems = Collections.emptyList();
    private List<SettingsProblem> carried = Collections.emptyList();
    private List<String> missing = Collections.emptyList();
    private @Nullable Object stamp;
    private int version;

    SettingsStore(String fileName, List<Setting> table, String... head) {
        this.fileName = fileName;
        this.table = table;
        this.name = "config/" + GameSettings.DIR + "/" + fileName;
        this.head = head;
        defaults();
    }

    private void defaults() {
        values = new LinkedHashMap<>();
        for (Setting s : SettingsTable.shown(table)) values.put(s.id, s.def);
    }

    /** as before any file (the tests') */
    synchronized void close() {
        file = null;
        stamp = null;
        problems = carried = Collections.emptyList();
        missing = Collections.emptyList();
        defaults();
        version++;
    }

    /** the file in this folder counts from now on; a new one starts with what is {@code carried} over from the old files */
    synchronized void open(Path dir, @Nullable OldSettings old) {
        file = dir.resolve(fileName);
        carried = Collections.emptyList();
        if (!Files.exists(file) && old != null) {
            OldSettings.Carried c = old.carry(table);
            if (c != null) {
                defaults();
                values.putAll(c.values());
                carried = c.problems();
                for (SettingsProblem p : carried) ModLog.LOGGER.warn("{}", p.text());
                make();
            }
        }
        poll();
        complete();
    }

    public synchronized boolean isOpen() {
        return file != null;
    }

    /** the file read again when it changed, made again when it is gone; {@link #version} tells whether anything came of it */
    public synchronized void poll() {
        if (file == null) return;
        try {
            if (!Files.exists(file)) {
                if (stamp == GONE) return;
                defaults();
                make();
                return;
            }
            Object now = stampOf(file);
            if (now.equals(stamp)) return;
            stamp = now;
            SettingsText.Read r = SettingsText.read(name, SettingsText.Text.of(Files.readAllBytes(file)).text(), table);
            values = r.values();
            missing = r.missing();
            told(r.problems());
            version++;
            ModLog.LOGGER.info("Read {}{}", name, changed());
        } catch (IOException | RuntimeException e) {
            told(Collections.singletonList(new SettingsProblem(SettingsProblem.Kind.FILE, name, 0, "", String.valueOf(e), "", "")));
        }
    }

    // each problem said once in the log; the chat has them from problems()
    private void told(List<SettingsProblem> now) {
        for (SettingsProblem p : now) if (!problems.contains(p)) ModLog.LOGGER.warn("{}", p.text());
        if (now.equals(problems)) return;
        problems = now;
        version++;
    }

    private String changed() {
        StringBuilder b = new StringBuilder();
        for (Setting s : SettingsTable.shown(table)) {
            String v = values.get(s.id);
            if (!s.def.equals(v)) b.append(b.length() == 0 ? ": " : ", ").append(s.id).append(" = ").append(v);
        }
        return b.length() == 0 ? ": all at the default" : b.toString();
    }

    // no file and none could be made: not tried again every second
    private static final Object GONE = new Object();

    // a new file with the values in force
    private void make() {
        version++;
        try {
            Files.createDirectories(file.getParent());
            SettingsFile.write(file, SettingsText.write(table, values, head).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            stamp = stampOf(file);
            told(Collections.emptyList());
        } catch (IOException | RuntimeException e) {
            stamp = GONE;
            told(Collections.singletonList(new SettingsProblem(SettingsProblem.Kind.FILE, name, 0, "", String.valueOf(e), "", "")));
        }
    }

    // settings the file does not name (it is an older mod's, or its owner took them out): put in with their defaults. Only
    // when the game starts: later the file may be read half saved
    private void complete() {
        for (String id : missing) {
            Setting s = SettingsTable.find(table, id);
            if (s != null) try {
                put(s, s.def);
            } catch (IOException | RuntimeException e) {
                ModLog.LOGGER.warn("Could not add {} to {}", id, name, e);
                break;
            }
        }
        missing = Collections.emptyList();
    }

    private void put(Setting s, String value) throws IOException {
        SettingsText.Text t = SettingsText.Text.of(Files.readAllBytes(file));
        SettingsFile.write(file, new SettingsText.Text(SettingsText.with(t.text(), s, value), t.letters()).bytes());
        stamp = stampOf(file);
    }

    // two writes in one millisecond differ in length, mostly; a write of ours is known anyway
    private static Object stampOf(Path f) throws IOException {
        return Files.getLastModifiedTime(f).toMillis() + ":" + Files.size(f);
    }

    // ---- what counts

    /** changes with every change of what counts or of the problems */
    public synchronized int version() {
        return version;
    }

    /** the setting's value now, as the file spells it */
    public synchronized String get(Setting s) {
        return values.getOrDefault(s.id, s.def);
    }

    /** what the values in force set of the mod's own keys */
    public synchronized Map<String, String> keys() {
        Map<String, String> out = new LinkedHashMap<>();
        for (Setting s : SettingsTable.shown(table)) out.putAll(s.keys(get(s)));
        return out;
    }

    /** every setting's value by its name */
    public synchronized Map<String, String> values() {
        return new LinkedHashMap<>(values);
    }

    /**
     * The setting's value from now on, in the file too. A value it does not have is refused; when the file is not
     * written, the value counts till the game ends all the same, and the failure is the asker's to tell.
     */
    public synchronized void set(Setting s, String value) throws IOException {
        String v = s.parse(value);
        if (v == null) throw new IllegalArgumentException(s.id + " = " + value + ": expected " + s.expected());
        poll();
        if (!v.equals(values.put(s.id, v))) version++;
        if (file == null) return;
        if (!Files.exists(file)) make();
        else put(s, v);
        // the line that did not fit is gone
        List<SettingsProblem> left = new ArrayList<>(problems);
        if (left.removeIf(p -> p.key().equals(s.id))) told(left);
    }

    /** what is wrong in the file now, and what an old file had that does not count any more */
    public synchronized List<SettingsProblem> problems() {
        List<SettingsProblem> out = new ArrayList<>(carried);
        out.addAll(problems);
        return out;
    }

    public List<Setting> table() {
        return table;
    }
}
