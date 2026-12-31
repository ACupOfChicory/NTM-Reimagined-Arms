package acup.ntmarms;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import java.util.function.ToIntFunction;

import org.jspecify.annotations.Nullable;

import acup.ntmarms.HurtNumbers.ArmorSet;
import acup.ntmarms.gas.GasRules;

/**
 * Which lines guns, blades, armour and medicines tell of themselves while the one door is open, with what numbers (HurtTips)
 * and in what order. A version words and paints them, and finds them their place among the game's and NTM's.
 */
final class TipLines {
    private static final String KEY = "ntmarms.tip.";

    private TipLines() {
    }

    /** PLAIN: as NTM's own lines */
    enum Ink {
        PLAIN, HEAD, STRONG, WEAK
    }

    /** a word that is translated too, filled into a line */
    record Word(String key) {
    }

    /** {@code key}: its translation's; {@code with}: what fills it, a {@link Word} among them; {@code step}: it stands a step in, under a heading */
    record Line(String key, Ink ink, boolean step, List<Object> with) {
        private Line ink(Ink other) {
            return new Line(key, other, step, with);
        }

        private Line under() {
            return new Line(key, ink, true, with);
        }
    }

    private static Line line(String key, Object... with) {
        return new Line(KEY + key, Ink.PLAIN, false, List.of(with));
    }

    // ---------------------------------------------------------------- guns

    /** {@code bare}: the reader wears nothing, and is told no number of their own */
    static List<Line> shot(HurtTips.Press p, boolean bare) {
        if (p == HurtTips.Press.EMPTY) return List.of();
        if (p.shot() == null) return List.of(line("harmless"));
        List<Line> out = new ArrayList<>();
        var pieces = p.pieces();
        if (pieces == null) {
            out.add(line("mob", HurtTips.shown(p.mob())));
            out.add(line(!p.most() ? "bare" : p.shot().hit() == null ? "blast_most" : "bare_most", HurtTips.shown(p.bare())));
            if (!bare) out.add(line("me", HurtTips.shown(p.me())));
        } else {
            out.add(line("drops", pieces.count(), HurtTips.shown(pieces.bare())));
            if (!bare) out.add(line("drops_me", HurtTips.shown(pieces.me())));
            out.add(bare ? line("flash", HurtTips.shown(p.bare())) : line("flash_me", HurtTips.shown(p.bare()), HurtTips.shown(p.me())));
        }
        out.add(p.shot().left() < 1 ? line("reach", HurtTips.shown(p.shot().full())) : line("reach_any"));
        return out;
    }

    /** NTM's two lines of a receiver, for {@link #gun}: its damage, and that with the round loaded */
    static final int BASE = 1, LOADED = 2;

    /**
     * NTM's two lines of each receiver give way to ours, two guns of a pair are told of once. {@code presses}: in the order of
     * the lines; null: nothing is known of it, NTM's stay. {@code of}: BASE, LOADED or 0; {@code worded}: one of ours as the version has it.
     */
    static <L> void gun(List<L> lines, List<HurtTips.@Nullable Press> presses, boolean bare, ToIntFunction<L> of, Function<Line, L> worded) {
        Set<List<Line>> told = new HashSet<>();
        int at = -1;
        for (int i = 0; i < lines.size(); i++) {
            int which = of.applyAsInt(lines.get(i));
            if (which == BASE) at++;
            else if (which != LOADED) continue;
            HurtTips.Press p = at >= 0 && at < presses.size() ? presses.get(at) : null;
            if (p == null) continue;
            lines.remove(i--);
            if (which != BASE) continue;
            List<Line> ours = shot(p, bare);
            if (!told.add(ours)) continue;
            for (Line l : ours) lines.add(++i, worded.apply(l));
        }
    }

    // ---------------------------------------------------------------- blades

