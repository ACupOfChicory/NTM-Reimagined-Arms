package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The healing rules as the game asks them, counted by core, are what 26.2's HealFight and BalanceKit counted: their code is kept here as it was. */
class HealFightSameTest {
    /** 26.2's HealFight and BalanceKit before the move, an event's end put by what is left of its heal: NaN for one not touched. */
    private static final class Old {
        final HealRule rule = new HealRule(HurtNumbers::get);

        boolean fighting(UUID who, long now) {
            return HurtDoorBase.on() && rule.fighting(who, now);
        }

        void lost(HurtDoorBase.Loss loss, UUID who, long now) {
            if (HealRule.fights(loss)) rule.struck(who, now);
            else rule.hurt(who, now);
        }

        int waits(UUID who, long now) {
            return HurtDoorBase.on() ? rule.waits(who, now) : 0;
        }

        int @Nullable [] awesome() {
            if (!HurtDoorBase.on()) return null;
            double[] v = HurtNumbers.get().row("heal", "awesome");
            return v == null ? null : new int[] {(int) v[0] - 1, (int) (v[1] * 20)};
        }

        float heals(UUID who, long now, float hp) {
            HealRule.Source source = HealRule.source();
            if (source == HealRule.Source.COUNTED) return Float.NaN;
            float left = 0F;
            if (source == HealRule.Source.POTION) rule.take(who, now, rule.potion(hp));
            else if (source != HealRule.Source.FOOD && hp >= HealRule.DOSE) rule.take(who, now, rule.unknown(hp));
            else left = rule.restored(who, now, hp);
            return left;
        }

        float drink(UUID who, long now, float hp) {
            return HurtDoorBase.on() ? rule.restored(who, now, hp) : hp;
        }

        boolean feeds(UUID who, long now) {
            return !HurtDoorBase.on() || rule.feeds(who, now);
        }
    }

    private static final String[] MEDICINES = {HealRule.STIMPAK, HealRule.SUPER_STIMPAK, HealRule.MED_BAG, HealRule.IV_BLOOD, HealRule.APPLE, HealRule.ENCHANTED_APPLE, "none"};
    private static final HurtWhat[] WHAT = {null, HurtWhat.once("mine_ap"), HurtWhat.blade("syringe_metal_stimpak"), HurtWhat.blade("schrabidium_sword"), HurtWhat.burn("fire")};

    private final Old old = new Old();
    private boolean on;

    @BeforeEach
    void open() {
        HurtDoorBase.open(() -> on);
        on = true;
        assertTrue(HurtDoorBase.on());
        HealFightBase.clear();
    }

    @AfterEach
    void shut() {
        on = true;
        HealFightBase.clear();
        HurtDoorBase.open(null);
    }

    /** four players hurt, healed, fed and dosed at random for ten minutes of the game, the door shut now and then */
    @Test
    void aLongFight() {
        Random r = new Random(1710);
        UUID[] who = {new UUID(0, 1), new UUID(0, 2), new UUID(0, 3), new UUID(0, 4)};
        var by = HurtDoorBase.By.values();
        var sources = HealRule.Source.values();
        int held = 0, given = 0, waited = 0;
        for (long now = 0; now < 12_000; now++) {
            on = now % 3000 < 2700;
            UUID p = who[r.nextInt(who.length)];
            String at = "tick " + now;
            long tick = now;
            switch (r.nextInt(12)) {
                case 0 -> {
                    var loss = new HurtDoorBase.Loss(null, by[r.nextInt(by.length)], null, WHAT[r.nextInt(WHAT.length)], true, 1F, 0F, 0F);
                    if (r.nextInt(6) == 0) {
                        old.lost(loss, p, now);
                        HealFightBase.lost(loss, p, now);
                    }
                }
                case 1 -> {
                    String id = MEDICINES[r.nextInt(MEDICINES.length)];
                    old.rule.take(p, now, old.rule.dose(id));
                    HealFightBase.take(p, now, id);
                }
                case 2 -> {
                    if (r.nextInt(40) == 0) {
                        if (HurtDoorBase.on()) old.rule.forget(p);
                        HealFightBase.back(p);
                    }
                }
                case 3 -> assertEquals(old.drink(p, now, 0.7F), HealFightBase.drinks(p, now, 0.7F), at);
                case 4 -> assertEquals(old.feeds(p, now), HealFightBase.feeds(p, now), at);
                case 5 -> assertEquals(old.rule.restored(p, now, old.rule.regen("bismuth")), HealFightBase.bySet(p, now, "bismuth"), at);
                default -> {
                    float hp = new float[] {0F, 0.3F, 1F, 1.99F, 2F, 4F, 8F, 20F}[r.nextInt(8)];
                    int s = r.nextInt(sources.length + 1);
                    float[] got = new float[2];
                    HealFightBase.from(s == sources.length ? null : sources[s], () -> {
                        got[0] = old.heals(p, tick, hp);
                        got[1] = HealFightBase.heals(p, tick, hp);
                    });
                    assertEquals(Float.isNaN(got[0]) ? hp : got[0], got[1], at);
                    if (got[1] < hp) held++;
                    else given++;
                }
            }
            if (now % 200 == 0) {
                if (HurtDoorBase.on()) old.rule.sweep(now);
                HealFightBase.sweep(now);
            }
            for (UUID one : who) {
                assertEquals(old.fighting(one, now), HealFightBase.fighting(one, now), at);
                int waits = old.waits(one, now);
                assertEquals(waits, HealFightBase.waits(one, now), at);
                assertEquals((waits + 19) / 20, HealFightBase.seconds(waits));
                if (waits > 0) waited++;
                assertEquals(old.rule.step(one), HealFightBase.rule().step(one), at);
            }
        }
        assertTrue(held > 500 && given > 500 && waited > 500, held + " held, " + given + " given, " + waited + " waited");
    }

    @Test
    void theRest() {
        for (boolean open : new boolean[] {true, false}) {
            on = open;
            int[] was = old.awesome(), is = HealFightBase.awesome();
            assertArrayEquals(was, is == null ? null : new int[] {is[0] - 1, is[1]});
            assertEquals(open, is != null);
        }
        for (double points = 0; points < 90; points += 0.5) assertEquals((float) HealRule.eased(points, old.rule.bonus()), HealFightBase.hearts(points));
        HealFightBase.fed(() -> assertEquals(HealRule.Source.FOOD, HealRule.source()));
        HealFightBase.potion(() -> assertEquals(HealRule.Source.POTION, HealRule.source()));
        assertEquals(null, HealRule.source());
    }
}
