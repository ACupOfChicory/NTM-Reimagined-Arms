package acup.ntmarms;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

import org.jspecify.annotations.Nullable;

/**
 * The common cap of a player's losses, without the game: whatever hits a player and however many shooters, turrets or
 * mines there are, any {@code ticks} ticks in a row take at most {@code hp} off them. A strong strike lifts the cap
 * ({@link Grows}): little by little up to full health, and one far beyond it is an overkill no cap holds. What counts as
 * one strike is the whole of a press: all the pellets and rockets a shooter has let off in one tick ({@link Press}).
 *
 * <p>One ledger a target, not one a shooter: four people firing at once share the same room. What counts is what the
 * target loses, after the armour: health, absorption and NTM's shield together, so neither a shield nor extra hearts
 * get around it. A set may have a stricter cap of its own on top ({@link #take}'s {@code own}); it counts the same
 * losses, those from before it was switched on too.
 */
public final class HurtCapRule {
    /** at most {@code hp} in any {@code ticks} ticks in a row */
    public record Cap(double hp, int ticks) {
        public Cap {
            if (!(hp >= 0) || ticks < 1) throw new IllegalArgumentException("cap " + hp + " in " + ticks);
        }
    }

    /**
     * The cap by the strike it holds: {@code from} for one of so much or less, from there evenly up to {@code top} for one
     * of {@code over}, and none for that one and stronger. {@code over} not above {@code from}: a plain cap of {@code from}.
     */
    public record Grows(double from, double top, double over) {
        public static final Grows NONE = new Grows(Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY);

        /** one that does not grow */
        public static Grows flat(double hp) {
            return new Grows(hp, hp, 0);
        }

        /** the cap of a strike that takes {@code hp} where nothing holds it */
        public double of(double hp) {
            if (!(hp > from) || !(over > from)) return from;
            if (hp >= over) return Double.POSITIVE_INFINITY;
            return from + Math.max(0, top - from) * (hp - from) / (over - from);
        }
    }

    /** all that one shooter has let off in one tick: a shotgun's pellets, a salvo's rockets, the guns of both hands */
    public record Press(Object shooter, long fired) {
    }

    /** what a press would have taken off its target and what it has */
    private static final class Dealt {
        long last;
        double whole, taken;
    }

    /**
     * What a hit leaves: the damage to absorption and health, and the shield to give back. {@code damage} may be more than
     * has come: the hit that makes an overkill of its press brings what the cap has held of the press before.
     */
    public record Cut(float damage, float shield) {
    }

    /** the losses of one tick */
    private static final class Lost {
        final long tick;
        double hp;

        Lost(long tick, double hp) {
            this.tick = tick;
            this.hp = hp;
        }
    }

    /** what one target lost lately, by whomever */
    public static final class Ledger {
        // a tick's hits are one entry: a minigun or a burning crowd does not make it longer than its ticks
        private final ArrayDeque<Lost> lost = new ArrayDeque<>();
        private final Map<Press, Dealt> presses = new HashMap<>();
        private final int keep;

        /** {@code keep}: the longest window asked of it, in ticks */
        public Ledger(int keep) {
            this.keep = keep;
        }

        /** lost in the {@code ticks} ticks up to {@code now}, this one too */
        public double lately(long now, int ticks) {
            if (ticks > keep) throw new IllegalArgumentException("window " + ticks + " of a ledger of " + keep);
            double sum = 0;
            for (Lost l : lost) if (l.tick <= now && now - l.tick < ticks) sum += l.hp;
            return sum;
        }

        /** nothing left that a window still sees */
        public boolean idle(long now) {
            prune(now);
            return lost.isEmpty() && presses.isEmpty();
        }

        // an entry from the future is another world's clock: it would hold its room until the clock came round to it
        private void prune(long now) {
            lost.removeIf(l -> l.tick > now || now - l.tick >= keep);
            presses.values().removeIf(d -> d.last > now || now - d.last >= keep);
        }

        /** the press the hit of {@code hp} is of, with the hit in it; a hit of none is a strike of its own */
        private Dealt dealt(@Nullable Press press, long now, double hp) {
            Dealt d = press == null ? new Dealt() : presses.computeIfAbsent(press, p -> new Dealt());
            d.last = now;
            d.whole += hp;
            return d;
        }

        private void add(long now, double hp) {
            if (hp <= 0) return;
            Lost tail = lost.peekLast();
            if (tail != null && tail.tick == now) tail.hp += hp;
            else lost.addLast(new Lost(now, hp));
        }
    }

    private HurtCapRule() {
    }

    /**
     * One hit, written down as lost. {@code all}: everyone's cap, {@code ticks} ticks long; {@code own}: the stricter one of
     * the target's set, or null; {@code press}: whose the hit is, or null for a strike of its own; {@code shield}: what NTM's
     * shield took of the hit already; {@code damage}: what is left for absorption and health.
     */
    public static Cut take(Ledger ledger, Grows all, int ticks, @Nullable Cap own, @Nullable Press press, long now, float shield, float damage) {
        ledger.prune(now);
        float s = positive(shield), d = positive(damage);
        Dealt dealt = ledger.dealt(press, now, sum(s, d));
        double cap = all.of(dealt.whole);
        // an overkill is whole, however many pieces it has come in: what was held of the earlier ones comes with this one
        if (cap == Double.POSITIVE_INFINITY) d = (float) Math.min(Float.MAX_VALUE, Math.max(d, dealt.whole - dealt.taken - s));
        double room = Math.max(0, cap - ledger.lately(now, ticks));
        if (own != null) room = Math.min(room, room(ledger, own, now));
        // the shield went first: it keeps its share, the rest of the room is health's
        float keptShield = (float) Math.min(s, room);
        // the shield's share rounded up to a float may be a hair over the room
        float keptDamage = (float) Math.min(d, Math.max(0, room - keptShield));
        ledger.add(now, (double) keptShield + keptDamage);
        dealt.taken += (double) keptShield + keptDamage;
        return new Cut(keptDamage, s - keptShield);
    }

    /** A hit the cap does not hold: written down all the same, it takes the room of those after it and counts for its press. */
    public static void pass(Ledger ledger, @Nullable Press press, long now, float shield, float damage) {
        ledger.prune(now);
        double hp = sum(positive(shield), positive(damage));
        ledger.dealt(press, now, hp).taken += hp;
        ledger.add(now, hp);
    }

    // no more than a float holds: an instant kill's infinite damage would leave the sums without a number
    private static double sum(float shield, float damage) {
        return Math.min((double) shield + damage, Float.MAX_VALUE);
    }

    private static double room(Ledger ledger, Cap cap, long now) {
        return Math.max(0, cap.hp() - ledger.lately(now, cap.ticks()));
    }

    // a hurt without a number takes nothing: Minecraft makes it the greatest damage there is before it comes here
    private static float positive(float v) {
        return v > 0F ? v : 0F;
    }
}
