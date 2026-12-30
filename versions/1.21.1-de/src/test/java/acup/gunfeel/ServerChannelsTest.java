package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

// A payload the client declares and a dedicated server does not: the server turns every client away.
class ServerChannelsTest {
    private static final Path MOD = Path.of(System.getProperty("ntmgunfeel.root"), "versions/1.21.1-de/src/main/java/acup/gunfeel/GunFeelMod.java");

    @Test
    void aServerDeclaresWhatTheClientDoes() throws IOException {
        String text = Files.readString(MOD);
        Set<String> client = all(text, "toClient\\(r, done, ([\\w.]+)\\.TYPE"), server = all(text, "done\\.add\\(([\\w.]+)\\.TYPE\\)\\) r\\.playToClient");
        assertFalse(client.isEmpty());
        assertEquals(client, server);
    }

    private static Set<String> all(String text, String pattern) {
        Set<String> out = new TreeSet<>();
        Matcher m = Pattern.compile(pattern).matcher(text);
        while (m.find()) out.add(m.group(1));
        return out;
    }
}
