package acup.gunfeel.ammo;

import java.lang.ref.WeakReference;
import java.util.Iterator;
import java.util.Map;
import java.util.WeakHashMap;

import acup.gunfeel.CoreServices;
import acup.gunfeel.host.RubberActors;

/** Rubber effects and their weak actor state, guarded by this class's monitor. */
public class RubberServerBase {
    protected RubberServerBase() {}

    private static final class ActorsPort {
        static final RubberActors ACTORS = CoreServices.load(RubberActors.class, RubberActors.MISSING);
    }

    public static synchronized void hit(Object bullet, Object target) { hit(bullet, target, ActorsPort.ACTORS); }
    public static synchronized float[] drift(Object bot) { return drift(bot, ActorsPort.ACTORS); }
    public static synchronized boolean afraid(Object actor) { return afraid(actor, ActorsPort.ACTORS); }
    /** Whether the actor (the server's) stands dazed now: asked of every one alive every tick. */
    public static boolean dazed(Object actor) { return dazing && dazed(actor, ActorsPort.ACTORS); }
    public static synchronized void tick() { tick(ActorsPort.ACTORS); }
    public static synchronized void clear() { clear(ActorsPort.ACTORS); }
    /** Whether the actor takes fright: an undead, not a boss. */
    public static boolean undead(Object actor) { return ActorsPort.ACTORS.undead(actor); }

    /**
     * game ticks: until when slowed, when the confusion began (MIN_VALUE: none), the ends of the fear, of the daze and
     * of the time it cannot be thrown down again; whom it runs from, and where that one was last
     */
    private static final class State {
        long slowUntil = Long.MIN_VALUE, confused = Long.MIN_VALUE, fearUntil = Long.MIN_VALUE, dazedUntil = Long.MIN_VALUE, downImmune = Long.MIN_VALUE;
        WeakReference<Object> shooter;
        Object from;
        final float phase;

        State(float phase) {
            this.phase = phase;
        }

        boolean over(long now) {
            return now >= slowUntil && now >= confused + RubberRule.CONFUSE_TICKS && now >= fearUntil && now >= dazedUntil && now >= downImmune;
        }
    }

    private static final Map<Object, State> STATE = new WeakHashMap<>();
    /** someone is dazed, or was a tick ago */
    private static volatile boolean dazing;

    // ---------------------------------------------------------------- a hit

    /**
     * the slug hit {@code target} (after its damage, which may be none: the floor). A player the shooter may not harm
     * (no PvP on the server, a team's friendly fire off) gets none of it
     */
    static synchronized void hit(Object bullet, Object target, RubberActors actors) {
        Object level = actors.level(target);
        if (!actors.serverLevel(level) || !actors.alive(target)) return;
        if (actors.player(target) && (actors.spectator(target) || actors.creative(target))) return;
        Object shooter = actors.thrower(bullet);
        if (actors.player(target) && actors.player(shooter) && shooter != target && !actors.mayHarm(shooter, target)) return;
        long now = actors.gameTime(level);
        actors.push(bullet, target, shooter);
        boolean bot = actors.bot(target);
        State s = STATE.computeIfAbsent(target, k -> new State(actors.nextFloat(level) * 6.2832F));
        if (actors.serverPlayer(target) || bot) {
            s.slowUntil = now + RubberRule.SLOW_TICKS;
            s.confused = now;
            actors.slow(target, true);
            if (actors.serverPlayer(target)) actors.send(target, RubberRule.CONFUSE_TICKS);
            actors.interrupt(target);
            actors.log(level, target, "confuse");
            // a gun quicker than the fall does not hold it on the ground: only a fall that came to be starts the time without one
            if (now >= s.downImmune && actors.leg(bullet, target) && actors.fall(target, RubberRule.DOWN_TICKS)) {
                s.downImmune = now + RubberRule.DOWN_TICKS + RubberRule.DOWN_IMMUNE_TICKS;
                actors.log(level, target, "fall");
            }
        } else if (actors.undead(target)) {
            if (shooter == null) return;
            s.fearUntil = now + RubberRule.FEAR_TICKS;
            s.shooter = new WeakReference<>(shooter);
            s.from = actors.position(shooter);
            forget(target, actors);
            actors.run(target, s.from);
            actors.log(level, target, "fear");
        } else if (actors.dazes(target)) {
            s.dazedUntil = now + RubberRule.DAZE_TICKS;
            dazing = true;
            actors.daze(target);
            actors.log(level, target, "daze");
        }
    }

    private static void forget(Object mob, RubberActors actors) {
        if (actors.mob(mob)) actors.clearTarget(mob);
        actors.forget(mob);
    }

    // ---------------------------------------------------------------- an AI bot's aim, a mob's target

    /** an AI bot's aim off by the confusion now: {yaw, pitch} degrees (0, 0 when not confused) */
    static synchronized float[] drift(Object bot, RubberActors actors) {
        State s = STATE.get(bot);
        if (s == null || s.confused == Long.MIN_VALUE) return new float[] {0F, 0F};
        return RubberRule.drift(actors.gameTime(actors.level(bot)) - s.confused, s.phase);
    }

    /** whether {@code e} is frightened now */
    static synchronized boolean afraid(Object e, RubberActors actors) {
        State s = STATE.get(e);
        return s != null && actors.gameTime(actors.level(e)) < s.fearUntil;
    }

    /** whether {@code e} is dazed now */
    static synchronized boolean dazed(Object e, RubberActors actors) {
        State s = STATE.get(e);
        return s != null && s.dazedUntil != Long.MIN_VALUE && actors.gameTime(actors.level(e)) < s.dazedUntil;
    }

    // ---------------------------------------------------------------- each tick

    static synchronized void tick(RubberActors actors) {
        if (STATE.isEmpty()) {
            dazing = false;
            return;
        }
        boolean dazed = false;
        for (Iterator<Map.Entry<Object, State>> it = STATE.entrySet().iterator(); it.hasNext();) {
            var en = it.next();
            Object e = en.getKey();
            State s = en.getValue();
            if (!actors.alive(e) || actors.removed(e)) {
                actors.slow(e, false);
                it.remove();
                continue;
            }
            long now = actors.gameTime(actors.level(e));
            if (now >= s.slowUntil) actors.slow(e, false);
            if (now < s.fearUntil) {
                if (actors.mob(e) && actors.target(e) != null) actors.clearTarget(e);
                long left = s.fearUntil - now;
                if (left % RubberRule.REPATH == 0) {
                    // from where the shooter is now, while it is in this world
                    Object shooter = s.shooter.get();
                    if (shooter != null && actors.alive(shooter) && !actors.removed(shooter) && actors.level(shooter) == actors.level(e))
                        s.from = actors.position(shooter);
                    if (left % RubberRule.REPATH_LONG == 0 || !actors.running(e, s.from)) actors.run(e, s.from);
                }
            } else if (s.fearUntil != Long.MIN_VALUE) {
                s.fearUntil = Long.MIN_VALUE;
                s.shooter = null;
                s.from = null;
                forget(e, actors);
                actors.log(actors.level(e), e, "forget");
            }
            if (now < s.dazedUntil) dazed = true;
            if (s.over(now)) it.remove();
        }
        dazing = dazed;
    }

    /** the stand: no one slowed, confused, dazed or frightened */
    static synchronized void clear(RubberActors actors) {
        for (Object e : STATE.keySet()) actors.slow(e, false);
        STATE.clear();
        dazing = false;
    }

}
