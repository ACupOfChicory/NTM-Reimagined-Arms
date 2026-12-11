package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * The stands' classes the mixins read, made as in a player's game (no stand on): none may fail. X1738 crashed a player's
 * game so: a particle engine mixin read ParticleStand's switch, which made the stand class, and its list of scenes was
 * made before a field it read.
 */
class StandClassesOutsideStandTest {
    private static final Path MIXINS = Path.of("src/main/java/acup/gunfeel/mixin");
    /** a class of the mod named in a mixin's source (an import or a full name) */
    private static final Pattern REF = Pattern.compile("\\bacup\\.gunfeel\\.((?:[a-z]\\w*\\.)*[A-Z]\\w*)");
    /** the stands', the checks' and their hooks' classes */
    private static final Pattern STAND = Pattern.compile("\\w*(Stand|Smoke|Bench|Metrics|Check|Shots|Scenario|Hooks)\\w*");

    private static Set<String> standClasses() throws IOException {
        Set<String> found = new TreeSet<>();
        try (Stream<Path> files = Files.walk(MIXINS)) {
            for (Path f : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                Matcher m = REF.matcher(Files.readString(f));
                while (m.find()) {
                    String name = m.group(1);
                    if (STAND.matcher(name.substring(name.lastIndexOf('.') + 1)).matches()) found.add("acup.gunfeel." + name);
                }
            }
        }
        return found;
    }

    @Test
    void theStandClassesTheMixinsReadAreMadeWithoutTheirStand() throws IOException {
        Set<String> classes = standClasses();
        assertTrue(classes.contains("acup.gunfeel.ParticleStandHooks"), classes::toString);
        assertFalse(ParticleStandHooks.ON, "the test runs without the particle stand");
        List<String> failed = new ArrayList<>();
        ClassLoader loader = getClass().getClassLoader();
        for (String name : classes) {
            try {
                Class.forName(name, true, loader);
            } catch (Throwable t) {
                Throwable c = t.getCause() != null ? t.getCause() : t;
                failed.add(name + ": " + c);
            }
        }
        assertEquals(List.of(), failed);
        assertFalse(ParticleStand.ENABLED);
    }

    @Test
    void theMixinsNameNoClassOfTheChecks() throws IOException {
        // the checks (src/checks) are not in the jar: a mixin naming one in its code would fail in a player's game
        List<String> named = new ArrayList<>();
        try (Stream<Path> files = Files.walk(MIXINS)) {
            for (Path f : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                String code = Files.readString(f).replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("//[^\n]*", "");
                Matcher m = REF.matcher(code);
                while (m.find()) {
                    String name = m.group(1);
                    if (Files.exists(Path.of("src/checks/java/acup/gunfeel/" + name.replace('.', '/') + ".java"))) named.add(f.getFileName() + ": " + name);
                }
            }
        }
        assertTrue(Files.isDirectory(Path.of("src/checks/java/acup/gunfeel")));
        assertEquals(List.of(), named);
    }

    @Test
    void theParticleEngineMixinsReadTheSwitchNotTheStand() throws IOException {
        // the stand's own field would make the stand class in every game
        try (Stream<Path> files = Files.walk(MIXINS)) {
            for (Path f : files.filter(p -> p.toString().endsWith(".java")).toList())
                assertFalse(Files.readString(f).contains("ParticleStand.ENABLED"), f::toString);
        }
    }
}
