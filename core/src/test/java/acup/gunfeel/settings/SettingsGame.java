package acup.gunfeel.settings;

import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;
import java.util.TreeSet;

import acup.gunfeel.Config;
import acup.gunfeel.Grips;
import acup.gunfeel.ReaimTimes;
import acup.gunfeel.RecoilPresets;

/** A game of the tests' own: started in a folder, its clocks run out at once, what counts in it as numbers; put back after. */
final class SettingsGame {
    private SettingsGame() {
    }

    static Field field(Class<?> c, String name) {
        try {
            Field f = c.getDeclaredField(name);
            f.setAccessible(true);
            return f;
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static Object get(Class<?> c, String name) {
        try {
            return field(c, name).get(null);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static void set(Class<?> c, String name, Object value) {
        try {
            field(c, name).set(null, value);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /** the game started in this folder, a client and its server in one */
    static void start(Path config, boolean dev) {
        end();
        GameSettings.start(config, dev, true);
        look();
    }

    /** the files looked at now, not in a second */
    static void look() {
        set(Config.class, "nextCheck", 0L);
        set(ReaimTimes.class, "lastPoll", 0L);
        set(RecoilPresets.class, "nextCheck", 0L);
        Config.poll();
        Config.select(null);
        ReaimTimes.number("bulletSpeed", 0F);
    }

    /** as if no game ever ran */
    static void end() {
        GameSettings.stop();
        for (String m : new String[] {"GLOBAL", "OLDER"}) ((Properties) get(Config.class, m)).clear();
        ((Map<?, ?>) get(Config.class, "SESSION")).clear();
        set(Config.class, "settingsRead", -1);
        set(Config.class, "stamp", Long.MIN_VALUE);
        set(Config.class, "nextCheck", 0L);
        set(Config.class, "selected", "nothing");
        ((Map<?, ?>) get(Grips.class, "USER")).clear();
        set(Grips.class, "stamp", Long.MIN_VALUE);
        set(Grips.class, "file", null);
        ((Properties) get(RecoilPresets.class, "MINE")).clear();
        set(RecoilPresets.class, "stamp", Long.MIN_VALUE);
        set(RecoilPresets.class, "file", null);
        for (String m : new String[] {"VALUES", "OLDER", "NUMBERS"}) ((Map<?, ?>) get(ReaimTimes.class, m)).clear();
        set(ReaimTimes.class, "settingsRead", -1);
        set(ReaimTimes.class, "stamp", Long.MIN_VALUE);
        set(ReaimTimes.class, "lastPoll", 0L);
        try {
            var merge = Grips.class.getDeclaredMethod("merge");
            merge.setAccessible(true);
            merge.invoke(null);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
        Config.select(null);
    }

    static Properties jar(String name) {
        Properties p = new Properties();
        try (var in = Config.class.getResourceAsStream("/" + name)) {
            p.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
        return p;
    }

    /** every gun the jar has settings of */
    static List<String> guns() {
        TreeSet<String> out = new TreeSet<>();
        for (String k : jar("ntmgunfeel-guns.properties").stringPropertyNames()) {
            String g = k.substring(0, k.lastIndexOf('.'));
            out.add(g.contains("-") ? g.substring(0, g.indexOf('-')) : g);
        }
        return new ArrayList<>(out);
    }

    /** every number of the player's side with this gun in hand, and how it is held */
    static Map<String, String> player(String gun) {
        Config.select(gun);
        Map<String, String> out = new TreeMap<>();
        for (Field f : Config.class.getFields()) {
            if (!Modifier.isStatic(f.getModifiers()) || Modifier.isFinal(f.getModifiers())) continue;
            try {
                Object v = f.get(null);
                out.put(f.getName(), v instanceof float[] a ? Arrays.toString(a) : String.valueOf(v));
            } catch (IllegalAccessException e) {
                throw new AssertionError(e);
            }
        }
        for (String[] part : new String[][] {RecoilPresets.KICK, RecoilPresets.CAMERA})
            for (String c : part) out.put("recoil " + c, String.valueOf(RecoilPresets.channel(c)));
        if (gun != null) {
            Grips.Grip g = Grips.get(gun);
            out.put("grip", Arrays.toString(g.right()) + Arrays.toString(g.left()) + Arrays.toString(g.rightAt()) + Arrays.toString(g.leftAt()));
        }
        return out;
    }

    static Map<String, Map<String, String>> players() {
        Map<String, Map<String, String>> out = new TreeMap<>();
        out.put("(none)", player(null));
        for (String g : guns()) out.put(g, player(g));
        return out;
    }

    /** every key of the server's side as the code reads it: what is not given is told by two defaults */
    static Map<String, String> server(Iterable<String> keys) {
        Map<String, String> out = new TreeMap<>();
        for (String k : keys) {
            String t = ReaimTimes.text(k, "(none)");
            out.put(k, t + " " + ReaimTimes.number(k, -77F));
        }
        return out;
    }

    /** what differs, "key: a -> b" */
    static List<String> diff(Map<String, String> a, Map<String, String> b) {
        List<String> out = new ArrayList<>();
        TreeSet<String> all = new TreeSet<>(a.keySet());
        all.addAll(b.keySet());
        for (String k : all) if (!java.util.Objects.equals(a.get(k), b.get(k))) out.add(k + ": " + a.get(k) + " -> " + b.get(k));
        return out;
    }
}
