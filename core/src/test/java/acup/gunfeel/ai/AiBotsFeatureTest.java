package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;

import org.junit.jupiter.api.Test;

import acup.gunfeel.compat.Feature;

// AiBotsBase.tickBot with the mob AI's feature off (as Compat turns it off on an NTM it does not fit): nothing of the
// tick, not a call to the game's part.
class AiBotsFeatureTest {
    static void set(Feature f, boolean on) throws ReflectiveOperationException {
        Field field = Feature.class.getDeclaredField("on");
        field.setAccessible(true);
        field.setBoolean(f, on);
    }

    @Test
    @SuppressWarnings("unchecked")
    void noTickWithTheMobAiOff() throws ReflectiveOperationException {
        int[] calls = {0};
        AiBotsBase.Ticks<AiBotBase> staff = (AiBotsBase.Ticks<AiBotBase>) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] {AiBotsBase.Ticks.class}, (p, m, a) -> {
                    calls[0]++;
                    throw new AssertionError(m.getName());
                });
        long ticks = AiBotsBase.botTicks;
        set(Feature.MOB_AI, false);
        try {
            AiBotsBase.tickBot(staff, new AiBotsBase.PerLevelBase<>(), null, new Object(), 40);
        } finally {
            set(Feature.MOB_AI, true);
        }
        assertEquals(0, calls[0]);
        assertEquals(ticks, AiBotsBase.botTicks);
    }
}
