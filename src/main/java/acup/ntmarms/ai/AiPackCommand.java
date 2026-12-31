package acup.ntmarms.ai;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import acup.ntmarms.GameDirs;
import acup.ntmarms.ai.pack.BotGroup;
import acup.ntmarms.ai.pack.BotPack;
import acup.ntmarms.ai.pack.BotRaid;
import acup.ntmarms.ai.pack.BotTakeover;
import acup.ntmarms.ai.pack.PackProblem;
import acup.ntmarms.ai.pack.PackWords;
import acup.ntmarms.ai.pack.RaidRunner;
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
 * /armsai pack example                 the examples of the mod copied to the game's config/ntmarms/pack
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
                .then(Commands.literal("stop").executes(c -> PackWords.stop(out(c), run(c), null)).then(raids().executes(c -> PackWords.stop(out(c), run(c), raid(c)))))
                .then(Commands.literal("list").executes(c -> PackWords.raids(out(c), run(c)))));
        root.then(Commands.literal("takeover").then(Commands.literal("check").then(id("takeover", () -> BotPack.current().takeovers.keySet())
                        .then(Commands.argument("mob", EntityArgument.entity()).executes(AiPackCommand::met))))
                .then(Commands.literal("list").executes(c -> PackWords.takeovers(out(c), AiPack.current(), AiTakeover.COUNT))));
        root.then(Commands.literal("pack").then(Commands.literal("list").executes(c -> PackWords.records(out(c), AiPack.current())))
                .then(Commands.literal("check").executes(c -> PackWords.problems(out(c), AiPack.current())))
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
        if (g == null) throw AiKitCommand.bad(PackWords.none("group", id));
        return g;
    }

    private static BotRaid raid(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        String id = IdentifierArgument.getId(c, "raid").toString();
        BotRaid r = AiPack.current().raids.get(id);
        if (r == null) throw AiKitCommand.bad(PackWords.none("raid", id));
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

    private static PackWords.Out out(CommandContext<CommandSourceStack> c) {
        CommandSourceStack to = c.getSource();
        return new PackWords.Out() {
            @Override
            public void say(String line, boolean others) {
                to.sendSuccess(() -> Component.literal(line), others);
            }

            @Override
            public void no(String line) {
                to.sendFailure(Component.literal(line));
            }

            @Override
            public void rule(String line, boolean ok) {
                to.sendSuccess(() -> Component.literal(line).withStyle(ok ? ChatFormatting.GREEN : ChatFormatting.RED), false);
            }

            @Override
            public void problem(PackProblem p) {
                to.sendSuccess(() -> AiPack.line(p), false);
            }
        };
    }

    private static RaidRunner<ServerPlayer, AiBot> run(CommandContext<CommandSourceStack> c) {
        return AiRaids.run(c.getSource().getServer());
    }

    // ------------------------------------------------------------------ groups and mobs

    private static int group(CommandContext<CommandSourceStack> c, List<Vec3> at) throws CommandSyntaxException {
        BotGroup g = group(c);
        ServerLevel level = c.getSource().getLevel();
        return PackWords.spawn(out(c), run(c), g, at, (pos, most, why) -> AiRecruit.spawn(level, pos, g, 0, most, why).size());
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
        return PackWords.took(out(c), n, why, g);
    }

    private static int release(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        int n = 0;
        for (Entity e : EntityArgument.getEntities(c, "targets")) if (e instanceof Mob mob && AiRecruit.release(mob)) n++;
        return PackWords.released(out(c), n);
    }

    // ------------------------------------------------------------------ raids and takeovers

    private static int start(CommandContext<CommandSourceStack> c, Collection<ServerPlayer> players, @Nullable Vec3 at, boolean check) throws CommandSyntaxException {
        return PackWords.start(out(c), run(c), raid(c), players, at == null ? null : new double[] {at.x, at.y, at.z}, check);
    }

    private static int check(CommandContext<CommandSourceStack> c, ServerPlayer p) throws CommandSyntaxException {
        return PackWords.check(out(c), run(c), raid(c), p);
    }

    private static int met(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        String id = IdentifierArgument.getId(c, "takeover").toString();
        BotTakeover t = AiPack.current().takeovers.get(id);
        if (t == null) throw AiKitCommand.bad(PackWords.none("takeover", id));
        if (!(EntityArgument.getEntity(c, "mob") instanceof Mob mob)) throw AiKitCommand.bad("that is no mob");
        return PackWords.met(out(c), t, new AiTakeover.Seen(mob), mob.getName().getString(), AiTakeover.met(mob));
    }

    // ------------------------------------------------------------------ files

    private static int example(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        try {
            return PackWords.examples(out(c), GameDirs.get().game(), "/reload");
        } catch (IOException e) {
            throw AiKitCommand.bad("the examples cannot be written: " + e.getMessage());
        }
    }

    private static int balance(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        try {
            return PackWords.balance(out(c), GameDirs.get().game());
        } catch (IOException e) {
            throw AiKitCommand.bad("the list cannot be written: " + e.getMessage());
        }
    }
}
