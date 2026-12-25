package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.hbm.handler.resistance.DamageCategory;

// core's names of NTM's categories (BalanceArmorBase.CAT_*) are this NTM's (NtmApi.damageCategory gives them by name)
class HurtCategoriesTest {
    @Test
    void ntms() {
        assertEquals(DamageCategory.EXPL.name(), BalanceArmorBase.CAT_EXPLOSION);
        assertEquals(DamageCategory.FIRE.name(), BalanceArmorBase.CAT_FIRE);
        assertEquals(DamageCategory.PHYS.name(), BalanceArmorBase.CAT_PHYSICAL);
        assertEquals(DamageCategory.EN.name(), BalanceArmorBase.CAT_ENERGY);
    }
}
