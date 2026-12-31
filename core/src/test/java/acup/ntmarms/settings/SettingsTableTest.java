package acup.ntmarms.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import acup.ntmarms.ReaimTimes;

/** The rows: each named once, each value understood, each value but the default changing what the mod does. */
class SettingsTableTest {
    @TempDir
    Path config;

    @AfterEach
    void asItWas() {
        SettingsGame.end();
    }

    static List<Setting> all() {
        List<Setting> out = new ArrayList<>(SettingsTable.PLAYER);
        out.addAll(SettingsTable.SERVER);
        return out;
    }

    static List<String> values(Setting s) {
        if (s.kind != Setting.Kind.NUMBER) return s.values;
        List<String> out = new ArrayList<>();
        for (int i = 0; i <= s.steps(); i++) out.add(s.at(i));
        return out;
    }

    @Test
    void namedOnce() {
        Set<String> ids = new HashSet<>(), names = new HashSet<>();
        for (Setting s : all()) {
            assertTrue(ids.add(s.id.toLowerCase(java.util.Locale.ROOT)), s.id + " twice");
            assertTrue(names.add(s.name), s.name + " twice");
            assertTrue(s.id.matches("[a-z][A-Za-z]+"), s.id);
            assertTrue(s.about.endsWith("."), s.id + ": " + s.about);
            assertFalse(s.about.contains("#"), s.id);
        }
    }

    @Test
    void whatIsAcceptedIsWhatIsWritten() {
        for (Setting s : all()) {
            assertEquals(s.def, s.parse(s.def), s.id);
            for (String v : values(s)) {
                assertEquals(v, s.parse(v), s.id);
                assertEquals(v, s.parse(" " + v.toUpperCase(java.util.Locale.ROOT) + " "), s.id);
                assertEquals(v, s.at(s.place(v)), s.id + ": its place on a slider");
            }
            for (String bad : new String[] {"", "onn", "0,8", "NaN", "1f", "-1", "9999", "true false", "Infinity"}) assertNull(s.parse(bad), s.id + " = " + bad);
        }
    }

    @Test
    void yesAndNoAreOneThingEverywhere() {
        for (Setting s : all()) {
            if (s.kind != Setting.Kind.SWITCH) continue;
            for (String yes : new String[] {"on", "true", "yes", "1", "On", "TRUE"}) assertEquals("on", s.parse(yes), s.id);
            for (String no : new String[] {"off", "false", "no", "0", "Off", "NO"}) assertEquals("off", s.parse(no), s.id);
        }
    }

    // a key a row sets is one the mod's code asks for: a slip in its name would switch nothing
    @Test
    void everyKeyIsRead() throws Exception {
        StringBuilder code = new StringBuilder();
        for (Path dir : List.of(Path.of("core/src/main/java"), Path.of("src/main/java"), Path.of("versions/1.21.1-de/src/main/java"))) try (Stream<Path> files = Files.walk(dir)) {
            for (Path f : files.filter(p -> p.toString().endsWith(".java") && !p.toString().contains("settings")).toList()) code.append(Files.readString(f));
        }
        for (Setting s : all()) if (s.ready) for (String v : values(s)) for (String k : s.keys(v).keySet())
            assertTrue(code.indexOf("\"" + k + "\"") >= 0, s.id + " sets " + k + ", which nothing reads");
    }

    // each value but the default makes one side's numbers others, and only this setting's; back at the default they are
    // the mod's own again
    @Test
    void everyValueChangesWhatItSays() throws Exception {
        SettingsGame.start(config, false);
        TreeSet<String> keys = SettingsDefaultsTest.serverKeys();
        Map<String, String> before = numbers(keys);
        for (Setting s : all()) {
            if (!s.ready) continue;
            SettingsStore store = SettingsTable.PLAYER.contains(s) ? GameSettings.PLAYER : GameSettings.SERVER;
            Set<String> seen = new HashSet<>();
            for (String v : values(s)) {
                store.set(s, v);
                SettingsGame.look();
                List<String> d = SettingsGame.diff(before, numbers(keys));
                assertEquals(v.equals(s.def), d.isEmpty(), s.id + " = " + v + " changes " + d);
                assertTrue(seen.add(d.toString()), s.id + " = " + v + " is as another value of it: " + d);
            }
            store.set(s, s.def);
            SettingsGame.look();
            assertEquals(List.of(), SettingsGame.diff(before, numbers(keys)), s.id + " back at its default");
        }
    }

