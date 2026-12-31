package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import acup.ntmarms.HurtNumbers.ArmorSet;
import acup.ntmarms.HurtNumbers.Facts;
import acup.ntmarms.HurtNumbers.Shot;

/** The tooltips' lines and the shot they tell of are as BalanceTips and ShotTips had them before the move. */
class TipLinesSameTest {
    private static final HurtNumbers N = table();

    private static HurtNumbers table() {
        try {
            return HurtNumbers.parse(java.nio.file.Files.readAllLines(java.nio.file.Path.of("src/main/resources/ntmarms-one-balance.tsv")), "the test");
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /** 26.2's code before the move, a component put by its key, what fills it and its last colour */
    private static final class Old {
        static String line(String key, Object... with) {
            return "ntmarms.tip." + key + List.of(with) + "PLAIN";
        }

        static String paint(String line, String ink) {
            return line.replaceAll("[A-Z]+$", ink);
        }

        static String step(String line) {
            return " " + line;
        }

        static List<String> shot(HurtTips.Press p, boolean bare) {
            if (p == HurtTips.Press.EMPTY) return List.of();
            if (p.shot() == null) return List.of(line("harmless"));
            List<String> out = new ArrayList<>();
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

        static void gun(List<String> lines, List<HurtTips.@Nullable Press> presses, boolean bare) {
            Set<String> told = new HashSet<>();
            int at = -1;
            for (int i = 0; i < lines.size(); i++) {
                String key = lines.get(i);
                if ("BASE".equals(key)) at++;
                else if (!"LOADED".equals(key)) continue;
                HurtTips.Press p = at >= 0 && at < presses.size() ? presses.get(at) : null;
                if (p == null) continue;
                lines.remove(i--);
                if (!"BASE".equals(key)) continue;
                List<String> ours = shot(p, bare);
                if (!told.add(String.join("\n", ours))) continue;
                lines.addAll(i + 1, ours);
                i += ours.size();
            }
        }

        static List<String> blade(HurtTips.Blow blow, boolean bare) {
            List<String> ours = new ArrayList<>();
            ours.add(line("blow", HurtTips.shown(blow.bare())));
            if (!bare) ours.add(line("me", HurtTips.shown(blow.me())));
            if (blow.rest() > 0) ours.add(line("slow", HurtTips.shown(blow.rest())));
            if (blow.stun() > 0) ours.add(line("stun", HurtTips.shown(blow.stun())));
            if (blow.drink() > 0) ours.add(line("drink", HurtTips.number(blow.drink())));
            return ours;
        }

        static List<String> armor(HurtNumbers n, ArmorSet set, boolean on, List<String> bonus, @Nullable String key, double left, int unbreaking) {
            double[] times = HurtTips.times(n, set, on);
            List<String> out = new ArrayList<>();
            out.add(paint(line("protection"), "HEAD"));
            List<HurtKind> strong = HurtTips.side(times, true), weak = HurtTips.side(times, false);
            for (int i = 0; i < times.length; i++) {
                HurtKind kind = HurtTips.KINDS.get(i);
                String name = "ntmarms.tip.kind." + kind.name().toLowerCase(Locale.ROOT);
                String of = Double.isInfinite(times[i]) ? line("times_all", name) : line("times", name, HurtTips.shown(times[i]));
                if (strong.contains(kind)) of = paint(of, "STRONG");
                else if (weak.contains(kind)) of = paint(of, "WEAK");
                out.add(step(of));
            }
            var apex = set.apex();
            if (apex != null) {
                bonus.add(step(line("bonus_gun", HurtTips.shown(apex.hit()))));
                if (apex.blade() != 1) bonus.add(step(line("bonus_blade", HurtTips.shown(apex.blade()))));
                bonus.add(step(line("bonus_cap", HurtTips.shown(apex.capHp()), HurtTips.shown(apex.capTicks() / 20.0))));
                bonus.add(step(line("bonus_shock", HurtTips.shown(n.shockTicks() / 20.0), Math.round((1 - apex.shockHold()) * 100))));
            }
            if (key != null) out.add(line(key, Math.round(HurtTips.lasts(n, set, left, unbreaking))));
            return out;
        }

        static String corrosion(double most, float hit) {
            long top = Math.round(most * 100), one = Math.round(most * hit / acup.ntmarms.gas.GasRules.ACID_K_MAX * 100);
            return hit > 0F ? line("corrosion_hit", one, top) : line("corrosion", top);
        }

        static List<String> medicine(@Nullable String id, double part) {
            double[] v = id == null ? null : N.row("med", id);
            return v == null || v.length < 3 ? List.of() : List.of(line("medicine", HurtTips.shown(v[0] * part), HurtTips.shown(v[1])), line("medicine_pause", HurtTips.shown(v[2])));
        }

        /** {@code durable}: the gun wears; {@code grenade}: null for a round of NTM's, else whether it has a blast */
        static ShotTipsBase.@Nullable Told told(@Nullable String gun, String ammo, float ownBase, float ownSplit, float base, float split, boolean durable, float wear, double byData,
                float times, @Nullable Boolean grenade, int drops, float piece) {
            if (gun == null || !(base > 0) || !(split > 0)) return null;
            HurtWhat what = HurtWhat.shot(gun + "." + ammo, false, false);
            boolean line = N.has(what.name(), what.ammo());
            if (!(times > 0) && !line || grenade != null && !grenade) return ShotTipsBase.Told.NONE;
            double strong = ownBase / base * (ownSplit / split);
            if (durable) strong *= wear;
            if (line) strong *= byData;
            return new ShotTipsBase.Told(N.shot(what.name(), what.ammo(), new Facts(null, base * times, 0)), strong, drops, piece);
        }

        static @Nullable AmmoStats figures(ShotTipsBase.@Nullable Told t, @Nullable AmmoStats ntm, boolean grenadeType, @Nullable Float perShot) {
            if (t == null) return ntm;
            float armored = t.shot() != null ? (float) HurtTips.armored(N, t.shot(), t.strong(), t.count(), t.piece()) : grenadeType ? Float.NaN : 0F;
            if (ntm != null) return ntm.armored(armored);
            return grenadeType && perShot != null ? new AmmoStats(perShot, 1F, 1F, 0F, 0F, armored) : null;
        }
    }

    private static String worded(TipLines.Line l) {
        String line = l.key() + l.with().stream().map(o -> o instanceof TipLines.Word w ? w.key() : o).toList() + l.ink();
        return l.step() ? " " + line : line;
    }

    private static List<String> worded(List<TipLines.Line> lines) {
        return lines.stream().map(TipLinesSameTest::worded).toList();
    }

    private final Random random = new Random(1710);

    private static List<Shot> shots() {
        List<Shot> out = new ArrayList<>();
        for (String line : rows("shot")) {
            String[] c = line.split("\t");
            if (N.has(c[1], c[2])) out.add(N.shot(c[1], c[2], null));
        }
        assertTrue(out.size() > 100, out.size() + " shots");
        return out;
    }

    private static List<String> rows(String kind) {
        try {
            return java.nio.file.Files.readAllLines(java.nio.file.Path.of("src/main/resources/ntmarms-one-balance.tsv")).stream().filter(l -> l.startsWith(kind + "\t")).toList();
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private HurtTips.@Nullable Press press(List<Shot> shots) {
        int what = random.nextInt(10);
        if (what == 0) return null;
        if (what == 1) return HurtTips.Press.EMPTY;
        if (what == 2) return HurtTips.Press.NONE;
        HurtTips.Pieces pieces = what < 5 ? new HurtTips.Pieces(random.nextInt(1, 12), number(), number()) : null;
        return new HurtTips.Press(shots.get(random.nextInt(shots.size())), number(), number(), pieces, number(), random.nextBoolean());
    }

    private double number() {
        return random.nextInt(5) == 0 ? random.nextInt(30) : random.nextDouble() * 30;
    }

    @Test
    void aGunsLines() {
        List<Shot> shots = shots();
        for (int i = 0; i < 5000; i++) {
            List<HurtTips.@Nullable Press> presses = new ArrayList<>();
            for (int k = random.nextInt(4); k > 0; k--) presses.add(!presses.isEmpty() && random.nextInt(3) == 0 ? presses.get(0) : press(shots));
            List<String> was = new ArrayList<>(List.of("name"));
            for (int k = random.nextInt(4); k > 0; k--) {
                was.add("BASE");
                if (random.nextInt(4) > 0) was.add("LOADED");
                if (random.nextBoolean()) was.add("other");
            }
            List<String> now = new ArrayList<>(was);
            boolean bare = random.nextBoolean();
            Old.gun(was, presses, bare);
            TipLines.gun(now, presses, bare, l -> l.equals("BASE") ? TipLines.BASE : l.equals("LOADED") ? TipLines.LOADED : 0, TipLinesSameTest::worded);
            assertEquals(was, now);
        }
    }

    @Test
    void aBladesLines() {
        for (int i = 0; i < 2000; i++) {
            var blow = new HurtTips.Blow(number(), number(), random.nextBoolean() ? 0 : number(), random.nextBoolean() ? 0 : 1, random.nextBoolean() ? 0 : random.nextDouble());
            boolean bare = random.nextBoolean();
            assertEquals(Old.blade(blow, bare), worded(TipLines.blow(blow, bare)));
        }
    }

    @Test
    void everySetsLines() {
        int sets = 0;
        for (String row : rows("set")) {
            ArmorSet set = N.set(row.split("\t")[1], null);
            if (set == null) continue;
            sets++;
            for (int i = 0; i < 40; i++) {
                boolean on = random.nextBoolean();
                double left = random.nextDouble();
                int unbreaking = random.nextInt(4);
                var of = random.nextInt(4) == 0 ? null : TipLines.Of.values()[random.nextInt(3)];
                String key = of == null ? null : switch (of) {
                    case FUEL -> "lasts_fuel";
                    case CHARGE -> "lasts_charge";
                    case DURABILITY -> "lasts";
                };
                List<String> bonus = new ArrayList<>();
                assertEquals(Old.armor(N, set, on, bonus, key, left, unbreaking), worded(TipLines.armor(N, set, on, of == null ? null : new TipLines.Left(of, left, unbreaking))));
                assertEquals(bonus, worded(TipLines.bonus(N, set)));
            }
        }
        assertTrue(sets > 10, sets + " sets");
        assertEquals(Old.paint(Old.line("bonus"), "HEAD"), worded(TipLines.bonusHead()));
    }

    @Test
    void acidAndMedicines() {
        for (double most : new double[] {N.corrosion, acup.ntmarms.gas.GasRules.ACID_K_MAX})
            for (float hit : new float[] {0F, acup.ntmarms.gas.GasRules.ACID_K_HIT, acup.ntmarms.gas.GasRules.ACID_K_GAIN})
                assertEquals(Old.corrosion(most, hit), worded(TipLines.corrosion(most, hit)));
        List<String> ids = new ArrayList<>(List.of("none"));
        for (String row : rows("med")) ids.add(row.split("\t")[1]);
        assertTrue(ids.size() > 5);
        for (String id : ids) for (double part : new double[] {1, 0.5}) assertEquals(Old.medicine(id, part), worded(TipLines.medicine(N, id, part)));
        assertEquals(List.of(), TipLines.medicine(N, null, 1));
    }

    @Test
    void whatAShotIs() {
        List<Shot> shots = shots();
        int known = 0;
        for (int i = 0; i < 20000; i++) {
            Shot s = shots.get(random.nextInt(shots.size()));
            String gun = random.nextInt(20) == 0 ? null : s.gun(), ammo = random.nextInt(6) == 0 ? "no_such_round" : s.ammo();
            float base = random.nextInt(20) == 0 ? 0 : random.nextFloat() * 40, split = random.nextInt(20) == 0 ? 0 : 1 + random.nextInt(3), own = random.nextFloat() * 60, ownSplit = 1 + random.nextInt(3);
            float wear = 0.5F + random.nextFloat() / 2, times = random.nextInt(6) == 0 ? 0 : random.nextFloat() * 3, piece = random.nextFloat();
            boolean durable = random.nextBoolean();
            double byData = random.nextBoolean() ? 1 : 1 + random.nextDouble();
            Boolean grenade = random.nextInt(4) > 0 ? null : (Boolean) random.nextBoolean();
            int drops = random.nextBoolean() ? 0 : 8;
            var was = Old.told(gun, ammo, own, ownSplit, base, split, durable, wear, byData, times, grenade, drops, piece);
            var now = ShotTipsBase.told(N, new ShotTipsBase.Barrel(gun, own, ownSplit, base, split, durable ? wear : 1F, byData), new ShotTipsBase.Round(ammo, times, grenade != null && !grenade, drops, piece));
            assertEquals(was, now);
            if (was != null && was.shot() != null) known++;
            AmmoStats ntm = random.nextBoolean() ? null : new AmmoStats(own, 1, 1.5F, 0, 0);
            Float perShot = random.nextInt(4) == 0 ? null : (Float) (random.nextFloat() * 30);
            assertEquals(Old.figures(was, ntm, grenade != null, perShot), ShotTipsBase.figures(N, now, ntm, grenade != null, grenade == null || perShot == null ? Float.NaN : perShot));
        }
        assertTrue(known > 10000, known + " known");
    }
}
