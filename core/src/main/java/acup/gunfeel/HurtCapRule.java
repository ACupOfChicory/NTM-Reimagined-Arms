package acup.gunfeel;

import java.util.ArrayDeque;

/**
 * The common cap of a player's losses, without the game: whatever hits a player and however many shooters, turrets or
 * mines there are, any {@code ticks} ticks in a row take at most {@code hp} off them.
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

    /** what a hit leaves: the damage to absorption and health, and the shield to give back */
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
            return lost.isEmpty();
        }

        // an entry from the future is another world's clock: it would hold its room until the clock came round to it
        private void prune(long now) {
            lost.removeIf(l -> l.tick > now || now - l.tick >= keep);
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
     * One hit, written down as lost. {@code all}: everyone's cap; {@code own}: the stricter one of the target's set, or
     * null; {@code shield}: what NTM's shield took of the hit already; {@code damage}: what is left for absorption and
     * health.
     */
    public static Cut take(Ledger ledger, Cap all, Cap own, long now, float shield, float damage) {
        ledger.prune(now);
        double room = room(ledger, all, now);
        if (own != null) room = Math.min(room, room(ledger, own, now));
        float s = positive(shield), d = positive(damage);
        // the shield went first: it keeps its share, the rest of the room is health's
        float keptShield = (float) Math.min(s, room);
        // the shield's share rounded up to a float may be a hair over the room
        float keptDamage = (float) Math.min(d, Math.max(0, room - keptShield));
        ledger.add(now, (double) keptShield + keptDamage);
        return new Cut(keptDamage, s - keptShield);
    }

    /** A hit the cap does not hold: written down all the same, it takes the room of those after it. */
    public static void pass(Ledger ledger, long now, float shield, float damage) {
        ledger.prune(now);
        // no more than a float holds: an instant kill's infinite damage would leave the sums without a number
        ledger.add(now, Math.min((double) positive(shield) + positive(damage), Float.MAX_VALUE));
    }

    private static double room(Ledger ledger, Cap cap, long now) {
        return Math.max(0, cap.hp() - ledger.lately(now, cap.ticks()));
    }

    // a hurt without a number takes nothing: Minecraft makes it the greatest damage there is before it comes here
    private static float positive(float v) {
        return v > 0F ? v : 0F;
    }
}
