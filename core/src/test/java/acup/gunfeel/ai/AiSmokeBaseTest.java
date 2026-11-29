package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import acup.gunfeel.host.NtmGrenades;

// Smoke on a fall back, off the game (AiSmokeBase): the stock the setting gives, 0 to 4 rounded; the burst half the
// way, 5 to 10 blocks off; the throw FORCE up to the frag's force, harder farther.
class AiSmokeBaseTest {
    /** NTM's frag thrown at 1 (EnumGrenadeShell.FRAG.getYeetForce), the rest none */
    static final NtmGrenades FRAG_1 = frag(1.0);

    /** NTM thrown at this; nothing else of it read */
    static NtmGrenades frag(double force) {
        return (NtmGrenades) java.lang.reflect.Proxy.newProxyInstance(NtmGrenades.class.getClassLoader(), new Class<?>[] {NtmGrenades.class}, (p, m, a) -> {
            if (m.getName().equals("fragForce")) return force;
            throw new AssertionError(m.getName());
        });
    }

    @Test
    void stockIsTheSettingRoundedFromNoneToFour() {
        assertEquals(0, AiSmokeBase.stock(-3F));
        assertEquals(0, AiSmokeBase.stock(0.49F));
        assertEquals(1, AiSmokeBase.stock(0.5F));
        assertEquals(1, AiSmokeBase.stock(1F));
        assertEquals(3, AiSmokeBase.stock(2.5F));
        assertEquals(4, AiSmokeBase.stock(4.4F));
        assertEquals(4, AiSmokeBase.stock(9F));
        assertEquals(0, AiSmokeBase.stock(Float.NaN));
    }

    @Test
    void theBurstHalfTheWayFiveToTenBlocksOff() {
        assertEquals(5.0, AiSmokeBase.aim(0));
        assertEquals(5.0, AiSmokeBase.aim(9.99));
        assertEquals(5.0, AiSmokeBase.aim(10));
        assertEquals(7.0, AiSmokeBase.aim(14));
        assertEquals(10.0, AiSmokeBase.aim(20));
        assertEquals(10.0, AiSmokeBase.aim(64));
        assertEquals(Double.doubleToRawLongBits(Double.NaN), Double.doubleToRawLongBits(AiSmokeBase.aim(Double.NaN)), "NaN as the game's clamp gives it");
    }

    @Test
    void theThrowFromForceToTheFragsHarderFarther() {
        assertEquals(AiSmokeBase.FORCE, AiSmokeBase.force(FRAG_1, 0));
        assertEquals(AiSmokeBase.FORCE, AiSmokeBase.force(FRAG_1, 10));
        assertEquals(Double.doubleToRawLongBits(AiSmokeBase.FORCE * Math.sqrt(20 / AiSmokeBase.MAX)), Double.doubleToRawLongBits(AiSmokeBase.force(FRAG_1, 20)));
        assertEquals(1.0, AiSmokeBase.force(FRAG_1, 33.06));
        assertEquals(1.0, AiSmokeBase.force(FRAG_1, 1e6));
        NtmGrenades frag2 = frag(2.0);
        assertEquals(Double.doubleToRawLongBits(AiSmokeBase.FORCE * Math.sqrt(100 / AiSmokeBase.MAX)), Double.doubleToRawLongBits(AiSmokeBase.force(frag2, 100)), "the frag's own force is the top");
    }
}
