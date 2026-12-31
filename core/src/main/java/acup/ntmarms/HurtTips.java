package acup.ntmarms;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import acup.ntmarms.HurtDoorBase.Strike;
import acup.ntmarms.HurtNumbers.ArmorSet;
import acup.ntmarms.HurtNumbers.Blade;
import acup.ntmarms.HurtNumbers.Force;
import acup.ntmarms.HurtNumbers.Guard;
import acup.ntmarms.HurtNumbers.Part;
import acup.ntmarms.HurtNumbers.Shot;
import acup.ntmarms.host.Body;

/**
 * The numbers of the tooltips while the one door is open. What a shot takes off the reader is asked of the door's own rule
 * (HurtDoorRule), so a tooltip cannot promise another number than the hit brings.
 */
final class HurtTips {
    /** the kinds a set's tooltip names, in its order */
    static final List<HurtKind> KINDS = List.of(HurtKind.BULLET, HurtKind.BEAM, HurtKind.BLAST, HurtKind.FIRE, HurtKind.SHOCK, HurtKind.MELEE);

    private HurtTips() {
    }

    /**
     * One shot with all of it in the body: HP off a bare one and off the reader as they are, both under the caps;
     * {@code mob}: off one without armour that is no person, whom no cap spares; {@code most}: the cap has cut the bare one's.
     */
    record Press(Shot shot, double bare, double me, @Nullable Pieces pieces, double mob, boolean most) {
        /** a round that hurts nobody by itself: smoke, gas, NTM's rounds that only call something down */
        static final Press NONE = new Press(null, 0, 0, null, 0, false);
        /** no round is in it (an empty GL-54): there is no number to tell, and NTM's would be a wrong one */
        static final Press EMPTY = new Press(null, -1, -1, null, -1, false);
    }

    /**
     * What a shot bursts into where it is these and not the shot itself that hurt the body it strikes (the Shredder's
     * drops of plasma; its press is then what the beam's flash does beside a block): how many, and HP off each.
     */
    record Pieces(int count, double bare, double me) {
    }

    /**
     * {@code strong}: how many times its table's damage the gun deals as it is, with its mods and its wear; {@code reads}:
     * of {@code reader}'s armour; null reader: nobody to ask. {@code count}: how many pieces it bursts into, 0 for none, each
     * of {@code piece} of the shot's own damage. However strong, what a shot that bursts brings a person is one line of the
     * table at most, by its flash and by a piece alike (HurtBurst); mobs are not spared by that.
     */
    static Press press(HurtNumbers n, Shot s, double strong, int count, double piece, @Nullable Body reader, HurtDoorRule.Reads reads) {
        Press all = press(n, s, strong, reader, reads);
        if (count < 1) return all;
        Press whole = press(n, s, Math.min(1, strong), reader, reads), one = press(n, s, Math.min(1, strong * piece), reader, reads);
        return new Press(s, whole.bare(), whole.me(), new Pieces(count, one.bare(), one.me()), all.mob(), whole.most());
    }

    static Press press(HurtNumbers n, Shot s, double strong, @Nullable Body reader, HurtDoorRule.Reads reads) {
        // each blast of a press hurts on its own and brings its part; the tooltip tells of the whole press
        double hit = s.hit() == null ? 0 : s.hit().ntm() * strong, blast = s.blast() == null ? 0 : s.blast().ntm() * strong / s.blasts();
        double all = (s.hit() == null ? 0 : s.hit().hp() * s.hit().share(hit) * n.part(Part.BODY)) + (s.blast() == null ? 0 : s.blast().hp() * s.blastShare(blast) * s.blasts());
        double bare = HurtDoorBase.capped(n, s.ammo(), all), mob = hit + blast * s.blasts();
        if (reader == null) return new Press(s, bare, bare, null, mob, all > bare);
        HurtDoorRule rule = new HurtDoorRule(new Asked(reads, null), n);
        double me = 0;
        if (hit > 0) me += rule.health(reader, s, (float) hit, Part.BODY, strike(s, false));
        if (blast > 0) me += s.blasts() * rule.health(reader, s, (float) blast, Part.BODY, strike(s, true));
        return new Press(s, bare, capped(n, rule, s.ammo(), reader, me), null, mob, all > bare);
    }

    /** the set the ammo menu compares by, as NTM's numbers did (AmmoStats.REF_DT) */
    private static final String REFERENCE = "t51";

    /** HP a whole shot takes off the body of one in {@link #REFERENCE}, from close by, for the ammo menu; the arguments are {@link #press}'s */
    static double armored(HurtNumbers n, Shot s, double strong, int count, double piece) {
        // all the pieces together: one line, as in press
        double each = count < 1 ? strong : Math.min(1, count * strong * piece);
        ArmorSet set = n.set(REFERENCE, null);
        double hit = s.hit() == null ? 0 : HurtRule.hurt(n, s.hit(), s.hit().share(s.hit().ntm() * each) * n.part(Part.BODY), set, true, false, false, 1);
        double blast = s.blast() == null ? 0 : HurtRule.hurt(n, s.blast(), s.blasts() * s.blastShare(s.blast().ntm() * each / s.blasts()), set, true, false, false, 1);
        return HurtDoorBase.capped(n, s.ammo(), hit + blast);
    }

