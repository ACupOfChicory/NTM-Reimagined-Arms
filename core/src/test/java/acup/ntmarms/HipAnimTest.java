package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class HipAnimTest {
    private static final float[] REST = {1.4F, 0.6F, 0.9F}, NEAR = {0.6F, 1F, 0.7F};
    private final GunAnimState was = ArmTimeline.ANIM;
    private final String key = Config.hipAnim;
    private final float x = Config.hipX, y = Config.hipY, z = Config.hipZ;
    private String type;
    private float millis;
    private long now;

    @BeforeEach
    void set() {
        ArmTimeline.ANIM = (GunAnimState) Proxy.newProxyInstance(GunAnimState.class.getClassLoader(), new Class<?>[] {GunAnimState.class},
                (p, m, a) -> switch (m.getName()) {
                    case "playing" -> type != null;
                    case "type" -> type;
                    case "millis" -> millis;
                    case "now" -> now;
                    default -> m.invoke(GunAnimState.NONE, a);
                });
        Config.hipX = REST[0];
        Config.hipY = REST[1];
        Config.hipZ = REST[2];
        keys("INSPECT 0..2800 0.6,1,0.7; RELOAD 100..700 ,,0.5; RELOAD 900..1600 ,,0.4; EQUIP -250..600 ,,0.5");
    }

    @AfterEach
    void back() {
        ArmTimeline.ANIM = was;
        Config.hipX = x;
        Config.hipY = y;
        Config.hipZ = z;
        keys(key);
    }

    // a new key: nothing held from before
    private static void keys(String s) {
        Config.hipAnim = "";
        HipAnim.hip();
        Config.hipAnim = s;
    }

    private float[] at(String type, float millis, long now) {
        this.type = type;
        this.millis = millis;
        this.now = now;
        return HipAnim.hip().clone();
    }

    @Test
    void reads() {
        assertArrayEquals(new float[] {0F, 2800F, 0.6F, 1F, 0.75F}, HipAnim.parse("INSPECT 0..2800 0.6,1,0.75").get("INSPECT"));
        assertArrayEquals(new float[] {-250F, 600F, Float.NaN, Float.NaN, 0.5F}, HipAnim.parse(" EQUIP  -250..600 , ,0.5 ;").get("EQUIP"));
        assertEquals(10, HipAnim.parse("RELOAD 0..5 1,1,1; RELOAD 7..9 1,1,1").get("RELOAD").length);
        for (String bad : new String[] {"", "INSPECT", "INSPECT 0..9", "INSPECT 0..9 1,1", "INSPECT 9..0 1,1,1", "INSPECT 0-9 1,1,1", "INSPECT 0..9 a,1,1"})
            assertTrue(HipAnim.parse(bad).isEmpty(), bad);
    }

    @Test
    void onlyInItsAnimation() {
        assertArrayEquals(REST, at(null, 0F, 1000L), 1e-6F);
        assertArrayEquals(REST, at("CYCLE", 1000F, 2000L), 1e-6F);
        assertArrayEquals(REST, at("INSPECT", 0F, 3000L), 1e-6F);
        assertArrayEquals(new float[] {1F, 0.8F, 0.8F}, at("INSPECT", 125F, 3125L), 1e-6F);
        assertArrayEquals(NEAR, at("INSPECT", 250F, 3250L), 1e-6F);
        assertArrayEquals(NEAR, at("INSPECT", 2550F, 5550L), 1e-6F);
        assertArrayEquals(REST, at("INSPECT", 2800F, 5800L), 1e-6F);
        keys("");
        assertArrayEquals(REST, at("INSPECT", 1000F, 6000L), 0F);
    }

    @Test
    void onlyTheDepthAndTwiceInOneAnimation() {
        at(null, 0F, 0L);
        assertArrayEquals(new float[] {1.4F, 0.6F, 0.5F}, at("RELOAD", 400F, 1000L), 1e-6F);
        assertArrayEquals(REST, at("RELOAD", 800F, 2000L), 1e-6F);
        assertArrayEquals(new float[] {1.4F, 0.6F, 0.4F}, at("RELOAD", 1200F, 3000L), 1e-6F);
    }

    // a gun just taken out is there from the first frame, and at its own place when the animation ends
    @Test
    void takenOut() {
        assertEquals(0.5F, at("EQUIP", 0F, 1000L)[2], 1e-6F);
        assertArrayEquals(REST, at("EQUIP", 600F, 1600L), 1e-6F);
    }

    // broken off by a shot, and begun again on the way back: no jump, the same however often it is asked in a frame
    @Test
    void neverJumps() {
        at(null, 0F, 0L);
        for (int t = 0; t <= 1000; t += 10) at("INSPECT", t, t);
        float last = HipAnim.hip()[0];
        assertEquals(NEAR[0], last, 1e-6F);
        for (int t = 10; t <= 600; t += 10) {
            boolean again = t > 120;
            float x = at(again ? "INSPECT" : "CYCLE", again ? t - 120 : t, 1000 + t)[0];
            assertTrue(Math.abs(x - last) <= 0.8F * 1.5F * 10 / HipAnim.RAMP + 1e-5F, t + ": " + last + " -> " + x);
            assertEquals(x, HipAnim.hip()[0], 0F);
            last = x;
        }
        assertEquals(NEAR[0], last, 1e-5F);
    }
}
