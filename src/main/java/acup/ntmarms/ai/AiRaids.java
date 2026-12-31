package acup.ntmarms.ai;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import acup.ntmarms.DebugLog;
import acup.ntmarms.GameRandoms;
import acup.ntmarms.ReaimTimes;
import acup.ntmarms.ai.pack.Action;
import acup.ntmarms.ai.pack.BotGroup;
import acup.ntmarms.ai.pack.BotPack;
import acup.ntmarms.ai.pack.BotRaid;
import acup.ntmarms.ai.pack.RaidBook;
import acup.ntmarms.ai.pack.RaidEvents;
import acup.ntmarms.ai.pack.RaidRules;
import acup.ntmarms.ai.pack.Trigger;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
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
 * An author's raids in the game: who is looked at and when (each player once in {@link #LOOK} ticks, and as something
 * happens to one), the mobs brought in, the raids that are on, their ends and what follows. When one may come is core's
 * (RaidRules), what the world remembers is the RaidBook. Nothing here runs while no raid is enabled and none is on.
 */
public final class AiRaids {
    /** the server keys: the most mobs of an author's groups alive at once, in the world and of one player's raids */
    public static final String WORLD_KEY = "aiRaidBots", PLAYER_KEY = "aiRaidBotsPlayer";
    static final int WORLD = 48, PLAYER = 24;
    /** ticks between two looks at a player for the raids that come by themselves */
    static final int LOOK = 100;
    /** mobs of a raid that is over leave where nobody sees them, or this far from everyone; past the near one, blocks, behind a back will do */
    static final double LEAVE_FAR = 96, LEAVE_NEAR = 24;

    private static @Nullable MinecraftServer server;
    private static @Nullable RaidSave save;
    /** what each player was in at the last look: the raids' places and quests, by the raid and the event's number in it */
    private static final Map<UUID, Map<String, String>> SEEN = new HashMap<>();

    private AiRaids() {
    }

