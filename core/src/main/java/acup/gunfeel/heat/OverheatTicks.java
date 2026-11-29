package acup.gunfeel.heat;

/**
 * The barrel's heat as the game ticks a gun (server), every version's: what goes out of the hand, the wet cooling and
 * its hiss, a hot gun's hiss, and the M2's round going off on its own from a hot closed bolt. The game's reads and
 * writes of the gun, its time, sounds, random and the shot itself go through the version's hooks, made in the order
 * they always were. S the gun's stack, E the one holding it, W the level.
 */
public abstract class OverheatTicks<S, E, W> extends OverheatBase {
    /** the gun's int value under key (0 when none) */
    protected abstract int value(S stack, String key);

    protected abstract void value(S stack, String key, int v);

    /** the heat as stored (the key's float, not cooled to now) */
    protected abstract float stored(S stack);

    protected abstract float heat(S stack, long now);

    protected abstract void set(S stack, float h, long now);

    protected abstract long time(W level);

    /** in water or rain */
    protected abstract boolean wet(E living);

    protected abstract int id(E living);

    /** the wet hiss and its steam at the muzzle */
    protected abstract void steam(W level, E living, float h);

    /** a hot gun's hiss in hand */
    protected abstract void hiss(W level, E living, float h);

    /** the gun's first state is idle */
    protected abstract boolean idleState(S stack);

    /** its trigger held */
    protected abstract boolean primary(S stack);

    protected abstract float nextFloat(E living);

    protected abstract int nextInt(E living, int bound);

    /** the cook-off's shot: the round goes off as the gun would fire it */
    protected abstract void fire(S stack, E living);

    /** the game ticks a gun of these (held: in the main hand) */
    public final void tick(S stack, W level, E living, Gun gun, boolean held) {
        if (!held) {
            // out of the hand nothing waits: a stoppage or a cook-off set goes (a gun picked up later is not fired by an old one)
            if (value(stack, KEY_JAM) != 0) value(stack, KEY_JAM, 0);
            if (value(stack, KEY_COOK) != 0) value(stack, KEY_COOK, 0);
        }
        if (stored(stack) <= 0F) return;
        long now = time(level);
        float h = heat(stack, now);
        if (wet(living) && wetNow(now)) {
            // the faster cooling: the air's and the water's on top, 1/TAU_WET in all
            float wet = wetCooled(h);
            if (held && wetHisses(h)) steam(level, living, h);
            set(stack, wet, now);
            h = wet;
        } else if (held && h > HISS_FROM && hissNow(now, id(living))) {
            hiss(level, living, h);
        }
        if (held && gun == Gun.M2) cookOff(stack, living, h, now);
    }

    /**
     * The M2 fires from a closed bolt: let go with the barrel hot, the round in the chamber may go off on its own a
     * moment after. Each stop rolls once (the tick of the last shot marks it); a pull before it goes takes it.
     */
    final void cookOff(S stack, E living, float h, long now) {
        boolean idleState = idleState(stack);
        int cook = value(stack, KEY_COOK);
        boolean idle = idleState && !primary(stack);
        if (!idle) {
            if (cook != 0) value(stack, KEY_COOK, 0);
            return;
        }
        long last = unwrap(value(stack, KEY_SHOT), now);
        int lastLow = low(last);
        if (cook == 0) {
            if (!cookRolls(value(stack, KEY_ROLLED), lastLow, last, now)) return;
            value(stack, KEY_ROLLED, lastLow);
            if (nextFloat(living) >= cookChance(Gun.M2, h)) return;
            int delay = COOK_DELAY_MIN + nextInt(living, COOK_DELAY_MAX - COOK_DELAY_MIN + 1);
            // 0 is none: the tick it goes, never 0
            value(stack, KEY_COOK, cookAt(now, delay));
            return;
        }
        // not yet: its tick ahead of now (by under a quarter of the 31 bits; the bits wrap round)
        if (!cookDue(cook, now)) return;
        value(stack, KEY_COOK, 0);
        fire(stack, living);
    }
}
