package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

// A settings file's write that breaks off (a full disk, the game gone) leaves the old file as it was, and nothing beside it.
class SettingsFileTest {
    @TempDir
    Path dir;
    final BrokenDisk disk = new BrokenDisk();

    static Field field(Class<?> c, String name) throws ReflectiveOperationException {
        Field f = c.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    @AfterEach
    void asItWas() throws Exception {
        for (Class<?> c : new Class<?>[] {Config.class, Grips.class, RecoilPresets.class}) {
            field(c, "file").set(null, null);
            field(c, "stamp").setLong(null, Long.MIN_VALUE);
        }
        ((Map<?, ?>) field(Grips.class, "USER").get(null)).clear();
    }

    interface Write {
        void run() throws Exception;
    }

    // the write works on a whole disk, then breaks off after some bytes of it: the file is what it was before that
    void breaksOff(Path real, int bytes, Write write) throws Exception {
        write.run();
        String before = Files.readString(real);
        assertTrue(before.length() > bytes, "the test breaks the write off in the middle");
        disk.left = bytes;
        try {
            write.run();
        } catch (IOException e) {
            // told to the asker, or to the log
        }
        disk.left = Long.MAX_VALUE;
        assertEquals(before, Files.readString(real), real.getFileName() + " broken off after " + bytes);
        try (var in = Files.list(dir)) {
            assertEquals(List.of(real.getFileName().toString()), in.map(p -> p.getFileName().toString()).toList());
        }
        // and the next write goes through (the comments tell its time)
        write.run();
        assertEquals(values(before), values(Files.readString(real)));
    }

    static List<String> values(String text) {
        return text.lines().filter(l -> !l.startsWith("#")).toList();
    }

    @Test
    void theSettings() throws Exception {
        Path real = dir.resolve("ntm-gunfeel.properties");
        field(Config.class, "file").set(null, disk.on(real));
        for (int bytes : new int[] {0, 100, 9000, 17000}) breaksOff(real, bytes, () -> Config.setInFile("hitVolume", "0.25"));
        assertTrue(Files.readString(real).contains("hitVolume=0.25"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void theGunsOwnSettings() throws Exception {
        Path real = dir.resolve("ntm-gunfeel-guns.properties");
        field(Grips.class, "file").set(null, disk.on(real));
        ((Map<String, String>) field(Grips.class, "USER").get(null)).put("hbm:gun_maresleg.armRollLeft", "-55");
        Method save = Grips.class.getDeclaredMethod("save");
        save.setAccessible(true);
        for (int bytes : new int[] {0, 300}) breaksOff(real, bytes, () -> save.invoke(null));
        assertTrue(Files.readString(real).contains("hbm\\:gun_maresleg.armRollLeft = -55"));
    }

    @Test
    void theRecoilPresets() throws Exception {
        Path real = dir.resolve("ntm-gunfeel-recoil.properties");
        field(RecoilPresets.class, "file").set(null, disk.on(real));
        field(RecoilPresets.class, "nextCheck").setLong(null, 0);
        Spring kick = Spring.parse("1.5,0.05,0.2,0.1,0,3");
        assertNotNull(kick);
        for (int bytes : new int[] {0, 100}) breaksOff(real, bytes, () -> RecoilPresets.save("mine", Map.of("kickPitch", kick)));
        assertTrue(Files.readString(real).contains("mine.kickPitch = "));
        field(RecoilPresets.class, "nextCheck").setLong(null, 0);
    }

    // settings kept elsewhere and linked to: written there, the link stays
    @Test
    void aLinkStaysALink() throws Exception {
        Path real = Files.writeString(Files.createDirectory(dir.resolve("kept")).resolve("mine.properties"), "old");
        Path link = Files.createSymbolicLink(dir.resolve("ntm-gunfeel.properties"), real);
        SettingsFile.write(link, w -> w.write("new"));
        assertTrue(Files.isSymbolicLink(link));
        assertEquals("new", Files.readString(real));
    }

    // the warning's own file is the version's (its folder is the loader's): it is written the same way
    @Test
    void everySettingsWriterGoesThroughIt() throws Exception {
        for (String source : new String[] {"core/src/main/java/acup/gunfeel/Config.java", "core/src/main/java/acup/gunfeel/Grips.java",
                "core/src/main/java/acup/gunfeel/RecoilPresets.java", "src/main/java/acup/gunfeel/compat/CompatClient.java"}) {
            String text = Files.readString(Path.of(source));
            assertTrue(text.contains("SettingsFile.write("), source);
            assertFalse(text.contains("Files.newBufferedWriter("), source);
        }
    }
}
