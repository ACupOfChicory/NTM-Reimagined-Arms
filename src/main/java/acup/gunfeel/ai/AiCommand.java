package acup.gunfeel.ai;

import acup.gunfeel.McApi;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import org.jspecify.annotations.Nullable;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * The mob AI's operator command:
 * <pre>
 * /armsai debug [radius]   show (again: hide) the tactical map's cells around you, radius 16 blocks by default, and
 *                          what the AI mobs round you think; while anyone watches, their decisions go to the journal
 * /armsai debug rooms [radius]  show (again: hide) the buildings round you as the AI reads them, radius 24 by default:
 *                          rooms, corridors, ways with the cells beside them, windows, stairs, places under a roof
 *                          that are no building; the colours are said in the chat
 * /armsai debug walls      with them, the blocks of the rooms' shells by their kind (again: without)
 * /armsai debug dump       the same in numbers: a line in the chat, the rest in the journal
 * /armsai log on|off       the AI mobs' decision journal in logs/ntm-gunfeel-debug.log with no one watching too
 *                          (AiThoughts); off by default
 * /armsai info             the map of this level: sections, builds, their time, block changes seen; the AI mobs and
 *                          what their looks cost
 * /armsai spawn fbi|dummy [count] [gun] [armor …] [ammo &lt;round&gt;] [role &lt;name&gt;] [team &lt;name&gt;]   AI mobs round you (NTM's FBI agent
 *                          or test dummy), 1 by default; in a team of the game's (made if there is none) they fight the
 *                          other teams (AiTeams); the armour they wear and the round their guns load, in any order (AiKit)
 * /armsai kit &lt;targets&gt; [armor …] [ammo &lt;round&gt;] [role &lt;name&gt;]   the AI mobs among the targets change armour, load
 *                          the round, take the role (what each is to its squad whatever its gun; auto: by its gun)
 * /armsai clear            every AI mob of this level goes
 * /armsai ammo infinite|&lt;rounds&gt;   what every AI mob of this level carries besides its gun
 * /armsai bunker [squad]   a bunker of stone bricks 20 blocks ahead, a slit facing you, a doorway at its back, one
 *                          inside at the slit (team bunker_in, it does not walk); beside you a squad, 4 by default, a
 *                          grenade each (team bunker_out), both knowing of the other (AiBunker)
 * </pre>
 * An author's groups and raids (spawn group, take, release, raid …, pack …): AiPackCommand.
 */
public final class AiCommand {
    /** where the decision journal goes (DebugLog's file) */
    static final String JOURNAL = AiCommandBase.JOURNAL;

