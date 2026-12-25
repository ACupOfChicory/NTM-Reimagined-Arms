package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Test;

// DE's crafting refuses an item with any changed component its recipe does not name in input_state: a gun that was ever
// fired or loaded (hbm:gun_state). Our recipes in place of DE's must name what DE's do, and the ones of the setting off
// must be DE's own.
class GunStateRecipesTest {
    private static final Path DATA = Path.of(System.getProperty("ntmgunfeel.resources")).resolve("data");

    @Test
    void ourRecipesTakeTheItemStatesDesOwnTake() throws IOException {
        List<String> wrong = new ArrayList<>();
        int states = 0;
        try (ZipFile de = new ZipFile(System.getProperty("ntmgunfeel.de"))) {
            for (String folder : List.of("hbm/recipe", "ntmgunfeel/recipe/ntm")) {
                List<Path> ours;
                try (Stream<Path> files = Files.list(DATA.resolve(folder))) {
                    ours = files.filter(f -> f.toString().endsWith(".json")).sorted().toList();
                }
                for (Path f : ours) {
                    ZipEntry entry = de.getEntry("data/hbm/recipe/" + f.getFileName());
                    if (entry == null) continue;
                    JsonObject whole;
                    try (var in = new InputStreamReader(de.getInputStream(entry), StandardCharsets.UTF_8)) {
                        whole = JsonParser.parseReader(in).getAsJsonObject();
                    }
                    JsonElement theirs = whole.get("input_state");
                    JsonObject mine = JsonParser.parseString(Files.readString(f)).getAsJsonObject();
                    if (theirs != null) states++;
                    if (folder.startsWith("ntmgunfeel/")) {
                        // NTM's own under our condition: DE's, not 26.2's (the T-51 made of a worn titanium part)
                        mine.remove("neoforge:conditions");
                        if (!whole.equals(mine)) wrong.add(folder + "/" + f.getFileName() + ": " + mine + ", DE's " + whole);
                        continue;
                    }
                    // an ingredient DE asks for by its components (the T-51's whole titanium part) is asked for so by ours
                    for (var k : whole.has("key") ? whole.getAsJsonObject("key").entrySet() : java.util.Set.<java.util.Map.Entry<String, JsonElement>>of())
                        if (k.getValue().isJsonObject() && !k.getValue().equals(mine.getAsJsonObject("key").get(k.getKey())))
                            wrong.add(folder + "/" + f.getFileName() + ": " + k.getKey() + " " + mine.getAsJsonObject("key").get(k.getKey()) + ", DE's " + k.getValue());
                    if (!java.util.Objects.equals(theirs, mine.get("input_state")))
                        wrong.add(folder + "/" + f.getFileName() + ": input_state " + mine.get("input_state") + ", DE's " + theirs);
                }
            }
        }
        assertEquals(List.of(), wrong);
        // the second versions of the guns, made of the gun: five, under both settings of gunMechanismRecipes
        assertTrue(states >= 10, "only " + states + " recipes with a state of DE's");
    }
}
