package acup.gunfeel.ai;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Predicate;

import org.jspecify.annotations.Nullable;

import com.hbm.handler.pollution.PollutionHandler;
import com.hbm.handler.pollution.PollutionType;
import com.hbm.handler.radiation.RadiationSystemNT;
import com.hbm.util.ContaminationUtil;

import acup.gunfeel.McApi;
import acup.gunfeel.ai.pack.Facts;
import acup.gunfeel.ai.pack.RaidBook;
import acup.gunfeel.ai.pack.When;
import acup.gunfeel.mixin.mc.CommandsAccess;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stat;
import net.minecraft.stats.Stats;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.ReadOnlyScoreInfo;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;

/**
 * What is so of a player now, for the conditions of an author's raids (core's Facts), read off the game as each is asked.
 * For a mob that appeared (AiTakeover) the player is the nearest one, and what is asked of a place is the mob's.
 */
public final class AiFacts implements Facts {
    private static final EquipmentSlot[] WORN = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final double TICKS_AN_HOUR = 72000;

    private final ServerPlayer player;
    private final ServerLevel level;
    private final MinecraftServer server;
    private final RaidBook book;
    private final Entity place;
    private final BlockPos at;

    AiFacts(ServerPlayer player, RaidBook book) {
        this(player, book, player);
    }

    /** place: whose place is asked of, in the player's level */
    AiFacts(ServerPlayer player, RaidBook book, Entity place) {
        this.player = player;
        this.level = level(player);
        this.server = level.getServer();
        this.book = book;
        this.place = place;
        this.at = place.blockPosition();
    }

    /** why there is no such condition (or event) here, null: there is */
    static @Nullable String missing(String name) {
        return switch (name) {
            case "quests", "quest" -> AiQuests.THERE ? null : "needs FTB Quests, which is not installed";
            default -> null;
        };
    }

    static ServerLevel level(ServerPlayer p) {
        return (ServerLevel) p.level();
    }

    /** the world's clock, ticks: the overworld's day time, which a night slept through moves on */
    static long clock(MinecraftServer server) {
        //? if >=26 {
        return server.overworld().getOverworldClockTime();
        //?} else {
        /*return server.overworld().getDayTime();
        *///?}
    }

    @Override
    public Object player() {
        return player;
    }

    @Override
    public Object level() {
        return level;
    }

    @Override
    public boolean flag(String condition) {
        return switch (condition) {
            case "raining" -> level.isRaining();
            case "thundering" -> level.isThundering();
            case "can_see_sky" -> level.canSeeSky(BlockPos.containing(place.getEyePosition()));
            default -> throw new IllegalArgumentException(condition);
        };
    }

    @Override
    public double number(String condition) {
        return switch (condition) {
            case "time" -> Math.floorMod(clock(server), When.DAY);
            case "day" -> Math.floorDiv(clock(server), When.DAY);
            case "moon_phase" -> Math.floorMod(Math.floorDiv(clock(server), When.DAY), 8L);
            case "players_online" -> server.getPlayerCount();
            case "y" -> place.getY();
            case "light" -> level.getMaxLocalRawBrightness(at);
            case "health" -> player.getHealth();
            case "food" -> player.getFoodData().getFoodLevel();
            case "level" -> player.experienceLevel;
            case "radiation" -> ContaminationUtil.getRads(player);
            case "chunk_radiation" -> RadiationSystemNT.getRadForCoord(level, at);
            case "bed_distance" -> bed();
            case "play_hours" -> player.getStats().getValue(Stats.CUSTOM.get(Stats.PLAY_TIME)) / TICKS_AN_HOUR;
            case "deaths" -> player.getStats().getValue(Stats.CUSTOM.get(Stats.DEATHS));
            default -> throw new IllegalArgumentException(condition);
        };
    }

    private double bed() {
        //? if >=26 {
        ServerPlayer.RespawnConfig own = player.getRespawnConfig();
        BlockPos bed = own == null || own.respawnData().dimension() != level.dimension() ? null : own.respawnData().pos();
        //?} else {
        /*BlockPos bed = player.getRespawnDimension() != level.dimension() ? null : player.getRespawnPosition();
        *///?}
        return bed == null ? Double.NaN : Math.sqrt(bed.distToCenterSqr(player.position()));
    }

    // ---- ids

    private static Identifier key(String id) {
        return Identifier.parse(id.startsWith("#") ? id.substring(1) : id);
    }

    /** an id or a #tag of a registry, asked of what is in it */
    private static <T> Predicate<Holder<T>> of(ResourceKey<? extends Registry<T>> registry, String id) {
        if (id.startsWith("#")) {
            TagKey<T> tag = TagKey.create(registry, key(id));
            return h -> h.is(tag);
        }
        Identifier key = key(id);
        return h -> h.is(key);
    }

