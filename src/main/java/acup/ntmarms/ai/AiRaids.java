package acup.ntmarms.ai;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BiPredicate;

import org.jspecify.annotations.Nullable;

import acup.ntmarms.GameRandom;
import acup.ntmarms.GameRandoms;
import acup.ntmarms.ai.pack.Action;
import acup.ntmarms.ai.pack.BotGroup;
import acup.ntmarms.ai.pack.BotPack;
import acup.ntmarms.ai.pack.BotRaid;
import acup.ntmarms.ai.pack.Facts;
import acup.ntmarms.ai.pack.RaidBook;
import acup.ntmarms.ai.pack.RaidPlace;
import acup.ntmarms.ai.pack.RaidRules;
import acup.ntmarms.ai.pack.RaidRunner;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerWakeUpEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * An author's raids in the game (core's RaidRunner): the server's one, with the world's RaidBook, what the game says of its
 * players and mobs, and the game's events that raids wait for.
 */
public final class AiRaids implements RaidRunner.Game<ServerPlayer, AiBot> {
    private static @Nullable AiRaids now;

    private final MinecraftServer server;
    private final RaidSave save;
    private final RaidRunner<ServerPlayer, AiBot> run;

    private AiRaids(MinecraftServer server) {
        this.server = server;
        this.save = RaidSave.of(server);
        this.run = new RaidRunner<>(this, save.book);
    }

    private static AiRaids of(MinecraftServer s) {
        AiRaids r = now;
        if (r == null || r.server != s) now = r = new AiRaids(s);
        return r;
    }

    /** the server's raids; made with the first asking */
    static RaidRunner<ServerPlayer, AiBot> run(MinecraftServer s) {
        return of(s).run;
    }

    static void register() {
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(ServerTickEvent.Post.class, e -> {
            AiRaids r = of(e.getServer());
            r.run.tick();
            if (r.run.book.changed()) r.save.setDirty();
        });
        bus.addListener(ServerStoppedEvent.class, e -> now = null);
        bus.addListener(PlayerEvent.PlayerLoggedOutEvent.class, e -> {
            if (now != null) now.run.left(e.getEntity().getStringUUID());
        });
        bus.addListener(AdvancementEvent.AdvancementEarnEvent.class, e -> happened(e.getEntity(), "advancement", (f, id) -> e.getAdvancement().id().toString().equals(id)));
        bus.addListener(PlayerEvent.ItemCraftedEvent.class, e -> {
            ItemStack made = e.getCrafting();
            happened(e.getEntity(), "craft", (f, id) -> AiFacts.item(made, id));
        });
        bus.addListener(EventPriority.LOWEST, false, BlockEvent.EntityPlaceEvent.class, e -> {
            BlockState placed = e.getPlacedBlock();
            happened(e.getEntity(), "place", (f, id) -> AiFacts.block(placed, id));
        });
        bus.addListener(PlayerWakeUpEvent.class, e -> happened(e.getEntity(), "wake", (f, id) -> false));
        bus.addListener(PlayerEvent.PlayerChangedDimensionEvent.class,
                e -> happened(e.getEntity(), "enter_dimension", (f, id) -> AiFacts.name(e.getTo()).equals(id)));
        bus.addListener(EventPriority.LOWEST, false, LivingDeathEvent.class, e -> {
            LivingEntity down = e.getEntity();
            if (down.level().isClientSide()) return;
            happened(down, "death", (f, id) -> false);
            AiBot bot = AiBots.get(down);
            happened(e.getSource().getEntity(), "kill", (f, id) -> f.equals("faction") ? bot != null && id.equals(bot.side) : AiFacts.kind(down.getType(), id));
        });
    }

    /** the world's book */
    static RaidBook book(MinecraftServer s) {
        return run(s).book;
    }

    /** a player's commands as the server's own functions run them: level 2, nothing said */
    static CommandSourceStack source(ServerPlayer p) {
        //? if >=26 {
        return p.createCommandSourceStack().withPermission(net.minecraft.server.permissions.LevelBasedPermissionSet.GAMEMASTER).withSuppressedOutput();
        //?} else {
        /*return p.createCommandSourceStack().withPermission(2).withSuppressedOutput();
        *///?}
    }

    /** something happened to this one */
    private static void happened(@Nullable Entity who, String event, BiPredicate<String, String> is) {
        if (who instanceof ServerPlayer p && BotPack.current().live) run(AiFacts.level(p).getServer()).happened(p, event, is);
    }

    /** a mob of an author's group is out of the world for good, or let go: its raid counts one less */
    static void gone(AiBot b, boolean killed) {
        if (b.mark != null && b.mark.raid() != 0 && b.mob.level() instanceof ServerLevel l) run(l.getServer()).gone(b.mark.raid(), killed);
    }

    // ------------------------------------------------------------------ the game for the raids

    @Override
    public BotPack pack() {
        return AiPack.current();
    }

