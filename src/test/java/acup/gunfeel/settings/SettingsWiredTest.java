package acup.gunfeel.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * Both versions go by the settings. One that did not start them would go by the older files without a word: a player's
 * file would move the hands again, and the screen would change nothing.
 */
class SettingsWiredTest {
    private static final List<Path> MODS = List.of(Path.of("src/main/java/acup/gunfeel/GunFeelMod.java"),
            Path.of("versions/1.21.1-de/src/main/java/acup/gunfeel/GunFeelMod.java"));

    @Test
    void bothVersionsStartThem() throws IOException {
        for (Path p : MODS) {
            String s = Files.readString(p);
            int log = s.indexOf("DebugLog.setup("), start = s.indexOf("settings.SettingsServer.start(!net.neoforged.fml.loading.FMLEnvironment."), first = s.indexOf("Feature.GL54.on()");
            assertTrue(log > 0 && start > log && start < first, p + ": started right after the log");
            for (String part : new String[] {"settings.client.SettingsClient.init(container)", "settings.SettingsServer.tick(", "settings.SettingsServer.join(sp)",
                    "settings.SettingsServer.started()", "playToServer(acup.gunfeel.settings.SettingChangePayload.TYPE"}) assertTrue(s.contains(part), p + " lacks " + part);
        }
    }

    // FireTuneFile is the fire's own; it asks before it reads
    @Test
    void theFiresSlidersAreADevelopers() throws IOException {
        String s = Files.readString(Path.of("src/main/java/acup/gunfeel/fire/FireTuneFile.java"));
        int load = s.indexOf("static void load() {"), asks = s.indexOf("if (!GameSettings.oldFiles()) return;", load), reads = s.indexOf("Files.readAllLines(", load);
        assertTrue(load > 0 && asks > load && asks < reads);
    }

    // the older files are read where GameSettings says whether they count, and nowhere past it
    @Test
    void nothingElseReadsTheOlderFiles() throws IOException {
        List<String> found = new ArrayList<>();
        for (Path dir : List.of(Path.of("core/src/main/java"), Path.of("src/main/java"), Path.of("versions/1.21.1-de/src/main/java"))) try (Stream<Path> files = Files.walk(dir)) {
            for (Path p : files.filter(f -> f.toString().endsWith(".java")).sorted().toList()) {
                String s = Files.readString(p);
                boolean reads = s.contains("Config.FILE") || s.contains("ReaimTimes.FILE") || s.contains("RecoilPresets.FILE")
                        || java.util.regex.Pattern.compile("\"ntm-gunfeel(-server|-guns|-recoil)?\\.properties\"").matcher(s).find();
                if (reads) found.add(p.getFileName().toString());
            }
        }
        assertEquals(List.of("Config.java", "Grips.java", "ReaimTimes.java", "RecoilPresets.java", "ServerSettingsPack.java", "GameSettings.java", "NtmRenderFixes.java"), found);
    }
}
