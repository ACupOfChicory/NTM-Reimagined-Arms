package acup.gunfeel;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

// powerArmorSpread and powerArmorRecoil (the balance's tiers, BalanceKeys): NTM's power armour holds the gun
// steadier and takes up part of the recoil, the later the set the more. Power armour is a chestplate NTM makes as a
// battery-powered suit (ArmorFSBPowered): T-51, AJR, AJRO, RPA, NCRPA, BJ (with or without the jetpack), Envsuit, HEV,
// FAU, DNS; Trenchmaster is on the table too. Not the fuelled steam and diesel suits nor Security; the chestplate is
// enough (it carries the arms), charged or not. The spread is the server's (Spread, any shooter); the recoil is drawn by
// the client (the camera kick, the gun model kick the arms follow, NTM's own recoil animation) by the server's numbers:
// it is the mod's balance, not a player's setting.
public final class PowerArmor extends PowerArmorBase {
    private PowerArmor() {
    }

    /**
     * The share of the spread moving, the air and the bloom add for this shooter with this gun: 1 out of the sets. In
     * order: the gun's own {@code <gun>.powerArmorSpread}; {@code powerArmorSpread.<set>}; for a power armour chestplate
     * with no line {@code powerArmorSpread} (0.5).
     */
    public static float spread(EntityLivingBase e, String gun) {
        return share(e, "powerArmorSpread", gun);
    }

    /** {@code <gun>.<key>}, {@code <key>.<set>}, {@code <key>} for power armour with no line; 1 out of the sets */
    static float share(EntityLivingBase e, String key, String gun) {
        if (e == null) return 1F;
        ItemStack chest = e.getEquipmentInSlot(3);
        if (chest == null) return 1F;
        String set = BalanceArmor.setOf(chest, 1);
        float line = set == null ? Float.NaN : ReaimTimes.number(key + "." + set, TIERS.getOrDefault(set, Float.NaN));
        if (Float.isNaN(line) && !worn(e)) return 1F;
        float k = gun == null ? Float.NaN : ReaimTimes.number(gun + "." + key, Float.NaN);
        if (Float.isNaN(k)) k = Float.isNaN(line) ? ReaimTimes.number(key, NO_LINE) : line;
        return factor(true, k, false);
    }

    public static boolean worn(EntityLivingBase wearer) {
        ItemStack chest = wearer == null ? null : wearer.getEquipmentInSlot(3);
        return chest != null && ArmorSuitsPort.powered(chest.getItem());
    }

    // the recoil multiplier: 1 out of the sets; in one the share, 0..1, and no lower than half for the camera on a
    // server that sets a minimum (cameraScaleMin), so the armour does not take the kick under it

    /** the recoil's share in the wearer's set: powerArmorRecoil.<set>, else powerArmorRecoil for power armour (0.5) */
    public static float recoil(EntityPlayer player) {
        return share(player, "powerArmorRecoil", null);
    }

    public static float cameraRecoil(EntityPlayer player) {
        return factor(true, recoil(player), ReaimTimes.number("cameraScaleMin", 0F) > 0F);
    }
}
