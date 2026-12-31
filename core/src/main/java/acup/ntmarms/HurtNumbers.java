package acup.ntmarms;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * The one balance's numbers ({@code ntmarms-one-balance.tsv}, made by a script): what every weapon, set, thrown thing,
 * turret and mob is worth to {@link HurtRule}. One table is never changed: a server's own numbers (ai.pack.BalancePack)
 * make another, which {@link #get} gives from then on, so whoever counts asks for it anew.
 *
 * <p>An item the file has no line for (another mod's, a later NTM's) gets the line of the item nearest to it by NTM's
 * damage, among the same gun's rounds first, then among its role; it is written to the log once and kept in
 * {@link #missing}. No lookup returns null or throws for an unknown name.
 */
public final class HurtNumbers {
    private static final String RESOURCE = "/ntmarms-one-balance.tsv";
    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("ntmarms");

    /** where on the body a round hits */
    public enum Part {
        HEAD, BODY, ARMS, LEGS
    }

    /**
     * How strong a hit is: {@code hp} off a bare body for {@code ntm} of NTM's (or the game's) damage (0: a fire of the
     * mod's own, which has none), the labor it stands for (0: none, the world's own hurt) and how far above it it bites
     */
    public record Force(double hp, double ntm, double labor, double pen, HurtKind kind) {
        /** what part of the force a hit of {@code arrived} NTM damage brings; the whole of one that stands for no damage */
        public double share(double arrived) {
            return ntm > 0 ? Math.max(0, arrived) / ntm : 1;
        }
    }

    /** What is known of an item the file may not have; any of it may be missing (null, 0): its role, NTM's damage of a press or a blow, its ticks */
    public record Facts(String role, double damage, double ticks) {
    }

    /**
     * One press of a gun with a round, or one shot of a turret, with every projectile of it in the target. {@code hit}:
     * the direct hit, {@code blast}: the middle of its blast (each null when it has none; together they are the press).
     * {@code radius}: where the blast ends, in blocks, {@code shrink}: that as a share of NTM's; {@code full}, {@code till},
     * {@code left}: the distance it is whole to, the one it falls till and what is left there; {@code shell}: an explosive
     * shotgun shell or a bullet, its blast falls with the shooter's distance too; {@code ticks}: a press with its share of
     * the reloads; {@code delay}: the least pause between two; {@code blasts}: how many blasts the press is, each hurting on
     * its own (two barrels, a cluster of small nukes), {@code blast} being all of them together
     */
    public record Shot(String gun, String ammo, String role, Force hit, Force blast, double radius, double shrink, double full, double till,
            double left, boolean shell, double ticks, int delay, int blasts) {
        /** the share of the force left at {@code blocks} from the shooter */
        public double reach(double blocks) {
            return blocks <= full ? 1 : Math.max(left, 1 - (1 - left) * (blocks - full) / (till - full));
        }

        /**
         * the share of the press's blast one of its blasts brings where NTM's own brings {@code arrived}: NTM's fades to
         * nothing at its edge, this one nearer
         */
        public double blastShare(double arrived) {
            // how near it is, is told by what one blast has in its middle, not by the whole press
            return blast == null ? 0 : fallen(blast, arrived * blasts, shrink) / blasts;
        }

        /** HP off a bare body, the whole press */
        public double hp() {
            return (hit == null ? 0 : hit.hp()) + (blast == null ? 0 : blast.hp());
        }

        /** NTM's damage of the press */
        double ntm() {
            return Math.max(hit == null ? 0 : hit.ntm(), blast == null ? 0 : blast.ntm());
        }

        double labor() {
            return (hit == null ? blast : hit).labor();
        }
    }

    /**
     * a blade, a fist, the bare hand: a blow, the ticks between two, whether it stuns and gives its owner health, how many
     * full blows one can count for ({@code most}: a mace from high up two, the rest one)
     */
    public record Blade(String item, Force force, double ticks, boolean stuns, boolean drinks, double most) {
        /** the share of a blow of {@code arrived} damage, before crits and charms: a weak swing brings less, a spear's charge no more */
        public double share(double arrived) {
            return Math.min(most, force.share(arrived));
        }
    }

    /**
     * a grenade, a mine, a charge: the middle of its blast and where the blast ends, in blocks; {@code shrink}: how much of
     * NTM's damage is lost by there (0: it does not fall with the distance)
     */
    public record Once(String item, Force force, double radius, double shrink) {
        /** the share of the blast where NTM's own brings {@code arrived} */
        public double blastShare(double arrived) {
            return fallen(force, arrived, shrink);
        }
    }

    // NTM's blast fades to nothing at its own edge, this one nearer: where NTM's has lost the share shrink
    private static double fallen(Force f, double arrived, double shrink) {
        double share = Math.min(1, f.share(arrived));
        return shrink > 0 ? Math.max(0, 1 - (1 - share) / shrink) : share;
    }

    /** a mob: the labor its hits count for, how many times NTM's damage and health it has */
    public record Mob(double labor, double damage, double health) {
        /** its hit of {@code ntm} damage */
        public Force force(double ntm, HurtKind kind) {
            return new Force(ntm * damage, ntm, labor, 1, kind);
        }
    }

    /** an insert: the shares it takes off bullets, off blasts and off everything, and what is left of the speed */
    public record Module(double bullets, double blasts, double all, double speed) {
    }

    /**
     * what the strongest sets have on top while whole, charged and not under a shock: the hit of the owner's gun and of
     * their blade, a cap on losses of their own; {@code shockHold}: the share of the set's life left under a shock
     */
    public record Apex(double hit, double blade, double capHp, int capTicks, double shockHold) {
    }

    /** What NTM's own armour of a set the file does not have is: points, toughness, the threshold and the share it takes off */
    public record Guard(double points, double toughness, double dt, double dr) {
        /** the share of a bullet of 10 damage that comes through it */
        double through() {
            double d = Math.max(0, 10 - dt) * (1 - Math.min(1, Math.max(0, dr)));
            double kept = Math.min(20, Math.max(points / 5, points - 4 * d / (toughness + 8)));
            return Math.max(1e-3, d * (1 - kept / 25) / 10);
        }
    }

    /** A set of armour, worn whole; also a bare body and a set put together of parts ({@link HurtNumbers#mixed}). */
    public static final class ArmorSet {
        private static final int KINDS = HurtKind.values().length;
        private final String name;
        private final double labor, charm, wear, speed, fall, regen, guard, flyHold;
        // by HurtKind: the life added to a bare body's 1, and what it would be without the price of the set's abilities
        // (the threshold looks at that: flying does not make a set younger)
        private final double[] add, core;
        private final Set<String> abilities;
        private final Apex apex;

        ArmorSet(String name, double labor, double[] add, double[] core, double charm, double wear, double speed, double fall, double regen,
                double guard, Set<String> abilities, Apex apex, double flyHold) {
            this.name = name;
            this.labor = labor;
            this.add = add;
            this.core = core;
            this.charm = charm;
            this.wear = wear;
            this.speed = speed;
            this.fall = fall;
            this.regen = regen;
            this.guard = guard;
            this.abilities = abilities;
            this.apex = apex;
            this.flyHold = flyHold;
        }

        public String name() {
            return name;
        }

        public double labor() {
            return labor;
        }

        /** the life the set adds against {@code kind} to a bare body's 1; infinite: it does not let it in */
        public double add(HurtKind kind) {
            return add[kind.ordinal()];
        }

        double core(HurtKind kind) {
            return core[kind.ordinal()];
        }

        /** the share of an enchantment's points that counts on it */
        double charm() {
            return charm;
        }

        /** how many times longer than the usual it lasts */
        public double wear() {
            return wear;
        }

        /** the share of the usual speed */
        public double speed() {
            return speed;
        }

        /** the share of a fall that comes through */
        public double fall() {
            return fall;
        }

        /** HP a second it gives back */
        public double regen() {
            return regen;
        }

        /** fly, glide, jump, bigjump, speed, fast, regen, dash, thermal, fist, strong, haste, sealed, rad, swim, ammo, rocket, nofire */
        public Set<String> abilities() {
            return abilities;
        }

        /** null for all but the strongest sets */
        public Apex apex() {
            return apex;
        }

        /** the share of the set's life left while flying */
        public double flyHold() {
            return flyHold;
        }
    }

    /** a body without armour */
    public static final ArmorSet BARE = new ArmorSet("", 0, new double[ArmorSet.KINDS], new double[ArmorSet.KINDS], 1, 1, 1, 1, 0, 1, Set.of(), null, 1);

    private static final class Jar {
        static final List<String> LINES = read();
    }

    /** the numbers with the rows of RowFile, which may come later than the table */
    private record With(RowFile.Read rows, HurtNumbers numbers) {
    }

    // the jar's table with nothing in the place of its own
    private static volatile @Nullable With plain;

    /** the jar's table with lines of a server's in the place of its own; none: the jar's. Read at the first need. */
    private static final class Tuned {
        final String lines;
        private volatile @Nullable With made;

        Tuned(String lines) {
            this.lines = lines;
        }

        HurtNumbers numbers() {
            RowFile.Read rows = RowFile.now();
            boolean jar = lines.isEmpty();
            With m = jar ? plain : made;
            if (m != null && m.rows() == rows) return m.numbers();
            List<String> all = new ArrayList<>(Jar.LINES);
            all.addAll(rows.shots());
            if (!jar) all.addAll(Arrays.asList(lines.split("\n")));
            m = new With(rows, new HurtNumbers(all, jar ? "the jar" : "the server"));
            if (jar) plain = m;
            else made = m;
            return m.numbers();
        }
    }

    // this game's own as a server, and those of the server it plays on
    private static volatile Tuned own = new Tuned("");
    private static volatile @Nullable Tuned remote;

    /** the lines this server puts in the place of the jar's, "" for none */
    public static void tune(String lines) {
        if (!own.lines.equals(lines)) own = new Tuned(lines);
    }

    /** the lines {@link #tune} was told: what the players are sent */
    public static String tuned() {
        return own.lines;
    }

    /** the lines of the server played on, "" for none; null: this game is on its own again */
    public static void follow(@Nullable String lines) {
        Tuned was = remote;
        if (lines == null) remote = null;
        else if (was == null || !was.lines.equals(lines)) remote = new Tuned(lines);
    }

    /** the jar's table, its comments too */
    public static List<String> table() {
        return Collections.unmodifiableList(Jar.LINES);
    }

    // the rule's constants, for HurtRule
    final double k, h0, q, margin, off, extra, charm, buff, strong, mobMin, corrosion, corrosionApex;
    private final double mixed, gunMob;
    private final HurtCapRule.Grows cap;
    private final int capTicks, shockTicks, shockFree;
    private final double[] pieces;
    private final Map<Part, Double> parts = new EnumMap<>(Part.class);
    private final Map<String, Map<String, Shot>> shots = new HashMap<>(), turrets = new HashMap<>();
    private final Map<String, Blade> blades = new HashMap<>();
    private final Map<String, Once> once = new HashMap<>();
    private final Map<String, Force> magic = new HashMap<>(), burns = new HashMap<>();
    private final Map<String, Mob> mobs = new HashMap<>();
    private final Map<String, Module> modules = new HashMap<>();
    private final Map<String, ArmorSet> sets = new HashMap<>();
    private final Map<String, Map<String, double[]>> rows = new HashMap<>();
    private final Set<String> missing = Collections.synchronizedSet(new LinkedHashSet<>());

    private HurtNumbers(Iterable<String> lines, String from) {
        List<String[]> armor = new ArrayList<>();
        for (String line : lines) {
            if (line.trim().isEmpty() || line.startsWith("#")) continue;
            String[] c = line.split("\t", -1);
            try {
                switch (c[0]) {
                    case "shot" -> shots.computeIfAbsent(c[1], x -> new HashMap<>()).put(c[2], shot(c));
                    case "turret" -> turrets.computeIfAbsent(c[1], x -> new HashMap<>()).put(c[2], shot(c));
                    case "blade" -> blades.put(c[1], new Blade(c[1], new Force(num(c, 2), num(c, 3), num(c, 4), num(c, 5), HurtKind.MELEE), num(c, 6),
                            num(c, 7) != 0, num(c, 8) != 0, num(c, 9)));
                    case "once" -> once.put(c[1], new Once(c[1], new Force(num(c, 3), num(c, 4), num(c, 5), num(c, 6), HurtKind.valueOf(c[2])),
                            num(c, 7), num(c, 8)));
                    case "magic" -> magic.put(c[1], new Force(num(c, 2), num(c, 3), num(c, 4), num(c, 5), HurtKind.ALL));
                    case "burn" -> burns.put(c[1], new Force(num(c, 2), 0, num(c, 4), num(c, 5), HurtKind.FIRE));
                    case "mob" -> mobs.put(c[1], new Mob(num(c, 2), num(c, 3), num(c, 4)));
                    case "module" -> modules.put(c[1], new Module(num(c, 2), num(c, 3), num(c, 4), num(c, 5)));
                    case "set" -> armor.add(c);
                    default -> {
                        double[] v = new double[c.length - 2];
                        for (int i = 0; i < v.length; i++) v[i] = num(c, i + 2);
                        rows.computeIfAbsent(c[0], x -> new HashMap<>()).put(c[1], v);
                    }
                }
            } catch (IllegalArgumentException | ArrayIndexOutOfBoundsException e) {
                LOGGER.warn("the balance's numbers of {}: a line left out: {}", from, line);
            }
        }
        k = rule("K", 0.585);
        h0 = rule("H0", 3);
        q = rule("q", 0.8);
        margin = rule("MARGIN", 1);
        off = rule("OFF", 0.5);
        extra = rule("EXTRA", 1.2);
        corrosion = rule("CORROSION", 0.4);
        corrosionApex = rule("CORROSION_APEX", 0.1);
        charm = rule("CHARM", 0.0075);
        buff = rule("BUFF", 0.05);
        strong = rule("STRONG", 1.2);
        mobMin = rule("MOB_MIN", 0.2);
        mixed = rule("MIXED", 0.8);
        cap = new HurtCapRule.Grows(rule("CAP", 17), rule("CAP_TOP", 20), rule("CAP_OVER", 40));
        capTicks = (int) rule("CAP_TICKS", 20);
        shockTicks = (int) rule("SHOCK_TICKS", 60);
        shockFree = (int) rule("SHOCK_FREE", 160);
        gunMob = rule("GUN_MOB", 0.45);
        pieces = new double[] {rule("PIECE_HEAD", 0.15), rule("PIECE_CHEST", 0.4), rule("PIECE_LEGS", 0.3), rule("PIECE_FEET", 0.15)};
        for (Part p : Part.values()) parts.put(p, rule("PART_" + p.name(), 1));
        for (String[] c : armor) {
            try {
                sets.put(c[1], set(c));
            } catch (IllegalArgumentException | ArrayIndexOutOfBoundsException e) {
                LOGGER.warn("the balance's numbers of {}: a set left out: {}", from, c[1]);
            }
        }
    }

    /** those in force: the jar's, or as the server's files change them */
    public static HurtNumbers get() {
        Tuned t = remote;
        return (t == null ? own : t).numbers();
    }

    /** from a table's lines: a server's, a test's; a broken line is left out and logged */
    public static HurtNumbers parse(Iterable<String> lines, String from) {
        return new HurtNumbers(lines, from);
    }

    private static List<String> read() {
        try (InputStream in = HurtNumbers.class.getResourceAsStream(RESOURCE)) {
            if (in == null) throw new IOException("not in the jar");
            List<String> lines = new ArrayList<>();
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String l = r.readLine(); l != null; l = r.readLine()) lines.add(l);
            return lines;
        } catch (IOException e) {
            throw new IllegalStateException("the mod's own " + RESOURCE, e);
        }
    }

    private static double num(String[] c, int i) {
        return c[i].equals("inf") ? Double.POSITIVE_INFINITY : Double.parseDouble(c[i]);
    }

    private static Shot shot(String[] c) {
        double labor = num(c, 6), pen = num(c, 7);
        Force hit = num(c, 8) > 0 ? new Force(num(c, 8), num(c, 9), labor, pen, HurtKind.valueOf(c[4])) : null;
        Force blast = num(c, 10) > 0 ? new Force(num(c, 10), num(c, 11), labor, pen, HurtKind.valueOf(c[5])) : null;
        if (hit == null && blast == null) throw new IllegalArgumentException("a shot of nothing");
        return new Shot(c[1], c[2], c[3], hit, blast, num(c, 12), num(c, 13), num(c, 14), num(c, 15), num(c, 16), num(c, 17) != 0, num(c, 18), (int) num(c, 19),
                c.length > 20 ? Math.max(1, (int) num(c, 20)) : 1);
    }

    // the columns of a set after its name, labor and free
    private static final HurtKind[] ADDS = {HurtKind.BULLET, HurtKind.BEAM, HurtKind.BLAST, HurtKind.FIRE, HurtKind.SHOCK, HurtKind.MELEE, HurtKind.ALL};

    private static ArmorSet set(String[] c) {
        double free = num(c, 3);
        double[] add = new double[ArmorSet.KINDS], core = new double[ArmorSet.KINDS];
        for (int i = 0; i < ADDS.length; i++) {
            add[ADDS[i].ordinal()] = num(c, 4 + i);
            core[ADDS[i].ordinal()] = num(c, 4 + i) / free;
        }
        int at = 4 + ADDS.length;
        Set<String> abilities = c[at + 6].equals("-") ? Set.of() : Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList(c[at + 6].split(","))));
        Apex apex = c[at + 7].equals("-") ? null : new Apex(num(c, at + 7), num(c, at + 8), num(c, at + 9), (int) num(c, at + 10), num(c, at + 11));
        return new ArmorSet(c[1], num(c, 2), add, core, num(c, at), num(c, at + 1), num(c, at + 2), num(c, at + 3), num(c, at + 4), num(c, at + 5),
                abilities, apex, num(c, at + 12));
    }

    // ---------------------------------------------------------------- lookups

    /** a gun's press with a round, by the balance's names of both (BalanceGunsBase.gunName, ammoName) */
    public Shot shot(String gun, String ammo, Facts facts) {
        return shot(shots, "gun", gun, ammo, facts);
    }

    /** whether the table has a line of this very gun and round; one it has not is not told of as missing */
    public boolean has(String gun, String ammo) {
        Map<String, Shot> own = shots.get(gun);
        return own != null && own.containsKey(ammo);
    }

    /** a turret's shot, by its name without turret_; a turret without rounds has the round "-" */
    public Shot turret(String turret, String ammo, Facts facts) {
        return shot(turrets, "turret", turret, ammo, facts);
    }

    private Shot shot(Map<String, Map<String, Shot>> all, String what, String gun, String ammo, Facts facts) {
        Map<String, Shot> own = all.get(gun);
        Shot s = own == null ? null : own.get(ammo);
        if (s != null) return s;
        Collection<Shot> near = own == null ? null : own.values();
        if (near == null) {
            List<Shot> everyone = new ArrayList<>(), role = new ArrayList<>();
            for (Map<String, Shot> m : all.values()) for (Shot x : m.values()) {
                everyone.add(x);
                if (facts != null && x.role().equals(facts.role())) role.add(x);
            }
            near = role.isEmpty() ? everyone : role;
        }
        double damage = facts == null ? 0 : facts.damage(), ticks = facts == null ? 0 : facts.ticks();
        s = nearest(near, damage, Shot::ntm, Shot::labor, x -> x.gun() + " " + x.ammo());
        missed(what, gun + " with " + ammo, s.gun() + " with " + s.ammo());
        // as strong a second as the one it is taken for: a press rarer than its hits harder
        double by = ticks > 0 && s.ticks() > 0 ? Math.max(0.25, Math.min(4, ticks / s.ticks())) : 1, ntm = damage > 0 ? damage / s.ntm() : 1;
        return new Shot(gun, ammo, s.role(), scaled(s.hit(), by, ntm), scaled(s.blast(), by, ntm), s.radius(), s.shrink(), s.full(), s.till(), s.left(), s.shell(),
                ticks > 0 ? ticks : s.ticks(), s.delay(), damage > 0 ? 1 : s.blasts());
    }

    private static Force scaled(Force f, double hp, double ntm) {
        return f == null ? null : new Force(f.hp() * hp, f.ntm() * ntm, f.labor(), f.pen(), f.kind());
    }

    // blows that are no item's plain swing: their damage says nothing about a sword with as much
    private static final Set<String> NO_SWING = Set.of("fist", "fist_light", "ballistic_gauntlet", "bayonet", "hangman_smack", "mandrake_butt", "plasma_bayonet", "ullapool_caber");

    /** a blade, an axe, a fist, by its item's name; "hand": the bare one, and any item that hits no harder */
    public Blade blade(String item, Facts facts) {
        Blade b = blades.get(item);
        if (b != null) return b;
        if (facts != null && facts.damage() > 0 && facts.damage() <= 1 && blades.containsKey("hand")) return blades.get("hand");
        List<Blade> swung = new ArrayList<>(blades.values());
        swung.removeIf(x -> NO_SWING.contains(x.item()) || x.item().endsWith("_spear"));
        b = nearest(swung, facts == null ? 0 : facts.damage(), x -> x.force().ntm(), x -> x.force().labor(), Blade::item);
        missed("blade", item, b.item());
        return new Blade(item, known(b.force(), facts), b.ticks(), b.stuns(), b.drinks(), b.most());
    }

    /** the table's own line of a blade, or null: no neighbour in its place */
    Blade bladeLine(String item) {
        return blades.get(item);
    }

    /** NTM's damage of a whole plain swing of {@code item} by the table's own line; 0: it has none */
    double swing(String item) {
        Blade b = NO_SWING.contains(item) ? null : blades.get(item);
        return b == null ? 0 : b.force().ntm();
    }

    /** a grenade by its filling's name (grenade_he), a mine, a charge */
    public Once once(String item, Facts facts) {
        Once o = once.get(item);
        if (o != null) return o;
        o = nearest(once.values(), facts == null ? 0 : facts.damage(), x -> x.force().ntm(), x -> x.force().labor(), Once::item);
        missed("thrown thing", item, o.item());
        return new Once(item, known(o.force(), facts), o.radius(), o.shrink());
    }

    /** a potion, a syringe, an arrow, by its name; poison and wither: HP a second */
    public Force magic(String id, Facts facts) {
        Force f = magic.get(id);
        if (f != null) return f;
        f = nearest(magic.values(), facts == null ? 0 : facts.damage(), Force::ntm, Force::labor, x -> "" + x.labor());
        missed("potion", id, "one of labor " + f.labor());
        return known(f, facts);
    }

    // the line taken for an unknown item stands for that item's own damage, when it is known
    private static Force known(Force f, Facts facts) {
        return facts != null && facts.damage() > 0 ? new Force(f.hp(), facts.damage(), f.labor(), f.pen(), f.kind()) : f;
    }

    /** a fire: fire, phosphorus, balefire, black; HP a second */
    public Force burn(String fire) {
        Force f = burns.get(fire);
        if (f != null) return f;
        missed("fire", fire, "fire");
        return burns.getOrDefault("fire", new Force(1, 0, h0, 1, HurtKind.FIRE));
    }

    /** a mob by its id's path; one without a line of its own is an early one, as the file means it */
    public Mob mob(String id) {
        Mob m = mobs.get(id);
        return m != null ? m : mobs.getOrDefault("default", new Mob(h0, 1, 1));
    }

    /** an insert by its item's name, null: it does nothing to a hit */
    public Module module(String item) {
        return modules.get(item);
    }

    private static final Pattern PIECE = Pattern.compile("(.+?)_(?:helmet|chestplate|plate|leggings|legs|boots)(?:_(red|grey))?(?:_jetpack)?");

    /** the set's name of the table a piece's item is of, null: by its name it is no piece of a set */
    public static @Nullable String setName(String item) {
        Matcher m = PIECE.matcher(item);
        return !m.matches() ? null : m.group(2) == null ? m.group(1) : m.group(1) + '_' + m.group(2);
    }

    /** a whole set by the name of its pieces before _helmet, _plate, _legs, _boots; null: a bare body */
    public ArmorSet set(String name, Guard ntm) {
        if (name == null) return BARE;
        ArmorSet s = sets.get(name);
        if (s != null) return s;
        s = nearest(sets.values(), ntm == null ? 0 : ntm.through(), x -> x.guard, x -> x.labor, ArmorSet::name);
        missed("set", name, s.name());
        // its life, not its tricks: an unknown set has none the balance could count
        return new ArmorSet(name, s.labor, finite(s.add, s), finite(s.core, s), s.charm, 1, 1, 1, 0, s.guard, Set.of(), null, 1);
    }

    private static double[] finite(double[] v, ArmorSet s) {
        double[] out = v.clone();
        for (int i = 0; i < out.length; i++) if (Double.isInfinite(out[i])) out[i] = s.add(HurtKind.ALL);
        return out;
    }

    /** Armour that is not one whole set: the sum of its parts, a little less, without abilities. null: nothing in that slot. */
    public ArmorSet mixed(ArmorSet head, ArmorSet chest, ArmorSet legs, ArmorSet feet) {
        ArmorSet[] worn = {head, chest, legs, feet};
        double[] add = new double[ArmorSet.KINDS], core = new double[ArmorSet.KINDS];
        double labor = 0, charm = 0, wear = 0, fall = 1, share = 0;
        for (int i = 0; i < worn.length; i++) {
            ArmorSet s = worn[i];
            if (s == null || s == BARE) continue;
            double[] a = finite(s.add, s), c = finite(s.core, s);
            for (int j = 0; j < add.length; j++) {
                add[j] += mixed * pieces[i] * a[j];
                core[j] += mixed * pieces[i] * c[j];
            }
            share += pieces[i];
            labor += pieces[i] * s.labor;
            charm += pieces[i] * s.charm;
            wear += pieces[i] * s.wear;
            fall -= mixed * pieces[i] * (1 - s.fall);
        }
        if (share <= 0) return BARE;
        return new ArmorSet("mixed", labor, add, core, charm / share, wear / share, 1, fall, 0, 1, Set.of(), null, 1);
    }

    /** the share of a hit a part of the body takes */
    public double part(Part part) {
        return parts.get(part);
    }

    /** the most off a player in {@link #capTicks} ticks, whoever hits them, by how strong the strike is */
    public HurtCapRule.Grows cap() {
        return cap;
    }

    public int capTicks() {
        return capTicks;
    }

    /** how long a shock keeps a set without its abilities */
    public int shockTicks() {
        return shockTicks;
    }

    /** how long after that no other shock takes */
    public int shockFree() {
        return shockFree;
    }

    /** the share of its strength a gun has in a mob's hands */
    public double gunMob() {
        return gunMob;
    }

    /** a line of the sections without a type of their own (turrethp, med, heal, gas, rad, weight, rule), null: none */
    public double[] row(String section, String id) {
        Map<String, double[]> m = rows.get(section);
        double[] v = m == null ? null : m.get(id);
        return v == null ? null : v.clone();
    }

    private double rule(String name, double def) {
        Map<String, double[]> m = rows.get("rule");
        double[] v = m == null ? null : m.get(name);
        return v == null || v.length == 0 ? def : v[0];
    }

    /** what was asked for and not found, each once */
    public List<String> missing() {
        synchronized (missing) {
            return new ArrayList<>(missing);
        }
    }

    // ---------------------------------------------------------------- the nearest

    private void missed(String what, String name, String taken) {
        if (missing.add(what + " " + name)) LOGGER.warn("the balance has no numbers for the {} {}: it counts as {}", what, name, taken);
    }

    private interface Read<T> {
        double of(T x);
    }

    private interface Name<T> {
        String of(T x);
    }

    /** the one of the nearest {@code by} to {@code want}, in times; {@code want} 0: the middle one by labor */
    private static <T> T nearest(Collection<T> all, double want, Read<T> by, Read<T> labor, Name<T> name) {
        // by name first: which of two as near is taken must not hang on a map's order
        List<T> list = new ArrayList<>(all);
        list.sort((a, b) -> name.of(a).compareTo(name.of(b)));
        if (list.isEmpty()) throw new IllegalStateException("the balance's numbers are empty");
        T best = null;
        double far = Double.POSITIVE_INFINITY;
        if (want > 0) for (T x : list) {
            double v = by.of(x), d = v > 0 ? Math.abs(Math.log(v / want)) : Double.POSITIVE_INFINITY;
            if (d < far) {
                far = d;
                best = x;
            }
        }
        if (best != null) return best;
        list.sort((a, b) -> Double.compare(labor.of(a), labor.of(b)));
        return list.get(list.size() / 2);
    }
}
