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

    // ---- medicines, food, revivals, the most of the bonuses

    private final HealRule own = new HealRule(HurtNumbers.get());

    private static float all(HealRule rule, UUID who) {
        float got = 0F;
        for (float now = rule.step(who); now > 0F; now = rule.step(who)) got += now;
        return got;
    }

    @Test void aMedicineComesOverItsTimeAndPausesThemAll() {
        own.struck(A, 0);
        var bag = own.dose(HealRule.MED_BAG);
        assertEquals(new HealRule.Dose(16F, 240, 600), bag);
        assertTrue(own.take(A, 10, bag));
        assertEquals(16F / 240, own.step(A), 1e-5F);
        assertFalse(own.take(A, 11, own.dose(HealRule.STIMPAK)));
        assertEquals(599, own.waits(A, 11));
        assertEquals(16F - 16F / 240, all(own, A), 1e-3F);
        own.struck(A, 250);
        own.struck(A, 500);
        assertFalse(own.take(A, 609, own.dose(HealRule.STIMPAK)));
        assertTrue(own.take(A, 610, own.dose(HealRule.STIMPAK)));
        assertEquals(5F, all(own, A), 1e-4F);
    }

    @Test void thePauseIsOfTheFightAlone() {
        assertFalse(own.take(A, 0, own.dose(HealRule.STIMPAK)));
        own.struck(A, 0);
        assertTrue(own.take(A, 290, own.dose(HealRule.MED_BAG)));
        assertEquals(0, own.waits(A, 300));
        own.struck(A, 310);
        assertEquals(580, own.waits(A, 310));
    }

    @Test void unknownHealsAndPotions() {
        assertEquals(5F, own.unknown(20F).hp());
        assertEquals(3F, own.unknown(3F).hp());
        assertEquals(6F, own.potion(8F).hp(), 1e-6F);
        assertEquals(3F, own.potion(4F).hp(), 1e-6F);
        assertEquals(6F, own.potion(16F).hp(), 1e-6F);
    }

    @Test void foodWaitsEightSecondsAndForAWholeHp() {
        assertTrue(own.feeds(A, 0));
        own.struck(A, 0);
        assertFalse(own.feeds(A, 159));
        assertTrue(own.feeds(A, 160));
        assertEquals(1F, own.restored(A, 160, 1F), 1e-6F);
        assertFalse(own.feeds(A, 161));
        own.hurt(A, 200);
        assertFalse(own.feeds(A, 299));
        assertTrue(own.feeds(A, 300));
    }

    @Test void aSetsRegenerationIsHalfOfTheAllowance() {
        assertEquals(0.5F, own.share("bismuth"), 1e-6F);
        own.struck(A, 0);
        float got = 0F;
        for (int t = 0; t < 290; t++) got += own.restored(A, t, 1F, own.share("bismuth"));
        assertEquals(0.2F * 14.45F, got, 0.05F);
    }

    @Test void oneRevivalInFiveMinutesOfFighting() {
        assertTrue(own.revives(A, 0));
        own.struck(A, 0);
        assertTrue(own.revives(A, 1));
        own.revived(A, 1);
        assertFalse(own.revives(A, 2));
        // death does not end the pause, the end of the fight lets NTM's work again
        own.forget(A);
        assertTrue(own.revives(A, 3));
        own.struck(A, 4);
        assertFalse(own.revives(A, 5));
        own.sweep(5000);
        own.struck(A, 6000);
        assertFalse(own.revives(A, 6000));
        assertTrue(own.revives(A, 6001));
    }

    @Test void noRevivalInAFightWithZero() {
        HealRule none = new HealRule(HurtNumbers.parse(List.of("heal\tfight\t15", "heal\trevive_hp\t0"), "the test"));
        assertTrue(none.revives(A, 0));
        none.struck(A, 0);
        assertFalse(none.revives(A, 1));
        assertTrue(none.revives(A, 300));
        assertEquals(10F, rule.revivedHp());
    }

    @Test void theBonusesTogether() {
        assertEquals(4F, own.shield(0F, 25F));
        assertEquals(1F, own.shield(3F, 25F));
        assertEquals(0F, own.shield(60F, 25F));
        assertEquals(4F, own.shield(-6F, 25F));
        assertEquals(4F, own.yellow(0F, 0F));
        assertEquals(1F, own.yellow(1F, 2F));
        assertEquals(0F, own.yellow(4F, 4F));
    }

    @Test void aShieldOfTheGameHoldsAShare() {
        var n = HurtNumbers.get();
        assertEquals(null, HealRule.blocks(n, null));
        assertEquals(null, HealRule.blocks(n, HurtWhat.burn("fire")));
        Float strong = HealRule.blocks(n, HurtWhat.shot("amat_subtlety.bmg50_sm", false, false));
        assertTrue(strong != null && strong > 0F && strong < 0.5F, "" + strong);
    }
}
