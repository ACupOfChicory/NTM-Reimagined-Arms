package acup.ntmarms.ai.pack;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Predicate;

import org.jspecify.annotations.Nullable;

import com.google.gson.JsonElement;

import acup.ntmarms.HurtNumbers;

/**
 * A modpack author's changes to the balance: the files {@code data/<namespace>/ntmarms/balance/<name>.json}
 * (docs/balance-tuning.md), each naming the items it changes and by how much. They are laid over the table of the mod
 * (HurtNumbers.table); what comes out is the table's lines that are other now ({@link #lines}), for HurtNumbers.tune, which
 * the server's players are sent too.
 *
 * <p>Numbers are times: 1.2 makes it a fifth more. {@code hp} says the damage itself. A mistake is told of with its place
 * (PackProblem) and leaves that number alone out; the rest of the file counts. Files count one after another by their ids,
 * so two that change one thing both do.
 */
public final class BalancePack {
    /** the lines that are other than the mod's, each ended with a line break; "" for none */
    public final String lines;
    /** the names of what is changed, as in the table */
    public final Set<String> changed;

    private BalancePack(String lines, Set<String> changed) {
        this.lines = lines;
        this.changed = changed;
    }

    /** the most a number is multiplied by, and the most HP one may say */
    private static final double TIMES = 100, HP = 10_000;
    /** the least a protection or a health is multiplied by: without any the rule has nothing to divide by */
    private static final double LEAST = 0.01;
    private static final String TWICE = "\"damage\" and \"hp\" say the same thing: leave one";

    // the table's columns, by HurtNumbers' own reading of them
    private static final int LABOR = 2;
    private static final int SHOT_PEN = 7, SHOT_HIT = 8, SHOT_BLAST = 10, SHOT_RADIUS = 12, SHOT_SHARE = 13, SHOT_FULL = 14, SHOT_TILL = 15;
    private static final int BLADE_HP = 2, BLADE_PEN = 5;
    private static final int ONCE_HP = 3, ONCE_PEN = 6, ONCE_RADIUS = 7, ONCE_SHARE = 8;
    private static final int FORCE_HP = 2, FORCE_PEN = 5;
    private static final int MOB_DAMAGE = 3, MOB_HEALTH = 4;
    private static final int SET_ADDS = 4, SET_WEAR = 12, SET_REGEN = 15;
    private static final List<String> KINDS = List.of("bullet", "beam", "blast", "fire", "shock", "melee");
    private static final Map<String, String> RULES = Map.of("most_hp_per_second", "CAP", "most_hp_of_a_strong_hit", "CAP_TOP", "overkill_hp", "CAP_OVER", "corrosion", "CORROSION", "corrosion_apex", "CORROSION_APEX", "head", "PART_HEAD", "body", "PART_BODY", "arms", "PART_ARMS", "legs", "PART_LEGS");

    /**
     * The files read over {@code table}; what is wrong with them is put to {@code files}' own problems, to be told with the
     * others. {@code mob}: whether the game has a mob of that id (one without a line of its own gets one).
     */
    public static BalancePack read(PackFiles files, List<String> table, Predicate<String> mob) {
        Over over = new Over(table);
        for (Map.Entry<String, PackFiles.Source> e : files.files.get(PackFiles.Kind.BALANCE).entrySet()) {
            PackReader.Sink sink = new PackReader.Sink(e.getValue().file(), "hbm", files.problems);
            JsonElement json = PackFiles.parse(sink, e.getValue().text());
            if (json != null) over.file(new PackReader(sink, "", json.getAsJsonObject()), mob);
        }
        StringBuilder out = new StringBuilder();
        Set<String> changed = new LinkedHashSet<>();
        for (Row r : over.rows.values()) if (r.changed) {
            out.append(String.join("\t", r.cells)).append('\n');
            changed.add(r.name());
        }
        return new BalancePack(out.toString(), changed);
    }

    private static final class Row {
        final String[] cells;
        boolean changed;

        Row(String[] cells) {
            this.cells = cells;
        }

        String name() {
            return cells[0] + " " + cells[1] + (paired(cells[0]) ? " " + cells[2] : "");
        }

        double get(int at) {
            return cells[at].equals("inf") ? Double.POSITIVE_INFINITY : cells[at].equals("-") ? 0 : Double.parseDouble(cells[at]);
        }

        void set(int at, double v) {
            if (get(at) == v) return;
            cells[at] = Double.isInfinite(v) ? "inf" : number(v);
            changed = true;
        }

        void times(int at, @Nullable Double by) {
            if (by != null) set(at, get(at) * by);
        }
    }

    private static boolean paired(String section) {
        return section.equals("shot") || section.equals("turret");
    }

    private static String number(double v) {
        return v == Math.rint(v) && Math.abs(v) < 1e9 ? Long.toString((long) v) : Double.toString(v);
    }

