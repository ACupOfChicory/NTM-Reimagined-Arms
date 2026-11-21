package acup.gunfeel.ai;

import com.hbm.items.weapon.grenade.ItemGrenadeShell.EnumGrenadeShell;

import net.minecraft.util.Mth;

/**
 * The former AiSmoke's stock, aim and force (main e96baf6), word for word but for stock's setting, which is given (the
 * file is read once, by the working code): the stands compare core's AiSmokeBase with them (AiN01Alike).
 */
final class AiSmokeOld {
    static final double SHARE = 0.5, MIN = 5, MAX = 10;
    static final double FORCE = 0.55;

    private AiSmokeOld() {
    }

    /** smoke grenades a mob new to the AI carries */
    static int stock(float setting) {
        return Math.max(0, Math.min(4, Math.round(setting)));
    }

    /** how far towards a threat this far off it aims the burst, blocks */
    static double aim(double threat) {
        return Mth.clamp(threat * SHARE, MIN, MAX);
    }

    /** as hard as it must be thrown to burst this far off: FORCE to MAX blocks, harder farther (a throw's reach grows with the square of its speed), a frag's at most */
    static double force(double far) {
        return Mth.clamp(FORCE * Math.sqrt(far / MAX), FORCE, EnumGrenadeShell.FRAG.getYeetForce());
    }
}
