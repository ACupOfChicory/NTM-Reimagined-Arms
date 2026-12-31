package acup.ntmarms.ai;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;

import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.mojang.authlib.GameProfile;

import acup.ntmarms.GameDirs;
import acup.ntmarms.ai.pack.BotPack;
import acup.ntmarms.ai.pack.BotRaid;
import acup.ntmarms.ai.pack.PackFiles;
import acup.ntmarms.ai.pack.PackProblem;
import acup.ntmarms.ai.pack.RaidBook;
import acup.ntmarms.ai.pack.RaidRunner;
import acup.ntmarms.ai.pack.When;
import acup.ntmarms.mixin.mc.MobGoalsAccess;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerWakeUpEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/**
 * A modpack author's bots on a real server of either version (a dev run: ./gradlew runCheckPack -PnoAssets), with one
 * player in its list who has no client: the mod's own example written out by the command, switched on in its file and
 * read by /reload; it comes with everything as asked and not with any one thing otherwise; the cooldown, the limits,
 * the player gone and back, the chunks unloaded; mobs taken and let go; each condition against the game; the events,
 * what follows a raid, the commands' numbers. -Dntmarms.checkAiPack=&lt;file&gt;: one line a check, then the server
 * stops (exit 1 if one failed). Written with the game's commands wherever the versions differ.
 */
public final class AiPackCheck {
    public static final String PROPERTY = "ntmarms.checkAiPack";
    /**
     * -Dntmarms.checkAiPackSides=4,5,6b: after the steps before it, the fight of the two sides alone, once for each: so
     * many undead against the two guards, all of them turned away from their foes with b; then the stand is over
     */
    public static final String SIDES = "ntmarms.checkAiPackSides";
    /**
     * -Dntmarms.checkAiPackJumps=24: no AI mob at all, only the player sent far off and back so many times, as the
     * check does it, and whether the game ticks the chunks round it after; 24off: with every system of the mod off
     */
    public static final String JUMPS = "ntmarms.checkAiPackJumps";
    private static final String WHO = "packstand", RAID = "example:steel_hunters";
    /** ticks in which a raid that may come by itself has come: two looks and a little */
    private static final int LOOKS = 2 * RaidRunner.LOOK + 20;

    private final MinecraftServer server;
    private final Path file;
    private final List<String> out = new ArrayList<>();
    private boolean ok = true;
    private ServerPlayer player;
    private EmbeddedChannel channel;
    private float hurtTo = Float.MAX_VALUE;
    private boolean heal = true, dead;

    private AiPackCheck(MinecraftServer server, Path file) {
        this.server = server;
        this.file = file;
    }