    private static Map<String, String> numbers(TreeSet<String> keys) {
        Map<String, String> out = new TreeMap<>(SettingsGame.player("hbm:gun_maresleg"));
        SettingsGame.server(keys).forEach((k, v) -> out.put("server " + k, v));
        return out;
    }

    // on unless the server says otherwise in so many words: a slip leaves it on
    @Test
    void theAntiCheatIsOn() throws Exception {
        Setting s = SettingsTable.find(SettingsTable.SERVER, "anticheat");
        assertEquals("on", s.def);
        assertEquals(Map.of(), s.keys("on"));
        assertEquals(Map.of("anticheat", "false"), s.keys("off"));
        for (String word : new String[] {"off", "false", " Off ", "no", "0"}) assertEquals("off", s.parse(word), word);
        for (String word : new String[] {"of", "", "watch"}) assertNull(s.parse(word), word);
        Files.createDirectories(config.resolve(GameSettings.DIR));
        for (String[] line : new String[][] {{"", "on"}, {"anticheat = of", "on"}, {"anticheat = no", "off"}}) {
            Files.writeString(config.resolve(GameSettings.DIR).resolve("server.properties"), line[0] + "\n");
            SettingsGame.start(config, false);
            assertEquals(line[1], GameSettings.SERVER.get(s), line[0]);
            assertEquals(line[1].equals("on"), ReaimTimes.flag("anticheat", true), line[0]);
            SettingsGame.end();
        }
    }

    // for those who make modpacks: in the file, carried over from the old one, and not on the screen
    @Test
    void theBotsOfModpacksAreTheFilesOwn() throws Exception {
        List<String> own = new ArrayList<>();
        for (Setting s : all()) if (!s.screen) own.add(s.id);
        assertEquals(List.of("aiRaidBots", "aiRaidBotsPlayer"), own);
        for (Setting s : SettingsTable.onScreen(SettingsTable.SERVER)) assertFalse(own.contains(s.id));
        Files.writeString(config.resolve(ReaimTimes.FILE), "aiRaidBots = 100\naiRaidBotsPlayer = 24\n");
        SettingsGame.start(config, false);
        assertEquals(100F, ReaimTimes.number("aiRaidBots", 0F));
        assertEquals(24F, ReaimTimes.number("aiRaidBotsPlayer", 0F));
        String file = Files.readString(config.resolve(GameSettings.DIR).resolve("server.properties"));
        assertTrue(file.contains("\naiRaidBots = 100\n") && file.contains("\naiRaidBotsPlayer = 24\n"), file);
    }

    // smoke, gas and fire cannot be taken off one's own screen
    @Test
    void noSettingOfThePlayersHidesWhatOthersSee() throws Exception {
        SettingsGame.start(config, false);
        Map<String, String> before = SettingsGame.player(null);
        for (Setting s : SettingsTable.PLAYER) {
            for (String v : values(s)) {
                GameSettings.PLAYER.set(s, v);
                SettingsGame.look();
                Map<String, String> now = SettingsGame.player(null);
                for (String k : new String[] {"smokeMaxClouds", "smokeDistance", "smokeWidth"}) assertEquals(before.get(k), now.get(k), s.id + " = " + v);
                assertNotEquals("off", now.get("smokeQuality"), s.id + " = " + v);
            }
            GameSettings.PLAYER.set(s, s.def);
        }
    }
}
