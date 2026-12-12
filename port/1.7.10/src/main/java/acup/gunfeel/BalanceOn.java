package acup.gunfeel;

import java.util.function.BooleanSupplier;

import com.hbm.config.ServerConfig;

import acup.gunfeel.compat.Feature;

/** The balance's feature on (Feature.BALANCE.on()) as core asks it; here also whether the balance may touch damage. */
final class BalanceOn {
    private BalanceOn() {
    }

    static final BooleanSupplier ON = Feature.BALANCE::on;

    /**
     * NTM's DAMAGE_COMPATIBILITY_MODE (hbmServer.json, off by default) sends its guns' damage another way: the mod
     * leaves all damage to NTM then.
     */
    static boolean compatibility() {
        return ServerConfig.DAMAGE_COMPATIBILITY_MODE.get();
    }

    /** the balance is on and damage is the mod's to change */
    static boolean damage() {
        return Feature.BALANCE.on() && !compatibility();
    }
}
