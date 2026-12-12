package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Test;

// 1.21.1's client works a level's getSkyDarken() out once, as it makes the level, at noon (26.2's does every tick): the
// fire and the smoke must not take the time of day from it, or the night sky lights them as the noon's does.
class ClientSkyTest {
    @Test
    void theSkyDarkensWithTheTimeAndTheWeather() {
        assertEquals(0, ClientSky.darken(0F, 0F, 0F), "noon");
        assertEquals(11, ClientSky.darken(0F, 0F, 0.5F), "midnight");
        assertEquals(3, ClientSky.darken(1F, 0F, 0F), "rain at noon");
    }

    @Test
    void theFireAndTheSmokeDoNotReadTheClientLevelsOwnDarkness() throws IOException {
        for (String name : List.of("acup/gunfeel/fire/VoxelFire", "acup/gunfeel/smoke/client/SmokeLight")) {
            List<String> stale = ClientClasses.calls(name).stream()
                    .filter(c -> c.endsWith(".getSkyDarken()I") || c.endsWith(".getMaxLocalRawBrightness(Lnet/minecraft/core/BlockPos;)I"))
                    .sorted().toList();
            assertEquals(List.of(), stale, name);
        }
    }
}
