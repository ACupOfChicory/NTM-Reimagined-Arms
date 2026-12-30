package acup.gunfeel;

import org.jspecify.annotations.Nullable;

import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.items.weapon.sedna.GunConfig;
import com.hbm.items.weapon.sedna.Receiver;
import com.hbm.items.weapon.sedna.factory.Lego;

import acup.gunfeel.HurtNumbers.Facts;
import acup.gunfeel.HurtNumbers.Shot;
import acup.gunfeel.gl54.GrenadeType;

import net.minecraft.world.item.ItemStack;

/**
 * What the one balance says of a shot of the gun in the hand as it is, with its mods and its wear: for its tooltip
 * (BalanceTips) and for the ammo menu (RadialMenu).
 */
final class ShotTips {
    private ShotTips() {
    }

    /**
     * {@code shot}: the balance's line, null for a round that hurts nobody by itself (smoke, gas, what only calls something
     * down); {@code strong}, {@code count}, {@code piece} as HurtTips.press has them
     */
    record Told(@Nullable Shot shot, double strong, int count, double piece) {
        static final Told NONE = new Told(null, 0, 0, 0);
    }

    /**
     * {@code own}: the receiver of {@code stack}; {@code bought}, {@code made}: the same gun and receiver as they are made.
     * null: nothing is known of the gun, NTM's own numbers stay.
     */
    static @Nullable Told told(ItemStack stack, ItemStack bought, GunConfig config, int index, Receiver own, Receiver made, BulletConfig round) {
        // a row's line is of the damage it has
        ItemStack plain = StackRows.alike(stack, bought);
        String gun = StackRows.name(stack, BalanceFinal.Reads.gunName0(stack.getItem()));
        float base = made.getBaseDamage(plain), split = made.getSplitProjectiles(plain);
        if (gun == null || !(base > 0) || !(split > 0)) return null;
        HurtWhat what = HurtWhat.shot(gun + "." + BalanceFinal.ammoName(round), false, false);
        HurtNumbers n = HurtNumbers.get();
        boolean line = n.has(what.name(), what.ammo());
        // smoke and gas have no blast; a nuclear round has no damage of its own, its blast is in the table
        if (!(round.damageMult > 0) && !line || round instanceof GrenadeType g && (g.grenade() == null || g.grenade().damage == null)) return Told.NONE;
        // the table's line is of the gun as it is made: its mods, its wear and the world's data are what is left to count
        double strong = own.getBaseDamage(stack) / base * (own.getSplitProjectiles(stack) / split);
        if (config.getDurability(stack) > 0) strong *= Lego.getStandardWearDamage(stack, config, index);
        //? if >=26 {
        if (line) strong *= ((ReceiverAccess) (Object) made).gunfeel$timesByData();
        //?}
        BulletConfig drops = NtmApi.drops(round);
        return new Told(n.shot(what.name(), what.ammo(), new Facts(null, base * round.damageMult, 0)), strong,
                drops == null ? 0 : drops.projectilesMax, drops == null ? 0 : drops.damageMult);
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
        if (t == null) return ntm;
        float armored = t.shot() != null ? (float) HurtTips.armored(HurtNumbers.get(), t.shot(), t.strong(), t.count(), t.piece()) : round instanceof GrenadeType ? Float.NaN : 0F;
        if (ntm != null) return ntm.armored(armored);
        // the GL-54's own figures are its grenades' (GrenadeKind): the look has them
        return round instanceof GrenadeType g && g.grenade() != null ? new AmmoStats(g.grenade().perShot, 1F, 1F, 0F, 0F, armored) : null;
    }
}
