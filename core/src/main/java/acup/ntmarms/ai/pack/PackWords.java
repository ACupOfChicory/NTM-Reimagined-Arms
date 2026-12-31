package acup.ntmarms.ai.pack;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import acup.ntmarms.HurtNumbers;

/**
 * What the operator's words on an author's bots do and answer (/armsai spawn group, take, release, raid, takeover, pack):
 * the version reads the words and hands over what they name; each answers with a number (/execute store).
 */
public final class PackWords {
    /** the examples of the mod's jar, by their places in it */
    static final List<String> EXAMPLES = List.of("bot_tier/conscript", "bot_tier/veteran", "bot_faction/undead", "bot_group/night_patrol", "bot_group/zombie_guard",
            "bot_raid/steel_hunters", "bot_raid/fallout_siege", "bot_faction/fbi", "bot_group/fbi_agents", "bot_takeover/ntm_fbi_raid", "balance/tuning");
    /** where /armsai pack balance writes, in the game's folder */
    public static final String LIST = "config/ntmarms/balance-list.txt";

    /** who gave the command */
    public interface Out {
        /** others: the other operators hear of it too */
        void say(String line, boolean others);

        void no(String line);

        /** a line of a rule: green where it is so, red where not */
        void rule(String line, boolean ok);

        /** {@link PackLoad#line}: red for a mistake, yellow for a warning */
        void problem(PackProblem p);
    }

    private PackWords() {
    }

    /** kind: "group"; why there is none of this id */
    public static String none(String kind, String id) {
        return "there is no " + kind + " " + id + " (/armsai pack list has them, /armsai pack check what is wrong with the files)";
    }

    // ------------------------------------------------------------------ groups and mobs

    /** makes the group's mobs at one of the places asked for; how many */
    public interface Maker<A> {
        int make(A at, int most, List<String> why);
    }

    /** /armsai spawn group */
    public static <A> int spawn(Out out, RaidRunner<?, ?> run, BotGroup g, List<A> at, Maker<A> maker) {
        List<String> why = new ArrayList<>();
        int n = 0;
        for (A pos : at) {
            RaidRules.Room room = run.room(null);
            int left = room.inWorldLeft();
            if (left == 0) why.add("there is no room for more mobs of groups (" + RaidRunner.WORLD_KEY + " " + room.world() + ")");
            else n += maker.make(pos, left, why);
        }
        for (String w : why) out.no(w);
        if (n > 0) out.say(n + " of " + g.id(), true);
        return n;
    }

    /** /armsai take, once done; why: of those that were not, each reason once */
    public static int took(Out out, int n, List<String> why, @Nullable BotGroup g) {
        for (String w : why) out.no(w);
        if (n > 0) out.say(n + " AI mob" + (n == 1 ? "" : "s") + (g == null ? "" : " of " + g.id()), true);
        else if (why.isEmpty()) out.no("none of those is a mob");
        return n;
    }

    /** /armsai release, once done */
    public static int released(Out out, int n) {
        if (n > 0) out.say(n + " let go", true);
        else out.no("none of those is an AI mob");
        return n;
    }

    // ------------------------------------------------------------------ raids

    /** /armsai raid start, and try (check); at: where, null: the raid finds it */
    public static <P> int start(Out out, RaidRunner<P, ?> run, BotRaid r, Collection<P> players, double @Nullable [] at, boolean check) {
        int n = 0;
        for (P p : players) {
            String who = run.game.name(p);
            if (check && !RaidRules.may(run.game.pack(), r, run.book, run.asked(p), run.game.random(p), RaidRules.Throw.NOW)) {
                out.no(r.id() + " does not come to " + who + ": /armsai raid check " + r.id() + " " + who);
                continue;
            }
            RaidRunner.Brought b = run.bring(p, r, at);
            if (b.why() != null) out.no(r.id() + " did not come to " + who + ": " + b.why());
            else out.say(r.id() + " comes to " + who + ": " + b.bots() + " mobs", true);
            n += b.bots();
        }
        return n;
    }

    /** /armsai raid check; 1: it would come */
    public static <P> int check(Out out, RaidRunner<P, ?> run, BotRaid r, P p) {
        List<When.Line> lines = new ArrayList<>();
        boolean comes = RaidRules.explain(run.game.pack(), r, run.book, run.asked(p), lines);
        List<String> on = new ArrayList<>();
        for (Trigger t : r.on()) on.add(t.toString());
        out.say(r.id() + " and " + run.game.name(p) + ", looked at " + String.join(", ", on) + ":", false);
        rules(out, lines);
        out.say(comes ? "it may come" : "it does not come", false);
        return comes ? 1 : 0;
    }

    private static void rules(Out out, List<When.Line> lines) {
        for (When.Line l : lines) {
            StringBuilder b = new StringBuilder();
            for (int i = 0; i <= l.depth(); i++) b.append("  ");
            out.rule(b + (l.ok() ? "yes  " : "NO   ") + l.wanted() + (l.now().isEmpty() ? "" : "  (now: " + l.now() + ")"), l.ok());
        }
    }

    /** /armsai raid stop; r: that one alone */
    public static int stop(Out out, RaidRunner<?, ?> run, @Nullable BotRaid r) {
        int n = run.stop(r == null ? null : r.id());
        if (n > 0) out.say(n + " raid" + (n == 1 ? " is" : "s are") + " over: the mobs leave as nobody looks", true);
        else out.no("no such raid is on");
        return n;
    }