    private static double capped(HurtNumbers n, HurtDoorRule rule, @Nullable String ammo, Body reader, double hp) {
        HurtCapRule.Cap own = HurtDoorBase.free(ammo) ? null : rule.own(reader);
        return Math.min(own == null ? hp : own.hp(), HurtDoorBase.capped(n, ammo, hp));
    }

    private static Strike strike(Shot s, boolean blast) {
        return new Strike(new HurtWhat(HurtWhat.Of.SHOT, s.gun(), s.ammo(), blast, false), true);
    }

    /**
     * One whole blow with a thing in the hand: HP off a bare body and off the reader; {@code rest}: the seconds between two
     * such where a player's arm is slower than the item shows, {@code stun}: how long it stuns, {@code drink}: the most health
     * it gives back, 0 each for none.
     */
    record Blow(double bare, double me, double rest, double stun, double drink) {
    }

    /** its table's row is of its blast, not of what the item says of itself */
    private static final String CABER = "ullapool_caber";

    /**
     * {@code damage}: the game's damage of the item's whole blow, {@code own}: its own delay in ticks, {@code runs}: it has
     * the charge it needs. An item the table has no line for strikes as the nearest, like in the door.
     */
    static Blow blow(HurtNumbers n, String item, double damage, double own, boolean runs, @Nullable Body reader, HurtDoorRule.Reads reads) {
        Blade line = n.bladeLine(item);
        double arrived = CABER.equals(item) && line != null ? line.force().ntm() : damage;
        Blade blade = n.blade(item, new HurtNumbers.Facts(null, arrived, 0));
        double bare = HurtDoorBase.capped(n, null, blade.force().hp() * HurtDoorRule.blow(n, blade, BLOW, (float) arrived, 1)), me = bare;
        if (reader != null) {
            HurtDoorRule rule = new HurtDoorRule(new Asked(reads, new Swing(item, (float) arrived)), n);
            me = capped(n, rule, null, reader, rule.health(reader, item, (float) arrived, Part.BODY, null));
        }
        MeleeRule melee = new MeleeRule(n);
        return new Blow(bare, me, melee.rest(item, own) / 20, runs && melee.stuns(item) ? melee.stunTicks() / 20.0 : 0, runs ? melee.drinks(item, Float.MAX_VALUE) : 0);
    }

    private static final String BLOW = "minecraft:player_attack";

    /** what the door is told of a player's blow with {@code weapon} */
    private record Swing(String weapon, float arrived) implements HurtWhat.Clues {
        @Override
        public String type() {
            return BLOW;
        }

        @Override
        public boolean blast() {
            return false;
        }

        @Override
        public @Nullable String turretRound() {
            return null;
        }

        @Override
        public boolean turret() {
            return false;
        }

        @Override
        public @Nullable String shot() {
            return null;
        }

        @Override
        public @Nullable String grenade() {
            return null;
        }

        @Override
        public Boolean byPlayer() {
            return true;
        }

        @Override
        public String striker() {
            return "player";
        }

        @Override
        public String direct() {
            return "player";
        }
    }

    /** A hit nobody has dealt: from close by, by one without armour. Only the reader's own side is read. */
    private record Asked(HurtDoorRule.Reads real, HurtWhat.@Nullable Clues told) implements HurtDoorRule.Reads {
        @Override
        public HurtWhat.@Nullable Clues clues(Object hurt, float arrived) {
            return told;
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

        // asked only for the shock of a hit that has landed
        @Override
        public boolean powered(Object hurt) {
            return true;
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
        public double corrosion(Body target) {
            return real.corrosion(target);
        }

        @Override
        public void struck(Body target, boolean shocks, boolean attack) {
        }

        @Override
        public @Nullable Object round(Object hurt) {
            return null;
        }

        @Override
        public double uncovered(Body target) {
            return 1;
        }

        @Override
        public float pads(Body target, Object hurt) {
            return 1;
        }
    }

    // ---------------------------------------------------------------- armour

    /** the set a piece is of, by its item's name; null: no armour. {@code guard}: what the game says of the piece */
    static @Nullable ArmorSet setOf(HurtNumbers n, String item, Guard guard) {
        String name = HurtNumbers.setName(item);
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

    /** two digits after the point at most: of a share of a heart */
    static String number(double v) {
        return java.math.BigDecimal.valueOf(Math.round(v * 100), 2).stripTrailingZeros().toPlainString();
    }

    /** one digit after the point, none where it says nothing; a hit too small to show is not shown as none */
    static String shown(double v) {
        if (Double.isInfinite(v)) return "∞";
        if (v > 0 && v < 0.05) return "<0.1";
        long tenths = Math.round(v * 10);
        return tenths % 10 == 0 ? Long.toString(tenths / 10) : tenths / 10 + "." + tenths % 10;
    }
}
