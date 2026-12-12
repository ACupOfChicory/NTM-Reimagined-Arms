package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.Test;

import net.minecraft.client.audio.SoundCategory;

/** The mod's sounds: how far and by which slider they are heard. */
class GunSoundsTest {
    @Test
    void theFilesDistances() throws IOException {
        try (Reader in = Files.newBufferedReader(Path.of("src/main/resources/assets/ntmgunfeel/sounds.json"))) {
            Map<String, Float> d = GunSounds.read(in);
            assertEquals(8F, d.get("bullet.whizz"));
            assertEquals(12F, d.get("bullet.crack"));
            assertEquals(24F, d.get("bullet.hit.steel"));
            assertEquals(32F, d.get("bullet.ricochet.steel"));
            assertTrue(d.size() > 40);
        }
    }

    @Test
    void aFileWithNoDistanceHasTheGames() {
        Map<String, Float> d = GunSounds.read(new StringReader("{\"a\":{\"sounds\":[\"ntmgunfeel:a\"]},\"b\":{\"sounds\":[{\"name\":\"ntmgunfeel:b\"}]}}"));
        assertEquals(16F, d.get("a"));
        assertEquals(16F, d.get("b"));
    }

    @Test
    void louderIsFurther() {
        assertEquals(24F, GunSounds.reach(24F, 0.4F));
        assertEquals(36F, GunSounds.reach(24F, 1.5F));
    }

    @Test
    void theSliders() {
        assertEquals(SoundCategory.PLAYERS, GunSound.category("bullet.hit.steel"));
        assertEquals(SoundCategory.MOBS, GunSound.category("ai.voice.v1.contact"));
    }
}
