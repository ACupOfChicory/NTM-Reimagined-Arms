package acup.ntmarms.gl54;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

// The grenade items' files: a model and a picture for each kind, and the kinds' colours on the HUD.
class GrenadeItemsTest {
    static final Path ASSETS = Path.of("src/main/resources/assets/ntmarms");
    // = tint.py TYPES = the first mock-up's: key -> rgb
    static final Map<String, int[]> TYPES = Map.of("airburst", new int[] {79, 163, 247}, "ap", new int[] {155, 92, 246}, "he", new int[] {229, 72, 60},
            "inc", new int[] {255, 154, 46}, "smoke", new int[] {196, 198, 200}, "chlorine", new int[] {200, 224, 60}, "phosgene", new int[] {143, 214, 160},
            "mustard", new int[] {184, 134, 11}, "acid", new int[] {25, 201, 122});

    @Test
    void coloursAreTheHudsAndTheMockups() {
        assertEquals(TYPES.size(), GrenadeKind.values().length);
        for (GrenadeKind k : GrenadeKind.values()) {
            int[] c = TYPES.get(k.key);
            assertEquals(c[0] << 16 | c[1] << 8 | c[2], k.rgb, k.key);
        }
    }

    @Test
    void everyKindHasItsItemFileAndItsOwnPicture() throws IOException {
        Set<String> pictures = new HashSet<>();
        for (GrenadeKind k : GrenadeKind.values()) {
            String name = "gl54_grenade_" + k.key, id = "ntmarms:item/" + name;
            JsonObject model = JsonParser.parseString(Files.readString(ASSETS.resolve("items/" + name + ".json"))).getAsJsonObject().getAsJsonObject("model");
            assertEquals(id, model.get("model").getAsString());
            JsonObject m = JsonParser.parseString(Files.readString(ASSETS.resolve("models/item/" + name + ".json"))).getAsJsonObject();
            assertEquals(id, m.getAsJsonObject("textures").get("layer0").getAsString());
            var p = ImageIO.read(ASSETS.resolve("textures/item/" + name + ".png").toFile());
            assertEquals(16, p.getWidth());
            assertEquals(16, p.getHeight());
            StringBuilder all = new StringBuilder();
            for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
                int a = p.getRGB(x, y) >>> 24;
                assertTrue(a == 0 || a == 255, name + ": half clear at " + x + " " + y);
                all.append(Integer.toHexString(a == 0 ? 0 : p.getRGB(x, y))).append(' ');
            }
            assertTrue(pictures.add(all.toString()), name + ": the same picture as another's");
        }
    }
}
