package acup.gunfeel.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import acup.gunfeel.Config;
import acup.gunfeel.Quality;
import acup.gunfeel.ReaimTimes;

/** The new files: made, read, a slip in them told and costing only itself, a value changed in the game kept in them. */
class SettingsStoreTest {
    @TempDir
    Path config;
    private Path player, server;
    private long clock = 1_000_000_000_000L;

    @BeforeEach
    void files() {
        player = config.resolve("ntmgunfeel/player.properties");
        server = config.resolve("ntmgunfeel/server.properties");
    }

    @AfterEach
    void asItWas() {
        SettingsGame.end();
    }

    private void write(Path f, byte[] text) throws IOException {
        Files.createDirectories(f.getParent());
        Files.write(f, text);
        Files.setLastModifiedTime(f, FileTime.fromMillis(clock += 5000));
    }

    private void write(Path f, String text) throws IOException {
        write(f, text.getBytes(StandardCharsets.UTF_8));
    }

    private static Setting row(List<Setting> table, String id) {
        return java.util.Objects.requireNonNull(SettingsTable.find(table, id), id);
    }

    private static String get(String id) {
        Setting s = SettingsTable.find(SettingsTable.PLAYER, id);
        return s != null ? GameSettings.PLAYER.get(s) : GameSettings.SERVER.get(row(SettingsTable.SERVER, id));
    }

    @Test
    void theNewFileNamesEverySetting() throws Exception {
        SettingsGame.start(config, false);
        for (var f : Map.of(player, SettingsTable.PLAYER, server, SettingsTable.SERVER).entrySet()) {
            String text = Files.readString(f.getKey());
            for (Setting s : SettingsTable.shown(f.getValue())) assertTrue(text.contains("\n" + s.id + " = " + s.def + "\n"), s.id + " in\n" + text);
            assertTrue(text.chars().allMatch(c -> c < 128), "letters any editor shows");
            for (String line : text.split("\n")) assertTrue(line.length() <= 125, line);
            var r = SettingsText.read("x", text, f.getValue());
            assertEquals(List.of(), r.problems());
            assertEquals(List.of(), r.missing());
        }
    }

    // the message says the file, the line, the setting, what stands there, what may, and what counts
    @Test
    void aSlipIsToldAndCostsOnlyItself() throws Exception {
        write(server, "prone = offf\nbulletSpeed = 9\nsupression = off\nshockShells = no\nhello\nsmoke = 0\n");
        SettingsGame.start(config, false);
        List<String> told = GameSettings.SERVER.problems().stream().map(SettingsProblem::text).toList();
        assertEquals(List.of(
                "config/ntmgunfeel/server.properties, line 1, prone: \"offf\" does not fit. Expected: on or off. The default counts: on.",
                "config/ntmgunfeel/server.properties, line 2, bulletSpeed: \"9\" does not fit. Expected: 0.5 to 3. The default counts: 1.6.",
                "config/ntmgunfeel/server.properties, line 3: there is no setting supression. Did you mean suppression?",
                "config/ntmgunfeel/server.properties, line 5: \"hello\" is not a setting. Expected: name = value."), told);
        assertEquals("on", get("prone"));
        assertEquals("1.6", get("bulletSpeed"));
        assertEquals("on", get("suppression"));
        assertEquals("off", get("shockShells"));
        assertEquals("off", get("smoke"));
        assertFalse(ReaimTimes.flag("shock", true));
        // what the owner wrote stays where it was, slips and all
        assertTrue(Files.readString(server).startsWith("prone = offf\nbulletSpeed = 9\nsupression = off\nshockShells = no\nhello\nsmoke = 0\n"));
        // put right in the game, it is told no more
        GameSettings.SERVER.set(row(SettingsTable.SERVER, "prone"), "off");
        assertEquals(3, GameSettings.SERVER.problems().size());
        SettingsGame.look();
        assertEquals("off", get("prone"));
        assertTrue(Files.readString(server).startsWith("prone = off\nbulletSpeed = 9\n"));
    }

    @Test
    void readAgainWhileTheGameRuns() throws Exception {
        SettingsGame.start(config, false);
        assertTrue(Config.tracers);
        write(player, "tracers = no\n");
        write(server, "bulletSpeed = 2\n");
        SettingsGame.look();
        assertFalse(Config.tracers);
        assertEquals(2F, ReaimTimes.number("bulletSpeed", 0F));
        write(player, "tracers = yes\n");
        SettingsGame.look();
        assertTrue(Config.tracers);
        Files.delete(player);
        SettingsGame.look();
        assertTrue(Files.exists(player), "made again");
    }

