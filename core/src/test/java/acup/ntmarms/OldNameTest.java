package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import acup.ntmarms.ai.pack.PackFiles;

class OldNameTest {
    @TempDir
    Path dir;

    private Path write(String at, String text) throws IOException {
        Path p = dir.resolve(at);
        Files.createDirectories(p.getParent());
        return Files.write(p, text.getBytes(StandardCharsets.UTF_8));
    }

    private String read(String at) throws IOException {
        return new String(Files.readAllBytes(dir.resolve(at)), StandardCharsets.UTF_8);
    }

    @Test
    void savedNames() {
        assertEquals("ntmarms_ammolock", OldName.name("gunfeel_ammolock"));
        assertEquals("ntmarms_row", OldName.name("ntmgunfeel_row"));
        assertEquals("ntmarms:gas", OldName.name("ntmgunfeel:gas"));
        assertEquals("ntmarms-server.properties", OldName.name("ntm-gunfeel-server.properties"));
        assertEquals("hbm:gun_maresleg", OldName.name("hbm:gun_maresleg"));
        assertEquals("[ntmarms:gun_gl54, #ntmarms:x]", OldName.text("[ntmgunfeel:gun_gl54, #ntmgunfeel:x]"));
        assertEquals("my ntmgunfeel notes", OldName.text("my ntmgunfeel notes"));
    }

    @Test
    void theConfigFolder() throws IOException {
        write("ntmgunfeel/player.properties", "quality = low");
        write("ntmgunfeel/old/2026-12-01/ntm-gunfeel.properties", "a = 1");
        write("ntmgunfeel/pack/data/mine/ntmgunfeel/bot_group/a.json", "{\"mob\": \"ntmgunfeel:x\"}");
        write("ntm-gunfeel-bullets.txt", "rules");
        write("other.toml", "ntmgunfeel");
        OldName.files(dir);
        assertEquals("quality = low", read("ntmarms/player.properties"));
        assertEquals("a = 1", read("ntmarms/old/2026-12-01/ntmarms.properties"));
        assertEquals("rules", read("ntmarms-bullets.txt"));
        assertEquals("ntmgunfeel", read("other.toml"));
        assertTrue(Files.isRegularFile(dir.resolve("ntmarms/pack/data/mine/ntmarms/bot_group/a.json")));
        assertFalse(Files.exists(dir.resolve("ntmgunfeel")));
        assertFalse(Files.exists(dir.resolve("ntm-gunfeel-bullets.txt")));
        // a second start finds nothing to do
        OldName.files(dir);
        assertEquals("quality = low", read("ntmarms/player.properties"));
    }

    @Test
    void whatIsThereAlreadyStays() throws IOException {
        write("ntmgunfeel/player.properties", "old");
        write("ntmgunfeel/server.properties", "old");
        write("ntmarms/player.properties", "new");
        OldName.files(dir);
        assertEquals("new", read("ntmarms/player.properties"));
        assertEquals("old", read("ntmarms/server.properties"));
        assertEquals("old", read("ntmgunfeel/player.properties"));
    }

    @Test
    void theChosenKeys() throws IOException {
        Path options = write("options.txt", "fov:0.5\nkey_key.ntmgunfeel.ammo:key.keyboard.g\nkey_key.jump:key.keyboard.space\n");
        OldName.keys(options);
        assertEquals("fov:0.5\nkey_key.ntmarms.ammo:key.keyboard.g\nkey_key.jump:key.keyboard.space\n", read("options.txt"));
        OldName.keys(dir.resolve("none.txt"));
    }

    @Test
    void anAuthorsOldFolder() throws IOException {
        write(PackFiles.FOLDER + "/data/mine/" + OldName.MOD + "/bot_group/a.json", "{\"is\": \"ntmgunfeel:b\"}");
        PackFiles files = new PackFiles();
        files.readFolder(dir);
        assertFalse(files.isEmpty());
    }
}