    /** the table's lines by what they are of, changed as the files are read */
    private static final class Over {
        final Map<String, Row> rows = new LinkedHashMap<>();
        // the names of each section, and the rounds of each gun and turret
        final Map<String, TreeSet<String>> names = new TreeMap<>();
        final Map<String, List<Row>> shots = new TreeMap<>();

        Over(List<String> table) {
            for (String line : table) {
                if (line.trim().isEmpty() || line.startsWith("#")) continue;
                add(new Row(line.split("\t", -1)));
            }
        }

        private Row add(Row r) {
            rows.put(r.name(), r);
            names.computeIfAbsent(r.cells[0], k -> new TreeSet<>()).add(r.cells[1]);
            if (paired(r.cells[0])) shots.computeIfAbsent(r.cells[0] + " " + r.cells[1], k -> new ArrayList<>()).add(r);
            return r;
        }

        void file(PackReader r, Predicate<String> mob) {
            if (!r.flag("enabled", true)) return;
            each(r, "guns", "gun", "shot", BalancePack::gun, (e, name) -> shots(e, "shot", name));
            each(r, "turrets", "turret", "turret", BalancePack::turret, (e, name) -> {
                Row health = rows.get("turrethp " + name);
                Double by = e.number("health", LEAST, TIMES);
                if (by != null && health == null) e.error("health", "this turret's health is not the balance's");
                else if (by != null) health.times(2, by);
                shots(e, "turret", name);
            });
            each(r, "melee", "blade", "blade", BalancePack::path, (e, name) -> {
                Row b = rows.get("blade " + name);
                damage(e, b, BLADE_HP);
                b.times(BLADE_PEN, times(e, "piercing"));
            });
            each(r, "thrown", "grenade, mine or charge", "once", BalancePack::path, (e, name) -> {
                Row o = rows.get("once " + name);
                damage(e, o, ONCE_HP);
                o.times(ONCE_PEN, times(e, "piercing"));
                radius(e, List.of(o), ONCE_RADIUS, ONCE_SHARE);
            });
            each(r, "effects", "potion, syringe or arrow", "magic", BalancePack::path, (e, name) -> force(e, rows.get("magic " + name)));
            each(r, "fires", "fire", "burn", BalancePack::path, (e, name) -> force(e, rows.get("burn " + name)));
            each(r, "armor", "set of armour", "set", BalancePack::set, (e, name) -> armor(e, rows.get("set " + name)));
            each(r, "inserts", "insert", "module", BalancePack::path, (e, name) -> {
                Double by = times(e, "protection");
                // the share it takes off: never all of it
                for (int i = 2; i <= 4 && by != null; i++) rows.get("module " + name).set(i, Math.min(0.9, rows.get("module " + name).get(i) * by));
            });
            each(r, "medicines", "medicine", "med", BalancePack::path, (e, name) -> {
                Row m = rows.get("med " + name);
                set(m, 2, e.number("hp", 0, HP));
                set(m, 3, e.number("seconds", 0.05, 600));
                set(m, 4, e.number("pause", 0, 600));
            });
            mobs(r, mob);
            PackReader rules = r.object("rules", "{ \"head\": 1.5, … }");
            if (rules != null) {
                for (String key : new TreeSet<>(RULES.keySet())) {
                    Double v = rules.number(key, key.contains("hp") ? 0.5 : 0, key.contains("hp") ? HP : key.startsWith("corrosion") ? 0.9 : TIMES);
                    if (v != null) rows.get("rule " + RULES.get(key)).set(2, v);
                }
                rules.done(false);
            }
            r.done(false);
        }

        private interface Item {
            void read(PackReader entry, String name);
        }

        private interface Named {
            String of(String written);
        }

        // each item of a section of the file, by the table's name of it; one the table has not is told of, with the nearest it has
        private void each(PackReader file, String key, String what, String section, Named named, Item item) {
            PackReader in = file.object(key, "{ \"hbm:…\": { \"damage\": 1.2 } }");
            if (in == null) return;
            TreeSet<String> known = names.getOrDefault(section, new TreeSet<>());
            for (String written : in.names()) {
                String name = named.of(written);
                if (!known.contains(name)) {
                    in.error(written, "the balance has no " + what + " of that name" + PackReader.maybe(name, known) + "; /armsai pack balance writes them all to a file");
                    continue;
                }
                PackReader e = in.object(written, "{ \"damage\": 1.2 }");
                if (e == null) continue;
                item.read(e, name);
                e.done(false);
            }
        }

