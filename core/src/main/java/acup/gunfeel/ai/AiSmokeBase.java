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

    /** off only for the stands' "before" */
    public static boolean on = true;
    /** the stands: smoke grenades thrown, and of them those that let smoke out (a cloud, or more to one there) */
    public static int thrown, clouds;
    /** the stands: falls back with no smoke, by why (WHY) */
    public static final int[] skipped = new int[6];
    public static final String[] WHY = {"off or none left", "not ready", "smoke off", "threat near or its squad's a while ago", "no throw planned this tick", "no throw there"};

    private AiSmokeBase() {
    }

    interface Staff<B extends AiBotBase, S, V> {
        /** 26.2: AiSmokeBase.on. */
        boolean on();
        /** 26.2: AiSmoke.ready(). */
        boolean ready();
        /** 26.2: SmokeClouds.enabled(). */
        boolean enabled();
        /** 26.2: AiWater.swims(bot.mob). */
        boolean swims(B bot);
        /** 26.2: AiSoldier.noSmoke(why). */
        boolean noSmoke(int why);
        /** 26.2: AiSoldier.lastSmoke. */
        long lastSmoke(S s);
        /** 26.2: AiSoldier.lastSmoke = tick. */
        void lastSmoke(S s, long tick);
        /** 26.2: AiSoldier.throwUntil. */
        long throwUntil(S s);
        /** 26.2: AiSoldier.throwUntil = tick + THROW_TICKS. */
        void throwUntil(S s, long tick);
        /** 26.2: AiSoldier.THROW_TICKS. */
        int throwTicks();
        /** 26.2: AiSquads.of(bot), then its bots, null without a squad. */
        java.util.@org.jspecify.annotations.Nullable Collection<B> squad(B bot);
        /** 26.2: bot.brain instanceof AiSoldier, else null. */
        @org.jspecify.annotations.Nullable S soldier(B bot);
        /** 26.2: AiGrenades.mayPlan(level, tick), including its budget write. */
        boolean mayPlan(Object level, long tick);
        /** 26.2: AiGrenades.plan(level, bot.mob, at, true, 0); the original Throw object. */
        @org.jspecify.annotations.Nullable Object plan(Object level, B bot, V at);
        /** 26.2: AiGrenades.plan(level, bot.mob, at, true, 0, force); the original Throw object. */
        @org.jspecify.annotations.Nullable Object plan(Object level, B bot, V at, double force);
        /** 26.2: AiSmoke.toss(level, bot.mob, th). */
        void toss(Object level, B bot, Object th);
        /** 26.2: AiSmoke.toss(level, bot.mob, th, force). */
        void toss(Object level, B bot, Object th, double force);
        /** 26.2: AiSmoke.force(far). */
        double force(double far);
        /** 26.2: AiAdapter.keepSmokes(bot). */
        void keepSmokes(B bot);
        /** 26.2: AiSoldier.smoked++. */
        void smoked(S s);
        /** 26.2: bot.gunner.reloading(). */
        boolean reloading(B bot);
        /** 26.2: bot.gunner.fire(false). */
        void ceaseFire(B bot);
        /** 26.2: AiVoice.say(level, bot, SMOKE_OUT, tick). */
        void say(Object level, B bot, long tick);
        /** 26.2: AiSoldier.event. */
        void event(S s, B bot, long tick, String text);
        /** 26.2: new Vec3(x, y, z). */
        V vector(double x, double y, double z);
        /** 26.2: Vec3.x. */
        double x(V v);
        /** 26.2: Vec3.z. */
        double z(V v);
    }

    static <B extends AiBotBase, S, V> boolean smoke(Staff<B, S, V> staff, S self, B bot, Object level, V threat, long tick) {
        if (!staff.on() || bot.smokes <= 0 || staff.swims(bot)) return staff.noSmoke(0);
        if (!staff.ready()) return staff.noSmoke(1);
        if (!staff.enabled()) return staff.noSmoke(2);
        double dx = staff.x(threat) - bot.body.x(), dz = staff.z(threat) - bot.body.z(), d = Math.hypot(dx, dz);
        if (d < NEAR || tick - staff.lastSmoke(self) < GAP) return staff.noSmoke(3);
        java.util.Collection<B> s = staff.squad(bot);
        if (s != null) for (B o : s)
            if (o != bot) {
                S os = staff.soldier(o);
                if (os != null && tick - staff.lastSmoke(os) < GAP) return staff.noSmoke(3);
            }
        if (!staff.mayPlan(level, tick)) return staff.noSmoke(4);
        double r = aim(d);
        Object th = staff.plan(level, bot, staff.vector(bot.body.x() + dx / d * r, bot.body.y(), bot.body.z() + dz / d * r));
        if (th == null) return staff.noSmoke(5);
        staff.toss(level, bot, th);
        bot.smokes--;
        staff.keepSmokes(bot);
        staff.lastSmoke(self, tick);
        staff.throwUntil(self, tick + staff.throwTicks());
        staff.smoked(self);
        staff.say(level, bot, tick);
        return true;
    }

    static <B extends AiBotBase, S, V> boolean smokeOver(Staff<B, S, V> staff, S self, B bot, Object level, V at, long tick) {
        if (!staff.on() || bot.smokes <= 0 || staff.swims(bot) || !staff.ready() || !staff.enabled()) return false;
        if (tick < staff.throwUntil(self) || staff.reloading(bot) || !staff.mayPlan(level, tick)) return false;
        double force = staff.force(Math.hypot(staff.x(at) - bot.body.x(), staff.z(at) - bot.body.z()));
        Object th = staff.plan(level, bot, at, force);
        if (th == null) return false;
        staff.toss(level, bot, th, force);
        bot.smokes--;
        staff.keepSmokes(bot);
        staff.lastSmoke(self, tick);
        staff.throwUntil(self, tick + staff.throwTicks());
        staff.smoked(self);
        staff.ceaseFire(bot);
        staff.say(level, bot, tick);
        staff.event(self, bot, tick, "smoke onto the far bank for its wave");
        return true;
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
