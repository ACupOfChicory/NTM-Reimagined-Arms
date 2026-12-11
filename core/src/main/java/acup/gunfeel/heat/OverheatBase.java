package acup.gunfeel.heat;

import acup.gunfeel.GameMath;
import acup.gunfeel.ReaimTimes;

/**
 * The numbers of a barrel's heat (the heat kept on the gun and the game's: heat.Overheat in 26.2). A barrel's heat on
 * the two guns that fire long from one barrel: the M2 and the AM-180 (the minigun turns its barrels as the real one
 * does, so it is left as it is). Heat goes from 0 to 1: each shot adds the gun's own share (times the
 * server's gunOverheat), it cools by Newton, TAU in the air, TAU_WET in water or rain. It is kept on the gun (two of
 * NTM's values beside its wear: the heat and the tick it was so) and worked out as it is read, so a gun cools in a
 * chest or on the ground as well as in hand, with nothing ticking it.
 * <p>
 * What it does, from these heats up:
 * <ul>
 * <li>SPREAD_FROM: the shot spreads more, at 1 by SPREAD_MAX times the gun's own spread over it;</li>
 * <li>WEAR_FROM: the barrel wears faster, at 1 WEAR_MAX times a shot's wear;</li>
 * <li>the AM-180 (open bolt, no round waits in a hot chamber): JAM_FROM, a stoppage in the burst, at 1 JAM_MAX a shot;</li>
 * <li>the M2 (closed bolt: a round sits in the hot chamber after the trigger is let go): COOK_FROM, the round goes off on
 * its own COOK_DELAY ticks after, at 1 COOK_MAX of the times it stops.</li>
 * </ul>
 * The numbers by the real guns: an M2's barrel is dangerously hot after some 180 rounds in one burst (here 18 s at NTM's
 * 600 a minute), while its sustained 40 a minute keeps it at about a quarter; an AM-180's light barrel takes a 177-round
 * pan to about half, a second pan straight after to 0.8, the third to the top (the balance's slower one with 60 rounds as
 * much a magazine).
 */
public class OverheatBase {
    OverheatBase() {
    }

    public enum Gun {
        M2("hbm:gun_m2", 1F / 155F, 2, 7),
        AM180("hbm:gun_am180", 1F / 365F, 1, 15);

        public final String id;
        /** heat a shot adds at NTM's own rate of fire */
        public final float perShot;
        /** NTM's ticks between shots, which perShot is for */
        public final int delay;
        /** an AI bot's longest burst once the barrel is warm (AI_SHORT) */
        public final int aiBurst;

        Gun(String id, float perShot, int delay, int aiBurst) {
            this.id = id;
            this.perShot = perShot;
            this.delay = delay;
            this.aiBurst = aiBurst;
        }
    }

    /** cooling, ticks for the heat to fall to 1/e: 60 s in the air, 15 s in water or rain */
    public static final float TAU = 1200F, TAU_WET = 300F;
    public static final float SPREAD_FROM = 0.5F, SPREAD_MAX = 3F;
    public static final float WEAR_FROM = 0.6F, WEAR_MAX = 5F;
    public static final float JAM_FROM = 0.7F, JAM_MAX = 0.1F;
    public static final float COOK_FROM = 0.9F, COOK_MAX = 0.5F;
    public static final int COOK_DELAY_MIN = 10, COOK_DELAY_MAX = 40;
    /** smoke from the muzzle, a hiss */
    public static final float SMOKE_FROM = 0.5F, HISS_FROM = 0.8F;
    /** AI bots: shorter bursts and longer pauses from AI_SHORT; at AI_WAIT a bot holds fire until the barrel is at AI_RESUME */
    public static final float AI_SHORT = 0.6F, AI_WAIT = 0.85F, AI_RESUME = 0.5F;

    static final String KEY_HEAT = "gunfeel_heat", KEY_TICK = "gunfeel_heat_t";
    static final String KEY_JAM = "gunfeel_heat_jam", KEY_COOK = "gunfeel_heat_cook", KEY_ROLLED = "gunfeel_heat_rolled";
    /** the tick of the gun's last shot, low 31 bits (the heat's own tick moves on as water cools it too) */
    static final String KEY_SHOT = "gunfeel_heat_shot";
    /** water and rain: cooled faster this often, ticks */
    static final int WET_EVERY = 10;
    /** the hiss of a hot gun in hand, ticks between */
    static final int HISS_EVERY = 20;

    /** at the top heat, NTM's smoke after a shot (Lego.handleStandardSmoke) this much longer (M2 2 s, AM-180 3 s), ms */
    static final int SMOKE_EXTRA = 8000;

    /** how much longer NTM's smoke after a shot hangs on from a barrel this hot, ms: from SMOKE_FROM up to SMOKE_EXTRA */
    public static int smokeExtraMillis(float h) {
        return Math.round(SMOKE_EXTRA * ramp(h, SMOKE_FROM, 1F));
    }

    /** 0 below from, 1 at to and over, a line between */
    public static float ramp(float h, float from, float to) {
        return GameMath.clamp((h - from) / (to - from), 0F, 1F);
    }

    /** heat after this many ticks of cooling with this time constant */
    public static float cooled(float h, long ticks, float tau) {
        if (ticks <= 0) return h;
        return h * (float) Math.exp(-ticks / (double) tau);
    }

    /**
     * the heat after a shot at this heat (the server's scale on the share), the gun firing one in this many ticks: a gun
     * firing slower than NTM's (the balance's AM-180, one in 3 with 60 rounds) puts as much more heat into each, so a
     * magazine emptied heats it as much
     */
    public static float afterShot(float h, Gun gun, float scale, int delay) {
        return Math.min(1F, h + gun.perShot * scale * Math.max(1, delay) / gun.delay);
    }

