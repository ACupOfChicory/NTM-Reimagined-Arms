package acup.ntmarms.gl54;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.hbm.items.weapon.sedna.GunBaseNTItem.GunState;
import com.hbm.render.anim.AnimationEnums.GunAnimation;

// The numbers of the GL-54's HUD (Gl54Hud): the number and its colour, LOW AMMO, the reserve, the reload bar.
class Gl54HudTest {
    @Test
    void numberIsTheGrenadesInTheGunInTheirColour() {
        Gl54Hud.Model m = Gl54Hud.model(8, "airburst", 21, -1F);
        assertEquals("008", m.big());
        assertEquals("0021", m.small());
        assertEquals(GrenadeKind.AIRBURST.argb(), m.color());
        assertFalse(m.dim());
        assertFalse(m.lowAmmo());
        assertEquals("\u221E", Gl54Hud.model(8, "he", acup.ntmarms.host.NtmGunHud.INFINITE_ROUNDS, -1F).small(), "the universal bag");
    }

    @Test
    void lowAmmoAtThreeNotRed() {
        for (int n = 0; n <= 3; n++) {
            Gl54Hud.Model m = Gl54Hud.model(n, "he", 5, -1F);
            assertTrue(m.lowAmmo(), "count " + n);
            assertTrue(m.color() != Gl54Hud.LOW_COLOR);
        }
        assertFalse(Gl54Hud.model(4, "he", 5, -1F).lowAmmo());
        assertEquals(0xFFFFFFFF, Gl54Hud.model(0, "he", 5, -1F).color(), "nothing to fire: white");
        assertFalse(Gl54Hud.model(0, "he", 5, 0.5F).lowAmmo(), "not while reloading");
    }

    @Test
    void blinks() {
        assertTrue(Gl54Hud.blinkOn(0));
        assertTrue(Gl54Hud.blinkOn(399));
        assertFalse(Gl54Hud.blinkOn(400));
        assertTrue(Gl54Hud.blinkOn(800));
    }

    @Test
    void reloadBarRunsFromTheBeginCueThroughTheEndCue() {
        // not empty: 28 + 12 = 40 ticks
        assertEquals(0F, Gl54Gun.reloadFrac(GunAnimation.RELOAD, 0, GunState.RELOADING, false));
        assertEquals(14F / 40F, Gl54Gun.reloadFrac(GunAnimation.RELOAD, 14, GunState.RELOADING, false), 1e-6);
        assertEquals(28F / 40F, Gl54Gun.reloadFrac(GunAnimation.RELOAD_END, 0, GunState.DRAWING, false), 1e-6);
        assertEquals(39F / 40F, Gl54Gun.reloadFrac(GunAnimation.RELOAD_END, 11, GunState.DRAWING, false), 1e-6);
        // an empty gun: 50 ticks, the handle at the end
        assertEquals(28F / 50F, Gl54Gun.reloadFrac(GunAnimation.RELOAD_END, 0, GunState.DRAWING, true), 1e-6);
        assertEquals(45F / 50F, Gl54Gun.reloadFrac(GunAnimation.RELOAD_END, 17, GunState.DRAWING, true), 1e-6);
        // over, or a stale cue
        assertEquals(-1F, Gl54Gun.reloadFrac(GunAnimation.RELOAD_END, 12, GunState.DRAWING, false));
        assertEquals(-1F, Gl54Gun.reloadFrac(GunAnimation.RELOAD_END, 5, GunState.IDLE, false));
        assertEquals(-1F, Gl54Gun.reloadFrac(GunAnimation.CYCLE, 5, GunState.RELOADING, false));
    }

    @Test
    void reloadDimsTheNumberAndFillsTheBar() {
        Gl54Hud.Model m = Gl54Hud.model(8, "he", 0, 0.5F);
        assertTrue(m.dim());
        assertEquals(0.5F, m.bar());
        assertEquals("0000", m.small());
    }
}
