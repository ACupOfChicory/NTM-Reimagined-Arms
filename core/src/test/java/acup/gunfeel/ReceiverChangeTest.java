package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** NTM 1.0.5's receiver in small: numbers that cannot be written, worked out once for each set of weapon mods. */
class ReceiverChangeTest {
    static final class Receiver {
        final float damage = 10F;
        final int delay = 4;
        final Map<Object, String> ntm = new HashMap<>();
        final ReceiverChange change = new ReceiverChange();
        int worked;

        // the mods' share of the damage, their ticks off the pause
        String values(float[] mods) {
            return change.values(mods, () -> ntm.computeIfAbsent(mods, m -> work(mods)), () -> work(mods));
        }

        private String work(float[] mods) {
            worked++;
            var n = ReceiverChange.working();
            return (n.damage() == null ? damage : n.damage()) * mods[0] + "/" + ((n.delay() == null ? delay : n.delay()) - (int) mods[1]);
        }
    }

    static final float[] NONE = {1F, 0}, BARREL = {1.5F, 1};

    @Test
    void theModsWorkOnTheBalancesNumbers() {
        Receiver r = new Receiver();
        r.change.damage(10F, 20F);
        r.change.delay(4, 3);
        assertEquals("20.0/3", r.values(NONE));
        assertEquals("30.0/2", r.values(BARREL));
        assertEquals("30.0/2", r.values(BARREL));
        assertEquals(2, r.worked, "each set of mods once");
    }

    @Test
    void theBalanceTurnedOffLeavesNothingBehind() {
        Receiver r = new Receiver();
        assertEquals("15.0/3", r.values(BARREL));
        r.change.damage(10F, 20F);
        assertEquals("30.0/3", r.values(BARREL));
        assertEquals("15.0/3", ReceiverChange.own(() -> r.values(BARREL)));
        r.change.damage(10F, 24F);
        assertEquals("36.0/3", r.values(BARREL), "a new table is seen at once");
        r.change.damage(10F, 10F);
        assertEquals("15.0/3", r.values(BARREL));
        assertEquals("10.0/4", r.values(NONE));
        assertEquals(ReceiverChange.Numbers.NONE, ReceiverChange.working());
    }

    // NTM 1.1.0 adds a data pack's damage at each look, past what it worked out for the mods
    @Test
    void aDamageOfNtmsDataIsReplacedToo() {
        float[] data = {30F};
        ReceiverChange change = new ReceiverChange();
        java.util.function.Function<float[], Float> base = mods -> change.damage(data[0]) * mods[0];
        assertEquals(45F, base.apply(BARREL));
        change.damage(ReceiverChange.own(() -> base.apply(NONE)), 40F);
        assertEquals(40F, base.apply(NONE));
        assertEquals(60F, base.apply(BARREL), "the mods work on the balance's number");
        assertEquals(30F, ReceiverChange.own(() -> base.apply(NONE)), "NTM's own is still to be seen");
        data[0] = 35F;
        change.clear();
        assertEquals(35F, base.apply(NONE), "back to the data's number of now");
    }

    // NTM's store is filled only by NTM's own numbers, whatever was asked while the balance was on
    @Test
    void ntmsStoreStaysItsOwn() {
        Receiver r = new Receiver();
        r.change.damage(10F, 20F);
        r.values(NONE);
        assertEquals(Map.of(), r.ntm);
    }
}