    /** spread added at this heat to a gun of this innate spread */
    public static float spreadAdd(float h, float innate) {
        return innate * SPREAD_MAX * ramp(h, SPREAD_FROM, 1F);
    }

    /** a shot's wear at this heat, times */
    public static float wearMult(float h) {
        return 1F + (WEAR_MAX - 1F) * ramp(h, WEAR_FROM, 1F);
    }

    /** the chance a shot of this gun at this heat jams the next (the AM-180 only) */
    public static float jamChance(Gun gun, float h) {
        return gun == Gun.AM180 ? JAM_MAX * ramp(h, JAM_FROM, 1F) : 0F;
    }

    /** the chance the round left in the chamber goes off as the trigger is let go at this heat (the M2 only) */
    public static float cookChance(Gun gun, float h) {
        return gun == Gun.M2 ? COOK_MAX * ramp(h, COOK_FROM, 1F) : 0F;
    }

    /** the server's gunOverheat: heat a shot times this (0 off) */
    public static float scale() {
        return Math.max(0F, ReaimTimes.number("gunOverheat", 1F));
    }

    // the server's heat as NTM ticks the gun (heat.OverheatServer): its decisions, by numbers; what it reads and writes
    // on the gun, its random rolls and their conditions stay with the caller

    /** a tick as the gun keeps it: its low 31 bits */
    static int low(long tick) {
        return (int) (tick & 0x7FFFFFFFL);
    }

    /** water or rain cools it faster at this tick (every WET_EVERY) */
    static boolean wetNow(long now) {
        return now % WET_EVERY == 0;
    }

    /** heat h cooled WET_EVERY ticks in water or rain: the air's and the water's on top, 1/TAU_WET in all */
    static float wetCooled(float h) {
        float extra = 1F / (1F / TAU_WET - 1F / TAU);
        return cooled(h, WET_EVERY, extra);
    }

    /** cooled wet, a gun in hand this hot hisses and steams */
    static boolean wetHisses(float h) {
        return h > 0.3F;
    }

    /** the hiss of a gun in hand cooled wet, its volume */
    static float wetHissVolume(float h) {
        return 0.15F + 0.35F * h;
    }

    /** the steam of a gun in hand cooled wet, its puffs */
    static int steamPuffs(float h) {
        return 1 + (int) (3 * h);
    }

    /** a hot gun in hand (over HISS_FROM) hisses at this tick: every HISS_EVERY, at its holder's own turn (its id) */
    static boolean hissNow(long now, int id) {
        return now % HISS_EVERY == id % HISS_EVERY;
    }

    /** the hiss of a hot gun in hand, its volume */
    static float hissVolume(float h) {
        return 0.06F + 0.12F * ramp(h, HISS_FROM, 1F);
    }

    /**
     * The M2's stop with no cook-off set rolls for one now: not rolled for this stop yet (the last shot's low bits) and
     * no more than 5 ticks after the shot.
     */
    static boolean cookRolls(int rolled, int lastLow, long last, long now) {
        return !(rolled == lastLow || now - last > 5);
    }

    /** a cook-off delay ticks after now, kept as its low 31 bits; 0 is none, so never 0 */
    static int cookAt(long now, int delay) {
        return Math.max(1, low(now + delay));
    }

    /** a cook-off set for tick cook (low 31 bits) goes now: not ahead of now by under a quarter of the bits (they wrap) */
    static boolean cookDue(int cook, long now) {
        int ahead = (cook - low(now)) & 0x7FFFFFFF;
        return !(ahead != 0 && ahead < 0x20000000);
    }

    /** a tick kept as its low 31 bits, put back next to now (never after it) */
    static long unwrap(int kept, long now) {
        int low = kept & 0x7FFFFFFF;
        long t = (now & ~0x7FFFFFFFL) | low;
        if (t - now > 0x40000000L) t -= 0x80000000L;
        else if (now - t > 0x40000000L) t += 0x80000000L;
        return Math.min(t, now);
    }

    /** a shot's wear (the gun's worn so far plus the round's) as the heat has it: the part the shot adds times mult */
    public static float worn(float before, float wear, float mult) {
        if (mult <= 1F || wear <= before) return wear;
        return before + (wear - before) * mult;
    }

    /** a shot's ticks to the next for its heat: the gun's own (Gun.delay) when it has no receiver to say */
    public static boolean ownDelay(Object[] receivers) {
        return receivers == null || receivers.length == 0;
    }

    // about where the muzzle is, from the eyes (ex, ey, ez) and the look (lx, ly, lz): 1.1 along the look, 0.25 to the
    // right (the look's flat normal made unit as the game's Vec3.normalize does: none under 1e-5F) and 0.25 down; each
    // sum in the game's order (eyes + look * 1.1, + right * 0.25, + (0, -0.25, 0))

    public static double muzzleX(double ex, double lx, double lz) {
        double d = right(lx, lz);
        return ex + lx * 1.1 + (d < 1.0E-5F ? 0.0 : -lz / d) * 0.25 + 0.0;
    }

    public static double muzzleY(double ey, double ly, double lx, double lz) {
        double d = right(lx, lz);
        return ey + ly * 1.1 + (d < 1.0E-5F ? 0.0 : 0.0 / d) * 0.25 + -0.25;
    }

    public static double muzzleZ(double ez, double lx, double lz) {
        double d = right(lx, lz);
        return ez + lz * 1.1 + (d < 1.0E-5F ? 0.0 : lx / d) * 0.25 + 0.0;
    }

    /** the length of the look's flat normal (-lz, 0, lx) */
    static double right(double lx, double lz) {
        return Math.sqrt(-lz * -lz + 0.0 * 0.0 + lx * lx);
    }
}
