package acup.ntmarms.ammo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.TreeSet;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

class AmmoBagOursTest {
    // the bag's tag holds every round of the mod's (an item model ammo_*, the GL-54's grenades), each optional (a feature off leaves it out)
    @Test
    void tagHoldsEveryRound() throws IOException {
        var tag = JsonParser.parseString(Files.readString(Path.of("src/main/resources/data/ntmarms/tags/item/ammo_bag.json"))).getAsJsonObject();
        TreeSet<String> inTag = new TreeSet<>();
        for (JsonElement e : tag.getAsJsonArray("values")) {
            assertFalse(e.getAsJsonObject().get("required").getAsBoolean(), e.toString());
            inTag.add(e.getAsJsonObject().get("id").getAsString());
        }
        // and what a data pack put into it under the mod's old name
        assertTrue(inTag.remove("#" + acup.ntmarms.OldName.MOD + ":ammo_bag"));
        TreeSet<String> rounds = new TreeSet<>();
        try (Stream<Path> s = Files.list(Path.of("src/main/resources/assets/ntmarms/items"))) {
            s.map(p -> p.getFileName().toString()).filter(n -> (n.startsWith("ammo_") || n.startsWith("gl54_grenade_") && !n.endsWith("_off.json")) && n.endsWith(".json"))
                    .forEach(n -> rounds.add("ntmarms:" + n.substring(0, n.length() - 5)));
        }
        assertEquals(rounds, inTag);
        assertEquals(14, inTag.size());
    }
}
