package acup.ntmarms;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ExplosiveRuleTest {
    @Test void contactAndBlastHaveSeparateBudgets() {
        assertEquals(25,ExplosiveRule.total(25,25,1,true),.001);
        assertEquals(36.25,ExplosiveRule.total(25,25,1.75F,true),.001);
        assertEquals(17.5,ExplosiveRule.total(25,25,.5F,true),.001);
        assertEquals(10,ExplosiveRule.total(25,25,1.75F,false),.001);
        assertEquals(26.25,ExplosiveRule.total(0,25,1.75F,true),.001);
    }
    @Test void largeImpactFamilyIsIndependentOfProjectileSpeed() {
        assertTrue(ExplosiveRule.heavyPath("ammo_standard_g40_he"));
        assertTrue(ExplosiveRule.heavyPath("ammo_standard_g40_heat"));
        assertTrue(ExplosiveRule.heavyPath("ammo_standard_rocket_he"));
        assertTrue(ExplosiveRule.heavyPath("ammo_standard_rocket_phosphorus"));
        assertFalse(ExplosiveRule.heavyPath("ammo_standard_g26_flare_supply"));
        assertFalse(ExplosiveRule.heavyPath("ammo_standard_bmg50_he"));
        for(String path:new String[]{"g12_explosive","g10_explosive","bmg50_he","r762_he","b75","b75_exp","g40_he","g40_demo","rocket_he","rocket_heat"})
            assertTrue(ExplosiveRule.wholeBlast("hbm","ammo_standard_"+path),path);
        for(String path:new String[]{"g12_shredder","b75_inc","g12"})assertFalse(ExplosiveRule.wholeBlast("hbm","ammo_standard_"+path),path);
        assertTrue(ExplosiveRule.wholeBlast("ntmarms","gl54_grenade_he"));
        assertFalse(ExplosiveRule.wholeBlast("hbm","gl54_grenade_he"));
        assertFalse(ExplosiveRule.wholeBlast("ntmarms","ammo_standard_g40_he"));
        assertTrue(ExplosiveRule.rocketPath("ammo_standard_rocket_he"));
        assertFalse(ExplosiveRule.rocketPath("ammo_standard_g40_he"));
        assertTrue(ExplosiveRule.shellPath("ammo_shell"));
        assertTrue(ExplosiveRule.shellPath("ammo_shell_w9"));
        assertFalse(ExplosiveRule.shellPath("ammo_shells"));
        assertEquals(.5F,ExplosiveRule.onSelf(true));
        assertEquals(1F,ExplosiveRule.onSelf(false));
        assertEquals(10F,ExplosiveRule.area(25F),1e-6F);
    }
    @Test void anthraxLeavesNoScorch() {
        assertTrue(ExplosiveRule.creatureOnlyPath("ammo_standard_g12_anthrax"));
        for (String path : new String[] {"ammo_standard_g12_phosphorus", "ammo_standard_g12_explosive", "ammo_standard_g12", "ammo_standard_g40_he"})
            assertFalse(ExplosiveRule.creatureOnlyPath(path), path);
    }
}
