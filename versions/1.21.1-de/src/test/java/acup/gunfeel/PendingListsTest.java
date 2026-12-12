package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

// The node's pending lists (versions/1.21.1-de/pending-<part>.txt): each names shared files that are there, and no file
// is in two parts' lists, so a part that ports one takes out its own line only. not-ported.txt (what 1.21.1 does not
// need): a file that is there, of one of the five parts, with a reason, in no pending list.
class PendingListsTest {
    private static final Path ROOT = Path.of(System.getProperty("ntmgunfeel.root"));
    private static final Path NODE = ROOT.resolve("versions/1.21.1-de");
    private static final Path SHARED = ROOT.resolve("src/main/java/acup/gunfeel");

    @Test
    void everyLineIsASharedFileOfOnePart() throws IOException {
        Map<String, String> part = new HashMap<>();
        List<String> wrong = new ArrayList<>();
        try (Stream<Path> files = Files.list(NODE)) {
            for (Path list : files.filter(PendingListsTest::isJavaList).sorted().toList()) {
                String name = list.getFileName().toString();
                for (String line : Files.readAllLines(list)) {
                    String path = line.split("\t", 2)[0].trim();
                    if (path.isEmpty() || path.startsWith("#")) continue;
                    if (!Files.isRegularFile(SHARED.resolve(path))) wrong.add(name + ": no src/main/java/acup/gunfeel/" + path);
                    String was = part.put(path, name);
                    if (was != null) wrong.add(path + ": in " + was + " and " + name);
                }
            }
        }
        Path notPorted = NODE.resolve("not-ported.txt");
        List<String> parts = List.of("alpha", "bravo", "charlie", "delta", "echo");
        Map<String, Integer> seen = new HashMap<>();
        int n = 0;
        for (String line : Files.readAllLines(notPorted)) {
            n++;
            if (line.isBlank() || line.startsWith("#")) continue;
            String[] f = line.split("\t", 3);
            String path = f[0].trim();
            String where = "not-ported.txt:" + n + " " + path;
            if (f.length < 3 || f[2].isBlank()) wrong.add(where + ": not <path>\t<part>\t<why>");
            else if (!parts.contains(f[1].trim())) wrong.add(where + ": part " + f[1] + " is none of " + parts);
            if (!Files.isRegularFile(SHARED.resolve(path))) wrong.add(where + ": no src/main/java/acup/gunfeel/" + path);
            if (part.containsKey(path)) wrong.add(where + ": also pending in " + part.get(path));
            if (seen.put(path, n) != null) wrong.add(where + ": twice");
        }
        assertTrue(!part.isEmpty() || Files.exists(NODE), "no pending lists read in " + NODE);
        assertEquals(List.of(), wrong);
    }

    private static boolean isJavaList(Path p) {
        String n = p.getFileName().toString();
        return n.startsWith("pending-") && n.endsWith(".txt") && !n.equals("pending-resources.txt");
    }
}
