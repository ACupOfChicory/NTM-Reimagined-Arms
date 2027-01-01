package acup.ntmarms;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What each step of {@link Quality} means: one row an effect's number, its values from minimal to realism. An effect
 * reads its row ({@code QualityTable.X.now()}) where it uses the number, so a step changed in game takes at once, and
 * keeps no thresholds of its own.
 *
 * <p>What a row must hold (QualityTableTest):
 * <ul>
 * <li>high is what the mod does by default;
 * <li>no step costs more than the next: {@link #row} for a number that costs more the bigger it is (a count, a
 * distance, a life), {@link #rare} for one that costs less (ticks between updates);
 * <li>no step gives an advantage: smoke, gas and fire hide the same, and what tells of a shot stays. So no row may
 * reach 0 but by {@link #mayVanish}, with the reason why nothing is lost to a player who does not see it.
 * </ul>
 *
 * <p>{@link #key} rows are settings of their own in {@link Config}: the step sets the ones the player has left at
 * their default, and the effect reads the Config field.
 */
public final class QualityTable {
    private static final List<Row> ROWS = new ArrayList<>();

    //                                                        minimal  low    medium  high   realism

    // ---- bullets: holes, tracers, hits, casings, water

    public static final Row HOLES = key("holeMax",              50,    100,    250,    500,   2500);
    /** hits on machines and doors: a piece of a hole for every part, heavier to draw */
    public static final Row HOLES_MACHINES = key("holeMaxMachines", 15, 30,     75,    150,    750);
    /** seconds */
    public static final Row HOLE_LIFE = key("holeLife",          6,     10,     20,     30,    150);
    /** share of the particles of a hit */
    public static final Row HIT_PARTICLES = key("particleScale", 0.15F, 0.25F,  0.5F,    1,      1);
    public static final Row CASINGS = key("casingMax",          16,     32,     64,     96,     96);
    /** blocks; past 48 a casing is under a pixel */
    public static final Row CASING_FAR = row("casingFar",       16,     24,     32,     48,     48);
    /**
     * share of the drops, foam and bubbles a bullet throws up in water. Its rings, water dust and sound tell where it
     * struck, and a blast's column hides what is behind it: those are the same at every step
     */
    public static final Row SPLASH = row("splashBits",       0.25F,   0.4F,  0.65F,      1,      1);
    /** rounds lying in the water, and for how many seconds */
    public static final Row SUNK = key("waterBodyMax",          40,    100,    200,    400,    400);
    public static final Row SUNK_LIFE = key("waterBodyLife",     8,     12,     20,     30,     30);

    // ---- smoke, fire, flashes, light

    /** how smoke's volume is drawn (SmokePlan.quality): resolution and steps, never whether */
    public static final Words SMOKE = new Words("smokeQuality", "minimal", "low", "medium", "high", "high");
    /** voxel fire: how near its cubes begin to be bigger and fewer (FireLod), as many pixels covered: share of high's way */
    public static final Row FIRE_FAR = row("fireFar",            0.35F, 0.5F,   0.75F,  1,      1);
    /** sparks and embers off a flamethrower's stream (its smoke, which hides, is the same at every step) */
    public static final Row FIRE_SPARKS = row("fireSparks",      0.25F, 0.5F,   0.75F,  1,      1);

    // ---- gas, fragments

    /** sparks of white phosphorus a tick from one grenade */
    public static final Row WP_SPARKS = row("wpSparks",          1,      1,      2,      3,      3);
    /** holes from the fragments of one GL-54 blast, at most; they last as HOLE_LIFE says */
    public static final Row FRAG_HOLES = row("fragHoles",        8,     12,     18,     24,     24);
    /** its glowing fragments in flight, and the sparks where one of them strikes a block */
    public static final Row FRAG_STREAKS = row("fragStreaks",   48,     80,    130,    200,    300);
    public static final Row FRAG_SPARKS = row("fragSparks",      1,      1,      2,      3,      4);

    // ----

    /** One effect's number at every step. */
    public static final class Row {
        public final String name;
        /** the bigger the number, the cheaper */
        public final boolean rare;
        /** a setting of Config's of that name */
        public final boolean key;
        private final float[] at;
        private String mayVanish;

        private Row(String name, boolean rare, boolean key, float[] at) {
            this.name = name;
            this.rare = rare;
            this.key = key;
            this.at = at;
            ROWS.add(this);
        }

        public float at(Quality q) {
            return at[q.ordinal()];
        }

        public float now() {
            return at[Quality.now().ordinal()];
        }

        public int count() {
            return Math.round(now());
        }

        /** 0 is allowed at the low steps: why a player who does not see it loses nothing, nor gains */
        Row mayVanish(String why) {
            mayVanish = why;
            return this;
        }

        String mayVanish() {
            return mayVanish;
        }

        // 100, not 100.0: as the settings file is written by hand
        private String text(Quality q) {
            float v = at(q);
            return v == Math.rint(v) ? Integer.toString((int) v) : Float.toString(v);
        }
    }

    /** A setting of Config's that is a word, at every step. */
    public static final class Words {
        public final String name;
        private final String[] at;

        private Words(String name, String... at) {
            this.name = name;
            this.at = at;
        }

        public String at(Quality q) {
            return at[q.ordinal()];
        }
    }

    private QualityTable() {
    }

    private static Row row(String name, float minimal, float low, float medium, float high, float realism) {
        return new Row(name, false, false, new float[] {minimal, low, medium, high, realism});
    }

    private static Row rare(String name, float minimal, float low, float medium, float high, float realism) {
        return new Row(name, true, false, new float[] {minimal, low, medium, high, realism});
    }

    private static Row key(String name, float minimal, float low, float medium, float high, float realism) {
        return new Row(name, false, true, new float[] {minimal, low, medium, high, realism});
    }

    static List<Row> rows() {
        return Collections.unmodifiableList(ROWS);
    }

    /** Config's presets: step -> its settings and their values */
    static Map<String, Map<String, String>> presets() {
        Map<String, Map<String, String>> out = new LinkedHashMap<>();
        for (Quality q : Quality.values()) {
            Map<String, String> keys = new LinkedHashMap<>();
            for (Row r : ROWS) if (r.key) keys.put(r.name, r.text(q));
            keys.put(SMOKE.name, SMOKE.at(q));
            out.put(q.id, Collections.unmodifiableMap(keys));
        }
        return Collections.unmodifiableMap(out);
    }
}
