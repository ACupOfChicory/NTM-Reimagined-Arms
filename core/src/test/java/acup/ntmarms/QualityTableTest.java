package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import acup.ntmarms.smoke.client.SmokePlan;

// The quality steps: the default step is the mod as it was before there were five, each step costs no more than the
// next, none takes away what a player must see, and the player's file, old ones too, is read as meant.
class QualityTableTest {
    /**
     * What each number was in the code before it got a row here: high and realism's looks did not change with it. A new
     * row is added with the number taken out of the effect.
     */
    static final Map<String, Float> BEFORE = new TreeMap<>(Map.of(
            "holeMax", 500F, "holeMaxMachines", 150F, "holeLife", 30F, "particleScale", 1F,
            "casingMax", 96F, "waterBodyMax", 400F, "waterBodyLife", 30F,
            "wpSparks", 3F, "fragHoles", 24F));

    static {
        BEFORE.putAll(Map.of("casingFar", 48F, "splashBits", 1F, "fireFar", 1F, "fireSparks", 1F,
                // the fragments fly as they do since there are these rows
                "fragStreaks", 200F, "fragSparks", 3F));
    }

    /** the only rows whose realism is more than high */
    static final Map<String, Float> REALISM = Map.of("holeMax", 2500F, "holeMaxMachines", 750F, "holeLife", 150F, "fragStreaks", 300F, "fragSparks", 4F);
    /** the steps there were before minimal */
    static final Map<String, Map<String, Float>> OLD_STEPS = Map.of(
            "low", Map.of("holeMax", 100F, "holeMaxMachines", 30F, "holeLife", 10F, "particleScale", 0.25F),
            "medium", Map.of("holeMax", 250F, "holeMaxMachines", 75F, "holeLife", 20F, "particleScale", 0.5F));

    @Test
    void highIsTheModAsItWas() {
        Map<String, Float> high = new TreeMap<>(), realism = new TreeMap<>(), want = new TreeMap<>(BEFORE);
        for (var r : QualityTable.rows()) {
            assertNull(high.put(r.name, r.at(Quality.HIGH)), "two rows named " + r.name);
            realism.put(r.name, r.at(Quality.REALISM));
            if (r.key) assertEquals(Float.parseFloat(Config.codeValue(r.name)), r.at(Quality.HIGH), r.name + ": Config's default");
        }
        assertEquals(BEFORE, high);
        want.putAll(REALISM);
        assertEquals(want, realism);
        assertEquals("high", QualityTable.SMOKE.at(Quality.HIGH));
        assertEquals("high", QualityTable.SMOKE.at(Quality.REALISM));
        assertEquals("high", Config.codeValue("smokeQuality"));
        assertEquals("high", Config.codeValue("quality"));
    }

    @Test
    void theOldStepsKeepTheirNumbers() {
        OLD_STEPS.forEach((step, keys) -> keys.forEach((k, v) ->
                assertEquals(v, Float.parseFloat(QualityTable.presets().get(step).get(k)), step + " " + k)));
    }

    @Test
    void noStepCostsMoreThanTheNext() {
        for (var r : QualityTable.rows()) {
            for (int i = 1; i < Quality.values().length; i++) {
                Quality less = Quality.values()[i - 1], more = Quality.values()[i];
                float a = r.at(less), b = r.at(more);
                assertTrue(r.rare ? a >= b : a <= b, r.name + ": " + less.id + " " + a + ", " + more.id + " " + b);
            }
        }
        for (int i = 1; i < Quality.values().length; i++) {
            assertTrue(SmokePlan.quality(QualityTable.SMOKE.at(Quality.values()[i - 1]))
                    <= SmokePlan.quality(QualityTable.SMOKE.at(Quality.values()[i])), "smoke");
        }
    }

