package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

// Config.layered fills its map with forEach, not putAll (snapshot()'s properties sort their entrySet on every call):
// the same properties as the copy before, on built-in sets sorted as snapshot() makes them, globals with and without
// the preset keys, at their built-in value or not, and every quality
class ConfigLayeredSameTest {
    // Config.layered before
    static Properties old(Properties builtin, Properties global) {
        Properties p = new Properties();
        p.putAll(builtin);
        p.putAll(global);
        Map<String, String> preset = Config.PRESETS.get(p.getProperty("quality", "high").trim().toLowerCase(Locale.ROOT));
        if (preset != null) {
            preset.forEach((k, v) -> {
                String mine = global.getProperty(k);
                if (mine == null || same(mine, builtin.getProperty(k))) p.setProperty(k, v);
            });
        }
        return p;
    }

    private static boolean same(String a, String b) {
        if (b == null) return false;
        try {
            return Float.parseFloat(a.trim()) == Float.parseFloat(b.trim());
        } catch (NumberFormatException e) {
            return a.trim().equals(b.trim());
        }
    }

    private static Properties sorted() {
        return new Properties() {
            @Override
            public synchronized Set<Map.Entry<Object, Object>> entrySet() {
                Set<Map.Entry<Object, Object>> s = new LinkedHashSet<>();
                super.entrySet().stream().sorted(Comparator.comparing(e -> e.getKey().toString())).forEach(s::add);
                return s;
            }
        };
    }

    @Test
    void sameAsBefore() {
        var r = new Random(26_11_26);
        List<String> keys = new ArrayList<>(List.of("holeMax", "holeMaxMachines", "holeLife", "particleScale", "quality", "enabled"));
        for (int i = 0; i < 40; i++) keys.add("k" + i);
        String[] qualities = {"low", "medium", " High ", "realism", "ultra", ""};
        String[] values = {"1", "1.0", " 500 ", "500", "0.25", "x", "true", "30"};
        int changed = 0;
        for (int round = 0; round < 3000; round++) {
            Properties builtin = sorted(), global = round % 2 == 0 ? sorted() : new Properties();
            for (String k : keys) {
                if (r.nextInt(3) > 0) builtin.setProperty(k, k.equals("quality") ? qualities[r.nextInt(qualities.length)] : values[r.nextInt(values.length)]);
                if (r.nextInt(3) == 0)
                    global.setProperty(k, k.equals("quality") ? qualities[r.nextInt(qualities.length)]
                            : r.nextBoolean() && builtin.getProperty(k) != null ? builtin.getProperty(k) : values[r.nextInt(values.length)]);
            }
            Properties before = old(builtin, global), now = Config.layered(builtin, global);
            assertEquals(before, now, "round " + round);
            if (!before.equals(builtin)) changed++;
        }
        // the presets did take over and the globals did count, in most rounds
        assertTrue(changed > 2500, "rounds where layering changed something: " + changed);
    }
}
