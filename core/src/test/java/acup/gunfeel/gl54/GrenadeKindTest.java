package acup.gunfeel.gl54;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;

class GrenadeKindTest {
    @Test
    void knownKeysKeepTheirKindColorAndOrder() {
        String[] keys = {"airburst", "ap", "he", "inc", "smoke", "chlorine", "phosgene", "mustard", "acid"};
        GrenadeKind[] kinds = {GrenadeKind.AIRBURST, GrenadeKind.AP, GrenadeKind.HE, GrenadeKind.INCENDIARY,
                GrenadeKind.SMOKE, GrenadeKind.CHLORINE, GrenadeKind.PHOSGENE, GrenadeKind.MUSTARD, GrenadeKind.ACID};
        int[] colors = {0xFF4FA3F7, 0xFF9B5CF6, 0xFFE5483C, 0xFFFF9A2E, 0xFFC4C6C8, 0xFFC8E03C,
                0xFF8FD6A0, 0xFFB8860B, 0xFF19C97A};
        assertEquals(GrenadeKind.values().length, keys.length);
        for (int i = 0; i < keys.length; i++) {
            assertSame(kinds[i], GrenadeKind.of(keys[i]), keys[i]);
            assertEquals(colors[i], GrenadeKind.argbOf(keys[i]), keys[i]);
            assertEquals(i, GrenadeKind.order(keys[i]), keys[i]);
        }
    }

    @Test
    void mixedEmptyNullAndUnknownKeysKeepTheirFallbacks() {
        for (String key : new String[] {GrenadeKind.MIXED, GrenadeKind.EMPTY, null, "unknown"}) {
            assertNull(GrenadeKind.of(key), key);
            assertEquals(0xFFFFFFFF, GrenadeKind.argbOf(key), key);
            assertEquals(GrenadeKind.MIXED.equals(key) ? 9 : 10, GrenadeKind.order(key), key);
        }
    }
}