    static void register() {
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(ServerTickEvent.Post.class, e -> tick(e.getServer()));
        bus.addListener(ServerStoppedEvent.class, e -> {
            server = null;
            save = null;
            SEEN.clear();
        });
        bus.addListener(PlayerEvent.PlayerLoggedOutEvent.class, e -> SEEN.remove(e.getEntity().getUUID()));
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

    /** the world's book; made with the first asking */
    static RaidBook book(MinecraftServer s) {
        if (server != s || save == null) {
            server = s;
            save = RaidSave.of(s);
        }
        return save.book;
    }

    /** a player's commands as the server's own functions run them: level 2, nothing said */
    static CommandSourceStack source(ServerPlayer p) {
        //? if >=26 {
        return p.createCommandSourceStack().withPermission(net.minecraft.server.permissions.LevelBasedPermissionSet.GAMEMASTER).withSuppressedOutput();
        //?} else {
        /*return p.createCommandSourceStack().withPermission(2).withSuppressedOutput();
        *///?}
    }

    // ------------------------------------------------------------------ when

    interface Is {
        boolean is(String field, String id);
    }

    /** something happened to this one: the raids that wait for it are sent for, looked at in the server's next tick */
    private static void happened(@Nullable Entity who, String event, Is is) {
        if (!(who instanceof ServerPlayer p) || !BotPack.current().live) return;
        Trigger.Happening h = new Trigger.Happening() {
            @Override
            public String event() {
                return event;
            }

            @Override
            public boolean is(String field, String id) {
                return is.is(field, id);
            }
        };
        for (BotRaid r : BotPack.current().raids.values()) if (r.enabled() && r.at(h)) sendFor(p, r);
    }

    private static void sendFor(ServerPlayer p, BotRaid r) {
        MinecraftServer s = AiFacts.level(p).getServer();
        book(s).send(new RaidBook.Due(r.id(), p.getStringUUID(), s.overworld().getGameTime(), 0, true));
    }

    private static void tick(MinecraftServer s) {
        BotPack pack = AiPack.current();
        RaidBook book = book(s);
        long now = s.overworld().getGameTime();
        if (acup.ntmarms.compat.Feature.MOB_AI.on()) {
            for (RaidBook.Due d : book.due(now)) due(s, pack, book, d, now);
            if (pack.live) for (ServerPlayer p : List.copyOf(s.getPlayerList().getPlayers()))
                if ((s.getTickCount() + p.getId()) % LOOK == 0) look(pack, book, p);
        }
        if (now % 20 == 0 && !book.active().isEmpty()) watch(s, pack, book, now);
        if (now % 20 == 10) leave(s, book);
        if (save != null && book.changed()) save.setDirty();
    }

    /** a raid sent for is due */
    private static void due(MinecraftServer s, BotPack pack, RaidBook book, RaidBook.Due d, long now) {
        BotRaid r = pack.raids.get(d.raid());
        ServerPlayer p = s.getPlayerList().getPlayer(UUID.fromString(d.player()));
        if (r == null) return;
        if (p == null) {
            RaidBook.Due later = d.away(now);
            if (later != null) book.send(later);
            return;
        }
        boolean again = !p.isAlive();
        if (!again && d.check() && !RaidRules.may(pack, r, book, asked(p, book), GameRandoms.of(p.getRandom()), d.till() == 0 ? RaidRules.Throw.NOW : RaidRules.Throw.DONE)) return;
        if (!again) again = bring(p, r, null).again;
        RaidBook.Due next = again ? d.again(now) : null;
        if (next != null) book.send(next);
    }

    /** a player looked at: the raids that come by themselves, and those that wait for a place or a quest of it */
    private static void look(BotPack pack, RaidBook book, ServerPlayer p) {
        RaidRules.Asked asked = asked(p, book);
        AiFacts facts = (AiFacts) asked.facts();
        Map<String, String> was = SEEN.get(p.getUUID()), is = new HashMap<>();
        for (BotRaid r : pack.raids.values()) {
            if (!r.enabled()) continue;
            for (int i = 0; i < r.on().size(); i++) {
                String in = in(facts, p, r.on().get(i));
                if (in == null) continue;
                String key = r.id() + " " + i;
                is.put(key, in);
                // (the first look after the player came, or after a new raid was written, tells what is so, not what is new)
                String before = was == null ? null : was.get(key);
                if (before != null && !in.isEmpty() && !in.equals(before)) sendFor(p, r);
            }
        }
        SEEN.put(p.getUUID(), is);
        // one a look: the next is looked at anew, with this one's mobs there
        for (BotRaid r : pack.raids.values())
            if (r.enabled() && r.timed() && RaidRules.may(pack, r, book, asked, GameRandoms.of(p.getRandom()), RaidRules.Throw.DAILY) && bring(p, r, null).bots > 0) return;
    }

    /** what of the event's is so of the player: a new word is news, "" none of it; null: no event that is found out by looking */
    private static @Nullable String in(AiFacts facts, ServerPlayer p, Trigger t) {
        switch (t.event()) {
            case "enter_biome" -> {
                List<String> ids = t.only().get("biome");
                if (ids == null) return facts.now("biomes");
                for (String id : ids) if (facts.is("biomes", id)) return "in";
                return "";
            }
            case "enter_structure" -> {
                List<String> ids = t.only().get("structure");
                if (ids == null) return facts.structure(h -> true) ? "in" : "";
                for (String id : ids) if (facts.is("structures", id)) return "in";
                return "";
            }
            case "quest" -> {
                StringBuilder done = new StringBuilder();
                for (String id : t.only().getOrDefault("quest", List.of())) if (Boolean.TRUE.equals(AiQuests.done(p, id))) done.append(id).append(' ');
                return done.toString();
            }
            default -> {
                return null;
            }
        }
    }

    static RaidRules.Asked asked(ServerPlayer p, RaidBook book) {
        ServerLevel level = AiFacts.level(p);
        String out = !acup.ntmarms.compat.Feature.MOB_AI.on() ? "the mob AI is off on this server" : level.getDifficulty() == Difficulty.PEACEFUL ? "the world is peaceful"
                : !p.isAlive() ? "dead" : p.isCreative() ? "in creative mode" : p.isSpectator() ? "a spectator" : null;
        return new RaidRules.Asked(p.getStringUUID(), out, new AiFacts(p, book), room(level.getServer(), book, p.getStringUUID()), AiFacts.clock(level.getServer()));
    }

    static RaidRules.Room room(MinecraftServer s, RaidBook book, @Nullable String player) {
        // those of the raids by the book (some of them may be in no loaded chunk), and the loaded ones of groups given by hand
        int loose = 0;
        for (ServerLevel l : s.getAllLevels()) for (AiBot b : AiBots.bots(l)) if (b.mark != null && b.mark.group() != null && b.mark.raid() == 0 && b.mob.isAlive()) loose++;
        int world = Math.max(0, Math.round(ReaimTimes.number(WORLD_KEY, WORLD))), one = Math.max(0, Math.round(ReaimTimes.number(PLAYER_KEY, PLAYER)));
        return new RaidRules.Room(world, one, book.mobs(null) + loose, player == null ? 0 : book.mobs(player));
    }

    // ------------------------------------------------------------------ how

    /** what came of a raid brought in: how many mobs, why none; again: it is worth another try soon */
    record Brought(int bots, @Nullable String why, boolean again) {
    }

    /**
     * The raid comes to the player now, whatever its conditions say: its groups at one place out of everyone's sight (at:
     * there), where the chunks tick, no more mobs than there is room for.
     */
    static Brought bring(ServerPlayer p, BotRaid r, @Nullable Vec3 at) {
        ServerLevel level = AiFacts.level(p);
        MinecraftServer s = level.getServer();
        RaidBook book = book(s);
        int room = room(s, book, p.getStringUUID()).left();
        if (r.limit().bots() > 0) room = Math.min(room, r.limit().bots());
        if (room == 0) return new Brought(0, "there is no room for more mobs of groups (" + WORLD_KEY + ", " + PLAYER_KEY + ")", true);
        if (!RaidEvents.mayCome(r, p, level)) return new Brought(0, "another mod forbade it", false);
        double round = SpawnPlace.farthest(Math.min(room, RaidRules.biggest(BotPack.current(), r)));
        if (at != null && !AiRaidPlace.ticks(level, at.x, at.z, round)) return new Brought(0, "the chunks there do not tick, its mobs would stand still: no player is near enough", false);
        Vec3 place = at != null ? at : AiRaidPlace.find(level, p, r.spawn(), round, level.getRandom());
        if (place == null) return new Brought(0, "no place to come in at was found " + Math.round(r.spawn().min()) + " to " + Math.round(r.spawn().max())
                + " blocks off" + (r.spawn().hidden() ? ", out of sight" : ""), true);
        int number = book.number();
        List<AiBot> bots = new ArrayList<>();
        List<String> why = new ArrayList<>();
        for (BotGroup g : RaidRules.roll(BotPack.current(), r, GameRandoms.of(level.getRandom())))
            if (bots.size() < room) bots.addAll(AiRecruit.spawn(level, place, g, number, room - bots.size(), why));
        for (String w : why) DebugLog.LOGGER.warn("raid {}: {}", r.id(), w);
        if (bots.isEmpty()) return new Brought(0, why.isEmpty() ? "its groups came to no mob" : String.join("; ", why), true);
        book.came(number, r, p.getStringUUID(), AiFacts.name(level.dimension()), s.overworld().getGameTime(), AiFacts.clock(s), bots.size());
        // they came for this player: they know where to look
        AiBots.refreshTargets(level);
        for (AiBot b : bots) if (AiTeams.enemy(b.mob, p)) b.memory.shotMate(p.getId(), p.getX(), p.getY(), p.getZ(), level.getGameTime());
        DebugLog.LOGGER.info("raid {} came to {}: {} mobs, {} blocks off", r.id(), p.getScoreboardName(), bots.size(), Math.round(Math.sqrt(p.distanceToSqr(place))));
        List<Mob> mobs = new ArrayList<>();
        for (AiBot b : bots) mobs.add(b.mob);
        for (RaidEvents e : RaidEvents.LISTENERS) e.came(r, p, mobs);
        follow(p, r.then().start(), r);
        return new Brought(bots.size(), null, false);
    }

    private static void follow(ServerPlayer p, List<Action> what, BotRaid of) {
        for (Action a : what) {
            try {
                a.run(new AiDeeds(p));
            } catch (RuntimeException e) {
                DebugLog.LOGGER.error("raid {}: {} failed", of.id(), a.told(), e);
            }
        }
    }

    // ------------------------------------------------------------------ and after

    /** a mob of an author's group is out of the world for good, or let go: its raid counts one less */
    static void gone(AiBot b, boolean killed) {
        if (b.mark != null && b.mark.raid() != 0 && b.mob.level() instanceof ServerLevel l) book(l.getServer()).fell(b.mark.raid(), killed);
    }

    /** the raids that are on: which of them are over */
    private static void watch(MinecraftServer s, BotPack pack, RaidBook book, long now) {
        for (RaidBook.Active a : book.active()) {
            ServerPlayer p = s.getPlayerList().getPlayer(UUID.fromString(a.player));
            double near = Double.NaN;
            if (p != null) for (AiBot b : AiBots.bots(AiFacts.level(p)))
                if (b.mark != null && b.mark.raid() == a.number && b.mob.isAlive()) {
                    double d = Math.sqrt(b.mob.distanceToSqr(p));
                    if (Double.isNaN(near) || d < near) near = d;
                }
            RaidBook.Over how = book.over(a, now, near);
            if (how != null) end(s, pack, book, a, p, how);
        }
    }

    static void end(MinecraftServer s, BotPack pack, RaidBook book, RaidBook.Active a, @Nullable ServerPlayer p, RaidBook.Over how) {
        book.ended(a, how);
        DebugLog.LOGGER.info("raid {} is over: {}, {} of {} left", a.raid, how, a.left(), a.total);
        for (RaidEvents e : RaidEvents.LISTENERS) e.over(a.raid, p, how);
        if (p == null) return;
        BotRaid r = pack.raids.get(a.raid);
        if (r != null) follow(p, how.won() ? r.then().win() : r.then().lose(), r);
        happened(p, how.won() ? "raid_won" : "raid_lost", (f, id) -> id.equals(a.raid));
    }

    /** the mobs of raids that are over go where nobody sees them go (one its chunk brings back long after, too) */
    private static void leave(MinecraftServer s, RaidBook book) {
        for (ServerLevel l : s.getAllLevels()) for (AiBot b : AiBots.all(l)) {
            if (b.mark == null || b.mark.raid() == 0 || !b.mob.isAlive() || book.active(b.mark.raid()) != null) continue;
            boolean seen = false;
            for (Iterator<ServerPlayer> it = l.players().iterator(); it.hasNext() && !seen;) {
                ServerPlayer p = it.next();
                double d = p.distanceToSqr(b.mob);
                seen = !p.isSpectator() && d < LEAVE_FAR * LEAVE_FAR && AiRaidPlace.sees(l, p, b.mob.getEyePosition(), d > LEAVE_NEAR * LEAVE_NEAR);
            }
            if (!seen) b.mob.discard();
        }
    }
}
