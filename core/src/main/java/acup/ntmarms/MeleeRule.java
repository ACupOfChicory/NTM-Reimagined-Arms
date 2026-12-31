package acup.ntmarms;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import acup.ntmarms.HurtNumbers.Blade;

/**
 * A blow between players beyond its damage, which is the door's (HurtDoorRule): how soon the next one is a whole one, the
 * stun, what a blade gives its owner back, and the shell of a Ballistic Gauntlet, one blow with its punch.
 *
 * <p>Times are the game's ticks. The server's thread alone.
 */
final class MeleeRule {
    /** {@code ticks} of the balance's table are as the game's own delay of an item up to this many times */
    private static final double SAME = 1.2;
    /** nobody's last blow matters after so long */
    static final int KEEP = 200;
    /** a throw's way up, blocks a tick: a hop. A fall is under no cap, and a throw into the sky would be the strongest blow of all */
    static final double UP = 0.4;

    private final Supplier<HurtNumbers> numbers;
    private final double stunSpeed, drink;
    private final int stunTicks, stunFree;

    private static final class Arm {
        long struck = Long.MIN_VALUE, paid = Long.MIN_VALUE, shot = Long.MIN_VALUE;
        double pace = 1;
        Shell shell;
    }

    private final Map<UUID, Arm> arms = new HashMap<>();
    private final Map<UUID, Long> stuns = new HashMap<>();

    MeleeRule(HurtNumbers numbers) {
        this(() -> numbers);
    }

    /** {@code numbers}: asked anew each time, a server's may change (HurtNumbers.get) */
    MeleeRule(Supplier<HurtNumbers> numbers) {
        this.numbers = numbers;
        stunSpeed = number("STUN_SPEED", 0.6);
        stunTicks = (int) number("STUN_TICKS", 20);
        stunFree = (int) number("STUN_FREE", 100);
        drink = number("VAMP", 0.25);
    }

    private double number(String rule, double def) {
        double[] v = numbers.get().row("rule", rule);
        return v == null || v.length == 0 ? def : v[0];
    }

    /** ticks since {@code then}, or a long time: never, or by another world's clock */
    private static double since(long then, long now) {
        return then == Long.MIN_VALUE || now < then ? KEEP : Math.min(KEEP, now - then);
    }

    private Arm arm(UUID striker) {
        return arms.computeIfAbsent(striker, k -> new Arm());
    }

    // ---------------------------------------------------------------- the pace

    /** the share of a blow struck with {@code swing} of the hand's rest over, 0 to 1: the game's own */
    static double weak(double swing) {
        double s = Math.max(0, Math.min(1, swing));
        return 0.2 + 0.8 * s * s;
    }

    /**
     * {@code striker} strikes a player with {@code item}: what the blow is to be multiplied by. NTM's hammers swing as fast
     * as its swords and the table gives them two or three times the rest, so what the game takes for a whole blow may be a
     * weak one. {@code swing}: the game's own share of the rest; {@code own}: the item's delay in ticks; {@code haste}: how
     * many times the striker's delay is longer than that (effects). 1 for every item as slow as the table has it.
     */
    double pace(UUID striker, String item, long now, double swing, double own, double haste) {
        Arm a = arm(striker);
        // a sweep: the same blow on another
        if (a.struck == now) return a.pace;
        double passed = since(a.struck, now), rest = rest(item, own) * haste;
        a.struck = now;
        return a.pace = rest > 0 ? Math.min(1, weak((passed + 0.5) / rest) / weak(swing)) : 1;
    }

    /**
     * A blow at a body still safe after a hurt, where the game's hand has no rest of its own (1.7.10): as strong as the
     * striker's last one, which it is weighed against, and the hand is no more tired by it.
     */
    double again(UUID striker) {
        Arm a = arms.get(striker);
        return a == null ? 1 : a.pace;
    }

    /** the ticks between two whole blows where the table asks for more than the item's {@code own}, else 0 */
    double rest(String item, double own) {
        Blade v = numbers.get().bladeLine(item);
        return v != null && v.ticks() > own * SAME ? v.ticks() : 0;
    }

    /**
     * NTM's damage of a blow with {@code pace}: the door holds a critical and the charms to {@code STRONG} times the whole,
     * and a slowed blow must not win its weakness back with them.
     */
    float paced(String item, float arrived, double swing, double pace) {
        Blade v = numbers.get().bladeLine(item);
        if (pace >= 1 || v == null) return arrived;
        return (float) (Math.min(arrived, v.force().ntm() * weak(swing) * numbers.get().strong) * pace);
    }

    // ---------------------------------------------------------------- the stun and the drink

    /** the first loss {@code striker} deals this tick: a blow stuns and drinks by the one it is aimed at, not by a sweep's */
    boolean first(UUID striker, long now) {
        Arm a = arm(striker);
        if (a.paid == now) return false;
        a.paid = now;
        return true;
    }

    boolean stuns(String item) {
        Blade v = numbers.get().bladeLine(item);
        return v != null && v.stuns();
    }

    /** a stunning blow on {@code target}; false: stunned or free of stuns after one */
    boolean stun(UUID target, long now) {
        Long last = stuns.get(target);
        if (last != null && now >= last && now - last < stunFree) return false;
        stuns.put(target, now);
        return true;
    }

    int stunTicks() {
        return stunTicks;
    }

    /** what a stunned one's speed is multiplied by */
    double stunSpeed() {
        return stunSpeed;
    }

    /** the health a blow with {@code item} that took {@code lost} gives its owner */
    float drinks(String item, float lost) {
        Blade v = numbers.get().bladeLine(item);
        return v != null && v.drinks() ? (float) Math.min(drink, Math.max(0F, lost)) : 0F;
    }

    // ---------------------------------------------------------------- the gauntlet

    static final String GAUNTLET = "ballistic_gauntlet";

    /**
     * One shell of the gauntlet: all its pellets and its blast bring no more than the table's blow, in NTM's damage. That
     * blow is the punch's 1 and the shell's; the door weighs the punch itself as a bare hand's, so the shell has its part.
     */
    static final class Shell {
        private final double whole;
        private double left;

        Shell(double whole, double share) {
            this.whole = whole;
            left = whole * share;
        }

        /** what goes to the door of {@code arrived} */
        float takes(float arrived) {
            float got = (float) Math.max(0, Math.min(arrived * whole / (whole - 1), left));
            left -= got;
            return got;
        }
    }

    /**
     * The shell {@code striker} fires now, one for all its pellets. NTM lets one off at every click: shells sooner than the
     * table's rest share its blow.
     */
    Shell shell(UUID striker, long now) {
        Arm a = arm(striker);
        if (a.shot == now && a.shell != null) return a.shell;
        Blade v = numbers.get().bladeLine(GAUNTLET);
        double whole = v == null ? 16 : v.force().ntm(), rest = v == null ? 20 : v.ticks();
        double share = Math.min(1, since(a.shot, now) / rest);
        a.shot = now;
        return a.shell = new Shell(whole, share);
    }

    // ----------------------------------------------------------------

    /** a new body is not stunned */
    void forget(UUID who) {
        stuns.remove(who);
    }

    /** those whose last blow is long past are forgotten */
    void sweep(long now) {
        arms.values().removeIf(a -> since(a.struck, now) >= KEEP && since(a.paid, now) >= KEEP && since(a.shot, now) >= KEEP);
        stuns.values().removeIf(last -> since(last, now) >= Math.max(KEEP, stunFree));
    }

    void clear() {
        arms.clear();
        stuns.clear();
    }
}
