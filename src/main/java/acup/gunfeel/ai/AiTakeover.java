package acup.gunfeel.ai;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.DebugLog;
import acup.gunfeel.GameRandoms;
import acup.gunfeel.McApi;
import acup.gunfeel.ai.pack.BotGroup;
import acup.gunfeel.ai.pack.BotPack;
import acup.gunfeel.ai.pack.BotTakeover;
import acup.gunfeel.ai.pack.Facts;
import acup.gunfeel.ai.pack.RaidRules;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * An author's takeovers in the game (core's BotTakeover): a mob that comes into a level for the first time is looked at
 * once, at the end of the same tick, when whoever made it has given it its things. What became of it is kept on it, so
 * neither its chunk loaded again nor another dimension asks anew. Nothing here runs while no takeover is enabled.
 */
public final class AiTakeover {
    /** on a mob that was looked at: by which takeover and what became of it, in words */
    static final String MET_KEY = "armsaiMet";

    private static final List<Mob> NEW = new ArrayList<>();
    /** since the server started, by takeover: how many were taken ("") and left, by why */
    private static final Map<String, Map<String, Integer>> TOLD = new TreeMap<>();

    private AiTakeover() {
    }

    static void register() {
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(EventPriority.LOWEST, false, EntityJoinLevelEvent.class, e -> {
            if (BotPack.current().takes && !e.loadedFromDisk() && e.getLevel() instanceof ServerLevel && e.getEntity() instanceof Mob mob
                    && !mob.getPersistentData().contains(MET_KEY)) NEW.add(mob);
        });
        // (one from another dimension comes in as if it were new)
        bus.addListener(EventPriority.LOWEST, false, EntityTravelToDimensionEvent.class, e -> {
            if (BotPack.current().takes && e.getEntity() instanceof Mob mob && !mob.level().isClientSide() && !mob.getPersistentData().contains(MET_KEY))
                mob.getPersistentData().putString(MET_KEY, "");
        });
        bus.addListener(ServerTickEvent.Post.class, e -> tick(e.getServer()));
        bus.addListener(ServerStoppedEvent.class, e -> {
            NEW.clear();
            TOLD.clear();
        });
    }

    private static void tick(MinecraftServer s) {
        if (NEW.isEmpty()) return;
        List<Mob> now = List.copyOf(NEW);
        NEW.clear();
        BotPack pack = AiPack.current();
        if (!pack.takes || !acup.gunfeel.compat.Feature.MOB_AI.on()) return;
        for (Mob mob : now) if (mob.isAlive() && !mob.isRemoved() && AiBots.get(mob) == null) meet(pack, mob);
    }

    private static void meet(BotPack pack, Mob mob) {
        BotTakeover.Met met = BotTakeover.meet(pack, new Seen(mob), GameRandoms.of(mob.getRandom()));
        if (met == null) return;
        String why = met.why();
        BotTakeover by = met.by();
        if (why == null) {
            BotGroup g = pack.groups.get(by.group());
            AiRecruit.Taken t = mob.isPassenger() ? new AiRecruit.Taken(null, "was riding") : AiRecruit.takeOver(mob, g, AiRecruit.line(g, mob));
            if (t.bot() == null) why = "it " + t.why();
            else if (by.hunt()) hunt(t.bot());
        }
        mob.getPersistentData().putString(MET_KEY, by.id() + ": " + (why == null ? "taken" : why));
        // (numbers of the moment left out: one line a reason)
        TOLD.computeIfAbsent(by.id(), k -> new TreeMap<>()).merge(why == null ? "" : why.startsWith("there was no room") ? "there was no room" : why, 1, Integer::sum);
    }

    private static void hunt(AiBot b) {
        if (!(b.mob.level() instanceof ServerLevel level)) return;
        ServerPlayer p = nearest(b.mob);
        if (p == null) return;
        AiBots.refreshTargets(level);
        if (AiTeams.enemy(b.mob, p)) b.memory.shotMate(p.getId(), p.getX(), p.getY(), p.getZ(), level.getGameTime());
    }

    private static @Nullable ServerPlayer nearest(Mob mob) {
        ServerPlayer best = null;
        if (mob.level() instanceof ServerLevel l) for (ServerPlayer p : l.players())
            if (!p.isSpectator() && p.isAlive() && (best == null || p.distanceToSqr(mob) < best.distanceToSqr(mob))) best = p;
        return best;
    }

    /** what became of the mobs met by this one since the server started: "took 5, left 3 (there was no room: 2, …)" */
    static String told(BotTakeover t) {
        Map<String, Integer> of = TOLD.getOrDefault(t.id(), Map.of());
        int left = 0;
        List<String> why = new ArrayList<>();
        for (var e : of.entrySet()) if (!e.getKey().isEmpty()) {
            left += e.getValue();
            why.add(e.getKey() + ": " + e.getValue());
        }
        return "took " + of.getOrDefault("", 0) + (left == 0 ? "" : ", left " + left + " as they were (" + String.join(", ", why) + ")");
    }

    static int took(BotTakeover t) {
        return TOLD.getOrDefault(t.id(), Map.of()).getOrDefault("", 0);
    }

    /** what was decided of this mob as it appeared; null: it was not looked at */
    static @Nullable String met(Mob mob) {
        String met = McApi.stringOr(mob.getPersistentData(), MET_KEY, "");
        return met.isEmpty() ? null : met;
    }

    /** the way it appeared in core's words */
    static String spawned(Mob mob) {
        var way = mob.getSpawnType();
        if (way == null) return BotTakeover.UNKNOWN;
        String name = way.name().toLowerCase(java.util.Locale.ROOT);
        // (26.2's name of it)
        if (name.equals("spawn_item_use")) name = "spawn_egg";
        return BotTakeover.WAYS.contains(name) ? name : BotTakeover.UNKNOWN;
    }

    /** a mob for core's rules */
    static final class Seen implements BotTakeover.Seen {
        private final Mob mob;
        private RaidRules.@Nullable Room room;

        Seen(Mob mob) {
            this.mob = mob;
        }

        @Override
        public boolean is(String kind) {
            return AiFacts.kind(mob.getType(), kind);
        }

        @Override
        public String kind() {
            return BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString();
        }

        @Override
        public String spawned() {
            return AiTakeover.spawned(mob);
        }

        @Override
        public @Nullable Facts facts() {
            ServerPlayer p = nearest(mob);
            return p == null ? null : new AiFacts(p, AiRaids.book(AiFacts.level(p).getServer()), mob);
        }

        private RaidRules.Room asked() {
            if (room == null) {
                MinecraftServer s = ((ServerLevel) mob.level()).getServer();
                room = AiRaids.room(s, AiRaids.book(s), null);
            }
            return room;
        }

        @Override
        public int room() {
            return Math.max(0, asked().world() - asked().inWorld());
        }

        @Override
        public String roomNow() {
            return asked().inWorld() + " of " + asked().world() + " (" + AiRaids.WORLD_KEY + ")";
        }
    }
}