    static boolean item(ItemStack stack, String id) {
        return !stack.isEmpty() && of(Registries.ITEM, id).test(BuiltInRegistries.ITEM.wrapAsHolder(stack.getItem()));
    }

    static boolean block(BlockState state, String id) {
        return of(Registries.BLOCK, id).test(BuiltInRegistries.BLOCK.wrapAsHolder(state.getBlock()));
    }

    static boolean kind(EntityType<?> type, String id) {
        return of(Registries.ENTITY_TYPE, id).test(BuiltInRegistries.ENTITY_TYPE.wrapAsHolder(type));
    }

    private static String name(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    @Override
    public boolean is(String condition, String id) {
        return switch (condition) {
            case "dimension" -> now(condition).equals(id);
            case "difficulty", "gamemode" -> now(condition).equals(id);
            case "biomes" -> of(Registries.BIOME, id).test(level.getBiome(at));
            case "structures" -> structure(of(Registries.STRUCTURE, id));
            case "wears" -> {
                for (EquipmentSlot s : WORN) if (item(player.getItemBySlot(s), id)) yield true;
                yield false;
            }
            case "holds" -> item(player.getMainHandItem(), id) || item(player.getOffhandItem(), id);
            case "effects" -> {
                for (MobEffectInstance e : player.getActiveEffects()) if (e.getEffect().is(key(id))) yield true;
                yield false;
            }
            case "team" -> player.getTeam() != null && player.getTeam().getName().equals(id);
            // (the stages of KubeJS and of FTB's mods are the player's tags)
            case "stage", "tag" -> tags().contains(id);
            case "advancements" -> advancement(id);
            case "recipes" -> player.getRecipeBook().contains(
                    //? if >=26 {
                    ResourceKey.create(Registries.RECIPE, key(id)));
                    //?} else {
                    /*key(id));
                    *///?}
            case "quests" -> Boolean.TRUE.equals(AiQuests.done(player, id));
            case "raid_active" -> book.count(id) > 0;
            case "predicate" -> predicate(id);
            case "function" -> function(id) != 0;
            default -> throw new IllegalArgumentException(condition);
        };
    }

    private java.util.Set<String> tags() {
        //? if >=26 {
        return player.entityTags();
        //?} else {
        /*return player.getTags();
        *///?}
    }

    /** whether the place is within a piece of a structure like this */
    boolean structure(Predicate<Holder<Structure>> which) {
        return level.structureManager().getStructureWithPieceAt(at, which).isValid();
    }

    private boolean advancement(String id) {
        AdvancementHolder a = server.getAdvancements().get(key(id));
        return a != null && player.getAdvancements().getOrStartProgress(a).isDone();
    }

    /** a data pack's predicate, asked as /execute if predicate asks it */
    private boolean predicate(String id) {
        ResourceKey<LootItemCondition> key = ResourceKey.create(Registries.PREDICATE, key(id));
        //? if >=26 {
        Optional<Holder.Reference<LootItemCondition>> found = server.reloadableRegistries().lookup().get(key);
        //?} else {
        /*Optional<Holder.Reference<LootItemCondition>> found = server.reloadableRegistries().lookup().get(Registries.PREDICATE, key);
        *///?}
        if (found.isEmpty()) return false;
        LootParams params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, place.position())
                .withOptionalParameter(LootContextParams.THIS_ENTITY, player).create(LootContextParamSets.COMMAND);
        return found.get().value().test(new LootContext.Builder(params).create(Optional.empty()));
    }

    /** what a data pack's function returns, run by the player with nothing said; 0: nothing, or there is no such function */
    private int function(String id) {
        if (server.getFunctions().get(key(id)).isEmpty()) return 0;
        int[] out = {0};
        var running = CommandsAccess.gunfeel$running();
        var outer = running.get();
        running.remove();
        try {
            server.getCommands().performPrefixedCommand(AiRaids.source(player).withPosition(place.position()).withCallback((ok, v) -> out[0] = ok ? v : 0), "function " + id);
        } finally {
            if (outer != null) running.set(outer);
        }
        return out[0];
    }

    // ---- counts

