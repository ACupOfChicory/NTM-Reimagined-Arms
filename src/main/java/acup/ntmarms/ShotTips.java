package acup.ntmarms;

import org.jspecify.annotations.Nullable;

import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.items.weapon.sedna.GunConfig;
import com.hbm.items.weapon.sedna.Receiver;
import com.hbm.items.weapon.sedna.factory.Lego;

import acup.ntmarms.gl54.GrenadeType;

import net.minecraft.world.item.ItemStack;

/**
 * What the one balance says of a shot of the gun in the hand as it is, with its mods and its wear: for its tooltip
 * (BalanceTips) and for the ammo menu (RadialMenu).
 */
final class ShotTips extends ShotTipsBase {
    private ShotTips() {
    }

    /**
     * {@code own}: the receiver of {@code stack}; {@code bought}, {@code made}: the same gun and receiver as they are made.
     * null: nothing is known of the gun, NTM's own numbers stay.
     */
    static @Nullable Told told(ItemStack stack, ItemStack bought, GunConfig config, int index, Receiver own, Receiver made, BulletConfig round) {
        // a row's line is of the damage it has
        ItemStack plain = StackRows.alike(stack, bought);
        BulletConfig drops = NtmApi.drops(round);
        double byData = 1;
        //? if >=26 {
        byData = ((ReceiverAccess) (Object) made).ntmarms$timesByData();
        //?}
        return told(HurtNumbers.get(), new Barrel(StackRows.name(stack, BalanceFinal.Reads.gunName0(stack.getItem())), own.getBaseDamage(stack), own.getSplitProjectiles(stack),
                        made.getBaseDamage(plain), made.getSplitProjectiles(plain), config.getDurability(stack) > 0 ? Lego.getStandardWearDamage(stack, config, index) : 1F, byData),
                new Round(BalanceFinal.ammoName(round), round.damageMult, round instanceof GrenadeType g && (g.grenade() == null || g.grenade().damage == null),
                        drops == null ? 0 : drops.projectilesMax, drops == null ? 0 : drops.damageMult));
    }

    /**
     * The ammo menu's figures of {@code round} from the gun's first receiver: {@code ntm}, NTM's own (null: it has none),
     * with what the shot takes off a player in T-51
     */
    static @Nullable AmmoStats figures(ItemStack stack, BulletConfig round, @Nullable AmmoStats ntm) {
        if (!(stack.getItem() instanceof GunBaseNTItem gun) || gun.getConfigCount() == 0) return ntm;
        ItemStack plain = new ItemStack(gun);
        GunConfig config = gun.getConfig(stack, 0);
        Receiver[] own = NtmApi.receivers(config, stack), made = NtmApi.receivers(gun.getConfig(plain, 0), plain);
        Told t = own.length == 0 || made.length == 0 ? null : told(stack, plain, config, 0, own[0], made[0], round);
        // the GL-54's own figures are its grenades' (GrenadeKind): the look has them
        return figures(HurtNumbers.get(), t, ntm, round instanceof GrenadeType, round instanceof GrenadeType g && g.grenade() != null ? g.grenade().perShot : Float.NaN);
    }
}