    private AiCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        var root = Commands.literal("armsai").requires(McApi.gameMasters());
        root.then(Commands.literal("debug").executes(c -> debug(c, 16))
                .then(Commands.argument("radius", IntegerArgumentType.integer(4, 48))
                        .executes(c -> debug(c, IntegerArgumentType.getInteger(c, "radius"))))
                .then(Commands.literal("rooms").executes(c -> rooms(c, 24))
                        .then(Commands.argument("radius", IntegerArgumentType.integer(4, 48))
                                .executes(c -> rooms(c, IntegerArgumentType.getInteger(c, "radius")))))
                .then(Commands.literal("terrain").executes(c -> terrain(c, 48))
                        .then(Commands.argument("radius", IntegerArgumentType.integer(8, 96))
                                .executes(c -> terrain(c, IntegerArgumentType.getInteger(c, "radius")))))
                .then(Commands.literal("walls").executes(AiCommand::walls))
                .then(Commands.literal("dump").executes(AiCommand::dump)));
        root.then(Commands.literal("info").executes(AiCommand::info));
        root.then(Commands.literal("log").then(Commands.literal("on").executes(c -> log(c, true)))
                .then(Commands.literal("off").executes(c -> log(c, false))));
        for (AiSpawn.Kind kind : AiSpawn.Kind.values()) {
            String name = kind.name().toLowerCase(java.util.Locale.ROOT);
            // spawn <kind> [count] [gun] [armor …] [ammo <round>] [team <name>]: the words after the gun in any order
            // (AiKit), after the count or the kind too (the kind's own gun)
            var byGun = Commands.argument("gun", IdentifierArgument.id()).suggests((c, b) -> SharedSuggestionProvider.suggestResource(guns(), b))
                    .executes(c -> spawn(c, kind, IntegerArgumentType.getInteger(c, "count"), IdentifierArgument.getId(c, "gun"), null));
            AiKitCommand.words(byGun, true, c -> java.util.List.of(hand(kind, BuiltInRegistries.ITEM.getOptional(IdentifierArgument.getId(c, "gun")).orElse(null))),
                    (c, words) -> spawn(c, kind, IntegerArgumentType.getInteger(c, "count"), IdentifierArgument.getId(c, "gun"), words));
            var byCount = Commands.argument("count", IntegerArgumentType.integer(1, 200))
                    .executes(c -> spawn(c, kind, IntegerArgumentType.getInteger(c, "count"), null, null));
            AiKitCommand.words(byCount, true, c -> java.util.List.of(hand(kind, null)),
                    (c, words) -> spawn(c, kind, IntegerArgumentType.getInteger(c, "count"), null, words));
            var byKind = Commands.literal(name).executes(c -> spawn(c, kind, 1, null, null));
            AiKitCommand.words(byKind, true, c -> java.util.List.of(hand(kind, null)), (c, words) -> spawn(c, kind, 1, null, words));
            root.then(Commands.literal("spawn").then(byKind.then(byCount.then(byGun))));
        }
        root.then(AiKitCommand.kit());
        AiPackCommand.register(root);
        root.then(Commands.literal("clear").executes(AiCommand::clear));
        root.then(Commands.literal("ammo").then(Commands.literal("infinite").executes(c -> ammo(c, AiAmmo.INFINITE)))
                .then(Commands.argument("rounds", IntegerArgumentType.integer(0, 100000))
                        .executes(c -> ammo(c, IntegerArgumentType.getInteger(c, "rounds")))));
        root.then(Commands.literal("bunker").executes(c -> bunker(c, 4))
                .then(Commands.argument("squad", IntegerArgumentType.integer(1, 12)).executes(c -> bunker(c, IntegerArgumentType.getInteger(c, "squad")))));
        d.register(root);
    }

    private static int debug(CommandContext<CommandSourceStack> c, int radius) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        boolean on = AiDebug.toggle(p, radius);
        c.getSource().sendSuccess(() -> Component.literal(AiCommandBase.debug(on, radius)),
                false);
        return 1;
    }

    /** what the colours of /armsai debug rooms mean, said as it is turned on */
    static final String[] LEGEND = AiCommandBase.LEGEND;

    private static int rooms(CommandContext<CommandSourceStack> c, int radius) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        boolean on = AiDebug.toggleRooms(p, radius);
        if (!on) c.getSource().sendSuccess(() -> Component.literal(AiCommandBase.rooms(false, null, radius)), false);
        else for (String line : LEGEND) c.getSource().sendSuccess(() -> Component.literal(AiCommandBase.rooms(true, line, radius)), false);
        return 1;
    }

    private static int terrain(CommandContext<CommandSourceStack> c, int radius) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        boolean on = AiDebug.toggleTerrain(p, radius);
        c.getSource().sendSuccess(() -> Component.literal(AiCommandBase.terrain(on, radius)), false);
        return 1;
    }

    private static int walls(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        boolean on = AiDebug.toggleWalls(p);
        c.getSource().sendSuccess(() -> Component.literal(AiCommandBase.walls(on)), false);
        return 1;
    }

    private static int dump(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        int radius = AiDebug.roomsRadius(p);
        //? if >=26 {
        java.util.List<String> lines = AiDebug.dump(TacticalMap.of(p.level()), p.blockPosition(), radius < 0 ? 24 : radius);
        //?} else {
        /*java.util.List<String> lines = AiDebug.dump(TacticalMap.of(p.serverLevel()), p.blockPosition(), radius < 0 ? 24 : radius);
        *///?}
        for (String line : lines) acup.gunfeel.DebugLog.LOGGER.info("armsai rooms: " + line);
        c.getSource().sendSuccess(() -> Component.literal(AiCommandBase.dumpFirst(lines)), false);
        c.getSource().sendSuccess(() -> Component.literal(AiCommandBase.dumpMore(lines.size())), false);
        return 1;
    }

    private static int log(CommandContext<CommandSourceStack> c, boolean on) {
        AiThoughts.log = on;
        c.getSource().sendSuccess(() -> Component.literal(AiCommandBase.log(on, !on && AiDebug.watching())), true);
        return 1;
    }

    private static java.util.List<Identifier> guns() {
        java.util.List<Identifier> out = new java.util.ArrayList<>();
        for (var item : BuiltInRegistries.ITEM)
            if (item instanceof com.hbm.items.weapon.sedna.GunBaseNTItem) out.add(BuiltInRegistries.ITEM.getKey(item));
        return out;
    }

    /** the gun every mob of the kind comes with: the one named, a dummy's own; empty when each has its own (FBI agents) */
    private static net.minecraft.world.item.ItemStack hand(AiSpawn.Kind kind, @Nullable Item gun) {
        if (gun == null && kind == AiSpawn.Kind.DUMMY) gun = McApi.value(BuiltInRegistries.ITEM, AiSpawn.DEFAULT_GUN);
        return gun == null ? net.minecraft.world.item.ItemStack.EMPTY : new net.minecraft.world.item.ItemStack(gun);
    }

    /** words: what follows the gun (AiKit): the armour, the round, the game's team the mobs join (made if there is none, AiTeams) */
    private static int spawn(CommandContext<CommandSourceStack> c, AiSpawn.Kind kind, int count, @Nullable Identifier gunId, @Nullable String words)
            throws CommandSyntaxException {
        Item gun = null;
        if (gunId != null) {
            gun = BuiltInRegistries.ITEM.getOptional(gunId).orElse(null);
            if (gun == null) {
                c.getSource().sendFailure(Component.literal(AiCommandBase.noItem(gunId.toString())));
                return 0;
            }
        }
        // a kit that makes no sense is told before any mob is made
        AiKitCommand.Kit kit = AiKitCommand.read(words, true);
        kit.fits(hand(kind, gun));
        String team = kit.team();
        var mobs = AiSpawn.spawn(c.getSource().getLevel(), c.getSource().getPosition(), kind, count, gun);
        if (team != null) for (var m : mobs) AiTeams.join(c.getSource().getLevel(), m, team);
        // a number and no role named: the roles are dealt among them (each a supplier or a medic by chance, aiSupplyShare,
        // aiMedicShare, from two up)
        int[] dealt = kit.role() == null ? AiRoles.deal(mobs, c.getSource().getLevel().getRandom()) : new int[2];
        String kitted = AiCommandBase.spawnKit(kit.putOn(mobs), dealt[0], dealt[1]);
        int n = mobs.size();
        c.getSource().sendSuccess(() -> Component.literal(AiCommandBase.spawn(n, kind.name(), team, kitted, count)), true);
        if (c.getSource().getEntity() instanceof ServerPlayer p && (p.isCreative() || p.isSpectator()))
            c.getSource().sendSuccess(() -> Component.translatable("ntmgunfeel.armsai.unseen"), false);
        return n;
    }

    private static int clear(CommandContext<CommandSourceStack> c) {
        var bots = AiBots.all(c.getSource().getLevel());
        for (AiBot b : bots) b.mob.discard();
        int n = bots.size();
        c.getSource().sendSuccess(() -> Component.literal(AiCommandBase.clear(n)), true);
        return n;
    }

    private static int ammo(CommandContext<CommandSourceStack> c, int rounds) {
        var bots = AiBots.all(c.getSource().getLevel());
        for (AiBot b : bots) {
            if (rounds == AiAmmo.INFINITE) b.gunner.ammo.setInfinite();
            else b.gunner.ammo.set(rounds);
            AiAdapter.keep(b);
        }
        c.getSource().sendSuccess(() -> Component.literal(AiCommandBase.ammo(bots.size(), rounds, rounds == AiAmmo.INFINITE)), true);
        return bots.size();
    }

    /** /armsai bunker: the box's middle this far ahead of the player, blocks */
    static final int BUNKER_AWAY = AiBunkerBuild.BUNKER_AWAY;
    /** the low wall before the squad, blocks either side of the middle */
    static final int BUNKER_WALL = AiBunkerBuild.BUNKER_WALL;

    private static int bunker(CommandContext<CommandSourceStack> c, int size) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        var made = bunker(c.getSource().getLevel(), p.position(), p.getDirection(), size);
        int n = made[1].size();
        c.getSource().sendSuccess(() -> Component.literal(AiCommandBase.bunker(n, AiBunker.on())), true);
        if (p.isCreative() || p.isSpectator()) c.getSource().sendSuccess(() -> Component.translatable("ntmgunfeel.armsai.unseen"), false);
        return n;
    }

    /**
     * The bunker of /armsai bunker, BUNKER_AWAY ahead of the place facing f, and its two sides: {the one inside, the
     * squad at the place}. The stand (AiCheckBunker) makes one too.
     */
    @SuppressWarnings("unchecked")
    static java.util.List<net.minecraft.world.entity.Mob>[] bunker(net.minecraft.server.level.ServerLevel level, net.minecraft.world.phys.Vec3 at, net.minecraft.core.Direction f, int size) {
        AiBunkerBuild.Site site = new AiBunkerBuild.Site() {
            private final net.minecraft.world.level.block.state.BlockState brick = net.minecraft.world.level.block.Blocks.STONE_BRICKS.defaultBlockState();
            private final net.minecraft.world.level.block.state.BlockState air = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
            @Override public void set(int x, int y, int z, boolean solid) {
                level.setBlockAndUpdate(new net.minecraft.core.BlockPos(x, y, z), solid ? brick : air);
            }
            @Override public int height(int x, int z) {
                return level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            }
        };
        var place = AiBunkerBuild.build(site, at.x, at.z, f.getStepX(), f.getStepZ(), size);
        float toPlace = f.getOpposite().toYRot();
        double ix = place.x(), iz = place.z();
        int y = place.y();
        var inside = AiSpawn.spawn(level, new net.minecraft.world.phys.Vec3(ix, y, iz), AiSpawn.Kind.DUMMY, 1, null);
        var squad = AiSpawn.spawn(level, at, AiSpawn.Kind.DUMMY, size, null);
        for (var m : inside) {
            m.setPos(ix, y, iz);
            m.setYRot(toPlace);
            m.setYHeadRot(toPlace);
            AiTeams.join(level, m, "bunker_in");
            var speed = m.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
            if (speed != null) speed.setBaseValue(0);
        }
        for (int i = 0; i < squad.size(); i++) {
            var row = AiBunkerBuild.row(site, at.x, at.z, f.getStepX(), f.getStepZ(), i, squad.size());
            squad.get(i).setPos(row.x(), row.y(), row.z());
        }
        for (var m : squad) {
            AiTeams.join(level, m, "bunker_out");
            AiBot b = AiBots.get(m);
            if (b != null) {
                b.grenades = Math.max(b.grenades, 1);
                AiAdapter.keepGrenades(b);
            }
        }
        AiBots.refreshTargets(level);
        long now = level.getGameTime();
        for (var m : squad)
            for (var o : inside) {
                AiBot b = AiBots.get(m), ob = AiBots.get(o);
                if (b != null) b.memory.seen(o.getId(), o.getX(), o.getY(), o.getZ(), now, 0);
                if (ob != null) ob.memory.seen(m.getId(), m.getX(), m.getY(), m.getZ(), now, 0);
            }
        return new java.util.List[] {inside, squad};
    }

    private static int info(CommandContext<CommandSourceStack> c) {
        TacticalMap map = TacticalMap.peek(c.getSource().getLevel());
        String text = AiCommandBase.info(map == null ? null : map.info(),
                AiBots.count(c.getSource().getLevel()), AiSquads.roles(AiBots.all(c.getSource().getLevel())),
                Senses.info(), CoverQuery.info(), AiMarksman.info(), AiGrenadier.info(), AiMedic.info(), AiCommander.info());
        AiTerrain terrain = AiTerrain.peek(c.getSource().getLevel());
        String all = AiCommandBase.infoTerrain(text, terrain == null ? null : terrain.info());
        c.getSource().sendSuccess(() -> Component.literal(all), false);
        return 1;
    }
}
