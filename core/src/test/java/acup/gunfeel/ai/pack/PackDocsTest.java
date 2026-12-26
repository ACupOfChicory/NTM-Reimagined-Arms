package acup.gunfeel.ai.pack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

// The page for modpack authors (docs/modpack-bots.md): its files are read without a word against them, and it has a line
// for every condition, event and action there is.
class PackDocsTest {
    private static final Pattern FILE = Pattern.compile("`data/(\\w+)/ntmgunfeel/(\\w+)/(\\w+)\\.json`\\n```json\\n(.*?)\\n```", Pattern.DOTALL);

    private static String page() throws Exception {
        Path at = Path.of("docs/modpack-bots.md");
        return Files.readString(Files.exists(at) ? at : Path.of("..").resolve(at));
    }

    private static List<String> rows(String page, String from, String to) {
        List<String> out = new ArrayList<>();
        int a = page.indexOf("\n## " + from), b = page.indexOf("\n## " + to);
        assertTrue(a > 0 && b > a, from);
        for (String line : page.substring(a, b).split("\n")) if (line.startsWith("| `")) {
            Matcher m = Pattern.compile("`([^`]+)`").matcher(line.substring(1, line.indexOf('|', 2)));
            while (m.find()) out.add(m.group(1));
        }
        return out.stream().sorted().toList();
    }

    @Test
    void theFilesOnThePageAreRight() throws Exception {
        PackFiles f = new PackFiles();
        Matcher m = FILE.matcher(page());
        int n = 0;
        while (m.find()) {
            for (PackFiles.Kind k : PackFiles.Kind.values()) if (k.folder.equals(m.group(2))) {
                f.put(k, m.group(1) + ":" + m.group(3), m.group(3), m.group(4));
                n++;
            }
        }
        assertEquals(12, n);
        BotPack p = PackFixture.pack(f);
        assertEquals(List.of(), p.problems);
        assertEquals(n, p.tiers.size() + p.factions.size() + p.groups.size() + p.raids.size());
    }

    @Test
    void everythingThereIsHasItsLine() throws Exception {
        String page = page();
        List<String> joins = List.of("any_of", "all_of", "not");
        assertEquals(Conditions.names().stream().filter(c -> !joins.contains(c)).sorted().toList(), rows(page, "Conditions", "Events"));
        assertEquals(Trigger.names().stream().sorted().toList(), rows(page, "Events", "What follows"));
        assertEquals(Actions.names().stream().sorted().toList(), rows(page, "What follows", "Commands"));
    }
}
