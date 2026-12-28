package acup.gunfeel.smoke.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

/**
 * smoke_fold.fsh lays the layers of 1.21.1's transparency chain in the chain's stead where smoke may be (SmokeRender.fold):
 * the same layers, in the same order, farthest first as the chain has them, else that part of the frame is another one.
 */
class SmokeFoldTest {
    private static String text(String path) throws IOException {
        try (var in = SmokeFoldTest.class.getResourceAsStream("/assets/" + path)) {
            assertNotNull(in, path);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static List<String> all(String regex, String in) {
        return Pattern.compile(regex).matcher(in).results().map(r -> r.group(1)).toList();
    }

    @Test
    void theFoldIsTheGamesChain() throws IOException {
        String fold = text("ntmgunfeel/shaders/core/smoke_fold.fsh"), chain = text("minecraft/shaders/program/transparency.fsh");
        var ours = all("try_insert\\(texture\\((\\w+)Sampler", fold);
        assertEquals(all("try_insert\\(\\s*texture\\(\\s*(\\w+)Sampler", chain), ours);
        assertEquals(new java.util.TreeSet<>(ours), new java.util.TreeSet<>(List.of(SmokeRender.LAYERS)));
        // each layer with a target of its own in the chain
        String json = text("minecraft/shaders/post/transparency.json");
        for (String l : SmokeRender.LAYERS) assertTrue(json.contains("\"" + l + "Sampler\"") && json.contains("\"" + l + "DepthSampler\""), l);
        // both sort the farthest first: the game's depth grows with the distance, the fold takes it turned round
        assertTrue(chain.contains("while ( jj > 0 && depth_layers[jj] > depth_layers[ii] ) {"), "the game's order");
        assertTrue(fold.contains("while (jj > 0 && depth_layers[jj] < depth_layers[ii]) {"), "ours");
        assertTrue(fold.contains("#if defined(DEPTH_FORWARD)\n#define DEPTH(from) (1.0 - texture(from, texCoord).r)\n"), "turned round");
        assertTrue(chain.contains("return ( dst * ( 1.0 - src.a ) ) + src.rgb;") && fold.contains("return (dst * (1.0 - src.a)) + src.rgb;"), "the laying");
    }

    // a depth read past DEPTH() would be taken the wrong way round here and no one would be told
    @Test
    void everyDepthIsTurnedRound() throws IOException {
        String fold = text("ntmgunfeel/shaders/core/smoke_fold.fsh");
        var declared = new ArrayList<>(all("uniform sampler2D (\\w+DepthSampler);", fold));
        assertEquals(6, declared.size());
        for (String d : declared) {
            assertEquals(2, all("DEPTH\\((" + d + ")\\)", fold).size(), d + ": once in each variant");
            assertEquals(3, all("\\b(" + d + ")\\b", fold).size(), d + ": and read no other way");
        }
    }
}
