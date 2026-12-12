package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** The fires' light in a packed one: the blocks' level only, and only where theirs is more. */
class FireBlockLightTest {
    @Test
    void theMoreOfTheTwo() {
        int packed = 13 << 20 | 6 << 4;
        assertEquals(13 << 20 | 11 << 4, FireBlockLight.with(packed, 11));
        assertEquals(packed, FireBlockLight.with(packed, 6));
        assertEquals(packed, FireBlockLight.with(packed, 0));
        assertEquals(15 << 4, FireBlockLight.with(0, 15));
    }
}
