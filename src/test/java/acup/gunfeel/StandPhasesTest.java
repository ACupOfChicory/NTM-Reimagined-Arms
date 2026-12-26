package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

// ClientSmoke gives each stand a number and calls the frame of the stand whose number it is: two stands of one number
// are both called, and the one nobody started throws
class StandPhasesTest {
    private static final Pattern FRAME = Pattern.compile("if ?\\(phase == (\\d+)\\) ([\\w.]+)\\.(?:frame|event)\\(");

    @Test
    void eachStandHasANumberOfItsOwn() throws IOException {
        Matcher m = FRAME.matcher(Files.readString(Path.of("src/dev/java/acup/gunfeel/ClientSmoke.java")));
        Map<String, String> stands = new HashMap<>();
        while (m.find()) {
            String before = stands.put(m.group(1), m.group(2));
            assertEquals(before == null ? m.group(2) : before, m.group(2), "stands of phase " + m.group(1));
        }
        assertTrue(stands.size() > 30, "found only " + stands);
    }
}
