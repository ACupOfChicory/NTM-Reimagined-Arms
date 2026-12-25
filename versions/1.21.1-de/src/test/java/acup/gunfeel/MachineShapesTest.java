package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Test;

// The machines' shapes in this node's jar are taken with its own DE (ShapesStand): ShapePack uses none made with
// another NTM, so with 26.2's file a dedicated server of 1.21.1 met every machine by NTM's boxes, and nothing said so.
class MachineShapesTest {
    private static byte[] file() throws IOException {
        try (InputStream in = ShapePack.class.getResourceAsStream("/" + ShapePack.FILE)) {
            assertNotNull(in, ShapePack.FILE);
            return in.readAllBytes();
        }
    }

    // the version the game gives for DE (NodeVersions): its jar's neoforge.mods.toml
    private static String de() throws IOException {
        try (ZipFile jar = new ZipFile(System.getProperty("ntmgunfeel.de"))) {
            String toml = new String(jar.getInputStream(jar.getEntry("META-INF/neoforge.mods.toml")).readAllBytes(), StandardCharsets.UTF_8);
            Matcher m = Pattern.compile("modId\\s*=\\s*\"hbm\".*?^version\\s*=\\s*\"([^\"]+)\"", Pattern.DOTALL | Pattern.MULTILINE).matcher(toml);
            assertTrue(m.find(), "DE's version");
            return m.group(1);
        }
    }

    @Test
    void theyAreMadeWithThisDe() throws IOException {
        assertEquals(de(), ShapePack.ntmOf(file()), "take them anew: runCheckClient -PshapesStand");
    }

    @Test
    void theBigMachinesAreThere() throws IOException {
        Map<String, long[]> shapes = ShapePack.read(file());
        Set<String> machines = shapes.keySet().stream().map(k -> k.substring(0, k.indexOf('['))).collect(Collectors.toSet());
        assertTrue(machines.size() >= 150, "machines: " + machines.size());
        for (String m : new String[] {"cargo_door", "cargo_elevator", "launchpad_soyuz", "machine_chemical_factory"})
            assertTrue(machines.contains("hbm:" + m), m);
    }
}
