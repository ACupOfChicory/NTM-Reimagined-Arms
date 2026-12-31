package acup.ntmarms.ai;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;

import com.hbm.items.weapon.sedna.GunBaseNTItem;

import acup.ntmarms.DebugLog;
import acup.ntmarms.GameDirs;
import acup.ntmarms.HurtNumbers;
import acup.ntmarms.McApi;
import acup.ntmarms.ai.pack.BalancePack;
import acup.ntmarms.ai.pack.BotPack;
import acup.ntmarms.ai.pack.PackFiles;
import acup.ntmarms.ai.pack.PackKnown;
import acup.ntmarms.ai.pack.PackProblem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.conditions.ICondition;

/**
 * A modpack author's bots (core's BotPack) and balance (BalancePack) on this version: the files of the data packs and of
 * config/ntmarms/pack are taken in with the server's data, at its start and at /reload. The balance is read there and
 * then, before the world's mobs come; the bots at the first need after it on the server's thread (an item's stack cannot be
 * made while the data loads). What is wrong with them goes to the game's log and to the operators' chat; /armsai pack tells
 * it again.
 */
public final class AiPack {
    /** the problems told in the chat at once; the rest are in the log */
    private static final int TOLD = 5;

    /** taken in and not yet read */
    private static volatile @Nullable PackFiles files;

    private AiPack() {
    }

    static void register() {
        //? if >=26 {
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.AddServerReloadListenersEvent.class,
                e -> e.addListener(Identifier.fromNamespaceAndPath("ntmarms", "bot_pack"), new Loader()));
        //?} else {
        /*NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.AddReloadListenerEvent.class, e -> e.addListener(new Loader()));
        *///?}
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, false, net.neoforged.neoforge.event.tick.ServerTickEvent.Pre.class, e -> {
            if (files == null) return;
            BotPack pack = current();
            for (ServerPlayer p : e.getServer().getPlayerList().getPlayers()) tell(p, pack, true);
        });
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p) tell(p, current(), false);
        });
    }

    /** the author's records as the last load left them; server thread */
    public static BotPack current() {
        PackFiles f = files;
        if (f != null) {
            files = null;
            BotPack pack = BotPack.read(f, KNOWN);
            BotPack.set(pack);
            for (PackProblem p : pack.problems) {
                if (p.error()) DebugLog.LOGGER.error("pack: {}", p);
                else DebugLog.LOGGER.warn("pack: {}", p);
            }
            DebugLog.LOGGER.info("pack: {}", pack.counts());
        }
        return BotPack.current();
    }

    static boolean operator(ServerPlayer p) {
        return McApi.gameMasters().test(p.createCommandSourceStack());
    }

    /** an operator's word of what is wrong; warnings too: as the files were just loaded */
    private static void tell(ServerPlayer p, BotPack pack, boolean warnings) {
        List<PackProblem> of = pack.problems.stream().filter(x -> warnings || x.error()).toList();
        if (of.isEmpty() || !operator(p)) return;
        for (int i = 0; i < Math.min(TOLD, of.size()); i++) p.sendSystemMessage(line(of.get(i)));
        if (of.size() > TOLD) p.sendSystemMessage(Component.literal((of.size() - TOLD) + " more: /armsai pack check").withStyle(ChatFormatting.GRAY));
    }

    static Component line(PackProblem p) {
        return Component.literal("Arms pack: " + p).withStyle(p.error() ? ChatFormatting.RED : ChatFormatting.YELLOW);
    }

    private static final class Loader extends SimplePreparableReloadListener<PackFiles> {
        @Override
        protected PackFiles prepare(ResourceManager resources, ProfilerFiller profiler) {
            PackFiles out = new PackFiles();
            // the mod's older folder first: a file of the new one takes the place of its namesake there
            for (String mod : List.of(acup.ntmarms.OldName.MOD, PackFiles.MOD)) for (PackFiles.Kind kind : PackFiles.Kind.values()) {
                FileToIdConverter in = FileToIdConverter.json(mod + "/" + kind.folder);
                for (Map.Entry<Identifier, Resource> e : in.listMatchingResources(resources).entrySet()) {
                    Identifier at = e.getKey();
                    String file = e.getValue().sourcePackId() + ": data/" + at.getNamespace() + "/" + at.getPath();
                    try (BufferedReader r = e.getValue().openAsReader()) {
                        out.put(kind, in.fileToId(at).toString(), file, r.lines().collect(Collectors.joining("\n")));
                    } catch (IOException | java.io.UncheckedIOException x) {
                        DebugLog.LOGGER.error("pack: {} cannot be read", file, x);
                    }
                }
            }
            out.readFolder(GameDirs.get().game());
            return out;
        }

        @Override
        protected void apply(PackFiles found, ResourceManager resources, ProfilerFiller profiler) {
            var ops = makeConditionalOps();
            found.leaveOut(json -> ICondition.conditionsMatched(ops, json));
            take(found);
        }
    }

    private static void take(PackFiles found) {
        BalancePack balance = BalancePack.read(found, HurtNumbers.table(), id -> type(id) != null);
        HurtNumbers.tune(balance.lines);
        if (!balance.changed.isEmpty()) DebugLog.LOGGER.info("pack: {} lines of the balance changed", balance.changed.size());
        files = found;
    }

    /** the stands: these files, as a load would have left them */
    static BotPack use(PackFiles found) {
        take(found);
        return current();
    }

    // ------------------------------------------------------------------ what the game has

    static @Nullable Item item(String id) {
        Identifier key = Identifier.tryParse(id);
        Item item = key == null ? null : BuiltInRegistries.ITEM.getOptional(key).orElse(null);
        return item == Items.AIR ? null : item;
    }

    static @Nullable EntityType<?> type(String id) {
        Identifier key = Identifier.tryParse(id);
        return key == null ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(key).orElse(null);
    }

    static final PackKnown KNOWN = new PackKnown() {
        @Override
        public boolean item(String id) {
            return AiPack.item(id) != null;
        }

        @Override
        public @Nullable String gun(String id, @Nullable String ammo) {
            Item item = AiPack.item(id);
            if (item == null) return "there is no item " + id;
            if (!(item instanceof GunBaseNTItem)) return id + " is no gun of NTM's";
            return ammo == null ? null : AiKitCommand.cannotLoad(new ItemStack(item), ammo);
        }

        @Override
        @SuppressWarnings("unchecked")
        public @Nullable String mob(String id) {
            EntityType<?> type = type(id);
            if (type == null) return "there is no mob " + id;
            // (what only mobs have: how far they notice; players and armour stands are living, but no mobs)
            if (!DefaultAttributes.hasSupplier(type)
                    || !DefaultAttributes.getSupplier((EntityType<? extends LivingEntity>) type).hasAttribute(Attributes.FOLLOW_RANGE)) return id + " is no mob";
            String why = AiFit.size(type.getWidth(), type.getHeight());
            return why == null ? null : id + " " + why;
        }

        @Override
        public @Nullable String condition(String name) {
            return AiFacts.missing(name);
        }

        @Override
        public @Nullable String event(String name) {
            return AiFacts.missing(name);
        }
    };
}
