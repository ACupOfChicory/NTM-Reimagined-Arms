package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

/** Healing in a fight between people: who starts one, how long it lasts, the most health it lets back in a second. */
class HealRuleTest {
    private static final UUID A = new UUID(0, 1), B = new UUID(0, 2);

    private final HealRule rule = new HealRule(HurtNumbers.parse(List.of("heal\tfight\t15", "heal\tregen_max\t0.4"), "the test"));

    private static boolean fights(HurtDoorBase.By by, HurtWhat what) {
        return HealRule.fights(new HurtDoorBase.Loss(null, by, null, what, true, 1F, 0F, 0F));
    }

    @Test void peopleTurretsAndMinesStartIt() {
        assertTrue(fights(HurtDoorBase.By.PLAYER, HurtWhat.shot("henry.m44_sp", false, false)));
        assertTrue(fights(HurtDoorBase.By.PLAYER, null));
        assertTrue(fights(HurtDoorBase.By.TURRET, null));
        assertTrue(fights(HurtDoorBase.By.THING, HurtWhat.once("mine_ap")));
    }

    @Test void mobsTheWorldFireAndOneselfDoNot() {
        for (var by : List.of(HurtDoorBase.By.MOB, HurtDoorBase.By.SELF, HurtDoorBase.By.WORLD)) assertFalse(fights(by, HurtWhat.once("mine_ap")), by.name());
        assertFalse(fights(HurtDoorBase.By.THING, HurtWhat.burn("fire")));
        assertFalse(fights(HurtDoorBase.By.THING, null));
    }

    @Test void aFriendsSyringeDoesNot() {
        assertFalse(fights(HurtDoorBase.By.PLAYER, HurtWhat.blade("syringe_metal_stimpak")));
        assertTrue(fights(HurtDoorBase.By.PLAYER, HurtWhat.blade("schrabidium_sword")));
    }

    @Test void itLastsFifteenSecondsFromTheLastHurt() {
        assertFalse(rule.fighting(A, 0));
        rule.struck(A, 0);
        assertTrue(rule.fighting(A, 299));
        assertFalse(rule.fighting(A, 300));
        assertFalse(rule.fighting(B, 1));
        rule.struck(A, 200);
        assertTrue(rule.fighting(A, 499));
        assertFalse(rule.fighting(A, 500));
    }

    @Test void outOfItEverythingComesWhole() {
        assertEquals(20F, rule.restored(A, 0, 20F));
        rule.struck(A, 0);
        assertEquals(20F, rule.restored(A, 300, 20F));
        assertEquals(20F, rule.restored(B, 1, 20F));
        assertEquals(0F, rule.restored(B, 1, -1F));
    }

    @Test void inItAllSourcesTogetherGiveNoMoreThanTheirShare() {
        rule.struck(A, 1000);
        float got = 0F;
        for (int t = 1000; t < 1200; t++) {
            if (t % 25 == 0) got += rule.restored(A, t, 1F);
            if (t % 10 == 0) got += rule.restored(A, t, 0.25F);
            if (t % 50 == 0) rule.struck(A, t);
        }
        // ten seconds of Regeneration II and of a vampire's blade
        assertTrue(got <= 4F + 1e-3F && got > 3.7F, "" + got);
    }

    @Test void aSlowRegenerationIsWhole() {
        rule.struck(A, 0);
        for (int t = 50; t < 300; t += 50) assertEquals(1F, rule.restored(A, t, 1F), 1e-3F);
    }

    @Test void theAllowanceIsNotSavedUp() {
        rule.struck(A, 0);
        assertEquals(HealRule.KEPT, rule.restored(A, 280, 20F), 1e-6F);
        assertEquals(0F, rule.restored(A, 280, 20F), 1e-6F);
    }

    @Test void aNewFightStartsFromNothing() {
        rule.struck(A, 0);
        rule.struck(A, 5000);
        assertEquals(0F, rule.restored(A, 5000, 1F));
    }

    @Test void deathEndsIt() {
        rule.struck(A, 0);
        rule.struck(B, 0);
        rule.forget(A);
        assertFalse(rule.fighting(A, 1));
        rule.sweep(100);
        assertTrue(rule.fighting(B, 100));
        rule.sweep(300);
        assertEquals(5F, rule.restored(B, 300, 5F));
    }

    @Test void theModsOwnNumbers() {
        HealRule own = new HealRule(HurtNumbers.get());
        own.struck(A, 0);
        assertTrue(own.fighting(A, 299));
        assertFalse(own.fighting(A, 300));
        assertEquals(0.4F, own.restored(A, 20, 5F), 1e-6F);
    }
}
