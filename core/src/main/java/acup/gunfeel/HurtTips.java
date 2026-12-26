package acup.gunfeel;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.HurtDoorBase.Strike;
import acup.gunfeel.HurtNumbers.ArmorSet;
import acup.gunfeel.HurtNumbers.Force;
import acup.gunfeel.HurtNumbers.Guard;
import acup.gunfeel.HurtNumbers.Part;
import acup.gunfeel.HurtNumbers.Shot;
import acup.gunfeel.host.Body;

/**
 * The numbers of the tooltips while the one door is open. What a shot takes off the reader is asked of the door's own rule
 * (HurtDoorRule), so a tooltip cannot promise another number than the hit brings.
 */
final class HurtTips {
    /** the kinds a set's tooltip names, in its order */
    static final List<HurtKind> KINDS = List.of(HurtKind.BULLET, HurtKind.BEAM, HurtKind.BLAST, HurtKind.FIRE, HurtKind.SHOCK, HurtKind.MELEE);

    private HurtTips() {
    }

    /** One shot with all of it in the body: HP off a bare one and off the reader as they are, both under the caps. */
    record Press(Shot shot, double bare, double me) {
    }

    /**
     * {@code strong}: how many times its table's damage the gun deals as it is, with its mods and its wear; {@code reads}:
     * of {@code reader}'s armour; null reader: nobody to ask.
     */
    static Press press(HurtNumbers n, Shot s, double strong, @Nullable Body reader, HurtDoorRule.Reads reads) {
        double hit = s.hit() == null ? 0 : s.hit().ntm() * strong, blast = s.blast() == null ? 0 : s.blast().ntm() * strong;
        double bare = Math.min(n.capHp(), (s.hit() == null ? 0 : s.hit().hp() * s.hit().share(hit)) + (s.blast() == null ? 0 : s.blast().hp() * s.blastShare(blast)));
        if (reader == null) return new Press(s, bare, bare);
        HurtDoorRule rule = new HurtDoorRule(new Asked(reads), n);
        double me = 0;
        if (hit > 0) me += rule.health(reader, s, (float) hit, Part.BODY, strike(s, false));
        if (blast > 0) me += rule.health(reader, s, (float) blast, Part.BODY, strike(s, true));
        HurtCapRule.Cap own = rule.own(reader);
        return new Press(s, bare, Math.min(own == null ? n.capHp() : Math.min(own.hp(), n.capHp()), me));
    }

    private static Strike strike(Shot s, boolean blast) {
        return new Strike(new HurtWhat(HurtWhat.Of.SHOT, s.gun(), s.ammo(), blast, false), true);
    }

    /** A hit nobody has dealt: from close by, by one without armour. Only the reader's own side is read. */
    private record Asked(HurtDoorRule.Reads real) implements HurtDoorRule.Reads {
        @Override
        public HurtWhat.@Nullable Clues clues(Object hurt, float arrived) {
            return null;
        }

        @Override
        public boolean is(Object hurt, int what) {
            return false;
        }

        @Override
        public double blocks(Body target, Object hurt) {
            return 0;
        }

        @Override
        public double swing(Object hurt) {
            return 1;
        }

        @Override
        public @Nullable Body owner(Object hurt) {
            return null;
        }

        @Override
        public HurtDoorRule.Worn worn(Body player) {
            return real.worn(player);
        }

        @Override
        public boolean shocked(Body player) {
            return real.shocked(player);
        }

        @Override
        public void struck(Body target, boolean shocks, boolean attack) {
        }

        @Override
        public float pads(Body target, Object hurt) {
            return 1;
        }
    }

    // ---------------------------------------------------------------- armour

    /** the set a piece is of, by its item's name; null: no armour. {@code guard}: what the game says of the piece */
    static @Nullable ArmorSet setOf(HurtNumbers n, String item, Guard guard) {
        String name = HurtDoorRule.setName(item);
        if (name == null && !(guard.points() > 0) && !(guard.toughness() > 0)) return null;
        return n.set(name == null ? item : name, guard);
    }

    /**
     * How many times weaker {@code set}, worn whole, makes a hit of each of {@link #KINDS} by a weapon no older than itself (an
     * older one is weaker still); infinite: it is not let in. {@code on}: it has its charge.
     */
    static double[] times(HurtNumbers n, ArmorSet set, boolean on) {
        double[] out = new double[KINDS.size()];
        for (int i = 0; i < out.length; i++) out[i] = HurtRule.life(n, new Force(1, 1, 0, 1, KINDS.get(i)), set, on, false, false, 1);
        return out;
    }

    /** the kinds the set is the strongest against (or the weakest): one or two that stand out, else none */
    static List<HurtKind> side(double[] times, boolean strong) {
        double best = times[0];
        for (double t : times) best = strong ? Math.max(best, t) : Math.min(best, t);
        List<HurtKind> out = new ArrayList<>();
        for (int i = 0; i < times.length; i++) if (shown(times[i]).equals(shown(best))) out.add(KINDS.get(i));
        return out.size() > 2 ? List.of() : out;
    }

    /**
     * The HP its wearer still loses before a piece with {@code left} of its durability, charge or fuel (0..1) is spent, by the
     * table's wear; {@code unbreaking}: the enchantment's level
     */
    static double lasts(HurtNumbers n, ArmorSet set, double left, int unbreaking) {
        double[] rule = n.row("rule", "WEAR");
        if (rule == null || !(rule[0] > 0)) return 0;
        // the game's own share of an armour's wear under Unbreaking
        double spared = unbreaking > 0 ? 0.6 + 0.4 / (unbreaking + 1) : 1;
        return Math.max(0, Math.min(1, left)) * set.wear() / (rule[0] * spared);
    }

    // ---------------------------------------------------------------- how a number is written

    /** one digit after the point, none where it says nothing; a hit too small to show is not shown as none */
    static String shown(double v) {
        if (Double.isInfinite(v)) return "∞";
        if (v > 0 && v < 0.05) return "<0.1";
        long tenths = Math.round(v * 10);
        return tenths % 10 == 0 ? Long.toString(tenths / 10) : tenths / 10 + "." + tenths % 10;
    }
}