    @Override
    public boolean on() {
        return acup.ntmarms.compat.Feature.MOB_AI.on();
    }

    @Override
    public long tick() {
        return server.overworld().getGameTime();
    }

    @Override
    public int beat() {
        return server.getTickCount();
    }

    @Override
    public long clock() {
        return AiFacts.clock(server);
    }

    @Override
    public List<ServerPlayer> players() {
        return List.copyOf(server.getPlayerList().getPlayers());
    }

    @Override
    public @Nullable ServerPlayer player(String id) {
        return server.getPlayerList().getPlayer(UUID.fromString(id));
    }

    @Override
    public String id(ServerPlayer p) {
        return p.getStringUUID();
    }

    @Override
    public String name(ServerPlayer p) {
        return p.getScoreboardName();
    }

    @Override
    public int number(ServerPlayer p) {
        return p.getId();
    }

    @Override
    public boolean alive(ServerPlayer p) {
        return p.isAlive();
    }

    @Override
    public GameRandom random(ServerPlayer p) {
        return GameRandoms.of(p.getRandom());
    }

    @Override
    public @Nullable String out(ServerPlayer p) {
        return RaidRules.out(on(), AiFacts.level(p).getDifficulty() == Difficulty.PEACEFUL, p.isAlive(), p.isCreative(), p.isSpectator());
    }

    @Override
    public Facts facts(ServerPlayer p) {
        return new AiFacts(p, run.book);
    }

    @Override
    public boolean structure(Facts facts) {
        return ((AiFacts) facts).structure(h -> true);
    }

    @Override
    public Action.Deeds deeds(ServerPlayer p) {
        return new AiDeeds(p);
    }

    @Override
    public Object level(ServerPlayer p) {
        return AiFacts.level(p);
    }

    @Override
    public String dimension(ServerPlayer p) {
        return AiFacts.name(AiFacts.level(p).dimension());
    }

    @Override
    public GameRandom levelRandom(ServerPlayer p) {
        return GameRandoms.of(AiFacts.level(p).getRandom());
    }

    @Override
    public boolean ticks(ServerPlayer p, double x, double z, double round) {
        return RaidPlace.ticks(new AiRaidPlace(AiFacts.level(p)), x, z, round);
    }

    @Override
    public double @Nullable [] place(ServerPlayer p, BotRaid.Spawn spawn, double round) {
        return RaidPlace.find(new AiRaidPlace(AiFacts.level(p)), p, spawn, round, levelRandom(p));
    }

    @Override
    public double away(ServerPlayer p, double[] at) {
        return Math.sqrt(p.distanceToSqr(at[0], at[1], at[2]));
    }

    @Override
    public List<AiBot> spawn(ServerPlayer p, double[] at, BotGroup g, int raid, int most, List<String> why) {
        return AiRecruit.spawn(AiFacts.level(p), new Vec3(at[0], at[1], at[2]), g, raid, most, why);
    }

    @Override
    public void hunt(ServerPlayer p, List<AiBot> bots) {
        ServerLevel level = AiFacts.level(p);
        AiBots.refreshTargets(level);
        for (AiBot b : bots) if (AiTeams.enemy(b.mob, p)) b.memory.shotMate(p.getId(), p.getX(), p.getY(), p.getZ(), level.getGameTime());
    }

    @Override
    public Object mob(AiBot b) {
        return b.mob;
    }

    @Override
    public int raid(AiBot b) {
        return b.mark == null ? 0 : b.mark.raid();
    }

    @Override
    public int loose() {
        int loose = 0;
        for (ServerLevel l : server.getAllLevels()) for (AiBot b : AiBots.bots(l)) if (b.mark != null && b.mark.group() != null && b.mark.raid() == 0 && b.mob.isAlive()) loose++;
        return loose;
    }

    @Override
    public List<AiBot> beside(ServerPlayer p) {
        return living(AiFacts.level(p), new ArrayList<>());
    }

    @Override
    public List<AiBot> all() {
        List<AiBot> out = new ArrayList<>();
        for (ServerLevel l : server.getAllLevels()) living(l, out);
        return out;
    }

    private static List<AiBot> living(ServerLevel l, List<AiBot> out) {
        for (AiBot b : AiBots.bots(l)) if (b.mob.isAlive()) out.add(b);
        return out;
    }

    @Override
    public Iterable<ServerPlayer> watchers(AiBot b) {
        return b.mob.level() instanceof ServerLevel l ? new AiRaidPlace(l).players() : List.of();
    }

    @Override
    public double apart(ServerPlayer p, AiBot b) {
        return p.distanceToSqr(b.mob);
    }

    @Override
    public boolean sees(ServerPlayer p, AiBot b, boolean looks) {
        return AiRaidPlace.sees(AiFacts.level(p), p, b.mob.getEyePosition(), looks);
    }

    @Override
    public void remove(AiBot b) {
        b.mob.discard();
    }
}