    @Test
    void aChangeInTheGameKeepsTheOwnersFile() throws Exception {
        byte[] cp1251 = "# мой файл\r\ntracers=yes   # мои\r\nARMS : 1\r\n".getBytes(Charset.forName("windows-1251"));
        write(player, cp1251);
        SettingsGame.start(config, false);
        GameSettings.PLAYER.set(row(SettingsTable.PLAYER, "tracers"), "off");
        GameSettings.PLAYER.set(row(SettingsTable.PLAYER, "arms"), "no");
        byte[] now = Files.readAllBytes(player);
        String text = new String(now, Charset.forName("windows-1251"));
        assertTrue(text.startsWith("# мой файл\r\ntracers = off # мои\r\narms = off\r\n"), text);
        assertFalse(text.replace("\r\n", "").contains("\n"), "its line ends");
        SettingsGame.start(config, false);
        assertEquals("off", get("tracers"));
        assertEquals("off", get("arms"));
        assertThrows(IllegalArgumentException.class, () -> GameSettings.PLAYER.set(row(SettingsTable.PLAYER, "arms"), "maybe"));
        assertEquals("off", get("arms"));
    }

    // what the commands and the quality's slider write goes into the new file; what is no setting any more ends with the game
    @Test
    void theCommandsKeys() throws Exception {
        SettingsGame.start(config, false);
        Quality.choose(Quality.LOW);
        Config.setInFile("hitVolume", "3.5");
        Config.setInFile("aiVoiceVolume", "0.5");
        Config.setInFile("botRunGait", "arms");
        SettingsGame.look();
        assertEquals("low", get("quality"));
        assertEquals(Quality.LOW, Quality.current());
        assertEquals(3.5F, Config.hitVolume);
        assertEquals(0.5F, Config.aiVoiceVolume);
        assertEquals("arms", SettingsGame.player(null).get("botRunGait"));
        assertThrows(IOException.class, () -> Config.setInFile("hitVolume", "9"));
        assertFalse(Files.exists(config.resolve("ntm-gunfeel.properties")));
        SettingsGame.start(config, false);
        SettingsGame.look();
        assertEquals(Quality.LOW, Quality.current());
        assertEquals("vanilla", SettingsGame.player(null).get("botRunGait"));
        Quality.choose(Quality.HIGH);
    }

    // in a developer's game a command's key goes where the older file has it on top
    @Test
    void aDevelopersOlderFileIsOnTop() throws Exception {
        write(config.resolve("ntm-gunfeel.properties"), "hitVolume=1\ntracers=true\n");
        SettingsGame.start(config, true);
        assertEquals(1F, Config.hitVolume);
        Config.setInFile("hitVolume", "4");
        Config.setInFile("botRunGait", "arms");
        SettingsGame.look();
        assertEquals(4F, Config.hitVolume);
        assertEquals("arms", SettingsGame.player(null).get("botRunGait"));
        assertEquals("2", get("hitVolume"));
        // at the mod's own value it does not hide the new file's
        GameSettings.PLAYER.set(row(SettingsTable.PLAYER, "tracers"), "off");
        SettingsGame.look();
        assertFalse(Config.tracers);
    }

    // the players of a server get its settings: the values its code reads, and those its owner chose, for their screen
    @Test
    void sentToThePlayers() throws Exception {
        write(server, "prone = off\nspread = 0.5\n");
        SettingsGame.start(config, false);
        Map<String, String> sent = ReaimTimes.values();
        assertEquals("false", sent.get("prone"));
        assertEquals("0.5", sent.get("spreadScale"));
        assertEquals("off", sent.get(ReaimTimes.SETTING + "prone"));
        for (Setting s : SettingsTable.shown(SettingsTable.SERVER)) assertEquals(get(s.id), sent.get(ReaimTimes.SETTING + s.id), s.id);
        // what is sent is looked at again when this changes (ServerSettingsPack)
        int before = GameSettings.SERVER.version();
        GameSettings.SERVER.poll();
        assertEquals(before, GameSettings.SERVER.version());
        GameSettings.SERVER.set(row(SettingsTable.SERVER, "prone"), "on");
        assertNotEquals(before, GameSettings.SERVER.version());
        assertEquals("on", ReaimTimes.values().get(ReaimTimes.SETTING + "prone"), "at once, not in a second");
    }
}
