package acup.gunfeel.guard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.Properties;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import acup.gunfeel.ReaimTimes;

class GuardSettingsTest {
    @AfterEach
    void done() {
        GuardSettings.fix(null);
    }

    private static GuardSettings of(String text) throws Exception {
        Properties p = new Properties();
        p.load(new StringReader(text));
        return GuardSettings.of(p);
    }

    @Test
    void aSlipInTheFileGuardsAllTheSame() throws Exception {
        assertEquals(GuardSettings.DEFAULTS, of(""));
        var d = GuardSettings.DEFAULTS;
        assertEquals(new GuardSettings(GuardSettings.Mode.ON, d.pathMargin(), d.targetMargin(), d.headMargin(), d.maxRewindMs()), of("guard = onn\npathMargin = a lot"));
        assertEquals(GuardSettings.Mode.ON, of("guard = on").mode());
        assertEquals(GuardSettings.DEFAULTS, of("pathMargin = NaN"));
        assertEquals(GuardSettings.DEFAULTS, of("pathMargin = -1"));
        assertEquals(new GuardSettings(GuardSettings.Mode.WATCH, 0.5, 1, 0.15, 400), of("guard = Watch \npathMargin = 0.5\ntargetMargin = 1\nmaxRewindMs = 400"));
        assertEquals(GuardSettings.Mode.OFF, of("guard = off").mode());
    }

    @Test
    void theFileIsWrittenWithTheDefaultsAndReadAgain(@TempDir Path dir) throws Exception {
        GuardSettings.fix(null);
        Path file = dir.resolve("config").resolve(GuardSettings.FILE);
        assertEquals(GuardSettings.DEFAULTS, GuardSettings.poll(file, GuardSettings.DEFAULTS));
        String text = Files.readString(file);
        assertEquals(GuardSettings.DEFAULTS, of(text), "the file as written says the defaults");
        Files.writeString(file, text.replace("guard = off", "guard = watch"));
        Files.setLastModifiedTime(file, FileTime.fromMillis(1_000_000));
        assertEquals(GuardSettings.Mode.WATCH, GuardSettings.poll(file, GuardSettings.DEFAULTS).mode());
    }

    // the players are sent all of ReaimTimes' file
    @Test
    void thePlayersAreNotToldTheMargins() {
        assertNotEquals(ReaimTimes.FILE, GuardSettings.FILE);
        assertFalse(ReaimTimes.values().containsKey("guard") || ReaimTimes.values().containsKey("pathMargin")
                || ReaimTimes.values().containsKey("targetMargin") || ReaimTimes.values().containsKey("maxRewindMs"));
    }
}
