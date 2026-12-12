package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.TreeSet;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Every mixin class there is stands in one part's list, once, and every one listed is there. */
class MixinListsTest {
    @ParameterizedTest
    @ValueSource(strings = {"early", "late"})
    void theListsAreTheClasses(String phase) throws IOException {
        var listed = MixinLists.of(phase, true);
        assertEquals(listed.size(), new TreeSet<>(listed).size(), "a mixin listed twice: " + listed);
        var there = new TreeSet<String>();
        Path dir = Path.of("port/1.7.10/src/main/java/acup/gunfeel/mixins", phase);
        if (Files.isDirectory(dir)) {
            try (Stream<Path> files = Files.walk(dir)) {
                files.filter(f -> f.toString().endsWith(".java") && !f.endsWith("package-info.java"))
                        .forEach(f -> there.add(dir.relativize(f).toString().replace(".java", "").replace(java.io.File.separatorChar, '.')));
            }
        }
        assertEquals(there, new TreeSet<>(listed));
    }

    @Test
    void theServersAreAmongTheClients() {
        for (String phase : new String[] {"early", "late"})
            assertEquals(true, MixinLists.of(phase, true).containsAll(MixinLists.of(phase, false)), phase);
    }
}
