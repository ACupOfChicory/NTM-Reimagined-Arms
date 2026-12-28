package acup.gunfeel.ai;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import acup.gunfeel.GameDirs;
import acup.gunfeel.GameRandoms;
import acup.gunfeel.HurtNumbers;
import acup.gunfeel.ai.pack.BalancePack;
import acup.gunfeel.ai.pack.BotGroup;
import acup.gunfeel.ai.pack.BotPack;
import acup.gunfeel.ai.pack.BotRaid;
import acup.gunfeel.ai.pack.BotTakeover;
import acup.gunfeel.ai.pack.PackFiles;
import acup.gunfeel.ai.pack.PackProblem;
import acup.gunfeel.ai.pack.RaidBook;
import acup.gunfeel.ai.pack.RaidRules;
import acup.gunfeel.ai.pack.When;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/**
 * The operator's words on an author's bots, under /armsai. They run from anywhere a command does (the chat, a command
 * block, a data pack's function, a quest's reward) and answer with a number for /execute store:
 * <pre>
 * /armsai spawn group &lt;group&gt; [at &lt;pos&gt; | &lt;players&gt;]    its mobs, there; how many came
 * /armsai take &lt;targets&gt; [&lt;group&gt;]     the mobs among the targets become AI mobs of the group (else of their kind's tier)
 * /armsai release &lt;targets&gt;            the AI lets them go: what they were before
 * /armsai raid start &lt;raid&gt; [&lt;players&gt; [at &lt;pos&gt;]]   it comes whatever its conditions say; how many mobs came
 * /armsai raid try &lt;raid&gt; [&lt;players&gt;]    it comes if its conditions, cooldown and limits let it
 * /armsai raid check &lt;raid&gt; [&lt;player&gt;]   why it comes or does not: every rule and what is so; 1: it would come
 * /armsai raid stop [&lt;raid&gt;]           those on are over (lost), their mobs leave
 * /armsai raid list                    those on now, and every raid there is
 * /armsai takeover check &lt;takeover&gt; &lt;mob&gt;   whether this mob would be taken now, every rule, and what was decided as it appeared
 * /armsai takeover list                every takeover, how many mobs it took and left since the server started, and why
 * /armsai pack list                    the tiers, factions, groups, raids and takeovers read
 * /armsai pack check                   what is wrong with the files; how many mistakes
 * /armsai pack example                 the examples of the mod copied to the game's config/ntmgunfeel/pack
 * /armsai pack balance                 every item of the balance with its numbers written to a file; how many are changed
 * </pre>
 */
final class AiPackCommand {
    private AiPackCommand() {
    }