        // what is said of the whole gun counts for each of its rounds, then what is said of the round
        private void shots(PackReader e, String section, String name) {
            List<Row> all = shots.get(section + " " + name);
            if (e.has("hp") && all.size() > 1) e.error("hp", "is of one round: write it in \"rounds\", or \"damage\" here for all of them");
            shot(e, all);
            PackReader rounds = e.object("rounds", "{ \"r762_ap\": { \"damage\": 1.2 } }");
            if (rounds == null) return;
            Map<String, Row> by = new TreeMap<>();
            for (Row s : all) by.put(s.cells[2], s);
            for (String written : rounds.names()) {
                Row s = by.get(round(written));
                if (s == null) {
                    rounds.error(written, "no round of its" + PackReader.maybe(round(written), by.keySet()) + "; it takes " + String.join(", ", by.keySet()));
                    continue;
                }
                PackReader one = rounds.object(written, "{ \"damage\": 1.2 }");
                if (one == null) continue;
                shot(one, List.of(s));
                one.done(false);
            }
        }

        private void shot(PackReader e, List<Row> of) {
            Double by = times(e, "damage"), hp = of.size() == 1 ? e.number("hp", 0.01, HP) : null, piercing = times(e, "piercing"), range = e.number("range", 0.05, TIMES);
            if (by != null && hp != null) e.error("hp", TWICE);
            else if (hp != null) by = hp / (of.get(0).get(SHOT_HIT) + of.get(0).get(SHOT_BLAST));
            List<Row> bursts = new ArrayList<>();
            for (Row s : of) {
                // nothing at all would be no such hit, and the line no shot
                for (int at : new int[] {SHOT_HIT, SHOT_BLAST}) if (by != null && s.get(at) > 0) s.set(at, Math.max(1e-6, s.get(at) * by));
                s.times(SHOT_PEN, piercing);
                s.times(SHOT_FULL, range);
                s.times(SHOT_TILL, range);
                if (s.get(SHOT_BLAST) > 0) bursts.add(s);
            }
            if (!bursts.isEmpty()) radius(e, bursts, SHOT_RADIUS, SHOT_SHARE);
            else if (e.has("radius")) e.sink.warn(e.at("radius"), "it has no blast, left out");
        }

        private void mobs(PackReader file, Predicate<String> there) {
            PackReader in = file.object("mobs", "{ \"minecraft:zombie\": { \"damage\": 1.2 } }");
            if (in == null) return;
            for (String written : in.names()) {
                String id = written.indexOf(':') < 0 && !written.equals("default") ? "minecraft:" + written : written, name = path(id);
                Row m = rows.get("mob " + name);
                if (m == null) {
                    if (!there.test(id)) {
                        in.error(written, "there is no such mob" + PackReader.maybe(name, names.get("mob")));
                        continue;
                    }
                    // as the default one until this file says otherwise
                    String[] cells = rows.get("mob default").cells.clone();
                    cells[1] = name;
                    m = add(new Row(cells));
                }
                PackReader e = in.object(written, "{ \"damage\": 1.2 }");
                if (e == null) continue;
                m.times(MOB_DAMAGE, times(e, "damage"));
                m.times(MOB_HEALTH, e.number("health", LEAST, TIMES));
                e.done(false);
            }
        }

        private static void armor(PackReader e, Row s) {
            Double all = e.number("protection", LEAST, TIMES);
            for (int i = 0; i <= KINDS.size(); i++) if (!Double.isInfinite(s.get(SET_ADDS + i))) s.times(SET_ADDS + i, all);
            PackReader from = e.object("protection_from", "{ \"bullet\": 1.2 }");
            if (from != null) {
                for (int i = 0; i < KINDS.size(); i++) {
                    Double by = from.number(KINDS.get(i), LEAST, TIMES);
                    if (by != null && Double.isInfinite(s.get(SET_ADDS + i))) from.error(KINDS.get(i), "this set lets none of it in");
                    else s.times(SET_ADDS + i, by);
                }
                from.done(false);
            }
            s.times(SET_WEAR, e.number("durability", LEAST, TIMES));
            set(s, SET_REGEN, e.number("regen", 0, HP));
        }

        private static void force(PackReader e, Row f) {
            damage(e, f, FORCE_HP);
            f.times(FORCE_PEN, times(e, "piercing"));
        }

        private static void damage(PackReader e, Row r, int at) {
            Double by = times(e, "damage"), hp = e.number("hp", 0.01, HP);
            if (by != null && hp != null) e.error("hp", TWICE);
            else if (hp != null) r.set(at, hp);
            else r.times(at, by);
        }

        // the blast NTM makes is not made wider: beyond its own edge nobody is asked for a hurt
        private static void radius(PackReader e, List<Row> of, int radius, int share) {
            Double by = e.number("radius", 0.05, TIMES);
            if (by == null) return;
            double least = by;
            for (Row r : of) {
                double most = r.get(share) > 0 ? Math.min(by, 1 / r.get(share)) : by;
                least = Math.min(least, most);
                r.times(radius, most);
                r.set(share, Math.min(1, r.get(share) * most));
            }
            if (least < by) e.sink.warn(e.at("radius"), "NTM's own blast ends sooner: " + number(Math.floor(least * 100) / 100) + " is the most, taken instead");
        }

