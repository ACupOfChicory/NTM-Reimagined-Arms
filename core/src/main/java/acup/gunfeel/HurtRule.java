package acup.gunfeel;

import acup.gunfeel.HurtNumbers.Apex;
import acup.gunfeel.HurtNumbers.ArmorSet;
import acup.gunfeel.HurtNumbers.Force;
import acup.gunfeel.HurtNumbers.Module;

/**
 * The one balance's rule: how many HP a hit takes off a player, whatever hits them: a round, a blade, a blast, a turret,
 * a mob, poison. One formula for all of it:
 *
 * <pre>HP = force.hp * share / (1 + the set's life against the kind) * threshold / extra</pre>
 *
 * A weapon's HP and a set's life both grow with the labor they cost ({@link HurtNumbers}). The threshold is what makes an
 * old weapon weak against late armour: {@code (pen * weapon's labor / set's labor)^q}, 1 at most. Minecraft's armour
 * points and NTM's thresholds are not in it. The caps on losses come after it (HurtCapRule).
 */
public final class HurtRule {
    private HurtRule() {
    }

    /**
     * The HP a hit takes, before the caps. {@code share}: of the force, what this hit brings: its part of the press, the
     * distance, the body part, the owner's {@link #boost}. {@code on}: the set is whole and has its charge; {@code extra}:
     * {@link #extra}, 1 for none.
     */
    public static double hurt(HurtNumbers n, Force f, double share, ArmorSet set, boolean on, boolean flying, boolean shocked, double extra) {
        return hurt(n, f, share, set, on, flying, shocked, 1, extra);
    }

    /** {@code left}: the share of the set's life acid has left ({@link #uncorroded}) */
    public static double hurt(HurtNumbers n, Force f, double share, ArmorSet set, boolean on, boolean flying, boolean shocked, double left, double extra) {
        if (!(share > 0) || !(f.hp() > 0)) return 0;
        return f.hp() * share / life(n, f, set, on, flying, shocked, left, extra);
    }

    /** What the acid's corrosion {@code k} (0 to GasRules.ACID_K_MAX) leaves of a set's life: the strongest sets lose less. */
    public static double uncorroded(HurtNumbers n, ArmorSet set, double k) {
        if (!(k > 0)) return 1;
        double lost = n.corrosion * Math.min(1, k / acup.gunfeel.gas.GasRules.ACID_K_MAX);
        return 1 - (set.apex() == null ? lost : Math.min(n.corrosionApex, lost));
    }

    /** How many times weaker than off a bare body a hit of {@code f} is: at least 1, infinite for what the set does not let in. */
    public static double life(HurtNumbers n, Force f, ArmorSet set, boolean on, boolean flying, boolean shocked, double extra) {
        return life(n, f, set, on, flying, shocked, 1, extra);
    }

    static double life(HurtNumbers n, Force f, ArmorSet set, boolean on, boolean flying, boolean shocked, double left, double extra) {
        if (f.kind() == HurtKind.FALL) return 1 / fall(n, set, on);
        double hold = hold(n, set, on, flying, shocked) * left, add = set.add(f.kind()), core = set.core(f.kind());
        if (Double.isInfinite(add)) {
            if (on) return Double.POSITIVE_INFINITY;
            // what the charge kept out altogether: without it the set's whole budget is left
            add = Math.pow(set.labor() / n.h0, n.k);
            core = add * set.core(HurtKind.ALL) / set.add(HurtKind.ALL);
        }
        double life = 1 + add * hold;
        // no labor: the world's own hurt (a fall of stones, lava) has none to compare with the set's
        if (f.labor() > 0 && core * hold > 0) {
            double seen = n.h0 * Math.pow(core * hold, 1 / n.k), x = f.pen() * f.labor() * n.margin / seen;
            if (x < 1) life /= Math.pow(x, n.q);
        }
        return life * Math.max(1, extra);
    }

    // the share of the set's life that is left as it is worn now
    private static double hold(HurtNumbers n, ArmorSet set, boolean on, boolean flying, boolean shocked) {
        double hold = on ? 1 : n.off;
        if (flying) hold *= set.flyHold();
        if (shocked && set.apex() != null) hold *= set.apex().shockHold();
        return hold;
    }

    // the share of a fall that comes through; a set without its charge takes off half of what it did
    private static double fall(HurtNumbers n, ArmorSet set, boolean on) {
        return on ? set.fall() : 1 - (1 - set.fall()) * n.off;
    }

    /** The world's own hurt, {@code damage} HP off a bare body: a fall, an anvil, lava, a saw. No labor, so no threshold. */
    public static double world(HurtNumbers n, HurtKind kind, double damage, ArmorSet set, boolean on, boolean shocked, double left, double extra) {
        if (!(damage > 0)) return 0;
        if (kind == HurtKind.FALL) return damage * fall(n, set, on);
        return damage / life(n, new Force(damage, damage, 0, 1, kind), set, on, false, shocked, left, extra);
    }

    /**
     * How many times stronger the owner's apex set makes the gun or the blade in their hands; 1 for any other set. Less than 1
     * is no gift but a price: a dead battery or a shock takes the gift away, never the price.
     */
    public static double boost(ArmorSet owner, boolean on, boolean shocked, boolean blade) {
        Apex a = owner == null ? null : owner.apex();
        if (a == null) return 1;
        double times = blade ? a.blade() : a.hit();
        return on && !shocked ? times : Math.min(1, times);
    }

    /**
     * Enchantments, Resistance and inserts together, 1 to {@code EXTRA}. {@code protection}: the levels of Protection on
     * the four pieces; {@code own}: of the one against this kind (Projectile, Blast, Fire Protection), it counts twice;
     * {@code resistance}: the effect's level; {@code modules}: the inserts' item names, null for none.
     */
    public static double extra(HurtNumbers n, ArmorSet set, HurtKind kind, int protection, int own, int resistance, Iterable<String> modules) {
        boolean has = kind == HurtKind.BULLET || kind == HurtKind.BLAST || kind == HurtKind.FIRE;
        double charms = Math.min(20, (Math.max(0, protection) + (has ? 2 * Math.max(0, own) : 0)) * set.charm());
        double x = (1 + n.charm * charms) * (1 + n.buff * Math.min(3, Math.max(0, resistance)));
        if (modules != null) for (String id : modules) {
            Module m = n.module(id);
            if (m != null) x /= 1 - (kind == HurtKind.BULLET ? m.bullets() : kind == HurtKind.BLAST ? m.blasts() : 0) - m.all();
        }
        return Math.min(n.extra, x);
    }

    /** A strong blow: a critical, Sharpness and Strength together ask for {@code asked} times the damage. */
    public static double strong(HurtNumbers n, double asked) {
        return asked > 0 ? Math.min(n.strong, asked) : 0;
    }

    /** A mob's hurt stays NTM's, but at least a share of it comes through: an early gun does something to a late mob. */
    public static double mob(HurtNumbers n, double raw, double afterNtm) {
        return Math.max(afterNtm, n.mobMin * raw);
    }
}
