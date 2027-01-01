package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

// NtmArmsMod is written twice, once for each version, and what one of the two does not hook up is silently missing in
// that version's game. So every call either names is counted in both, and a count that differs has to be told here.
class ModTwinTest {
    private static final Path ROOT = Path.of(System.getProperty("ntmarms.root"));
    private static final String FILE = "src/main/java/acup/ntmarms/NtmArmsMod.java";
    /** what stands before a dot and begins with a capital, or a payload's p, and the member after it */
    private static final Pattern CALL = Pattern.compile("\\b(?:[A-Z]\\w*|p)(?:::|\\.)[a-z]\\w*");
    private static final Pattern COMMENT = Pattern.compile("//[^\n]*|/\\*.*?\\*/", Pattern.DOTALL);

    /** 26.2's count less 1.21.1's */
    private static final Map<String, Integer> KNOWN = new TreeMap<>(Map.ofEntries(
            // the game's and the loader's own names
            Map.entry("AddClientReloadListenersEvent.class", 2), Map.entry("RegisterClientReloadListenersEvent.class", -2),
            Map.entry("FMLEnvironment.isProduction", 2), Map.entry("FMLEnvironment.production", -2),
            Map.entry("Identifier.fromNamespaceAndPath", 2),
            // NTM 26.2 reads its guns' damage from the world's data, Decentralized Edition does not
            Map.entry("BalanceGuns.followData", 1), Map.entry("BALANCE.on", 1),
            // not-ported.txt
            Map.entry("ExplosionWarmup.register", 1),
            // each version's own drawing
            Map.entry("RibbonPasses26.register", 1), Map.entry("RibbonPasses.register", -1),
            Map.entry("SmokeFront.register", 1), Map.entry("HoleDepths.register", -1), Map.entry("CloudsOver.register", -1),
            Map.entry("ModelDebugRender.register", 1), Map.entry("NtmRenderFixes.register", -1), Map.entry("StandInLooks.register", -1),
            // a bot's gun has a clock of its own on 1.21.1
            Map.entry("AiGunClock.register", -1), Map.entry("MOB_AI.on", -1)));

    @Test
    void bothVersionsHookUpTheSame() throws IOException {
        Map<String, Integer> off = calls(ROOT.resolve(FILE));
        calls(ROOT.resolve("versions/1.21.1-de").resolve(FILE)).forEach((call, n) -> off.merge(call, -n, Integer::sum));
        off.values().removeIf(n -> n == 0);
        assertEquals(KNOWN, off, "26.2's NtmArmsMod and 1.21.1's do not do the same (26.2's count less 1.21.1's)");
    }

    private static Map<String, Integer> calls(Path file) throws IOException {
        Map<String, Integer> out = new TreeMap<>();
        var m = CALL.matcher(COMMENT.matcher(Files.readString(file)).replaceAll(""));
        while (m.find()) out.merge(m.group().replace("::", "."), 1, Integer::sum);
        return out;
    }
}
