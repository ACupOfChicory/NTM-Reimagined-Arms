package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

// The node's copy of GunFeel.init against the shared one: whatever the shared init names (a system's call, an event) the
// node's names too, or it is here with why not. The camera's recoil, the use key under an aimed gun and the machines'
// shapes were built by the node and never called.
class GunFeelInitTest {
    private static final Path ROOT = Path.of(System.getProperty("ntmgunfeel.root"));
    private static final Pattern NAMED = Pattern.compile("\\b([A-Z]\\w*\\.\\w+)");

    private static final Set<String> NOT_ON_THE_NODE = Set.of(
            // 26.2's render events: the node's are RenderLevelStageEvent's stages
            "RenderLevelStageEvent.AfterLevel", "RenderLevelStageEvent.AfterOpaqueBlocks", "RenderLevelStageEvent.AfterOpaqueFeatures",
            "RenderLevelStageEvent.AfterWeather", "SubmitCustomGeometryEvent.class", "EventPriority.HIGHEST",
            // the node's copies draw at their own stage (ArmorInstances.stage, DE's particle submit) and F3+B's targets
            // are taken at AFTER_SKY (ModelHitDebug.beginLevel)
            "ArmorInstances.draw", "CasingInstances.draw", "ModelHitDebug.captureTerrain",
            // no Punchy and no Punchy Moves for 1.21.1 to try them with (not-ported.txt)
            "PunchyCompat.install", "PunchyMovesCompat.install",
            // only a line in the log: how many sounds played
            "SoundNoWait.leaving", "SoundNoWait.played", "PlaySoundEvent.class",
            // never run on 1.21.1 yet: on after its first run in a world
            "Feature.MACHINE_MESH", "MeshShapes.generate", "MeshShapes.tick", "MeshShapes.frame");

    @Test
    void theNodesInitHasWhatTheSharedOneHas() throws IOException {
        Set<String> missing = named("src/main/java/acup/gunfeel/GunFeel.java");
        missing.removeAll(named("versions/1.21.1-de/src/main/java/acup/gunfeel/GunFeel.java"));
        assertEquals(new TreeSet<>(NOT_ON_THE_NODE), missing);
    }

    private static Set<String> named(String file) throws IOException {
        String text = Files.readString(ROOT.resolve(file));
        int from = text.indexOf("static void init()"), to = text.indexOf("\n    }\n", from);
        Set<String> out = new TreeSet<>();
        Matcher m = NAMED.matcher(text.substring(from, to).replaceAll("//.*", ""));
        while (m.find()) out.add(m.group(1));
        return out;
    }
}
