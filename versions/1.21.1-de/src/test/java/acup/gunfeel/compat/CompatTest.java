package acup.gunfeel.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.tree.ClassNode;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import acup.gunfeel.MachineShapesTest;

/**
 * 1.21.1's protection against a DE the mod was not tested with, 26.2's CompatTest over the node's five configs: what is
 * older is refused, with the tested one nothing goes off, and a point gone from any of the five turns its system off.
 * NtmApiTest and ServerCompatTest are the shared ones and stand on this.
 */
class CompatTest {
    static final Path RES = Path.of(System.getProperty("ntmgunfeel.root")).resolve("versions/1.21.1-de/src/main/resources");
    static final String BOUNCY = "com/hbm/entity/grenade/EntityGrenadeBouncyGeneric";

    static MixinProbe.Classes classes() {
        Map<String, ClassNode> cache = new HashMap<>();
        ClassLoader cl = CompatTest.class.getClassLoader();
        return n -> cache.computeIfAbsent(n, k -> HbmMixinPlugin.read(cl, k));
    }

    static MixinProbe.Classes mixins() {
        ClassLoader cl = CompatTest.class.getClassLoader();
        return m -> HbmMixinPlugin.mixin(cl, m);
    }

    static List<String> api() throws IOException {
        return Files.readAllLines(RES.resolve(ApiProbe.FILE));
    }

    // the configs, by file name: their mixins by simple name, the ones into NTM apart
    static Map<String, List<String>> configs(boolean ntm) throws IOException {
        Map<String, List<String>> out = new TreeMap<>();
        List<Path> files;
        try (Stream<Path> s = Files.list(RES)) {
            files = s.filter(p -> p.toString().endsWith(".mixins.json")).toList();
        }
        for (Path f : files) {
            JsonObject o = JsonParser.parseString(Files.readString(f)).getAsJsonObject();
            assertEquals(DeMixinPlugin.class.getName(), o.get("plugin").getAsString(), f.toString());
            List<String> in = out.computeIfAbsent(f.getFileName().toString(), k -> new ArrayList<>());
            for (String side : List.of("mixins", "client", "server")) {
                JsonArray a = o.getAsJsonArray(side);
                if (a == null) continue;
                a.forEach(e -> {
                    ClassNode node = HbmMixinPlugin.read(CompatTest.class.getClassLoader(), "acup/gunfeel/mixin/" + e.getAsString().replace('.', '/'));
                    assertNotNull(node, e.getAsString());
                    if (HbmMixinPlugin.intoNtm(node) == ntm) in.add(e.getAsString().substring(e.getAsString().lastIndexOf('.') + 1));
                });
            }
        }
        return out;
    }

    static List<String> intoNtm() throws IOException {
        return configs(true).values().stream().flatMap(List::stream).toList();
    }

    private static String toml(String pattern) throws IOException {
        Matcher m = Pattern.compile(pattern, Pattern.DOTALL).matcher(Files.readString(RES.resolve("META-INF/neoforge.mods.toml")));
        assertTrue(m.find(), pattern);
        return m.group(1);
    }

    @Test
    void anOlderDeIsRefusedAndANewerOneIsNotTheTestedOne() throws IOException {
        String loads = toml("modId = \"hbm\".*?versionRange = \"([^\"]+)\""), tested = toml("ntmTested = \"([^\"]+)\"");
        assertTrue(CompatRange.inRange(MachineShapesTest.de(), loads) && CompatRange.inRange(MachineShapesTest.de(), tested), "the DE it is built against");
        for (String old : List.of("1.0.0-beta.9", "1.0.0-beta.14", "1.0.0-beta.15")) assertFalse(CompatRange.inRange(old, loads), old);
        for (String newer : List.of("1.0.0-beta.17", "1.0.0-beta.20", "1.0.0", "1.1.0")) {
            assertTrue(CompatRange.inRange(newer, loads), newer);
            assertFalse(CompatRange.inRange(newer, tested), newer);
        }
    }

    @Test
    void testedDeTurnsNothingOff() throws IOException {
        Compat.Result r = HbmMixinPlugin.evaluate(mixins(), classes(), api());
        assertNotNull(r, "no class of DE's could be read");
        assertEquals(Map.of(), r.skipped());
        assertEquals(Map.of(), r.off());
    }

    // one point gone at a time, in every file: the system of its mixin goes off and the rest of the mod stays
    @Test
    void aPointGoneInAnyFileTurnsOffItsSystemAlone() throws IOException {
        Map<String, Integer> tried = new TreeMap<>();
        for (Map.Entry<String, List<String>> file : configs(true).entrySet()) for (String m : file.getValue()) {
            ClassNode mixin = mixins().get(m);
            for (String t : MixinProbe.targets(mixin)) for (String s : ServerCompatTest.selectors(mixin)) {
                MixinProbe.Classes without = ServerCompatTest.renamed(t, s, classes());
                if (without == null) continue;
                Compat.Result r = HbmMixinPlugin.evaluate(mixins(), without, api());
                assertTrue(r.skipped().containsKey(m), m + " would still be applied without " + t + "." + s);
                for (Feature f : Feature.values()) if (VersionSystems.SYSTEMS.mixins(f).contains(m)) assertTrue(r.off().containsKey(f), f + " without " + t + "." + s);
                // a method the mod's own core calls too takes everything with it, and rightly
                if (r.off().containsKey(Feature.CORE)) {
                    assertFalse(ApiProbe.missing(api(), without).getOrDefault(Feature.CORE, List.of()).isEmpty(), "everything went off without " + t + "." + s + ": " + r.off());
                    continue;
                }
                tried.merge(file.getKey(), 1, Integer::sum);
                break;
            }
        }
        assertEquals(5, tried.size(), "files with a point tried: " + tried);
    }

    // or nothing would turn it off (HbmMixinErrors goes by this too)
    @Test
    void everyMixinIntoNtmBelongsToASystem() throws IOException {
        Set<String> without = new TreeSet<>();
        for (String m : intoNtm()) if (!VersionSystems.SYSTEMS.has(m)) without.add(m);
        assertEquals(Set.of(), without);
        // the ones into Minecraft that go with a system: the bots', and no other of them
        Set<String> others = new TreeSet<>();
        configs(false).values().forEach(l -> l.stream().filter(VersionSystems.SYSTEMS::has).forEach(others::add));
        assertEquals(new TreeSet<>(Set.of("MixinBotState1211", "MixinBotRender1211", "MixinBotHand1211", "MixinBotArmour1211",
                "MixinBotPosing1211", "MixinBotLayer1211", "MixinBotDrowned")), others);
        Set<String> listed = new HashSet<>(intoNtm());
        listed.addAll(others);
        Set<String> unknown = new TreeSet<>();
        VersionSystems.SYSTEMS.moreMixins().values().forEach(l -> l.stream().filter(m -> !listed.contains(m)).forEach(unknown::add));
        assertEquals(Set.of(), unknown, "named for a system and in no config");
    }
}
