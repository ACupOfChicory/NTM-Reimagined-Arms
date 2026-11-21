package acup.gunfeel.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

class RadialEntriesFeatureTest {
    @Test
    void radialReadsBelongOnlyToAmmoChoice() {
        assertEquals(List.of(Feature.AMMO_CHOICE), NtmApiTest.owners().get("RadialMenuEntries"));
        assertEquals(List.of(Feature.AMMO_CHOICE), NtmApiTest.owners().get("RadialMenu"));
    }
}
