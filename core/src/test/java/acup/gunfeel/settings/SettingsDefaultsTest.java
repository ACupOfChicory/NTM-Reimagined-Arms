package acup.gunfeel.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** With the settings as they come, the mod is the one without any: the same numbers on both sides, whatever is in hand. */
class SettingsDefaultsTest {
    @TempDir
    Path config;

    @AfterEach
    void asItWas() {
        SettingsGame.end();
    }

    /** every key the mod's code asks the server's settings for, and every key of the jar's file */
    static TreeSet<String> serverKeys() throws Exception {
        TreeSet<String> keys = new TreeSet<>(SettingsGame.jar("ntmgunfeel-server.properties").stringPropertyNames());
        Pattern read = Pattern.compile("(?:ReaimTimes|settings)\\.(?:flag|number|text)\\(\"([\\w.]+)\"|KEY\\w* = \"([\\w.]+)\"|key\\(gun, \"(\\w+)\"");
        for (Path dir : List.of(Path.of("core/src/main/java"), Path.of("src/main/java"))) try (Stream<Path> files = Files.walk(dir)) {
            for (Path f : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                Matcher m = read.matcher(Files.readString(f));
                while (m.find()) for (int i = 1; i <= 3; i++) if (m.group(i) != null) keys.add(m.group(i));
            }
        }
        for (Setting s : SettingsTable.SERVER) for (String v : s.kind == Setting.Kind.NUMBER ? List.of(s.at(0)) : s.values) keys.addAll(s.keys(v).keySet());
        return keys;
    }

    @Test
    void everyNumberIsTheModsOwn() throws Exception {
        SettingsGame.end();
        TreeSet<String> keys = serverKeys();
        assertTrue(keys.size() > 200, keys.size() + " keys");
        var player = SettingsGame.players();
        Map<String, String> server = SettingsGame.server(keys);
        assertTrue(player.size() > 50, player.size() + " guns");

        for (boolean dev : new boolean[] {false, true}) for (int round = 0; round < 2; round++) {
            // the files made, and then read
            SettingsGame.start(config.resolve(dev ? "dev" : "game"), dev);
            var now = SettingsGame.players();
            for (String gun : player.keySet()) assertEquals(List.of(), SettingsGame.diff(player.get(gun), now.get(gun)), gun);
            // the tilt from hits is on by the settings themselves, whatever the jar's file says of it
            Map<String, String> tilt = new java.util.TreeMap<>(server);
            tilt.put("gunHitTilt", "true 1.0");
            assertEquals(List.of(), SettingsGame.diff(tilt, SettingsGame.server(keys)));
            assertEquals(List.of(), GameSettings.PLAYER.problems());
            assertEquals(List.of(), GameSettings.SERVER.problems());
        }
    }
}
