package acup.gunfeel.ai;

import acup.gunfeel.GameMath;
import acup.gunfeel.ReaimTimes;
import acup.gunfeel.host.NtmGrenades;

/**
 * Smoke on a fall back, what of it is no game's (stage3-plan 3.3b): how many smoke grenades a bot carries, how far
 * towards the threat the burst goes and how hard it is thrown. The grenade itself, its mark and its cloud are the
 * version's (26.2: AiSmoke, MixinAiSmoke). Server thread.
 */
public final class AiSmokeBase {
    /** the server setting: how many a bot carries */
    public static final String KEY = "aiSmokes";
    /** the burst this share of the way to the threat, from MIN to MAX blocks off */
    public static final double SHARE = 0.5, MIN = 5, MAX = 10;
    /**
     * thrown this hard, blocks a tick (a frag's 1: its nearest burst, a lob, some 16 blocks off), with NTM's impact fuze
     * (it goes off where it first hits a block from half a second on): a lob lands 5 to 10 blocks off and stays there
     */
    public static final double FORCE = 0.55;
    /** none with the threat nearer than this, blocks (no time for the cloud) */
    public static final double NEAR = 8;
    /** none again by it or its squad for this many ticks (35 seconds: a cloud now and then, the frags the more) */
    public static final int GAP = 700;

    private AiSmokeBase() {
    }

    /** smoke grenades a mob new to the AI carries: the server setting, read once */
    public static int stock() {
        return stock(ReaimTimes.number(KEY, 1F));
    }

    /** smoke grenades a mob new to the AI carries, the setting read as this */
    public static int stock(float setting) {
        return Math.max(0, Math.min(4, Math.round(setting)));
    }

    /** how far towards a threat this far off it aims the burst, blocks */
    public static double aim(double threat) {
        return GameMath.clamp(threat * SHARE, MIN, MAX);
    }

    /**
     * as hard as it must be thrown to burst this far off: FORCE to MAX blocks, harder farther (a throw's reach grows
     * with the square of its speed), a frag's at most (NtmGrenades.fragForce)
     */
    public static double force(NtmGrenades guns, double far) {
        return GameMath.clamp(FORCE * Math.sqrt(far / MAX), FORCE, guns.fragForce());
    }
}