        private static void set(Row r, int at, @Nullable Double v) {
            if (v != null) r.set(at, v);
        }

        private static @Nullable Double times(PackReader e, String key) {
            return e.number(key, 0, TIMES);
        }
    }

    // ---------------------------------------------------------------- the table's names, by the game's ids

    private static String path(String id) {
        return id.substring(id.indexOf(':') + 1);
    }

    private static String without(String name, String start) {
        return name.startsWith(start) ? name.substring(start.length()) : name;
    }

    private static String gun(String id) {
        return without(path(id), "gun_");
    }

    // as the balance names a round by its item (BalanceGunsBase.ammoName)
    private static String round(String id) {
        return without(without(path(id), "ammo_standard_"), "ammo_");
    }

    private static String turret(String id) {
        return without(path(id), "turret_");
    }

    // a piece's id is as good as its set's name
    private static String set(String id) {
        String set = HurtNumbers.setName(path(id));
        return set == null ? path(id) : set;
    }

    // ---------------------------------------------------------------- everything there is

    private static final Map<String, String> TITLES = new LinkedHashMap<>();

    static {
        TITLES.put("shot", "guns: HP a shot takes off a player without armour, by round");
        TITLES.put("turret", "turrets: the same");
        TITLES.put("blade", "melee: HP of a full blow");
        TITLES.put("once", "thrown: HP in the middle of the blast, how far it reaches in blocks");
        TITLES.put("set", "armor: times fewer HP lost to a bullet, a beam, a blast, a fire, a shock, a blow of its own time");
        TITLES.put("mob", "mobs: times NTM's damage and health (any other mob may be named too: it is as \"default\")");
        TITLES.put("magic", "effects: HP");
        TITLES.put("burn", "fires: HP a second");
        TITLES.put("module", "inserts: the share taken off bullets, blasts, everything");
        TITLES.put("med", "medicines: HP, over so many seconds, the pause before the next");
    }

    /** every item of {@code table} as {@code lines} leave it, for an author to see the names and the numbers */
    public static String list(List<String> table, String lines) {
        List<String> all = new ArrayList<>(table);
        all.addAll(List.of(lines.split("\n")));
        Map<String, Row> rows = new LinkedHashMap<>();
        Collection<String> own = new LinkedHashSet<>();
        for (int i = 0; i < all.size(); i++) {
            String line = all.get(i);
            if (line.trim().isEmpty() || line.startsWith("#")) continue;
            Row r = new Row(line.split("\t", -1));
            rows.put(r.name(), r);
            if (i >= table.size()) own.add(r.name());
        }
        StringBuilder out = new StringBuilder("# What the balance has, with the changes of this server's files (marked *). /armsai pack balance writes it anew.\n"
                + "# How to change it: docs/balance-tuning.md of the mod's page.\n");
        for (Map.Entry<String, String> t : TITLES.entrySet()) {
            out.append("\n# ").append(t.getValue()).append('\n');
            String gun = null;
            for (Row r : rows.values()) {
                if (!r.cells[0].equals(t.getKey())) continue;
                String mark = own.contains(r.name()) ? " *" : "";
                if (paired(r.cells[0])) {
                    if (!r.cells[1].equals(gun)) out.append(gun = r.cells[1]).append('\n');
                    out.append("    ").append(r.cells[2]).append(' ').append(shown(r.get(SHOT_HIT) + r.get(SHOT_BLAST))).append(mark).append('\n');
                } else out.append(r.cells[1]).append(' ').append(numbers(r)).append(mark).append('\n');
            }
        }
        return out.toString();
    }

    private static String numbers(Row r) {
        return switch (r.cells[0]) {
            case "blade", "magic", "burn" -> shown(r.get(BLADE_HP));
            case "once" -> shown(r.get(ONCE_HP)) + ", " + shown(r.get(ONCE_RADIUS));
            case "set" -> {
                List<String> v = new ArrayList<>();
                for (int i = 0; i < KINDS.size(); i++) v.add(Double.isInfinite(r.get(SET_ADDS + i)) ? "none gets in" : shown(1 + r.get(SET_ADDS + i)));
                yield String.join(", ", v);
            }
            case "mob" -> shown(r.get(MOB_DAMAGE)) + ", " + shown(r.get(MOB_HEALTH));
            default -> shown(r.get(LABOR)) + ", " + shown(r.get(LABOR + 1)) + ", " + shown(r.get(LABOR + 2));
        };
    }

    private static String shown(double v) {
        String s = String.format(Locale.ROOT, "%.2f", v);
        return s.endsWith("00") ? s.substring(0, s.length() - 3) : s;
    }
}