    @Test
    void noStepTakesAnEffectAway() {
        for (var r : QualityTable.rows()) for (Quality q : Quality.values()) {
            assertTrue(r.at(q) >= 0, r.name); // and no NaN
            if (r.mayVanish() == null) assertTrue(r.at(q) > 0, r.name + " is 0 at " + q.id + " with no reason given");
            else assertFalse(r.mayVanish().isBlank(), r.name);
        }
        for (Quality q : Quality.values()) assertTrue(smokeDrawn(QualityTable.SMOKE.at(q)), "smoke drawn at " + q.id);
    }

    private static boolean smokeDrawn(String smokeQuality) {
        SmokePlan plan = new SmokePlan();
        return plan.wanted(smokeQuality, () -> false, 0) || plan.slicesWanted(smokeQuality, () -> false, 0);
    }

    // ---------------------------------------------------------------- the player's file

    @TempDir
    Path dir;

    static void set(String field, Object value) throws ReflectiveOperationException {
        Field f = Config.class.getDeclaredField(field);
        f.setAccessible(true);
        f.set(null, value);
    }

    Path file(String text) throws Exception {
        Path file = dir.resolve("ntmarms.properties");
        Files.writeString(file, text);
        set("file", file);
        set("stamp", Long.MIN_VALUE);
        set("nextCheck", 0L);
        return file;
    }

    @AfterEach
    void asItWas() throws Exception {
        file("");
        Quality.current();
        set("file", null);
        set("stamp", Long.MIN_VALUE);
        set("nextCheck", 0L);
    }

    @Test
    void oldFilesAreRead() throws Exception {
        for (Quality q : Quality.values()) {
            file("quality=" + q.id + "\nsmokeQuality=high\nholeMax=500\ncasingMax=96\n");
            assertEquals(q, Quality.current());
            assertEquals(QualityTable.SMOKE.at(q), Config.smokeQuality, q.id);
            assertEquals(QualityTable.HOLES.count(), Config.holeMax, q.id);
            assertEquals(QualityTable.CASINGS.count(), Config.casingMax, q.id);
        }
        file("quality= Low \n");
        assertEquals(Quality.LOW, Quality.current());
        file("quality=nonsense\n");
        assertEquals(Quality.HIGH, Quality.current());
        file("hipY=1\n");
        assertEquals(Quality.HIGH, Quality.current());
    }

    @Test
    void whatThePlayerSetByHandStays() throws Exception {
        for (Quality q : Quality.values()) {
            for (String smoke : new String[] {"slices", "low", "medium", "ultra"}) {
                file("quality=" + q.id + "\nsmokeQuality=" + smoke + "\ncasingMax=-1\n");
                Quality.current();
                assertEquals(smoke, Config.smokeQuality);
                assertEquals(-1, Config.casingMax);
            }
        }
    }

    // "off" let its player see through the smoke
    @Test
    void smokeIsNeverOff() throws Exception {
        for (Quality q : Quality.values()) {
            file("quality=" + q.id + "\nsmokeQuality= OFF \n");
            Quality.current();
            assertTrue(smokeDrawn(Config.smokeQuality), q.id);
            assertEquals("minimal", Config.smokeQuality);
        }
    }

    // a slider dragged: every step in force at once, whatever the file's time says, the rest of the file kept
    @Test
    void choosingTakesAtOnce() throws Exception {
        file("quality=low\nhipY=1.3\n");
        Quality.current();
        for (int round = 0; round < 20; round++) for (Quality q : Quality.values()) {
            Quality.choose(q);
            assertEquals(q, Quality.now());
            assertEquals(QualityTable.HOLES.count(), Config.holeMax);
            assertEquals(1.3F, Config.hipY);
        }
        assertEquals(Quality.REALISM, Quality.current());
    }

    @Test
    void names() {
        assertEquals("minimal, low, medium, high, realism", Quality.names());
        for (Quality q : Quality.values()) assertSame(q, Quality.find(q.id));
        assertNull(Quality.find("off"));
        assertNull(Quality.find(null));
    }
}
