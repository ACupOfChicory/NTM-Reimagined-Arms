package acup.ntmarms.gl54;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

// What is left of the magazines the GL-54 once took: read as worlds have them, each grenade given back.
class OldMagazineTest {
    @Test
    void aStackOfMagazinesIsItsGrenades() {
        MagContents saved = MagContents.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("[\"he\",\"ap\",\"he\",\"smoke\"]")).getOrThrow();
        assertEquals(Map.of("he", 6, "ap", 3, "smoke", 3), saved.grenades(3));
        assertEquals(List.of("he", "ap", "smoke"), List.copyOf(saved.grenades(1).keySet()));
    }
}
