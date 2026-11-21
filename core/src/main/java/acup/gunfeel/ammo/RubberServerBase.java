package acup.gunfeel.ammo;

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
    public static synchronized void tick() { tick(ActorsPort.ACTORS); }
    public static synchronized void clear() { clear(ActorsPort.ACTORS); }
    /** Whether the actor takes fright: an undead, not a boss. */
    public static boolean undead(Object actor) { return ActorsPort.ACTORS.undead(actor); }

    /** game ticks: until when slowed, when the confusion began (MIN_VALUE: none), the fear's end and its immunity's, whom it runs from */
    private static final class State {
        long slowUntil = Long.MIN_VALUE, confused = Long.MIN_VALUE, fearUntil = Long.MIN_VALUE, fearImmune = Long.MIN_VALUE;
        Object from;
        final float phase;

        State(float phase) {
            this.phase = phase;
        }

        boolean over(long now) {
            return now >= slowUntil && now >= confused + RubberRule.CONFUSE_TICKS && now >= fearImmune;
        }
    }

    private static final Map<Object, State> STATE = new WeakHashMap<>();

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
            actors.log(level, target, "confuse");
        } else if (!bot && shooter != null && actors.undead(target) && now >= s.fearImmune) {
            s.fearUntil = now + RubberRule.FEAR_TICKS;
            s.fearImmune = s.fearUntil + RubberRule.FEAR_IMMUNE_TICKS;
            s.from = actors.position(shooter);
            if (actors.mob(target)) actors.clearTarget(target);
            actors.run(target, s.from);
            actors.log(level, target, "fear");
        }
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

    // ---------------------------------------------------------------- each tick

    static synchronized void tick(RubberActors actors) {
        if (STATE.isEmpty()) return;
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
                if ((s.fearUntil - now) % 10 == 0) actors.run(e, s.from);
            }
            if (s.over(now)) it.remove();
        }
    }

    /** the stand: no one slowed, confused or frightened */
    static synchronized void clear(RubberActors actors) {
        for (Object e : STATE.keySet()) actors.slow(e, false);
        STATE.clear();
    }

}
