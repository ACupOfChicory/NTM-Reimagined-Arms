package acup.gunfeel;

import com.hbm.config.ServerConfig;

import acup.gunfeel.compat.Feature;

/**
 * Whether damage is the mod's to change. NTM 1.7.10's DAMAGE_COMPATIBILITY_MODE (hbmServer.json, false by default; 26.2
 * has none) hurts through the game's own attackEntityFrom, for other mods that watch it. With it on the mod leaves all
 * damage to NTM: no formula, scheme, pools, cap nor head multiplier of ours, and one line in the log says so.
 */
public final class DamageMode {
    private static volatile boolean told;

    private DamageMode() {
    }

    /** read at each hurt: /ntmserver reload changes it in a running game */
    public static boolean ours() {
        boolean ntms = ServerConfig.DAMAGE_COMPATIBILITY_MODE.get();
        if (ntms != told) {
            told = ntms;
            if (ntms) GunFeel.LOGGER.warn("NTM's DAMAGE_COMPATIBILITY_MODE is on: the mod changes no damage (no armour balance, immunity pools, damage cap or head multiplier), NTM's own numbers stay");
        }
        return !ntms;
    }

    /** the balance's feature is on and damage is the mod's (26.2: BalanceOn.ON) */
    static boolean balance() {
        return Feature.BALANCE.on() && ours();
    }
}
