package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;

import acup.gunfeel.host.Body;
import acup.gunfeel.host.FinalShots;
import java.lang.reflect.Proxy;
import org.junit.jupiter.api.Test;

// A flamer pair's share of its q a hit (BalanceFinalBase.stream): the stream's share; the Daybreaker's on the head
// x1.75 and at most HEAD_MOST of 20 HP
class FlamerStreamShareTest {
    private static final BalanceFinalRule.Armor HEV = new BalanceFinalRule.Armor("hev", 4, 4, 0, 0);

    private static FinalShots reads(boolean head) {
        return (FinalShots) Proxy.newProxyInstance(FinalShots.class.getClassLoader(), new Class<?>[] {FinalShots.class}, (p, m, a) -> switch (m.getName()) {
            case "direct" -> null;
            case "struckHead" -> head;
            default -> throw new AssertionError(m.getName());
        });
    }

    private static float share(String gun, int fuel, double click, boolean head) {
        var h = new BalanceFinalBase.Hit(FlamerRule.pair(gun, fuel), HEV, click);
        return BalanceFinalBase.stream((Body) null, h, null, reads(head));
    }

    @Test
    void theStreamsShare() {
        assertEquals(0.80, share("flamer", 0, 1, true), 1e-6);
        assertEquals(0.40, share("flamer_topaz", 3, 1, false), 1e-6);
    }

    @Test
    void theDaybreakersHeadAndMost() {
        assertEquals(0.55, share("flamer_daybreaker", 2, 1, false), 1e-6);
        assertEquals(0.55 * 1.75, share("flamer_daybreaker", 2, 1, true), 1e-6);
        // q 40 a shot: the head's 0.55 x 1.75 x 40 = 38.5 HP held to 16
        assertEquals(16.0 / 40, share("flamer_daybreaker", 2, 40, true), 1e-6);
    }
}
