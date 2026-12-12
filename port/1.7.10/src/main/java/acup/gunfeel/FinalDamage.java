package acup.gunfeel;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.gas.GasModel;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.DamageSource;

/**
 * A hurt's damage after all the armour, before absorption: 26.2's LivingDamageEvent.Pre, which 1.7.10 has not. Called
 * from the three places that take health off: the game's EntityLivingBase.damageEntity, EntityPlayer's own one, and
 * NTM's EntityDamageUtil.damageEntityNT with its older twin (MixinLivingFinalDamage, MixinPlayerFinalDamage,
 * MixinNtmFinalDamage). A system that changes damage here has its line in {@link #of}, in the order of 26.2's listeners.
 *
 * <p>26.2's MixinVanillaBack is spread: the points of the combat sets that a hit of the formula does not meet
 * (balance.vanilla0), balance.fbiArmor and a mob's own points are counted by the armour where the game sums the points.
 * 1.7.10's points are the pieces' own, not an attribute, so there is nothing to take off and give back, and it has no
 * toughness: what 26.2 does to toughness has no counterpart. The acid's corrosion is here ({@link #armor}): points take
 * 4% each off a hit on 1.7.10, so (1 - K) of the points is (1 - K) of what they took off. That holds for Forge's special
 * armour too, which has no points to cut.
 */
public final class FinalDamage {
    /** what the gas tells the damage; set by the gas's part, none until then */
    public interface Gas {
        /** the hurt under way is the gas's (26.2: GasServer.gasNow) */
        boolean now();

        /** the acid's corrosion K of its armour (26.2: GasServer.corrosion) */
        float corrosion(EntityLivingBase target);
    }

    public static volatile @Nullable Gas gas;

    private FinalDamage() {
    }

    static boolean gasNow() {
        Gas g = gas;
        return g != null && g.now();
    }

    static float corrosion(EntityLivingBase target) {
        Gas g = gas;
        return g == null ? 0F : g.corrosion(target);
    }

    /** what is left of {@code before} once armour that left {@code after} of it has been eaten by the acid */
    public static float armor(EntityLivingBase target, float before, float after) {
        if (!(before > after) || target.worldObj.isRemote) return after;
        float k = corrosion(target);
        return k > 0F ? before - GasModel.corrode(before - after, k) : after;
    }

    /** {@code raw}: the hurt as it came in; {@code damage}: what the armour and the potions left of it */
    public static float of(EntityLivingBase target, DamageSource source, float raw, float damage) {
        if (target.worldObj.isRemote) return damage;
        return DamageCap.damage(target, source, raw, HeadDamage.afterArmor(target, damage));
    }

    /**
     * The hurt is over. On 26.2 a hurt of which nothing is left still comes to the cap, which gives back what NTM's
     * shield took over it; 1.7.10 returns as soon as nothing is left.
     */
    public static void over(EntityLivingBase target, DamageSource source, float raw) {
        if (!target.worldObj.isRemote) DamageCap.nothingLeft(target, source, raw);
    }
}
