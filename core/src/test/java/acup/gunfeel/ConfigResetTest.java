package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import java.io.Reader;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

// The settings file deleted while the game runs comes back with the mod's own values, whatever the player had set and
// whichever gun is in hand.
class ConfigResetTest {
    @TempDir
    Path dir;
    Path file;

    static Field field(String name) throws ReflectiveOperationException {
        Field f = Config.class.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    static Properties builtin() throws ReflectiveOperationException {
        return (Properties) field("BUILTIN").get(null);
    }

    // the file read again now, not in a second
    static void poll() throws ReflectiveOperationException {
        field("nextCheck").setLong(null, 0);
        Config.poll();
    }

    static Properties read(Path file) throws Exception {
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(file)) {
            p.load(r);
        }
        return p;
    }

    @BeforeEach
    void ownFile() throws Exception {
        file = dir.resolve("ntm-gunfeel.properties");
        field("file").set(null, file);
        field("stamp").setLong(null, Long.MIN_VALUE);
    }

    @AfterEach
    void asItWas() throws Exception {
        field("file").set(null, null);
        field("stamp").setLong(null, Long.MIN_VALUE);
        ((Properties) field("GLOBAL").get(null)).clear();
        field("selected").set(null, "nothing");
        Config.select(null);
    }

    @Test
    void theNewFileHasTheModsOwnValues() throws Exception {
        Files.writeString(file, "quality=low\nhipY=1.3\n");
        poll();
        for (String gun : new String[] {"hbm:gun_autoshotgun", "hbm:gun_henry", "hbm:gun_flamer"}) {
            Config.select(gun);
            assertEquals(100, Config.holeMax, "the player's low quality");
            assertFalse(Grips.overrides(gun).isEmpty(), gun + " has settings of its own");
            Files.delete(file);
            poll();
            assertEquals(builtin(), read(file), "with " + gun + " in hand");
            // and they are in force at once: the gun's own on top of the mod's
            Config.select(gun);
            assertEquals(500, Config.holeMax);
            assertEquals("high", Config.quality);
            // for the next gun: the player's file as before
            Files.writeString(file, "quality=low\nhipY=1.3\n");
            field("stamp").setLong(null, Long.MIN_VALUE);
            poll();
        }
    }

    // no gun in hand, neither before nor after: the changed file is in force all the same
    @Test
    void aChangedFileWithEmptyHands() throws Exception {
        Files.writeString(file, "holeLife=11\n");
        poll();
        Config.select(null);
        assertEquals(11, Config.holeLife);
        Files.writeString(file, "holeLife=12\n");
        field("stamp").setLong(null, Long.MIN_VALUE);
        poll();
        Config.select(null);
        assertEquals(12, Config.holeLife);
    }

    // a command with no file there: the new file is the mod's own but for the key it sets
    @Test
    void aCommandsNewFileToo() throws Exception {
        Files.writeString(file, "hipY=1.3\n");
        poll();
        Config.select("hbm:gun_autoshotgun");
        Files.delete(file);
        Config.setInFile("hitVolume", "0.25");
        Properties want = new Properties();
        builtin().forEach(want::put);
        want.setProperty("hitVolume", "0.25");
        assertEquals(want, read(file));
    }
}
