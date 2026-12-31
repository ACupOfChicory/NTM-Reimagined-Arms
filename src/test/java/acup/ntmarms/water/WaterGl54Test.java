package acup.ntmarms.water;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import acup.ntmarms.gl54.Gl54Ammo;
import acup.ntmarms.gl54.GrenadeKind;
import acup.ntmarms.gl54.GrenadeType;

// The GL-54's grenades as the game's configs read in water: like NTM's 40 mm ones, though their ammo item is the magazine
// (what such a round then does there: core's Gl54WaterTest)
class WaterGl54Test {
    @Test
    void everyKindReadsAsA40mmGrenade() {
        for (GrenadeKind kind : GrenadeKind.values()) {
            GrenadeType type = Gl54Ammo.type(kind.key);
            assertEquals(kind, type.grenade());
            assertEquals(kind == GrenadeKind.INCENDIARY ? "ammo_standard_g40_inc" : "ammo_standard_g40_he", WaterClasses.ammoName(type), kind.key);
            assertEquals(WaterClass.GRENADE, WaterClasses.of(type), kind.key);
            assertEquals(WaterClass.Fuze.IMPACT, WaterClasses.fuze(type), kind.key);
            assertEquals(kind == GrenadeKind.INCENDIARY, WaterClasses.incendiary(type), kind.key);
        }
    }
}