    /** /armsai raid list; how many are on */
    public static <P> int raids(Out out, RaidRunner<P, ?> run) {
        long now = run.game.tick();
        for (RaidBook.Active a : run.book.active()) {
            P p = run.game.player(a.player);
            out.say("on: " + a.raid + " at " + (p == null ? a.player : run.game.name(p)) + " in " + a.dimension + ", " + a.left() + " of " + a.total + " left, over in "
                    + String.format(Locale.ROOT, "%.1f", Math.max(0, a.end - now) / 1200.0) + " min", false);
        }
        Map<String, BotRaid> raids = run.game.pack().raids;
        for (BotRaid r : raids.values())
            out.say(r.id() + (r.enabled() ? "" : " (off)") + ": came " + run.book.count(RaidBook.What.CAME, r.id(), null) + ", beaten "
                    + run.book.count(RaidBook.What.WON, r.id(), null), false);
        if (raids.isEmpty()) out.say("there are no raids", false);
        return run.book.active().size();
    }

    // ------------------------------------------------------------------ takeovers

    /** /armsai takeover check; name: the mob's, met: what was decided of it as it appeared, null: nothing. 1: it would be taken */
    public static int met(Out out, BotTakeover t, BotTakeover.Seen mob, String name, @Nullable String met) {
        List<When.Line> lines = new ArrayList<>();
        boolean takes = t.explain(mob, lines);
        out.say(t.id() + " and " + name + ":", false);
        rules(out, lines);
        out.say("decided as it appeared: " + (met == null ? "nothing, no takeover was about it then" : met), false);
        out.say(takes ? "one like it would be taken now" : "one like it would be left as it is", false);
        return takes ? 1 : 0;
    }

    /** /armsai takeover list; how many mobs were taken */
    public static int takeovers(Out out, BotPack pack, TakeoverCount count) {
        int n = 0;
        for (BotTakeover t : pack.takeovers.values()) {
            out.say(t.id() + (t.enabled() ? "" : " (off)") + ": " + count.told(t), false);
            n += count.took(t);
        }
        if (pack.takeovers.isEmpty()) out.say("there are no takeovers", false);
        return n;
    }

    // ------------------------------------------------------------------ files

    /** /armsai pack list; how many records */
    public static int records(Out out, BotPack p) {
        out.say(p.counts(), false);
        for (BotTier t : p.tiers.values())
            out.say("tier " + t.id() + (t.danger() == 0 ? "" : ", danger " + t.danger()) + (t.mobs().isEmpty() ? "" : ": " + String.join(", ", t.mobs())), false);
        for (BotFaction f : p.factions.values()) out.say("faction " + f.id() + ": " + f.name(), false);
        for (BotGroup g : p.groups.values()) {
            List<String> who = new ArrayList<>();
            for (BotGroup.Member m : g.members()) who.add(m.count() + " " + m.entity());
            out.say("group " + g.id() + ": " + String.join(", ", who), false);
        }
        for (BotRaid r : p.raids.values()) out.say("raid " + r.id() + (r.enabled() ? "" : " (off)"), false);
        for (BotTakeover t : p.takeovers.values())
            out.say("takeover " + t.id() + (t.enabled() ? "" : " (off)") + ": " + String.join(", ", t.mobs()) + " into " + t.group(), false);
        return p.tiers.size() + p.factions.size() + p.groups.size() + p.raids.size() + p.takeovers.size();
    }

    /** /armsai pack check; how many mistakes */
    public static int problems(Out out, BotPack p) {
        int errors = 0;
        for (PackProblem x : p.problems) {
            if (x.error()) errors++;
            out.problem(x);
        }
        out.say(p.counts() + "; " + errors + " mistakes, " + (p.problems.size() - errors) + " warnings", false);
        return errors;
    }

    /**
     * /armsai pack example: the examples copied out of the jar to the author's folder; how many were written.
     *
     * @param reload the command that reads them, in this version
     */
    public static int examples(Out out, Path gameDir, String reload) throws IOException {
        Path to = gameDir.resolve(PackFiles.FOLDER);
        int n = 0;
        for (String e : EXAMPLES) {
            String at = "data/example/" + PackFiles.MOD + "/" + e + ".json";
            Path file = to.resolve(at);
            // an author's own work under that name is his
            if (Files.exists(file)) continue;
            try (InputStream in = PackWords.class.getResourceAsStream("/" + at)) {
                if (in == null) throw new IOException(at + " is not in the mod's jar");
                Files.createDirectories(file.getParent());
                Files.copy(in, file);
                n++;
            }
        }
        out.say(n + " example files written to " + PackFiles.FOLDER + ": change them, set a raid's (a takeover's, the balance's) \"enabled\" to true, then " + reload, true);
        return n;
    }

    /** /armsai pack balance: every item of the balance with its numbers in {@link #LIST}; how many are changed by the server's files */
    public static int balance(Out out, Path gameDir) throws IOException {
        Path to = gameDir.resolve(LIST);
        String changed = HurtNumbers.tuned();
        Files.createDirectories(to.getParent());
        Files.write(to, BalancePack.list(HurtNumbers.table(), changed).getBytes(StandardCharsets.UTF_8));
        int n = (int) changed.lines().count();
        out.say("every item of the balance is in " + LIST + ", " + n + " changed by this server's files", false);
        return n;
    }
}