    public static void registerIfAsked() {
        String file = System.getProperty(PROPERTY);
        if (file == null || file.isBlank()) return;
        NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, e -> {
            AiPackCheck check = new AiPackCheck(e.getServer(), Path.of(file));
            check.plan();
            NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, t -> check.tick());
            NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent.class, h -> {
                if (h.getEntity() instanceof Mob m && AiBots.get(m) != null) check.hits.merge(m.getUUID(), 1, Integer::sum);
            });
            NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post.class, h -> {
                //? if >=26 {
                double lost = h.getHealthDamage();
                //?} else {
                /*double lost = h.getNewDamage();
                *///?}
                if (h.getEntity() instanceof Mob m && AiBots.get(m) != null) check.harm.merge(m.getUUID(), lost, Double::sum);
            });
        });
    }

    /** of the AI's mobs since the two sides met: how many times each was hit, what it lost by it, the rounds it had */
    private final Map<UUID, Integer> hits = new LinkedHashMap<>(), rounds = new LinkedHashMap<>();
    private final Map<UUID, Double> harm = new LinkedHashMap<>();

    private static int rounds(AiBot b) {
        return b.gunner.ammo.reserve() + b.gunner.loaded();
    }

    // ------------------------------------------------------------------ the steps

    /** a step: done on its first tick, then waited for; till: null waits all of its ticks, else no longer than it takes */
    private record Step(String name, Runnable run, int ticks, @Nullable BooleanSupplier till, boolean must) {
    }

    private final ArrayDeque<Step> steps = new ArrayDeque<>();
    private @Nullable Step now;
    private int ticks;
    private long began;

    private void then(String name, Runnable run) {
        steps.add(new Step(name, run, 0, null, false));
    }

    /** ticks that only have to pass: as fast as they go */
    private void rest(int ticks) {
        steps.add(new Step("rest", () -> {
            if (ticks >= RaidRunner.LOOK) server.tickRateManager().requestGameToSprint(ticks);
        }, ticks, null, false));
    }

    /** ticks in which mobs think: twenty a second, for the maps they think over are made beside the ticks */
    private void fight(int ticks) {
        steps.add(new Step("fight", () -> {
        }, ticks, null, false));
    }

    /** waited for at most so many ticks; it is a check of its own that it happened */
    private void until(String what, int ticks, BooleanSupplier till) {
        steps.add(new Step(what, () -> {
        }, ticks, till, true));
    }

    private void tick() {
        try {
            if (player != null) {
                hurtTo = Math.min(hurtTo, player.getHealth());
                if (heal && player.isAlive()) player.setHealth(player.getMaxHealth());
                else if (heal && !dead && player.isDeadOrDying()) {
                    dead = true;
                    check("the player lives through \"" + (now == null ? "" : now.name) + "\"", false);
                }
                channel.releaseOutbound();
            }
            while (true) {
                if (now == null) {
                    now = steps.poll();
                    if (now == null) {
                        finish();
                        return;
                    }
                    ticks = 0;
                    began = System.nanoTime();
                    now.run.run();
                }
                boolean there = now.till != null && now.till.getAsBoolean();
                // (a reload is waited for in real time: the ticks run on)
                boolean late = ticks >= now.ticks && (now.till == null || System.nanoTime() - began > 90e9 || now.ticks < 5000);
                if (!there && !late) {
                    ticks++;
                    return;
                }
                if (server.tickRateManager().isSprinting()) server.tickRateManager().stopSprinting();
                if (now.must) check(now.name, there);
                now = null;
            }
        } catch (Throwable t) {
            out.add("FAIL crashed in \"" + (now == null ? "" : now.name) + "\": " + t);
            for (StackTraceElement s : t.getStackTrace()) out.add("    at " + s);
            ok = false;
            finish();
        }
    }

    private void check(String what, boolean good) {
        out.add((good ? "OK   " : "FAIL ") + what);
        System.out.println(out.get(out.size() - 1));
        ok &= good;
    }

    private void note(String line) {
        out.add("     " + line);
        System.out.println(line);
    }

    private void finish() {
        out.add(ok ? "ALL OK" : "FAILED");
        try {
            Files.createDirectories(file.getParent());
            Files.write(file, out);
        } catch (IOException e) {
            e.printStackTrace();
            ok = false;
        }
        Runtime.getRuntime().halt(ok ? 0 : 1);
    }

    // ------------------------------------------------------------------ at hand

    /** a command as the server's console runs it: what it answers, 0 a failure */
    private int run(String command) {
        int[] got = {0};
        CommandSourceStack s = server.createCommandSourceStack().withCallback((good, v) -> got[0] = good ? v : 0);
        server.getCommands().performPrefixedCommand(s, command);
        return got[0];
    }

    private ServerLevel level() {
        return server.overworld();
    }

    private void join() {
        GameProfile who = new GameProfile(UUID.fromString("6a1b2c3d-0000-4000-8000-c7c7c7c7ee01"), WHO);
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(who, false);
        player = new ServerPlayer(server, level(), who, cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        channel = new EmbeddedChannel(connection);
        NetworkRegistry.configureMockConnection(connection);
        //? if >=26 {
        // (what the configuration phase leaves behind: a config changed later is sent to whoever went through it)
        net.neoforged.neoforge.network.ConfigSync.syncAllConfigs(new net.minecraft.server.network.ServerConfigurationPacketListenerImpl(server, connection, cookie));
        //?}
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        //? if >=26 {
        player.connection.markClientLoaded();
        //?}
        run("attribute " + WHO + " " + net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.getKey(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH.value()) + " base set 1000");
        player.setHealth(player.getMaxHealth());
        run("gamemode survival " + WHO);
        steel();
    }

    private void to(double x, double y, double z) {
        run(String.format(Locale.ROOT, "tp %s %.1f %.1f %.1f 0 0", WHO, x, y, z));
        settled();
    }

    /** the client's answers: a teleport done (its chunks come along), a dimension's change done (till then nothing hurts it) */
    private void settled() {
        AiFacts.level(player).getChunkSource().move(player);
        player.hasChangedDimension();
        //? if >=26 {
        player.connection.markClientLoaded();
        //?}
    }

    /** from now on it counts who shoots at the player */
    private void unhurt() {
        hurtTo = Float.MAX_VALUE;
        player.setLastHurtByMob(null);
        player.setHealth(player.getMaxHealth());
    }

    /** whether anyone has shot at the player since {@link #unhurt} */
    private boolean shotAt() {
        return hurtTo < player.getMaxHealth() || player.getLastHurtByMob() != null;
    }

    private RaidBook book() {
        return AiRaids.book(server);
    }

    private List<AiBot> bots() {
        List<AiBot> all = new ArrayList<>();
        for (ServerLevel l : server.getAllLevels()) for (AiBot b : AiBots.bots(l)) if (b.mob.isAlive()) all.add(b);
        return all;
    }

    private List<AiBot> of(int raid) {
        return bots().stream().filter(b -> b.mark != null && b.mark.raid() == raid).toList();
    }

    private int came(String raid) {
        return book().count(RaidBook.What.CAME, raid, null);
    }

    private static String kind(Mob m) {
        return EntityType.getKey(m.getType()).toString();
    }

    private static String held(Mob m) {
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(m.getMainHandItem().getItem()).toString();
    }

    private void write(Path at, String text) {
        try {
            Files.createDirectories(at.getParent());
            Files.writeString(at, text);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private Path pack(String at) {
        return GameDirs.get().game().resolve(PackFiles.FOLDER).resolve("data").resolve(at + ".json");
    }

    /** a raid of one zombie for the stand's own, with no cooldown, no matter when */
    private void raid(String name, String more) {
        write(pack("stand/ntmarms/bot_raid/" + name), "{ \"groups\": [\"stand:one\"], \"cooldown\": { \"days\": 0 }, \"spawn\": { \"distance\": { \"min\": 24, \"max\": 48 } }" + more + " }");
    }

    private void steel() {
        String[] slots = {"head", "chest", "legs", "feet"}, pieces = {"helmet", "plate", "legs", "boots"};
        for (int i = 0; i < 4; i++) run("item replace entity " + WHO + " armor." + slots[i] + " with hbm:steel_" + pieces[i]);
    }

    /** the world's clock on to this hour of a day so many on */
    private void clock(int days, int hour) {
        long at = AiFacts.clock(server), to = (Math.floorDiv(at, When.DAY) + days) * When.DAY + hour;
        run("time add " + (to - at));
    }

    /** nothing may be left of a raid, nor of the mobs */
    private void clear() {
        run("armsai raid stop");
        run("kill @e[tag=" + AiAdapter.TAG + "]");
        run("kill @e[type=!player]");
    }

    // ------------------------------------------------------------------ the plan

    private int before, number, met;
    private final Map<String, List<String>> was = new LinkedHashMap<>();
    private final List<UUID> ids = new ArrayList<>();
    private String magazines = "", gear = "";

    private void plan() {
        String jumps = System.getProperty(JUMPS, "");
        if (!jumps.isBlank()) {
            jumps(Integer.parseInt(jumps.replace("off", "")), jumps.endsWith("off"));
            return;
        }
        then("the player", () -> {
            join();
            to(8, -60, 8);
            clock(1, 14000);
        });
        rest(20);
        nothingWithoutFiles();
        theExampleSwitchedOn();
        notWithAnyOneThingOtherwise();
        itComes();
        limits();
        cooldown();
        behindWalls();
        leftAndCameBack();
        chunksUnloaded();
        takenAndLetGo();
        String only = System.getProperty(SIDES, "");
        if (!only.isBlank()) {
            sidesFiles(only);
            for (String fight : only.split(",")) sidesFight(fight);
            return;
        }
        sides();
        ntmsRaid();
        conditions();
        eventsAndWhatFollows();
        commands();
        saved();
    }

    private void nothingWithoutFiles() {
        then("without an author's files", () -> {
            check("the player is in the world's list, at night, in steel: " + player.getHealth() + " health, clock " + AiFacts.clock(server),
                    server.getPlayerList().getPlayer(player.getUUID()) == player && Math.floorMod(AiFacts.clock(server), When.DAY) >= 13000
                            && AiFacts.item(player.getItemBySlot(EquipmentSlot.CHEST), "hbm:steel_plate"));
            BotPack p = AiPack.current();
            check("without an author's files: the examples alone, no raid and no takeover enabled, no mistake: " + p.counts() + " " + p.problems, !p.live && !p.takes && p.raids.size() == 2 && p.takeovers.size() == 1 && p.problems.isEmpty());
            run("summon minecraft:zombie 40 -60 -30 {Tags:[\"plain\"],PersistenceRequired:1b}");
            run("execute positioned 8 -60 28 run armsai spawn fbi 1");
        });
        rest(LOOKS);
        then("as before", () -> {
            List<Mob> plain = named("plain");
            check("a zombie of the world's is no AI mob: its own goals, no mark: " + plain.size(), plain.size() == 1 && AiBots.get(plain.get(0)) == null && !AiPose.bot(plain.get(0))
                    && ((MobGoalsAccess) plain.get(0)).ntmarms$goals().getAvailableGoals().size() > 3);
            List<AiBot> own = bots();
            check("the AI's own mobs as before: of no group, no tier, no side; it goes for the player", own.size() == 1 && own.get(0).mark == null && own.get(0).side == null
                    && AiTeams.enemy(own.get(0).mob, player));
            check("no raid came by itself", book().active().isEmpty() && came(RAID) == 0);
            clear();
        });
        rest(40);
        then("NTM's raid", this::raidOfNtm);
        rest(3);
        then("NTM's raid", () -> {
            List<Mob> all = agents();
            check("NTM's own FBI raid, called by its own code, with the example off: " + all.size() + " agents, none the AI's, their own goals", all.size() == RAID_AMOUNT.get()
                    && all.stream().allMatch(m -> AiBots.get(m) == null && !AiPose.bot(m) && AiTakeover.met(m) == null
                            && ((MobGoalsAccess) m).ntmarms$goals().getAvailableGoals().stream().noneMatch(g -> g.getGoal() instanceof AiGoal)));
            clear();
        });
        rest(40);
    }

    // ---- NTM's own raid

    private static final com.hbm.data.DataGroups.Param<Integer> RAID_AMOUNT = com.hbm.data.MobData.RAID_AMOUNT;
    private static final String AGENT = "hbm:entity_fbi", TAKEOVER = "example:ntm_fbi_raid";

    private void raidOfNtm() {
        com.hbm.handler.BossSpawnHandler.raid(level(), player);
    }

    private List<Mob> agents() {
        List<Mob> all = new ArrayList<>();
        for (Entity e : level().getAllEntities()) if (e instanceof Mob m && m.isAlive() && kind(m).equals(AGENT)) all.add(m);
        return all;
    }

    private static String gear(Mob m) {
        StringBuilder b = new StringBuilder(held(m));
        for (EquipmentSlot s : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)) b.append(' ').append(m.getItemBySlot(s).getItem());
        return b.toString();
    }

    private String gears() {
        return String.join("; ", agents().stream().map(AiPackCheck::gear).sorted().toList());
    }

    private void ntmsRaid() {
        then("NTM's raid", () -> {
            run("gamemode survival " + WHO);
            raidOfNtm();
            // (as NTM has just made them: they are looked at when the tick is over)
            gear = gears();
            unhurt();
        });
        rest(3);
        then("the agents", () -> {
            List<Mob> all = agents();
            note(gear);
            check("NTM's raid with the example on: all " + all.size() + " agents are the AI's, of one side, of no raid of the author's", all.size() == RAID_AMOUNT.get()
                    && all.stream().allMatch(m -> AiBots.get(m) != null && "example:fbi_agents".equals(AiBots.get(m).mark.group()) && "example:fbi".equals(AiBots.get(m).side)
                            && AiBots.get(m).mark.raid() == 0 && AiPose.bot(m)) && book().active().isEmpty());
            check("with the guns and the armour NTM gave them", gears().equals(gear) && all.stream().allMatch(m -> held(m).equals("hbm:gun_heavy_revolver") || held(m).equals("hbm:gun_spas12")));
            check("enemies of the player's, not of each other", all.stream().allMatch(m -> AiTeams.enemy(m, player)) && !AiTeams.enemy(all.get(0), all.get(1)));
            check("/armsai takeover list counts them: " + AiTakeover.COUNT.told(AiPack.current().takeovers.get(TAKEOVER)), run("armsai takeover list") == all.size());
            before = all.size();
            // (NTM's drones bomb the player, and whoever is near)
            run("kill @e[type=hbm:entity_fbi_drone]");
        });
        until("they know where the player is, come and shoot", 2400, this::shotAt);
        fight(300);
        then("the agents", () -> {
            List<Mob> all = agents();
            for (Mob m : all) if (m.getHealth() < m.getMaxHealth()) note(gear(m) + ": " + m.getHealth() + " health, hurt by " + m.getLastHurtByMob());
            check("and hit none of their own", all.size() == before && all.stream().allMatch(m -> m.getLastHurtByMob() == null || !EntityType.getKey(m.getLastHurtByMob().getType()).toString().equals(AGENT)));
            gear = gears();
            server.getPlayerList().remove(player);
        });
        rest(100);
        then("back in", () -> {
            join();
            run("item replace entity " + WHO + " armor.head with minecraft:air");
            to(8, -60, 8);
        });
        chunksTick();
        until("the player gone and back: the same agents, the AI's", 5000, () -> agents().size() == before && agents().stream().allMatch(m -> AiBots.get(m) != null));
        then("back in", () -> {
            check("of the same side, with their guns; it was decided once", agents().stream().allMatch(m -> "example:fbi".equals(AiBots.get(m).side) && (TAKEOVER + ": taken").equals(AiTakeover.met(m)))
                    && gears().equals(gear) && AiTakeover.COUNT.took(AiPack.current().takeovers.get(TAKEOVER)) == before);
            run("gamemode creative " + WHO);
            check("/armsai release gives NTM its agents back", run("armsai release @e[type=" + AGENT + "]") == before);
        });
        rest(100);
        then("let go", () -> {
            check("and nothing takes them again", bots().isEmpty() && agents().size() == before);
            clear();
        });
        rest(40);
        then("one by a command, a full world", () -> {
            run("summon " + AGENT + " 20 -60 8");
            // (grown ones: with no data given one in twenty is a baby, which the AI does not take)
            run("summon minecraft:husk 20 -20 20 {IsBaby:0b}");
            run("summon minecraft:husk 24 -60 20 {IsBaby:0b}");
        });
        rest(3);
        then("one by a command", () -> {
            Mob m = agents().get(0);
            check("an agent that came by a command stays NTM's: " + AiTakeover.met(m), AiBots.get(m) == null && (TAKEOVER + ": it appeared by command").equals(AiTakeover.met(m))
                    && run("armsai takeover check " + TAKEOVER + " @e[type=" + AGENT + ",limit=1]") == 0);
            List<Mob> husks = new ArrayList<>();
            for (Entity e : level().getAllEntities()) if (e instanceof Mob h && h.isAlive() && kind(h).equals("minecraft:husk")) husks.add(h);
            husks.sort(java.util.Comparator.comparingDouble(Entity::getY));
            check("a place's condition is asked at the mob's: of two husks the high one is taken: " + husks.stream().map(h -> held(h) + " " + AiTakeover.met(h)).toList(), husks.size() == 2 && AiBots.get(husks.get(0)) == null && AiBots.get(husks.get(1)) != null
                    && held(husks.get(1)).equals("hbm:gun_g3") && "stand:husks: the conditions did not hold".equals(AiTakeover.met(husks.get(0))));
            clear();
            for (int i = 0; i < 12; i++) run("execute positioned " + (60 - 8 * i) + " -60 50 run armsai spawn group example:zombie_guard");
            before = bots().size();
            raidOfNtm();
        });
        rest(3);
        then("a full world", () -> {
            String told = AiTakeover.COUNT.told(AiPack.current().takeovers.get(TAKEOVER));
            check("over the limit of " + RaidRunner.WORLD + " the agents stay NTM's, and it is told: " + told, before == RaidRunner.WORLD && bots().size() == before && agents().size() == RAID_AMOUNT.get()
                    && agents().stream().allMatch(m -> AiBots.get(m) == null) && told.contains("there was no room: " + agents().size()));
            clear();
        });
        rest(40);
    }

    private List<Mob> named(String tag) {
        List<Mob> all = new ArrayList<>();
        for (Entity e : level().getAllEntities()) if (e instanceof Mob m && m.isAlive() && tags(m).contains(tag)) all.add(m);
        return all;
    }

    private static java.util.Set<String> tags(Entity e) {
        //? if >=26 {
        return e.entityTags();
        //?} else {
        /*return e.getTags();
        *///?}
    }

    private void theExampleSwitchedOn() {
        then("the example", () -> {
            check("/armsai pack example writes its 10 files", run("armsai pack example") == 10);
            check("and not over them", run("armsai pack example") == 0);
            Path raid = pack("example/ntmarms/bot_raid/steel_hunters");
            try {
                write(raid, Files.readString(raid).replace("\"enabled\": false", "\"enabled\": true"));
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            // a mistake of the author's in another file
            write(pack("stand/ntmarms/bot_tier/broken"), "{ \"weapons\": [\"hbm:gun_g4\"], \"skil\": \"veteran\" }");
            write(pack("stand/ntmarms/bot_group/one"), "{ \"faction\": \"example:undead\", \"tier\": \"example:conscript\", \"members\": [ { \"entity\": \"minecraft:zombie\" } ] }");
            // a data pack of the author's: a function that answers, one that starts a raid, a predicate, what follows
            Path data = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve("stand");
            write(data.resolve("pack.mcmeta"), "{ \"pack\": { \"description\": \"stand\", \"pack_format\": 48, \"min_format\": 48, \"max_format\": 9999, \"supported_formats\": [48, 9999] } }");
            write(data.resolve("data/stand/function/yes.mcfunction"), "scoreboard players add asked coins 1\nreturn 1\n");
            write(data.resolve("data/stand/function/no.mcfunction"), "return 0\n");
            write(data.resolve("data/stand/function/call.mcfunction"), "execute store result score bots coins run armsai raid start " + RAID + " " + WHO + "\n");
            write(data.resolve("data/stand/function/won.mcfunction"), "scoreboard players add won coins 1\n");
            write(data.resolve("data/stand/function/nested.mcfunction"), "execute store result score nested coins run armsai raid check stand:asks " + WHO + "\n");
            write(data.resolve("data/stand/predicate/rain.json"), "{ \"condition\": \"minecraft:weather_check\", \"raining\": true }");
            write(data.resolve("data/stand/predicate/clear.json"), "{ \"condition\": \"minecraft:weather_check\", \"raining\": false }");
            run("scoreboard objectives add coins dummy");
            // (not in steel as the raid is switched on: the first thing otherwise)
            run("item replace entity " + WHO + " armor.head with minecraft:air");
            run("reload");
        });
        until("/reload reads the raid switched on in config/" + "ntmarms/pack", 5000, () -> AiPack.current().live);
        then("read", () -> {
            BotPack p = AiPack.current();
            for (PackProblem x : p.problems) note(x.toString());
            check("the broken file told with its place, /armsai pack check counts its mistakes, the others read: " + p.counts(),
                    !p.problems.isEmpty() && p.problems.stream().allMatch(x -> x.toString().contains("broken")) && run("armsai pack check") >= 1 && p.groups.size() == 4 && p.raids.get(RAID).enabled() && !p.tiers.containsKey("stand:broken"));
        });
    }

    private void not(String why, String change, String back) {
        then(why, () -> {
            for (String c : change.split("\n")) run(c);
        });
        rest(LOOKS);
        then(why, () -> {
            check("it does not come " + why + ", and /armsai raid check says 0", came(RAID) == 0 && run("armsai raid check " + RAID + " " + WHO) == 0);
            for (String c : back.split("\n")) run(c);
        });
    }

    private void notWithAnyOneThingOtherwise() {
        // (switched on at night in steel, it would have come: the look is every hundred ticks, so the first wrong thing goes in at once)
        String[] slots = {"head", "chest", "legs", "feet"}, pieces = {"helmet", "plate", "legs", "boots"};
        for (int i = 0; i < 4; i++) not("without the " + pieces[i], "item replace entity " + WHO + " armor." + slots[i] + " with minecraft:air",
                "item replace entity " + WHO + " armor." + slots[i] + " with hbm:steel_" + pieces[i]);
        then("the day", () -> clock(1, 1000));
        rest(LOOKS);
        then("the day", () -> {
            check("it does not come by day", came(RAID) == 0 && run("armsai raid check " + RAID + " " + WHO) == 0);
            check("nor by /armsai raid try", run("armsai raid try " + RAID + " " + WHO) == 0);
            clock(0, 14000);
            run("gamemode creative " + WHO);
        });
        rest(LOOKS);
        then("creative", () -> {
            check("it does not come to a player in creative mode", came(RAID) == 0 && run("armsai raid check " + RAID + " " + WHO) == 0);
            run("gamemode survival " + WHO);
            run("difficulty peaceful");
        });
        rest(LOOKS);
        then("peaceful", () -> {
            check("nor in a peaceful world", came(RAID) == 0);
            run("difficulty normal");
            run("execute in minecraft:the_nether run tp " + WHO + " 0 100 0");
            settled();
        });
        rest(LOOKS);
        then("the Nether", () -> {
            check("nor in another dimension (" + new AiFacts(player, book()).now("dimension") + ")", came(RAID) == 0
                    && new AiFacts(player, book()).is("dimension", "minecraft:the_nether") && run("armsai raid check " + RAID + " " + WHO) == 0);
            run("execute in minecraft:overworld run tp " + WHO + " 8 -60 8 0 0");
            settled();
            clock(0, 14000);
        });
    }

    private RaidBook.@Nullable Active on() {
        List<RaidBook.Active> all = book().active();
        return all.isEmpty() ? null : all.get(all.size() - 1);
    }

    private double nearest(List<AiBot> bots) {
        return bots.stream().mapToDouble(b -> Math.sqrt(b.mob.distanceToSqr(player))).min().orElse(Double.NaN);
    }

    private void itComes() {
        until("at night, in steel, in the overworld the example comes by itself", 2 * LOOKS, () -> came(RAID) == 1);
        then("the example's mobs", () -> {
            RaidBook.Active a = on();
            number = a.number;
            List<AiBot> all = of(number);
            for (AiBot b : all) note(String.format(Locale.ROOT, "%s %s tier %s side %s, %s, %.0f blocks off, chest %s, %.0f health, spare %d", kind(b.mob), b.mob.getName().getString(), b.mark.tier(),
                    b.side, held(b.mob), Math.sqrt(b.mob.distanceToSqr(player)), b.mob.getItemBySlot(EquipmentSlot.CHEST), b.mob.getMaxHealth(), b.gunner.ammo.reserve()));
            check("three zombies and a skeleton", all.size() == 4 && all.stream().filter(b -> kind(b.mob).equals("minecraft:zombie")).count() == 3
                    && all.stream().filter(b -> kind(b.mob).equals("minecraft:skeleton")).count() == 1);
            AiBot lead = all.stream().filter(b -> b.mark.leader()).findFirst().orElse(null);
            check("the skeleton is the commander: a veteran with its name, in steel, stronger", lead != null && kind(lead.mob).equals("minecraft:skeleton")
                    && "example:veteran".equals(lead.mark.tier()) && lead.mob.getName().getString().equals("Commander") && lead.mob.getMaxHealth() == 30
                    && AiFacts.item(lead.mob.getItemBySlot(EquipmentSlot.CHEST), "hbm:steel_plate"));
            check("the zombies are conscripts with G3s and no armour", all.stream().filter(b -> b != lead).allMatch(b -> "example:conscript".equals(b.mark.tier()) && held(b.mob).equals("hbm:gun_g3")
                    && b.mob.getItemBySlot(EquipmentSlot.CHEST).isEmpty()));
            check("all on one side, marked for the client, the gun in the right hand", all.stream().allMatch(b -> "example:undead".equals(b.side) && AiPose.bot(b.mob) && !b.mob.isLeftHanded()));
            double near = nearest(all);
            check(String.format(Locale.ROOT, "48 to 80 blocks off, not in the player's view: %.0f", near), near > 36 && near < 92
                    && all.stream().noneMatch(b -> AiRaidPlace.sees(level(), player, b.mob.getEyePosition(), true)));
            check("each where the chunks tick", all.stream().allMatch(b -> level().isPositionEntityTicking(b.mob.blockPosition())));
            check("enemies of the player's, not of each other", all.stream().allMatch(b -> AiTeams.enemy(b.mob, player)) && !AiTeams.enemy(all.get(0).mob, all.get(1).mob));
            unhurt();
        });
        until("they find the player and shoot at it", 2400, this::shotAt);
        then("the fight", () -> note(String.format(Locale.ROOT, "the nearest %.0f blocks off, health down to %.1f", nearest(of(number)), hurtTo)));
    }

    private void limits() {
        rest(LOOKS);
        then("the limits", () -> {
            check("not a second one while it is on", came(RAID) == 1 && run("armsai raid check " + RAID + " " + WHO) == 0);
            int all = of(number).size(), last = -1;
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < 8; i++) {
                b.append(' ').append(last = run("armsai raid start " + RAID + " " + WHO));
                all += last;
            }
            check("started by hand over and over: no more than " + RaidRunner.PLAYER + " at one player:" + b, all == RaidRunner.PLAYER && last == 0 && book().mobs(player.getStringUUID()) == RaidRunner.PLAYER);
            int group = run("execute positioned 40 -60 40 run armsai spawn group example:zombie_guard");
            int more = 0;
            for (int i = 0; i < 8; i++) more += run("execute positioned " + (40 - 8 * i) + " -60 50 run armsai spawn group example:zombie_guard");
            check("groups by hand up to " + RaidRunner.WORLD + " in the world: " + group + " and " + more, group >= 4 && group <= 6 && all + group + more == RaidRunner.WORLD);
            before = came(RAID);
            clear();
        });
        rest(60);
        then("cleared", () -> check("stopped and cleared: no raid on, no mob left", book().active().isEmpty() && bots().isEmpty()));
    }

    private void cooldown() {
        then("two days on", () -> {
            // (the fight may have worn its armour out)
            steel();
            clock(2, 14000);
        });
        rest(LOOKS);
        then("two days on", () -> {
            check("two nights later it does not come again", came(RAID) == before && run("armsai raid check " + RAID + " " + WHO) == 0);
            clock(1, 15000);
        });
        until("three nights later it does", 2 * LOOKS, () -> came(RAID) == before + 1);
        then("beaten", () -> {
            number = on().number;
            ids.clear();
            run("kill @e[tag=" + AiAdapter.TAG + "]");
        });
        until("all of them down: the raid is over and won", 200, () -> book().active().isEmpty() && book().count(RaidBook.What.WON, RAID, player.getStringUUID()) == 1);
    }

    private void behindWalls() {
        then("walls", () -> {
            run("fill 0 -61 0 16 -52 16 minecraft:stone outline");
            run("fill 1 -52 1 15 -52 15 minecraft:air");
            check("started by hand by the console, whatever the cooldown", run("armsai raid start " + RAID + " " + WHO) == 4);
            number = on().number;
            check("walls all round: something is between the player and every one of them",
                    of(number).stream().noneMatch(b -> AiRaidPlace.sees(level(), player, b.mob.getEyePosition(), false)));
            run("armsai raid stop " + RAID);
        });
        until("a raid that is over: its mobs leave as nobody sees them", 200, () -> of(number).isEmpty());
        then("the count", () -> check("which is no victory", book().count(RaidBook.What.WON, RAID, null) == 1));
    }

    private void leftAndCameBack() {
        then("the player leaves", () -> {
            check("it comes again by hand", run("armsai raid start " + RAID + " " + WHO) == 4);
            number = on().number;
            server.getPlayerList().remove(player);
        });
        rest(100);
        then("and is back", () -> {
            RaidBook.Active a = book().active(number);
            check("the player gone for a while: the raid is still on, none counted as down", a != null && a.left() == 4);
            join();
            to(8, -60, 8);
        });
        until("their chunks and they are back", 5000, () -> of(number).size() == 4);
        chunksTick();
        then("back", () -> {
            check("back in: the same four of the raid, with their group, tier and guns: " + of(number).size(), of(number).size() == 4
                    && of(number).stream().allMatch(b -> "example:night_patrol".equals(b.mark.group()) && b.mark.tier() != null && b.mob.getMainHandItem().getItem() instanceof GunBaseNTItem)
                    && server.getPlayerList().getPlayer(player.getUUID()) == player);
            clear();
        });
        rest(40);
    }

    private String shown(AiBot b) {
        return kind(b.mob) + " " + b.mark.group() + " " + b.mark.tier() + " " + b.side + " " + b.mark.leader() + " " + held(b.mob) + " " + b.gunner.ammo.reserve() + " " + b.mob.getMaxHealth() + " " + b.grenades;
    }

    private void chunksUnloaded() {
        then("a group far off", () -> to(600, -60, 600));
        until("the chunks there tick", 5000, () -> level().isPositionEntityTicking(new BlockPos(616, -60, 616)));
        then("a group far off", () -> {
            clock(1, 14000);
            run("gamemode creative " + WHO);
            check("a group given by hand at a player", run("armsai spawn group example:night_patrol " + WHO) == 4);
            ids.clear();
            List<String> kept = new ArrayList<>();
            for (AiBot b : bots()) {
                ids.add(b.mob.getUUID());
                kept.add(shown(b));
            }
            kept.sort(null);
            magazines = String.join("; ", kept);
            to(8, -60, 8);
        });
        until("the player far away: their chunks and they are out of the world", 5000, () -> ids.stream().allMatch(id -> level().getEntity(id) == null) && bots().isEmpty());
        then("back to them", () -> to(600, -60, 600));
        until("the player back: they are loaded, AI mobs again", 5000, () -> bots().size() == 4);
        chunksTick();
        then("as they were", () -> {
            List<String> kept = new ArrayList<>();
            for (AiBot b : bots()) kept.add(shown(b));
            kept.sort(null);
            check("with their group, tier, side, gun, rounds and health: " + String.join("; ", kept), String.join("; ", kept).equals(magazines) && bots().stream().allMatch(b -> AiPose.bot(b.mob)));
            clear();
            run("gamemode survival " + WHO);
            to(8, -60, 8);
        });
        chunksTick();
        rest(40);
    }

    // ---- taken and let go

    private static final String[] KINDS = {"minecraft:zombie", "minecraft:skeleton", "minecraft:piglin", "hbm:entity_fbi"};

    private static List<String> goals(Mob m) {
        List<String> all = new ArrayList<>();
        ((MobGoalsAccess) m).ntmarms$goals().getAvailableGoals().forEach(g -> all.add(g.getPriority() + " " + g.getGoal().getClass().getName()));
        ((MobGoalsAccess) m).ntmarms$targets().getAvailableGoals().forEach(g -> all.add("t" + g.getPriority() + " " + g.getGoal().getClass().getName()));
        all.sort(null);
        all.add("legs " + m.getMoveControl().getClass().getName() + ", jump " + m.getJumpControl().getClass().getName());
        all.add("holds " + m.getMainHandItem() + ", wears " + m.getItemBySlot(EquipmentSlot.HEAD) + ", left " + m.isLeftHanded() + ", loot " + m.canPickUpLoot() + ", name " + m.hasCustomName()
                + ", health " + m.getMaxHealth());
        return all;
    }

    private void takenAndLetGo() {
        then("four kinds", () -> {
            run("fill 0 -60 0 16 -52 16 minecraft:air");
            to(8, -60, 8);
            clock(1, 14000);
            // (the example is still on: not in steel, or it would come between)
            run("item replace entity " + WHO + " armor.head with minecraft:air");
            String fbi = kindOfFbi();
            String[] summon = {"minecraft:zombie 20 -60 8 {Tags:[\"four\"],LeftHanded:1b}", "minecraft:skeleton 24 -60 8 {Tags:[\"four\"],LeftHanded:1b}",
                    "minecraft:piglin 28 -60 8 {Tags:[\"four\"],LeftHanded:1b}", fbi + " 32 -60 8 {Tags:[\"four\"]}"};
            for (String s : summon) run("summon " + s);
            run("item replace entity @e[type=minecraft:skeleton,tag=four] weapon.mainhand with minecraft:bow");
            run("item replace entity @e[type=minecraft:piglin,tag=four] weapon.mainhand with minecraft:golden_sword");
            run("item replace entity @e[type=minecraft:zombie,tag=four] armor.head with minecraft:leather_helmet");
            run("gamemode creative " + WHO);
        });
        rest(5);
        then("taken", () -> {
            List<Mob> four = named("four");
            for (Mob m : four) was.put(kind(m), goals(m));
            check("four mobs of the game's and of NTM's, three left-handed: " + was.keySet(), four.size() == 4 && four.stream().filter(Mob::isLeftHanded).count() == 3);
            check("/armsai take makes AI mobs of all four", run("armsai take @e[tag=four] example:zombie_guard") == 4);
            for (Mob m : four) {
                AiBot b = AiBots.get(m);
                check(kind(m) + ": the AI's, with a gun in its right hand, the client's mark, a tier and a side; its own goals gone: " + held(m), b != null
                        && m.getMainHandItem().getItem() instanceof GunBaseNTItem && !m.isLeftHanded() && AiPose.bot(m) && "example:veteran".equals(b.mark.tier()) && "example:undead".equals(b.side)
                        && ((MobGoalsAccess) m).ntmarms$goals().getAvailableGoals().size() <= 3 && ((MobGoalsAccess) m).ntmarms$targets().getAvailableGoals().isEmpty());
            }
            run("gamemode survival " + WHO);
            unhurt();
        });
        fight(400);
        then("at the player", () -> {
            int seen = 0, spent = 0;
            for (Mob m : named("four")) {
                AiBot b = AiBots.get(m);
                boolean shot = b != null && b.gunner.ammo.reserve() + b.gunner.loaded() < b.gunner.capacity() * 6;
                if (shot) spent++;
                note(kind(m) + ": spare " + (b == null ? "-" : b.gunner.ammo.reserve() + " in the gun " + b.gunner.loaded()) + ", " + m.getMainHandItem());
                seen++;
            }
            check("all four still there, their own minds silent, they shot: " + spent, seen == 4 && spent >= 2 && shotAt());
            run("gamemode creative " + WHO);
            check("/armsai release lets them go", run("armsai release @e[tag=four]") == 4);
            for (Mob m : named("four")) {
                List<String> is = goals(m);
                boolean same = is.equals(was.get(kind(m)));
                check(kind(m) + ": its own goals, legs, hands and things again, no mark", same && AiBots.get(m) == null && !AiPose.bot(m) && !tags(m).contains(AiAdapter.TAG));
                if (!same) {
                    note("was " + was.get(kind(m)));
                    note("is  " + is);
                }
            }
        });
        rest(100);
        then("on their own", () -> {
            check("they live on, nobody's AI takes them back", named("four").size() == 4 && bots().isEmpty());
            clear();
        });
        rest(20);
        then("what is not fit", () -> {
            for (String kind : List.of("enderman", "ghast", "wither_skeleton", "spider")) run("summon minecraft:" + kind + " 24 -40 24 {Tags:[\"unfit\"],NoAI:1b}");
            run("summon minecraft:zombie 24 -60 24 {Tags:[\"unfit\"],IsBaby:1b}");
        });
        rest(3);
        then("what is not fit", () -> {
            int n = named("unfit").size();
            check("an enderman, a ghast, a wither skeleton, a spider, a baby are refused: " + named("unfit").stream().map(AiPackCheck::kind).toList(), n == 5 && run("armsai take @e[tag=unfit] example:zombie_guard") == 0 && bots().isEmpty());
            clear();
        });
        rest(20);
    }

    private String kindOfFbi() {
        for (EntityType<?> t : net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE) {
            String id = EntityType.getKey(t).toString();
            if (id.startsWith("hbm:") && id.contains("fbi") && !id.contains("drone")) return id;
        }
        return KINDS[3];
    }

    private void sides() {
        then("the files of the sides", () -> {
            write(pack("stand/ntmarms/bot_faction/guards"), "{ \"name\": \"Guards\", \"relations\": { \"players\": \"ally\", \"example:undead\": \"hostile\" } }");
            write(pack("stand/ntmarms/bot_group/guards"), "{ \"faction\": \"stand:guards\", \"tier\": \"example:veteran\", \"members\": [ { \"entity\": \"minecraft:zombie\", \"count\": 2 } ] }");
            try {
                Path fbi = pack("example/ntmarms/bot_takeover/ntm_fbi_raid");
                write(fbi, Files.readString(fbi).replace("\"enabled\": false", "\"enabled\": true"));
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            write(pack("stand/ntmarms/bot_takeover/husks"), "{ \"mobs\": \"husk\", \"group\": \"one\", \"when\": { \"y\": { \"min\": -40 } } }");
            // the raids of the events and what follows, for later
            raid("on_advancement", ", \"on\": { \"event\": \"advancement\", \"advancement\": \"story/smelt_iron\" }");
            raid("on_kill", ", \"on\": { \"event\": \"kill\", \"entity\": \"cow\" }");
            raid("on_craft", ", \"on\": { \"event\": \"craft\", \"item\": \"clock\" }");
            raid("on_place", ", \"on\": { \"event\": \"place\", \"block\": \"diamond_block\" }");
            raid("on_wake", ", \"on\": \"wake\"");
            raid("on_death", ", \"on\": \"death\", \"when\": { \"tag\": \"mourned\" }");
            raid("on_nether", ", \"on\": { \"event\": \"enter_dimension\", \"dimension\": \"the_nether\" }");
            raid("on_biome", ", \"on\": { \"event\": \"enter_biome\", \"biome\": \"desert\" }");
            raid("on_won", ", \"on\": { \"event\": \"raid_won\", \"raid\": \"first\" }");
            raid("first", ", \"on\": \"command\", \"then\": { \"start\": [ { \"message\": { \"text\": \"They come\", \"color\": \"red\" } }, { \"add_tag\": \"raided\" } ],"
                    + " \"win\": [ { \"function\": \"stand:won\" }, { \"command\": \"scoreboard players add @s coins 5\" }, { \"loot\": \"minecraft:chests/simple_dungeon\" },"
                    + " { \"raid\": \"after\", \"after_seconds\": 2 } ], \"lose\": { \"command\": \"scoreboard players add lost coins 1\" } }");
            raid("after", ", \"on\": \"command\"");
            raid("asks", ", \"on\": \"command\", \"when\": { \"function\": \"stand:yes\", \"predicate\": \"stand:clear\" }");
            run("reload");
        });
        until("the sides' files are read", 5000, () -> AiPack.current().groups.containsKey("stand:guards"));
        chunksTick();
        then("two sides", () -> {
            check("all read with no new mistake", AiPack.current().problems.stream().allMatch(x -> x.toString().contains("broken")));
            clock(1, 14000);
            run("gamemode survival " + WHO);
            run("execute positioned 8 -60 30 run armsai spawn group stand:guards");
            run("execute positioned 8 -60 60 run armsai spawn group example:zombie_guard");
            List<AiBot> guards = bots().stream().filter(b -> "stand:guards".equals(b.side)).toList(), dead = bots().stream().filter(b -> "example:undead".equals(b.side)).toList();
            check("friends of the player's and foes of the undead, who are foes of both", guards.size() == 2 && dead.size() >= 4 && !AiTeams.enemy(guards.get(0).mob, player)
                    && AiTeams.enemy(guards.get(0).mob, dead.get(0).mob) && AiTeams.enemy(dead.get(0).mob, guards.get(0).mob) && AiTeams.enemy(dead.get(0).mob, player));
            before = bots().size();
            hits.clear();
            harm.clear();
            met = server.getTickCount();
            for (AiBot b : bots()) rounds.put(b.mob.getUUID(), rounds(b));
        });
        until("the two sides fight: somebody falls", 2400, () -> bots().size() < before || journal());
        theEnd();
    }

    /** the files of the sides, with a group of so many undead for each of the fights */
    private void sidesFiles(String only) {
        then("the files of the sides", () -> {
            write(pack("stand/ntmarms/bot_faction/guards"), "{ \"name\": \"Guards\", \"relations\": { \"players\": \"ally\", \"example:undead\": \"hostile\" } }");
            write(pack("stand/ntmarms/bot_group/guards"), "{ \"faction\": \"stand:guards\", \"tier\": \"example:veteran\", \"members\": [ { \"entity\": \"minecraft:zombie\", \"count\": 2 } ] }");
            for (String fight : only.split(",")) write(pack("stand/ntmarms/bot_group/undead" + count(fight)), "{ \"faction\": \"example:undead\", \"tier\": \"example:veteran\", \"members\": [ { \"entity\": \"minecraft:zombie\", \"count\": "
                    + count(fight) + " } ] }");
            run("reload");
        });
        until("the sides' files are read", 5000, () -> AiPack.current().groups.containsKey("stand:guards"));
        chunksTick();
    }

    private static int count(String fight) {
        return Integer.parseInt(fight.trim().replace("b", ""));
    }

    // ---- the chunks

    /** the chunks looked at round the player, each way: well within the server's simulation distance (8) */
    private static final int ROUND = 6;

    private boolean ticks(int cx, int cz) {
        return AiFacts.level(player).isPositionEntityTicking(new BlockPos(cx << 4, -60, cz << 4));
    }

    /** the chunks round the player that do not tick */
    private List<int[]> still() {
        List<int[]> out = new ArrayList<>();
        int px = player.getBlockX() >> 4, pz = player.getBlockZ() >> 4;
        for (int x = px - ROUND; x <= px + ROUND; x++) for (int z = pz - ROUND; z <= pz + ROUND; z++) if (!ticks(x, z)) out.add(new int[] {x, z});
        return out;
    }

    private void wait(String what, int ticks, BooleanSupplier till) {
        steps.add(new Step(what, () -> {
        }, ticks, till, false));
    }

    /**
     * On once the game ticks the chunks round the player. If it does not in a minute, that is said and the check is over: a
     * mob in a chunk that does not tick thinks nothing, and what is asked of it after would tell nothing of the AI
     */
    private void chunksTick() {
        wait("the chunks round the player", 1200, () -> still().isEmpty());
        then("the chunks round the player", () -> {
            if (still().isEmpty()) return;
            check("the game ticks the chunks round the player: " + still().size() + " it does not", false);
            chunks();
            finish();
        });
    }

    /** the chunks round the player as the game has them: how far each is, and what holds the first few of those that do not tick */
    private void chunks() {
        ServerLevel level = AiFacts.level(player);
        int px = player.getBlockX() >> 4, pz = player.getBlockZ() >> 4;
        note("the chunks round " + px + " " + pz + ", x across, z down: . none, f loaded, b its blocks tick, e its mobs tick; a capital: the level ticks it");
        for (int z = pz - 9; z <= pz + 9; z++) {
            StringBuilder line = new StringBuilder("  ");
            for (int x = px - 9; x <= px + 9; x++) {
                net.minecraft.world.level.chunk.LevelChunk c = level.getChunkSource().getChunkNow(x, z);
                char at = c == null ? '.' : switch (c.getFullStatus()) {
                    case INACCESSIBLE -> 'i';
                    case FULL -> 'f';
                    case BLOCK_TICKING -> 'b';
                    case ENTITY_TICKING -> 'e';
                };
                line.append(ticks(x, z) ? Character.toUpperCase(at) : at);
            }
            note(line.toString());
        }
        int told = 0;
        for (int[] c : still()) if (told++ < 6) note(chunk(level, c[0], c[1]));
        //? if >=26 {
        Object dispatcher = field(level.getChunkSource().chunkMap.getDistanceManager(), net.minecraft.server.level.DistanceManager.class, "ticketDispatcher");
        StringBuilder held = new StringBuilder();
        if (field(dispatcher, net.minecraft.server.level.ThrottlingChunkTaskDispatcher.class, "chunkPositionsInExecution") instanceof it.unimi.dsi.fastutil.longs.LongSet in)
            for (long k : in.toLongArray()) held.append(' ').append(net.minecraft.world.level.ChunkPos.unpack(k));
        note("the game's queue for a player's chunks, at most " + field(dispatcher, net.minecraft.server.level.ThrottlingChunkTaskDispatcher.class, "maxChunksInExecution") + " under way:" + held);
        //?}
    }

    private String chunk(ServerLevel level, int x, int z) {
        //? if >=26 {
        long at = net.minecraft.world.level.ChunkPos.pack(x, z);
        //?} else {
        /*long at = net.minecraft.world.level.ChunkPos.asLong(x, z);
        *///?}
        net.minecraft.server.level.ChunkMap map = level.getChunkSource().chunkMap;
        net.minecraft.server.level.ChunkHolder h = map.getVisibleChunkIfPresent(at);
        String tickets;
        try {
            //? if >=26 {
            tickets = String.valueOf(((net.minecraft.world.level.TicketStorage) field(level.getChunkSource(), net.minecraft.server.level.ServerChunkCache.class, "ticketStorage")).getTickets(at));
            //?} else {
            /*java.lang.reflect.Method m = net.minecraft.server.level.DistanceManager.class.getDeclaredMethod("getTicketDebugString", long.class);
            m.setAccessible(true);
            tickets = String.valueOf(m.invoke(map.getDistanceManager(), at));
            *///?}
        } catch (Exception e) {
            tickets = e.toString();
        }
        return "chunk " + x + " " + z + ": " + (h == null ? "no holder" : "level " + h.getTicketLevel() + ", full " + done(h.getFullChunkFuture()) + ", ticking " + done(h.getTickingChunkFuture()) + ", mobs ticking "
                + done(h.getEntityTickingChunkFuture())) + "; in simulation range " + map.getDistanceManager().inEntityTickingRange(at) + ", its mobs loaded " + level.areEntitiesLoaded(at) + "; tickets " + tickets;
    }

    private static String done(java.util.concurrent.CompletableFuture<? extends net.minecraft.server.level.ChunkResult<?>> f) {
        return !f.isDone() ? "waited for" : f.isCompletedExceptionally() ? "failed" : f.join().isSuccess() ? "yes" : "no";
    }

    private static @Nullable Object field(@Nullable Object of, Class<?> in, String name) {
        if (of == null) return null;
        try {
            java.lang.reflect.Field f = in.getDeclaredField(name);
            f.setAccessible(true);
            return f.get(of);
        } catch (Exception e) {
            return e.toString();
        }
    }

    private int stuck, looked;

    /** one look after a jump: how many chunks do not tick, and what holds them */
    private void look(String after) {
        int n = still().size();
        note(after + ": " + (n == 0 ? "all tick" : n + " chunks round the player do not tick"));
        if (n != 0) chunks();
    }

    private void jumps(int times, boolean off) {
        then("the player", () -> {
            if (off) try {
                java.lang.reflect.Method set = acup.ntmarms.compat.Feature.class.getDeclaredMethod("set", boolean.class);
                set.setAccessible(true);
                for (acup.ntmarms.compat.Feature f : acup.ntmarms.compat.Feature.values()) set.invoke(f, false);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
            note("the mob AI is " + (acup.ntmarms.compat.Feature.MOB_AI.on() ? "on" : "off") + ", its mobs in the world: " + bots().size());
            join();
            to(8, -60, 8);
        });
        chunksTick();
        for (int i = 0; i < times; i++) {
            int late = i % 4, k = i + 1;
            if (k % 6 == 0) {
                then("gone", () -> server.getPlayerList().remove(player));
                rest(100);
                then("and in again", () -> {
                    join();
                    to(8, -60, 8);
                });
            } else {
                then("far off", () -> to(600, -60, 600));
                wait("the chunks there tick", 1200, () -> ticks(38, 38));
                then("back", () -> to(8, -60, 8));
                wait("the chunks there are gone", 1200, () -> level().getChunkSource().getChunkNow(38, 38) == null);
                then("far off again", () -> to(600, -60, 600));
                wait("the first of the chunks there", 1200, () -> level().getChunkSource().getChunkNow(38, 38) != null);
                if (late > 0) fight(late);
                then("and at once back", () -> to(8, -60, 8));
            }
            fight(100);
            then("a look", () -> {
                look("jump " + k + (k % 6 == 0 ? ", out of the game and in again" : ", back " + late + " ticks after the first chunk"));
                if (still().isEmpty()) return;
                stuck++;
                if (looked++ >= 2) return;
                // what brings them back (ahead of the rest of the plan)
                List<Step> after = new ArrayList<>(steps);
                steps.clear();
                fight(600);
                then("later", () -> look("half a minute later"));
                then("away", () -> to(40, -60, 8));
                fight(100);
                then("away", () -> look("the player two chunks on"));
                then("back", () -> to(8, -60, 8));
                fight(100);
                then("back", () -> look("and back"));
                then("gone", () -> server.getPlayerList().remove(player));
                fight(100);
                then("in again", () -> {
                    join();
                    to(8, -60, 8);
                });
                fight(100);
                then("in again", () -> look("out of the game and in again"));
                steps.addAll(after);
            });
        }
        then("the jumps", () -> check("after each of " + times + " jumps the chunks round the player tick: after " + stuck + " they do not", stuck == 0));
    }

    private void sidesFight(String fight) {
        then("two sides", () -> {
            clock(1, 14000);
            run("gamemode survival " + WHO);
            run("execute positioned 8 -60 30 run armsai spawn group stand:guards");
            run("execute positioned 8 -60 60 run armsai spawn group stand:undead" + count(fight));
            before = bots().size();
            note("fight " + fight + ": " + before + " of them, the player at " + player.blockPosition().toShortString());
            if (fight.contains("b")) for (AiBot b : bots()) {
                // the guards stand north of the undead: each looks the other way
                float away = "stand:guards".equals(b.side) ? 180F : 0F;
                b.mob.setYRot(away);
                b.mob.setYHeadRot(away);
                b.mob.setYBodyRot(away);
            }
            hits.clear();
            harm.clear();
            met = server.getTickCount();
            for (AiBot b : bots()) rounds.put(b.mob.getUUID(), rounds(b));
        });
        until("the two sides fight (" + fight + "): somebody falls", 1200, () -> bots().size() < before || journal());
        theEnd();
    }

    private long ticksBefore;

    /** a line each for the fighters now and then: whether it thinks, whom it sees and knows of, its squad and its order; false */
    private boolean journal() {
        int t = server.getTickCount() - met;
        if (t % 100 != 0 && t != 1 && t != 20 && t != 50) return false;
        ServerLevel level = level();
        long now = level.getGameTime();
        note(String.format(Locale.ROOT, "-- %d ticks, game time %d, %d AI ticks since; the player at %s %s, thinking within %.0f; %s", t, now, AiBotsBase.botTicks - ticksBefore, player.blockPosition().toShortString(),
                player.gameMode.getGameModeForPlayer().getName(), AiBots.radius(), AiCommanderBase.info(AiCommander.STAFF)));
        ticksBefore = AiBotsBase.botTicks;
        List<AiSquads.Squad> squads = AiSquads.squads(level);
        for (AiBot b : bots()) {
            StringBuilder s = new StringBuilder();
            AiBot near = bots().stream().filter(o -> AiTeams.enemy(b.mob, o.mob)).min(java.util.Comparator.comparingDouble(o -> o.mob.distanceTo(b.mob))).orElse(null);
            double off = near == null ? Double.NaN : net.minecraft.util.Mth.wrapDegrees(Math.toDegrees(Math.atan2(near.mob.getZ() - b.mob.getZ(), near.mob.getX() - b.mob.getX())) - 90 - b.mob.getYHeadRot());
            s.append(String.format(Locale.ROOT, "#%d %s %s head %.0f body %.0f, the nearest foe %.0f bl, %.0f deg off", b.mob.getId(), b.side, b.mob.position(), b.mob.getYHeadRot(), b.mob.yBodyRot,
                    near == null ? -1 : near.mob.distanceTo(b.mob), off));
            s.append(b.active ? "; thinks" : "; ASLEEP").append(level.isPositionEntityTicking(b.mob.blockPosition()) ? "" : ", its chunk does not tick").append(", ").append(b.mob.tickCount).append(" ticks old, the player ")
                    .append(Math.round(b.mob.distanceTo(player))).append(" bl");
            s.append("; sees");
            for (AiBot o : bots()) if (AiTeams.enemy(b.mob, o.mob) && look(b, o.mob) >= 0) s.append(" #").append(o.mob.getId());
            if (AiTeams.enemy(b.mob, player) && look(b, player) >= 0) s.append(" the player");
            s.append("; knows of");
            for (TargetMemory.Contact c : b.memory.contacts()) s.append(" #").append(c.id).append(' ').append(c.state).append(' ').append(c.sightTicks).append('/').append(c.notice);
            AiSquads.Squad squad = AiSquads.of(b);
            s.append("; squad ").append(squad == null ? "none" : squads.indexOf(squad) + " of " + squad.bots.size() + ", at #" + squad.target);
            AiCommander.Order o = b.order;
            if (o == null) s.append("; no order");
            else s.append(String.format(Locale.ROOT, "; order %s at %.0f %.0f r %.0f, till %d, inside %d, fails %d, way %s, mode %s", o.job == null ? "-" : o.job.kind + (o.job.there ? " there" : ""), o.x, o.z, o.r, o.until - now, o.inside, o.fails,
                    o.route == null ? o.noRoute ? "given up" : "none" : o.at + "/" + o.route.size(), o.job == null ? "-" : o.job.move.mode));
            s.append(String.format(Locale.ROOT, "; legs %s%s%s", b.mover.goal() == Long.MIN_VALUE ? "still" : "to " + BlockPos.of(b.mover.goal()).toShortString(), b.mover.arrived() ? " there" : "", b.mover.failed() ? " failed" : ""));
            if (b.brain instanceof AiSoldier d) s.append("; ").append(AiThoughts.describe(d, b).replace('\n', '|'));
            note(s.toString());
        }
        return false;
    }

    private int look(AiBot b, net.minecraft.world.entity.LivingEntity at) {
        return SensesBase.look(AiBots.voxels(level()), acup.ntmarms.smoke.SmokeClouds.get(level()), AiLean.STAFF, b.body, acup.ntmarms.EntityBody.of(at), b.eyes(), true, false);
    }

    private void theEnd() {
        then("the end of it", () -> {
            for (AiBot b : bots()) {
                double foe = bots().stream().filter(o -> AiTeams.enemy(b.mob, o.mob)).mapToDouble(o -> o.mob.distanceTo(b.mob)).min().orElse(Double.NaN);
                UUID id = b.mob.getUUID();
                note(String.format(Locale.ROOT, "%s of %s at %s: %.1f of %.0f health, a foe %.0f blocks off, shot %d rounds of %d, was hit %d times and lost %.1f", kind(b.mob), b.side,
                        b.mob.blockPosition().toShortString(), b.mob.getHealth(), b.mob.getMaxHealth(), foe, rounds.getOrDefault(id, 0) - rounds(b), rounds.getOrDefault(id, 0),
                        hits.getOrDefault(id, 0), harm.getOrDefault(id, 0.0)));
            }
            note(String.format(Locale.ROOT, "in all, the fallen too: hit %d times, lost %.1f, the fight was %d ticks", hits.values().stream().mapToInt(i -> i).sum(),
                    harm.values().stream().mapToDouble(d -> d).sum(), server.getTickCount() - met));
            clear();
            clock(1, 6000);
        });
        rest(40);
    }

    // ---- each condition against the game

    private void conditions() {
        then("the player's things", () -> {
            run("gamemode survival " + WHO);
            for (String c : List.of("weather rain", "difficulty normal", "setblock 10 -60 10 minecraft:diamond_block", "setblock 11 -60 10 minecraft:diamond_block", "item replace entity " + WHO + " weapon.mainhand with minecraft:iron_sword",
                    "give " + WHO + " minecraft:bread 5", "experience set " + WHO + " 12 levels", "effect give " + WHO + " minecraft:speed 1000",
                    "team add red", "team join red " + WHO, "tag " + WHO + " add steel_age", "advancement grant " + WHO + " only minecraft:story/root", "recipe give " + WHO + " minecraft:clock",
                    "scoreboard players set " + WHO + " coins 7", "scoreboard players set asked coins 0", "spawnpoint " + WHO + " 60 -60 8", "summon minecraft:pig 9 -60 12 {Tags:[\"pig\"]}",
                    "damage @e[tag=pig,limit=1] 1000 minecraft:player_attack by " + WHO)) run(c);
            to(8, -60, 8);
            steel();
        });
        rest(100);
        then("each condition", () -> {
            // the condition, whether it is so
            Object[][] of = {{"\"dimension\": \"overworld\"", true}, {"\"dimension\": \"the_nether\"", false}, {"\"time\": \"day\"", true}, {"\"time\": \"night\"", false}, {"\"day\": { \"min\": 1 }", true},
                    {"\"day\": 0", false}, {"\"moon_phase\": { \"min\": 0, \"max\": 7 }", true}, {"\"raining\": true", true}, {"\"raining\": false", false}, {"\"thundering\": true", false},
                    {"\"difficulty\": \"normal\"", true}, {"\"difficulty\": \"hard\"", false}, {"\"players_online\": { \"min\": 1, \"max\": 1 }", true}, {"\"players_online\": { \"min\": 2 }", false},
                    {"\"y\": { \"max\": -50 }", true}, {"\"y\": { \"min\": 0 }", false}, {"\"light\": { \"min\": 8 }", true}, {"\"light\": { \"max\": 7 }", false}, {"\"can_see_sky\": true", true},
                    {"\"can_see_sky\": false", false}, {"\"biomes\": \"plains\"", true}, {"\"biomes\": \"#minecraft:is_nether\"", false}, {"\"structures\": \"#minecraft:village\"", false},
                    {"\"wears\": [\"hbm:steel_helmet\", \"hbm:steel_boots\"]", true}, {"\"wears\": \"iron_helmet\"", false}, {"\"holds\": \"iron_sword\"", true}, {"\"holds\": \"#minecraft:swords\"", true},
                    {"\"holds\": \"bow\"", false}, {"\"has\": { \"item\": \"bread\", \"count\": 5 }", true}, {"\"has\": { \"item\": \"bread\", \"count\": 6 }", false}, {"\"health\": { \"min\": 900 }", true},
                    {"\"health\": { \"max\": 20 }", false}, {"\"food\": { \"min\": 10 }", true}, {"\"food\": { \"max\": 5 }", false}, {"\"level\": 12", true}, {"\"level\": 13", false}, {"\"effects\": \"speed\"", true},
                    {"\"effects\": \"poison\"", false}, {"\"gamemode\": \"survival\"", true}, {"\"gamemode\": \"adventure\"", false}, {"\"team\": \"red\"", true}, {"\"team\": \"blue\"", false},
                    {"\"radiation\": { \"max\": 100 }", true}, {"\"radiation\": { \"min\": 200 }", false}, {"\"bed_distance\": { \"min\": 40, \"max\": 60 }", true}, {"\"bed_distance\": { \"max\": 40 }", false},
                    {"\"distance_to\": { \"x\": 8, \"z\": 20, \"blocks\": { \"max\": 13 } }", true}, {"\"distance_to\": { \"x\": 8, \"z\": 200, \"blocks\": { \"max\": 13 } }", false},
                    {"\"play_hours\": { \"max\": 5 }", true}, {"\"play_hours\": { \"min\": 5 }", false}, {"\"deaths\": { \"max\": 0 }", true}, {"\"deaths\": 1", false}, {"\"kills\": 1", true},
                    {"\"kills\": { \"pig\": 1 }", true}, {"\"kills\": { \"cow\": 1 }", false}, {"\"stats\": { \"minecraft.killed:minecraft.pig\": 1 }", true},
                    {"\"stats\": { \"minecraft.crafted:minecraft.clock\": 1 }", false}, {"\"advancements\": \"story/root\"", true}, {"\"advancements\": \"story/smelt_iron\"", false},
                    {"\"recipes\": \"clock\"", true}, {"\"recipes\": \"compass\"", false}, {"\"stage\": \"steel_age\"", true}, {"\"tag\": \"nobody\"", false}, {"\"scores\": { \"coins\": 7 }", true},
                    {"\"scores\": { \"coins\": 8 }", false}, {"\"raids_came\": { \"" + RAID + "\": 2 }", true}, {"\"raids_won\": { \"" + RAID + "\": 1 }", true}, {"\"raids_won\": 50", false},
                    {"\"raids_lost\": 1", true}, {"\"raids_lost\": 500", false}, {"\"days_since_raid\": { \"" + RAID + "\": { \"max\": 20 } }", true}, {"\"days_since_raid\": { \"" + RAID + "\": 50 }", false},
                    {"\"raid_active\": \"" + RAID + "\"", false}, {"\"blocks_near\": { \"block\": \"diamond_block\", \"radius\": 8, \"count\": 2 }", true},
                    {"\"blocks_near\": { \"block\": \"diamond_block\", \"radius\": 8, \"count\": 3 }", false}, {"\"blocks_near\": { \"block\": \"diamond_block\", \"radius\": 1 }", false},
                    {"\"chunk_radiation\": { \"max\": 100 }", true}, {"\"chunk_radiation\": { \"min\": 100 }", false}, {"\"pollution\": { \"soot\": { \"max\": 100 } }", true}, {"\"pollution\": { \"soot\": 100 }", false},
                    {"\"predicate\": \"stand:clear\"", false}, {"\"predicate\": \"stand:rain\"", true}, {"\"function\": \"stand:yes\"", true}, {"\"function\": \"stand:no\"", false}, {"\"function\": \"stand:none\"", false}};
            PackFiles f = new PackFiles();
            f.put(PackFiles.Kind.GROUP, "stand:g", "g", "{ \"members\": [ { \"entity\": \"minecraft:zombie\" } ] }");
            for (int i = 0; i < of.length; i++) f.put(PackFiles.Kind.RAID, "stand:c" + i, String.valueOf(of[i][0]), "{ \"groups\": [\"g\"], \"when\": { " + of[i][0] + " } }");
            BotPack p = BotPack.read(f, AiPack.KNOWN);
            for (PackProblem x : p.problems) note(x.toString());
            AiFacts facts = new AiFacts(player, book());
            int good = 0;
            for (int i = 0; i < of.length; i++) {
                BotRaid r = p.raids.get("stand:c" + i);
                List<When.Line> why = new ArrayList<>();
                boolean is = r != null && r.when().explain(facts, why);
                if (r != null && is == (Boolean) of[i][1] && r.when().test(facts) == is) good++;
                else check("the condition { " + of[i][0] + " } is " + of[i][1] + ": " + why, false);
            }
            check("the conditions against the game: " + good + " of " + of.length, good == of.length);
            check("a condition's function is run each time it is asked", run("scoreboard players get asked coins") >= 1);
            boolean quests = p.raids.isEmpty() || AiQuests.THERE;
            PackFiles q = new PackFiles();
            q.put(PackFiles.Kind.GROUP, "stand:g", "g", "{ \"members\": [ { \"entity\": \"minecraft:zombie\" } ] }");
            q.put(PackFiles.Kind.RAID, "stand:q", "q", "{ \"groups\": [\"g\"], \"when\": { \"quests\": \"0A1B2C3D4E5F6071\" } }");
            BotPack none = BotPack.read(q, AiPack.KNOWN);
            check("a quest asked for without FTB Quests is a mistake of the file's, no crash: " + none.problems, quests || none.raids.isEmpty() && none.problems.stream().anyMatch(PackProblem::error));
            run("weather clear");
        });
        rest(140);
        then("asked from within", () -> {
            run("item replace entity " + WHO + " armor.head with minecraft:air");
            run("function stand:nested");
            check("a condition's function and predicate asked by a check that a function runs: " + run("scoreboard players get nested coins"), run("scoreboard players get nested coins") == 1);
        });
    }

    // ---- events

    private void event(String raid, String what, Runnable does) {
        then(what, () -> {
            clear();
            before = came("stand:" + raid);
        });
        rest(RaidRunner.LOOK + 10);
        then(what, does);
        until("the raid that waits for it comes: " + what, 1400, () -> came("stand:" + raid) == before + 1);
    }

    private void eventsAndWhatFollows() {
        then("night", () -> clock(1, 14000));
        event("on_advancement", "an advancement", () -> {
            run("advancement grant " + WHO + " only minecraft:story/mine_stone");
            run("advancement grant " + WHO + " only minecraft:story/smelt_iron");
        });
        event("on_kill", "a cow killed", () -> {
            run("summon minecraft:cow 9 -60 12 {Tags:[\"cow\"]}");
            run("damage @e[tag=cow,limit=1] 1000 minecraft:player_attack by " + WHO);
        });
        event("on_craft", "a clock made", () -> net.neoforged.neoforge.event.EventHooks.firePlayerCraftingEvent(player, new ItemStack(net.minecraft.world.item.Items.CLOCK),
                new net.minecraft.world.SimpleContainer(9)));
        event("on_place", "a block of diamond placed", () -> {
            BlockPos at = new BlockPos(9, -60, 9);
            var snapshot = net.neoforged.neoforge.common.util.BlockSnapshot.create(level().dimension(), level(), at);
            level().setBlockAndUpdate(at, net.minecraft.world.level.block.Blocks.DIAMOND_BLOCK.defaultBlockState());
            net.neoforged.neoforge.event.EventHooks.onBlockPlace(player, snapshot, net.minecraft.core.Direction.UP);
        });
        event("on_wake", "the player woke up", () -> NeoForge.EVENT_BUS.post(new PlayerWakeUpEvent(player, false, true)));
        event("on_biome", "into a desert", () -> {
            run("fillbiome 0 -64 0 15 -50 15 minecraft:desert");
            note("biome " + new AiFacts(player, book()).now("biomes"));
        });
        event("on_nether", "into the Nether", () -> {
            run("execute in minecraft:the_nether run tp " + WHO + " 0 100 0");
            settled();
        });
        then("home", () -> {
            clear();
            run("execute in minecraft:overworld run tp " + WHO + " 8 -60 8 0 0");
            settled();
        });
        rest(60);
        then("a chain", () -> {
            clear();
            check("a raid that comes by command alone", run("armsai raid start stand:first " + WHO) == 1);
            check("what follows its start: the player's tag", tags(player).contains("raided"));
            before = things();
            run("kill @e[tag=" + AiAdapter.TAG + "]");
        });
        until("beaten, the next of the chain comes in a while", 1400, () -> came("stand:after") == 1);
        until("and the one that waits for the victory", 1400, () -> came("stand:on_won") == 1);
        then("the spoils", () -> {
            check("what follows a victory: the function, the command of the player's (" + run("scoreboard players get " + WHO + " coins") + "), the loot (" + (things() - before) + ")",
                    run("scoreboard players get won coins") == 1 && run("scoreboard players get " + WHO + " coins") == 12 && things() > before);
            clear();
        });
        rest(40);
        then("death", () -> {
            before = came("stand:on_death");
            run("tag " + WHO + " add mourned");
            heal = false;
            run("kill " + WHO);
            check("the player is dead", !player.isAlive());
        });
        rest(40);
        then("alive again", () -> {
            player = server.getPlayerList().respawn(player, false, Entity.RemovalReason.KILLED);
            player.connection.player = player;
            player.setHealth(player.getMaxHealth());
            heal = true;
            to(8, -60, 8);
        });
        until("a raid the death sent for comes as the player is back", 1400, () -> came("stand:on_death") == before + 1);
        then("cleared", this::clear);
        rest(40);
    }

    private int things() {
        int n = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) n += player.getInventory().getItem(i).getCount();
        return n;
    }

    private void commands() {
        then("the commands", () -> {
            run("gamemode survival " + WHO);
            run("function stand:call");
            check("a data pack's function starts the raid and gets the number of its mobs: " + run("scoreboard players get bots coins"), run("scoreboard players get bots coins") == 4);
            clear();
            // (26.2's rule; before it the server's own property)
            run("gamerule minecraft:command_blocks_work true");
            run("setblock 4 -60 4 minecraft:command_block{Command:\"armsai raid start " + RAID + " " + WHO + " at 40 -60 40\",auto:1b}");
            run("setblock 4 -60 5 minecraft:redstone_block");
        });
        rest(10);
        then("a command block", () -> {
            check("a command block starts it at a place of its own", !book().active().isEmpty() && of(on().number).stream().allMatch(b -> b.mob.distanceToSqr(new Vec3(40, -60, 40)) < 400));
            check("/armsai raid list counts those on, /armsai pack list the records", run("armsai raid list") == book().active().size() && run("armsai pack list") == AiPack.current().raids.size() + AiPack.current().groups.size()
                    + AiPack.current().tiers.size() + AiPack.current().factions.size() + AiPack.current().takeovers.size());
            check("it does not come where no chunk ticks", run("armsai raid start " + RAID + " " + WHO + " at 600 -60 600") == 0 && bots().stream().noneMatch(b -> b.mob.getX() > 300));
            check("an unknown raid is an error, no crash", run("armsai raid start example:nothing " + WHO) == 0);
        });
    }

    private void saved() {
        then("the world's file", () -> {
            run("save-all flush");
            RaidBook read = RaidBook.read(book().write());
            check("the book reads itself back: those on, " + came(RAID) + " came", read.active().size() == book().active().size() && !read.active().isEmpty() && read.count(RaidBook.What.CAME, RAID, null) == came(RAID));
            boolean found = false;
            try (Stream<Path> files = Files.walk(server.getWorldPath(LevelResource.ROOT))) {
                for (Path p : files.filter(x -> x.getFileName().toString().endsWith("raids.dat") && x.toString().contains("ntmarms")).toList()) {
                    try (var in = new java.util.zip.GZIPInputStream(Files.newInputStream(p))) {
                        String text = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                        found |= text.contains(RAID) && text.contains(player.getStringUUID());
                        note("saved in " + server.getWorldPath(LevelResource.ROOT).relativize(p));
                    }
                }
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            check("the cooldowns and the raid that is on are in the world's data on the disk", found);
        });
    }
}
