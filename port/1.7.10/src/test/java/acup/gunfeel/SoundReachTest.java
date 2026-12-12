package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** The sounds of 1.7.10's own sounds.json are 26.2's, and are heard as far. */
class SoundReachTest {
    private static JsonObject sounds(String root) throws IOException {
        Path file = Path.of(root, "src/main/resources/assets/ntmgunfeel/sounds.json");
        return new JsonParser().parse(Files.readString(file)).getAsJsonObject();
    }

    @Test
    void theSoundsAre262s() throws IOException {
        JsonObject modern = sounds(""), here = sounds("port/1.7.10");
        assertEquals(modern.entrySet().size(), here.entrySet().size());
        for (Map.Entry<String, JsonElement> e : modern.entrySet()) {
            String id = e.getKey();
            List<String> theirs = new ArrayList<>(), ours = new ArrayList<>();
            for (JsonElement s : e.getValue().getAsJsonObject().getAsJsonArray("sounds")) {
                JsonObject o = s.getAsJsonObject();
                theirs.add(o.get("name").getAsString());
                float reach = o.has("attenuation_distance") ? o.get("attenuation_distance").getAsFloat() : SoundReach.GAME;
                assertEquals(reach, SoundReach.of("ntmgunfeel:" + id), id);
            }
            assertTrue(here.has(id), id);
            for (JsonElement s : here.getAsJsonObject(id).getAsJsonArray("sounds")) ours.add(s.getAsString());
            assertEquals(theirs, ours, id);
            assertEquals("player", here.getAsJsonObject(id).get("category").getAsString(), id);
        }
        assertEquals(16F, SoundReach.of("step.stone"));
    }

    @Test
    void aSoundFadesOutAtItsReach() {
        double[] p = new double[3];
        // the game's loudness at d blocks is 1 - d / 16
        assertTrue(SoundReach.placed(4, 0, 0, 0, 0, 0, 8F, p));
        assertArrayEquals(new double[] {8, 0, 0}, p, 1e-9);
        assertFalse(SoundReach.placed(8, 0, 0, 0, 0, 0, 8F, p));
        assertTrue(SoundReach.placed(10, 1, 0, 0, 1, 0, 16F, p));
        assertArrayEquals(new double[] {10, 1, 0}, p, 1e-9);
        assertTrue(SoundReach.placed(0, 0, 12, 0, 0, 0, 24F, p));
        assertArrayEquals(new double[] {0, 0, 8}, p, 1e-5);
        assertFalse(SoundReach.placed(0, 0, 24, 0, 0, 0, 24F, p));
    }
}
