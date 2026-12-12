package acup.gunfeel;

import java.util.Set;

import com.hbm.entity.projectile.EntityBulletBeamBase;
import com.hbm.util.DamageResistanceHandler;

import acup.gunfeel.compat.Feature;
import acup.gunfeel.host.Hurts;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;

/**
 * The balance's armour (server settings balanceArmor*, balanceS.*): NTM's combat sets take bullets, beams and blasts
 * (NTM's categories PHYS, EN, EXPL) by the formula C of BalanceArmorRule instead of NTM's threshold and resistance.
 *
 * <p>Put where NTM takes its threshold and resistance off a hit ({@code DamageResistanceHandler.calculateDamage}, called
 * from its LivingHurtEvent, after NTM's shield and armour mods and the electric multiplier): what comes back is the
 * formula's, the rest of the hurt goes as before (the armour's points, potions, absorption). Fire, radiation, gas,
 * nuclear blasts, falling and the rest are NTM's as they are. Anyone wearing the sets: players, NTM's mobs (FBI agents
 * in Security armour), AI bots.
 *
 * <p>A piece from the table takes its share of the body (diamond's 3/8/6/3 of 20) with its own set's result; the rest
 * of the body what NTM leaves (for a body with no piece from the table, NTM's result alone). The joke set (the
 * dineutronium ingot set) keeps NTM's numbers, but a hit keeps at least balanceRoflFloor of itself. The set is the
 * piece's name: 1.7.10's AJR, AJRO, RPA and NCRPA share a material, not a name.
 */
public final class BalanceArmor extends BalanceArmorBase {
    private BalanceArmor() {
    }

    public static Set<String> knownSets() { return BalanceArmorBase.knownSets(); }
    public static boolean knownSet(String set) { return BalanceArmorBase.knownSet(set); }

    /** the set of a piece worn in slot {@code i} (0 head .. 3 feet), or null when it is none of NTM's */
    static String setOf(ItemStack stack, int i) {
        return setOfItem(ItemNumbers.number(stack), i);
    }

    static String category(DamageSource source) { return categoryOf(source); }
    public static boolean irBeam(DamageSource source) { return irBeamOf(source); }
    static String categoryAny(DamageSource source) { return categoryAnyOf(source); }
    static boolean shot(DamageSource source) { return shotTypeOf(source); }

    public static boolean covers(EntityLivingBase target, DamageSource source) {
        return coversOf(EntityBody.of(target), source);
    }

    public static float apply(EntityLivingBase target, DamageSource source, float amount, float neg, float pen, float ntm) {
        return applyOf(EntityBody.of(target), source, amount, neg, pen, ntm);
    }

    static float takeAmount(EntityLivingBase target, float fallback) {
        return BalanceArmorBase.takeAmount(target, fallback);
    }

    static Entity floorShot(DamageSource source, boolean blast) {
        return (Entity) floorShotOf(source, blast);
    }

    /** DNS takes hits by its rating, not NTM's immunity (balance.immune.dns.mode: pool or formula; MixinBalanceDns) */
    public static boolean dnsFormula() {
        return EuphImmunityBase.dnsFormulaOf(Feature.BALANCE::on);
    }

    /** NTM's reads of a hurt for core (Hurts). 1.7.10 has no damage types: NTM's is its class's name, in any case. */
    static final class Reads {
        private Reads() {
        }

        /** NTM's fire class (an IR beam's) */
        static boolean ntmFire(DamageSource source) {
            return "fire".equalsIgnoreCase(source.damageType);
        }

        /** NTM's electric class (it counts five times on a powered chestplate) */
        static boolean ntmElectric(DamageSource source) {
            return "electric".equalsIgnoreCase(source.damageType);
        }

        /** the direct entity: living (Hurts.LIVING), NTM's beam (Hurts.NTM_BEAM) */
        static int directKind(DamageSource source) {
            Entity direct = source.getSourceOfDamage();
            return (direct instanceof EntityLivingBase ? Hurts.LIVING : 0) | (direct instanceof EntityBulletBeamBase ? Hurts.NTM_BEAM : 0);
        }

        static String ntmCategory(DamageSource source) {
            return DamageResistanceHandler.typeToCategory(source);
        }
    }
}