    @Override
    public double count(String condition, @Nullable String id) {
        return switch (condition) {
            case "has" -> {
                int n = 0;
                for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                    ItemStack s = player.getInventory().getItem(i);
                    if (item(s, id)) n += s.getCount();
                }
                yield n;
            }
            case "kills" -> kills(id);
            case "stats" -> {
                ObjectiveCriteria c = ObjectiveCriteria.byName(id).orElse(null);
                yield c instanceof Stat<?> s ? player.getStats().getValue(s) : 0;
            }
            case "scores" -> {
                Objective o = server.getScoreboard().getObjective(id);
                ReadOnlyScoreInfo score = o == null ? null : server.getScoreboard().getPlayerScoreInfo(player, o);
                yield score == null ? 0 : score.value();
            }
            case "raids_came" -> book.count(RaidBook.What.CAME, id, player.getStringUUID());
            case "raids_won" -> book.count(RaidBook.What.WON, id, player.getStringUUID());
            case "raids_lost" -> book.count(RaidBook.What.LOST, id, player.getStringUUID());
            case "days_since_raid" -> book.days(id, player.getStringUUID(), clock(server));
            case "distance_to" -> switch (id) {
                case "x" -> place.getX();
                case "y" -> place.getY();
                default -> place.getZ();
            };
            case "pollution" -> pollution(id);
            case "blocks_near" -> blocks(id);
            default -> throw new IllegalArgumentException(condition);
        };
    }

    private int kills(@Nullable String id) {
        if (id == null) return player.getStats().getValue(Stats.CUSTOM.get(Stats.MOB_KILLS));
        if (!id.startsWith("#")) {
            EntityType<?> type = AiPack.type(id);
            return type == null ? 0 : player.getStats().getValue(Stats.ENTITY_KILLED, type);
        }
        int n = 0;
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) if (kind(type, id)) n += player.getStats().getValue(Stats.ENTITY_KILLED, type);
        return n;
    }

    private double pollution(String id) {
        PollutionType type;
        switch (id) {
            case "soot" -> type = PollutionType.SOOT;
            case "poison" -> type = PollutionType.POISON;
            case "heavy_metal" -> type = PollutionType.HEAVYMETAL;
            case "fallout" -> type = PollutionType.FALLOUT;
            default -> {
                return 0;
            }
        }
        //? if >=26 {
        return PollutionHandler.read(level, at, type);
        //?} else {
        /*return PollutionHandler.getPollution(level, at, type);
        *///?}
    }

    /** "16 hbm:machine_reactor #c:ores": how many of these blocks are this near (in a cube); sections with none of them are passed over */
    private int blocks(String ask) {
        String[] words = ask.split(" ");
        int r = Integer.parseInt(words[0]);
        List<Predicate<Holder<net.minecraft.world.level.block.Block>>> any = new ArrayList<>();
        for (int i = 1; i < words.length; i++) any.add(of(Registries.BLOCK, words[i]));
        Predicate<BlockState> which = s -> {
            for (var p : any) if (p.test(BuiltInRegistries.BLOCK.wrapAsHolder(s.getBlock()))) return true;
            return false;
        };
        int n = 0, low = McApi.minSectionY(level);
        for (int cx = at.getX() - r >> 4; cx <= at.getX() + r >> 4; cx++) for (int cz = at.getZ() - r >> 4; cz <= at.getZ() + r >> 4; cz++) {
            LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
            if (chunk == null) continue;
            LevelChunkSection[] sections = chunk.getSections();
            for (int sy = at.getY() - r >> 4; sy <= at.getY() + r >> 4; sy++) {
                if (sy < low || sy - low >= sections.length) continue;
                LevelChunkSection s = sections[sy - low];
                if (s.hasOnlyAir() || !s.maybeHas(which)) continue;
                for (int y = 0; y < 16; y++) {
                    if (Math.abs((sy << 4) + y - at.getY()) > r) continue;
                    for (int z = 0; z < 16; z++) {
                        if (Math.abs((cz << 4) + z - at.getZ()) > r) continue;
                        for (int x = 0; x < 16; x++)
                            if (Math.abs((cx << 4) + x - at.getX()) <= r && which.test(s.getBlockState(x, y, z))) n++;
                    }
                }
            }
        }
        return n;
    }

    // ---- in words

    @Override
    public @Nullable String now(String condition) {
        return switch (condition) {
            case "dimension" -> name(level.dimension());
            case "difficulty" -> level.getDifficulty().name().toLowerCase(Locale.ROOT);
            case "gamemode" -> player.gameMode.getGameModeForPlayer().getName();
            case "biomes" -> level.getBiome(at).unwrapKey().map(AiFacts::name).orElse("a biome with no name");
            case "wears" -> {
                List<String> on = new ArrayList<>();
                for (EquipmentSlot s : WORN) if (!player.getItemBySlot(s).isEmpty()) on.add(name(player.getItemBySlot(s)));
                yield on.isEmpty() ? "nothing" : String.join(", ", on);
            }
            case "holds" -> player.getMainHandItem().isEmpty() ? "nothing" : name(player.getMainHandItem());
            case "team" -> player.getTeam() == null ? "no team" : player.getTeam().getName();
            case "stage", "tag" -> tags().isEmpty() ? "none" : String.join(", ", new java.util.TreeSet<>(tags()));
            default -> null;
        };
    }

    static String name(ResourceKey<?> key) {
        //? if >=26 {
        return key.identifier().toString();
        //?} else {
        /*return key.location().toString();
        *///?}
    }
}