    static List<Line> blow(HurtTips.Blow blow, boolean bare) {
        List<Line> out = new ArrayList<>();
        out.add(line("blow", HurtTips.shown(blow.bare())));
        if (!bare) out.add(line("me", HurtTips.shown(blow.me())));
        if (blow.rest() > 0) out.add(line("slow", HurtTips.shown(blow.rest())));
        if (blow.stun() > 0) out.add(line("stun", HurtTips.shown(blow.stun())));
        if (blow.drink() > 0) out.add(line("drink", HurtTips.number(blow.drink())));
        return out;
    }

    // ---------------------------------------------------------------- armour

    /** What a piece's wear takes from. */
    enum Of {
        FUEL("lasts_fuel"), CHARGE("lasts_charge"), DURABILITY("lasts");

        private final String key;

        Of(String key) {
            this.key = key;
        }
    }

    /** {@code part}: how much of the whole a piece still has, 0 to 1; {@code unbreaking}: the enchantment's level */
    record Left(Of of, double part, int unbreaking) {
    }

    /** the heading of what a set brings, where NTM has none */
    static Line bonusHead() {
        return line("bonus").ink(Ink.HEAD);
    }

    /** what the full {@code set} brings besides its protection */
    static List<Line> bonus(HurtNumbers n, ArmorSet set) {
        var apex = set.apex();
        if (apex == null) return List.of();
        List<Line> out = new ArrayList<>();
        out.add(line("bonus_gun", HurtTips.shown(apex.hit())).under());
        if (apex.blade() != 1) out.add(line("bonus_blade", HurtTips.shown(apex.blade())).under());
        out.add(line("bonus_cap", HurtTips.shown(apex.capHp()), HurtTips.shown(apex.capTicks() / 20.0)).under());
        out.add(line("bonus_shock", HurtTips.shown(n.shockTicks() / 20.0), Math.round((1 - apex.shockHold()) * 100)).under());
        return out;
    }

    /** a piece of {@code set}: its protection worn whole, and how long the piece lasts. {@code on}: it has its charge; {@code left}: null, it does not wear */
    static List<Line> armor(HurtNumbers n, ArmorSet set, boolean on, @Nullable Left left) {
        double[] times = HurtTips.times(n, set, on);
        List<Line> out = new ArrayList<>();
        out.add(line("protection").ink(Ink.HEAD));
        List<HurtKind> strong = HurtTips.side(times, true), weak = HurtTips.side(times, false);
        for (int i = 0; i < times.length; i++) {
            HurtKind kind = HurtTips.KINDS.get(i);
            Word name = new Word(KEY + "kind." + kind.name().toLowerCase(Locale.ROOT));
            Line of = Double.isInfinite(times[i]) ? line("times_all", name) : line("times", name, HurtTips.shown(times[i]));
            out.add(of.ink(strong.contains(kind) ? Ink.STRONG : weak.contains(kind) ? Ink.WEAK : Ink.PLAIN).under());
        }
        if (left != null) out.add(line(left.of().key, Math.round(HurtTips.lasts(n, set, left.part(), left.unbreaking()))));
        return out;
    }

    /** what acid does to armour: {@code hit}, what one hit of it takes off a set, 0 for a cloud; {@code most}: the most it takes */
    static Line corrosion(double most, float hit) {
        long top = Math.round(most * 100), one = Math.round(most * hit / GasRules.ACID_K_MAX * 100);
        return hit > 0F ? line("corrosion_hit", one, top) : line("corrosion", top);
    }

    /** the most acid takes off armour now */
    static double corrosionMost() {
        return HurtDoorBase.on() ? HurtNumbers.get().corrosion : GasRules.ACID_K_MAX;
    }

    // ---------------------------------------------------------------- medicines

    /** what the medicine {@code id} gives one in a fight with people, and the pause it starts for them all; {@code part}: of the table's health */
    static List<Line> medicine(HurtNumbers n, @Nullable String id, double part) {
        double[] v = id == null ? null : n.row("med", id);
        return v == null || v.length < 3 ? List.of() : List.of(line("medicine", HurtTips.shown(v[0] * part), HurtTips.shown(v[1])), line("medicine_pause", HurtTips.shown(v[2])));
    }
}