    static void register(LiteralArgumentBuilder<CommandSourceStack> root) {
        root.then(Commands.literal("spawn").then(Commands.literal("group").then(id("group", () -> BotPack.current().groups.keySet())
                .executes(c -> group(c, List.of(c.getSource().getPosition())))
                .then(Commands.literal("at").then(Commands.argument("pos", Vec3Argument.vec3()).executes(c -> group(c, List.of(Vec3Argument.getVec3(c, "pos"))))))
                .then(Commands.argument("players", EntityArgument.players()).executes(c -> {
                    List<Vec3> at = new ArrayList<>();
                    for (ServerPlayer p : EntityArgument.getPlayers(c, "players")) at.add(p.position());
                    return group(c, at);
                })))));
        root.then(Commands.literal("take").then(Commands.argument("targets", EntityArgument.entities()).executes(c -> take(c, null))
                .then(id("group", () -> BotPack.current().groups.keySet()).executes(c -> take(c, group(c))))));
        root.then(Commands.literal("release").then(Commands.argument("targets", EntityArgument.entities()).executes(AiPackCommand::release)));
        root.then(Commands.literal("raid")
                .then(Commands.literal("start").then(raids().executes(c -> start(c, one(c), null, false))
                        .then(Commands.argument("players", EntityArgument.players()).executes(c -> start(c, EntityArgument.getPlayers(c, "players"), null, false))
                                .then(Commands.literal("at").then(Commands.argument("pos", Vec3Argument.vec3())
                                        .executes(c -> start(c, EntityArgument.getPlayers(c, "players"), Vec3Argument.getVec3(c, "pos"), false)))))))
                .then(Commands.literal("try").then(raids().executes(c -> start(c, one(c), null, true))
                        .then(Commands.argument("players", EntityArgument.players()).executes(c -> start(c, EntityArgument.getPlayers(c, "players"), null, true)))))
                .then(Commands.literal("check").then(raids().executes(c -> check(c, one(c).get(0)))
                        .then(Commands.argument("player", EntityArgument.player()).executes(c -> check(c, EntityArgument.getPlayer(c, "player"))))))
                .then(Commands.literal("stop").executes(c -> stop(c, null)).then(raids().executes(c -> stop(c, raid(c)))))
                .then(Commands.literal("list").executes(AiPackCommand::list)));
        root.then(Commands.literal("takeover").then(Commands.literal("check").then(id("takeover", () -> BotPack.current().takeovers.keySet())
                        .then(Commands.argument("mob", EntityArgument.entity()).executes(AiPackCommand::met))))
                .then(Commands.literal("list").executes(AiPackCommand::takeovers)));
        root.then(Commands.literal("pack").then(Commands.literal("list").executes(AiPackCommand::records)).then(Commands.literal("check").executes(AiPackCommand::problems))
                .then(Commands.literal("example").executes(AiPackCommand::example)).then(Commands.literal("balance").executes(AiPackCommand::balance)));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, Identifier> id(String name, Supplier<Collection<String>> known) {
        return Commands.argument(name, IdentifierArgument.id()).suggests((c, b) -> SharedSuggestionProvider.suggestResource(known.get().stream().map(Identifier::parse), b));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, Identifier> raids() {
        return id("raid", () -> BotPack.current().raids.keySet());
    }

    private static BotGroup group(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        String id = IdentifierArgument.getId(c, "group").toString();
        BotGroup g = AiPack.current().groups.get(id);
        if (g == null) throw AiKitCommand.bad("there is no group " + id + " (/armsai pack list has them, /armsai pack check what is wrong with the files)");
        return g;
    }

    private static BotRaid raid(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        String id = IdentifierArgument.getId(c, "raid").toString();
        BotRaid r = AiPack.current().raids.get(id);
        if (r == null) throw AiKitCommand.bad("there is no raid " + id + " (/armsai pack list has them, /armsai pack check what is wrong with the files)");
        return r;
    }

    /** no player named: the one who runs it, else the nearest to where it runs (a command block) */
    private static List<ServerPlayer> one(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        if (c.getSource().getEntity() instanceof ServerPlayer p) return List.of(p);
        ServerPlayer best = null;
        Vec3 at = c.getSource().getPosition();
        for (ServerPlayer p : c.getSource().getLevel().players())
            if (!p.isSpectator() && (best == null || p.distanceToSqr(at) < best.distanceToSqr(at))) best = p;
        if (best == null) throw AiKitCommand.bad("there is no player here: name one");
        return List.of(best);
    }

    private static void say(CommandContext<CommandSourceStack> c, String line, boolean others) {
        c.getSource().sendSuccess(() -> Component.literal(line), others);
    }

    private static void no(CommandContext<CommandSourceStack> c, String line) {
        c.getSource().sendFailure(Component.literal(line));
    }

    // ------------------------------------------------------------------ groups and mobs

    private static int group(CommandContext<CommandSourceStack> c, List<Vec3> at) throws CommandSyntaxException {
        BotGroup g = group(c);
        ServerLevel level = c.getSource().getLevel();
        List<String> why = new ArrayList<>();
        int n = 0;
        for (Vec3 pos : at) {
            RaidRules.Room room = AiRaids.room(level.getServer(), AiRaids.book(level.getServer()), null);
            int left = Math.max(0, room.world() - room.inWorld());
            if (left == 0) why.add("there is no room for more mobs of groups (" + AiRaids.WORLD_KEY + " " + room.world() + ")");
            else n += AiRecruit.spawn(level, pos, g, 0, left, why).size();
        }
        for (String w : why) no(c, w);
        if (n > 0) say(c, n + " of " + g.id(), true);
        return n;
    }

    private static int take(CommandContext<CommandSourceStack> c, @Nullable BotGroup g) throws CommandSyntaxException {
        int n = 0;
        List<String> why = new ArrayList<>();
        for (Entity e : EntityArgument.getEntities(c, "targets")) {
            if (!(e instanceof Mob mob)) continue;
            AiRecruit.Taken t = AiRecruit.take(mob, g, g == null ? null : AiRecruit.line(g, mob), 0);
            if (t.bot() != null) n++;
            else {
                String line = mob.getName().getString() + " " + t.why();
                if (!why.contains(line)) why.add(line);
            }
        }
        for (String w : why) no(c, w);
        int made = n;
        if (n > 0) say(c, made + " AI mob" + (made == 1 ? "" : "s") + (g == null ? "" : " of " + g.id()), true);
        else if (why.isEmpty()) no(c, "none of those is a mob");
        return n;
    }

    private static int release(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        int n = 0;
        for (Entity e : EntityArgument.getEntities(c, "targets")) if (e instanceof Mob mob && AiRecruit.release(mob)) n++;
        if (n > 0) say(c, n + " let go", true);
        else no(c, "none of those is an AI mob");
        return n;
    }

    // ------------------------------------------------------------------ raids

    private static int start(CommandContext<CommandSourceStack> c, Collection<ServerPlayer> players, @Nullable Vec3 at, boolean check) throws CommandSyntaxException {
        BotRaid r = raid(c);
        int n = 0;
        for (ServerPlayer p : players) {
            String who = p.getScoreboardName();
            if (check) {
                RaidBook book = AiRaids.book(AiFacts.level(p).getServer());
                if (!RaidRules.may(AiPack.current(), r, book, AiRaids.asked(p, book), GameRandoms.of(p.getRandom()), RaidRules.Throw.NOW)) {
                    no(c, r.id() + " does not come to " + who + ": /armsai raid check " + r.id() + " " + who);
                    continue;
                }
            }
            AiRaids.Brought b = AiRaids.bring(p, r, at);
            if (b.why() != null) no(c, r.id() + " did not come to " + who + ": " + b.why());
            else say(c, r.id() + " comes to " + who + ": " + b.bots() + " mobs", true);
            n += b.bots();
        }
        return n;
    }

    private static int check(CommandContext<CommandSourceStack> c, ServerPlayer p) throws CommandSyntaxException {
        BotRaid r = raid(c);
        RaidBook book = AiRaids.book(AiFacts.level(p).getServer());
        List<When.Line> lines = new ArrayList<>();
        boolean comes = RaidRules.explain(AiPack.current(), r, book, AiRaids.asked(p, book), lines);
        List<String> on = new ArrayList<>();
        r.on().forEach(t -> on.add(t.toString()));
        say(c, r.id() + " and " + p.getScoreboardName() + ", looked at " + String.join(", ", on) + ":", false);
        lines(c, lines);
        say(c, comes ? "it may come" : "it does not come", false);
        return comes ? 1 : 0;
    }

    private static void lines(CommandContext<CommandSourceStack> c, List<When.Line> lines) {
        for (When.Line l : lines) {
            String text = "  ".repeat(l.depth() + 1) + (l.ok() ? "yes  " : "NO   ") + l.wanted() + (l.now().isEmpty() ? "" : "  (now: " + l.now() + ")");
            c.getSource().sendSuccess(() -> Component.literal(text).withStyle(l.ok() ? ChatFormatting.GREEN : ChatFormatting.RED), false);
        }
    }

    private static int stop(CommandContext<CommandSourceStack> c, @Nullable BotRaid r) {
        var server = c.getSource().getServer();
        RaidBook book = AiRaids.book(server);
        int n = 0;
        for (RaidBook.Active a : book.active()) {
            if (r != null && !a.raid.equals(r.id())) continue;
            AiRaids.end(server, AiPack.current(), book, a, server.getPlayerList().getPlayer(java.util.UUID.fromString(a.player)), RaidBook.Over.GONE);
            n++;
        }
        int over = n;
        if (n > 0) say(c, over + " raid" + (over == 1 ? " is" : "s are") + " over: the mobs leave as nobody looks", true);
        else no(c, "no such raid is on");
        return n;
    }

    private static int list(CommandContext<CommandSourceStack> c) {
        var server = c.getSource().getServer();
        RaidBook book = AiRaids.book(server);
        long now = server.overworld().getGameTime();
        for (RaidBook.Active a : book.active()) {
            ServerPlayer p = server.getPlayerList().getPlayer(java.util.UUID.fromString(a.player));
            say(c, "on: " + a.raid + " at " + (p == null ? a.player : p.getScoreboardName()) + " in " + a.dimension + ", " + a.left() + " of " + a.total + " left, over in "
                    + String.format(Locale.ROOT, "%.1f", Math.max(0, a.end - now) / 1200.0) + " min", false);
        }
        for (BotRaid r : AiPack.current().raids.values())
            say(c, r.id() + (r.enabled() ? "" : " (off)") + ": came " + book.count(RaidBook.What.CAME, r.id(), null) + ", beaten " + book.count(RaidBook.What.WON, r.id(), null), false);
        if (AiPack.current().raids.isEmpty()) say(c, "there are no raids", false);
        return book.active().size();
    }

    // ------------------------------------------------------------------ takeovers

    private static int met(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        String id = IdentifierArgument.getId(c, "takeover").toString();
        BotTakeover t = AiPack.current().takeovers.get(id);
        if (t == null) throw AiKitCommand.bad("there is no takeover " + id + " (/armsai pack list has them, /armsai pack check what is wrong with the files)");
        if (!(EntityArgument.getEntity(c, "mob") instanceof Mob mob)) throw AiKitCommand.bad("that is no mob");
        List<When.Line> lines = new ArrayList<>();
        boolean takes = t.explain(new AiTakeover.Seen(mob), lines);
        say(c, t.id() + " and " + mob.getName().getString() + ":", false);
        lines(c, lines);
        String met = AiTakeover.met(mob);
        say(c, "decided as it appeared: " + (met == null ? "nothing, no takeover was about it then" : met), false);
        say(c, takes ? "one like it would be taken now" : "one like it would be left as it is", false);
        return takes ? 1 : 0;
    }

    private static int takeovers(CommandContext<CommandSourceStack> c) {
        int n = 0;
        for (BotTakeover t : AiPack.current().takeovers.values()) {
            say(c, t.id() + (t.enabled() ? "" : " (off)") + ": " + AiTakeover.told(t), false);
            n += AiTakeover.took(t);
        }
        if (AiPack.current().takeovers.isEmpty()) say(c, "there are no takeovers", false);
        return n;
    }

    // ------------------------------------------------------------------ files

    private static int records(CommandContext<CommandSourceStack> c) {
        BotPack p = AiPack.current();
        say(c, p.counts(), false);
        for (var t : p.tiers.values()) say(c, "tier " + t.id() + (t.danger() == 0 ? "" : ", danger " + t.danger()) + (t.mobs().isEmpty() ? "" : ": " + String.join(", ", t.mobs())), false);
        for (var f : p.factions.values()) say(c, "faction " + f.id() + ": " + f.name(), false);
        for (var g : p.groups.values()) {
            List<String> who = new ArrayList<>();
            for (var m : g.members()) who.add(m.count() + " " + m.entity());
            say(c, "group " + g.id() + ": " + String.join(", ", who), false);
        }
        for (var r : p.raids.values()) say(c, "raid " + r.id() + (r.enabled() ? "" : " (off)"), false);
        for (var t : p.takeovers.values()) say(c, "takeover " + t.id() + (t.enabled() ? "" : " (off)") + ": " + String.join(", ", t.mobs()) + " into " + t.group(), false);
        return p.tiers.size() + p.factions.size() + p.groups.size() + p.raids.size() + p.takeovers.size();
    }

    private static int problems(CommandContext<CommandSourceStack> c) {
        BotPack p = AiPack.current();
        int errors = 0;
        for (PackProblem x : p.problems) {
            if (x.error()) errors++;
            c.getSource().sendSuccess(() -> AiPack.line(x), false);
        }
        say(c, p.counts() + "; " + errors + " mistakes, " + (p.problems.size() - errors) + " warnings", false);
        return errors;
    }

    /** the examples of the mod's jar, by their places in it */
    private static final List<String> EXAMPLES = List.of("bot_tier/conscript", "bot_tier/veteran", "bot_faction/undead", "bot_group/night_patrol", "bot_group/zombie_guard",
            "bot_raid/steel_hunters", "bot_raid/fallout_siege", "bot_faction/fbi", "bot_group/fbi_agents", "bot_takeover/ntm_fbi_raid", "balance/tuning");

    private static int example(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        Path to = GameDirs.get().game().resolve(PackFiles.FOLDER);
        int n = 0;
        try {
            for (String e : EXAMPLES) {
                String at = "data/example/" + PackFiles.MOD + "/" + e + ".json";
                Path file = to.resolve(at);
                // an author's own work under that name is his
                if (Files.exists(file)) continue;
                try (InputStream in = AiPackCommand.class.getResourceAsStream("/" + at)) {
                    if (in == null) throw new IOException(at + " is not in the mod's jar");
                    Files.createDirectories(file.getParent());
                    Files.copy(in, file);
                    n++;
                }
            }
        } catch (IOException e) {
            throw AiKitCommand.bad("the examples cannot be written: " + e.getMessage());
        }
        int made = n;
        say(c, made + " example files written to " + PackFiles.FOLDER + ": change them, set a raid's (a takeover's, the balance's) \"enabled\" to true, then /reload", true);
        return n;
    }

    private static final String LIST = "config/ntmgunfeel/balance-list.txt";

    private static int balance(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        Path to = GameDirs.get().game().resolve(LIST);
        String changed = HurtNumbers.tuned();
        try {
            Files.createDirectories(to.getParent());
            Files.writeString(to, BalancePack.list(HurtNumbers.table(), changed));
        } catch (IOException e) {
            throw AiKitCommand.bad("the list cannot be written: " + e.getMessage());
        }
        int n = (int) changed.lines().count();
        say(c, "every item of the balance is in " + LIST + ", " + n + " changed by this server's files", false);
        return n;
    }
}
