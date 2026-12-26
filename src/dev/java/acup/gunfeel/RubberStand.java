package acup.gunfeel;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.function.IntConsumer;

import com.hbm.entity.projectile.BulletBaseMK4Entity;
import com.hbm.handler.KeybindType;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.items.weapon.sedna.factory.XFactory50;
import com.mojang.blaze3d.platform.NativeImage;

import acup.gunfeel.ammo.RubberRule;
import acup.gunfeel.ammo.RubberServer;
import acup.gunfeel.ammo.RubberSlug;
import acup.gunfeel.ammo.client.RubberClient;
import acup.gunfeel.guard.GuardSettings;
import acup.gunfeel.tacz.CrawlKey;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * The rubber slug in the game itself (-PrubberStand=<folder>: runBlastStand, on 1.21.1 runCheckClient): the player of a
 * real client is pushed, thrown down by a leg and got up, its box and pose the same for its client, for the server and
 * for another player's; no key gets it up sooner; it stands after death, a boat, water and another dimension; a reload
 * broken off at any time loses and makes no round; a zombie runs for half a minute, then may notice the player anew.
 * Pictures of the falls and of the flight go into the folder.
 */
final class RubberStand {
    static final String DIR = System.getProperty("ntmgunfeel.rubberStand", "");
    static final boolean ON = !DIR.isEmpty();
    static final long TIMEOUT = 900_000_000_000L;

    private static final int Y = 100, FAR = 90;
    /** where the player stands to be hit, and the pool */
    private static final double X = 0.5, Z = 20.5, POOL = 12.5;

    /** another player, whom a hit moves as its own client would */
    private static final class Other extends RubberCheck.Dummy {
        Other(ServerLevel level, String name) {
            super(level, name);
            entityData.set(DATA_PLAYER_MODE_CUSTOMISATION, (byte) 0x7F);
        }

        @Override
        public void tick() {
            super.tick();
            Vec3 v = getDeltaMovement();
            move(MoverType.SELF, v);
            double keep = onGround() ? 0.546 : 0.91;
            setDeltaMovement(v.x * keep, onGround() ? -0.0784 : (v.y - 0.08) * 0.98, v.z * keep);
        }
    }

    /** whom the server watches at the end of each of its ticks, and how it was: no frame of the client's in between */
    private static volatile Player watched;
    private static final StringBuffer WATCH = new StringBuffer();

    private static void watch(Player p) {
        watched = null;
        server(x -> {
            WATCH.setLength(0);
            watched = p;
            return null;
        });
    }

    private static String watched() {
        return server(p -> {
            watched = null;
            return WATCH.toString();
        });
    }

    private record Step(Runnable run, int ticks, IntConsumer each) {
    }

    private static final ArrayDeque<Step> STEPS = new ArrayDeque<>();
    private static Step now;
    private static int since, pending, served;
    private static Other shooter, other;
    private static Mob zombie;
    private static String shot;
    private static volatile Throwable broken;
    private static boolean done;

    private RubberStand() {
    }

    static void start() throws Exception {
        Files.createDirectories(Path.of(DIR));
        Minecraft mc = Minecraft.getInstance();
        mc.options.pauseOnLostFocus = false;
        mc.options.gamma().set(1.0);
        //? if >=26 {
        if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle();
        //?} else {
        /*mc.options.hideGui = true;
        *///?}
        server(p -> {
            build(p.level() instanceof ServerLevel l ? l : null, p);
            return null;
        });
        plan();
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.tick.ServerTickEvent.Post.class, e -> {
            Player p = watched;
            if (p != null) WATCH.append(pose(p));
        });
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> {
            if (done || broken != null || Minecraft.getInstance().player == null) return;
            try {
                tick();
            } catch (Throwable x) {
                broken = x;
            }
        });
    }

    /** each frame: the picture asked for, then the end */
    static void frame() {
        if (shot != null) {
            String name = shot;
            shot = null;
            Minecraft mc = Minecraft.getInstance();
            Path file = Path.of(DIR, name + ".png");
            pending++;
            //? if >=26 {
            net.minecraft.client.Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> write(image, file));
            //?} else {
            /*write(net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget()), file);
            *///?}
        }
        if (broken != null) {
            GunFeel.LOGGER.error("[rubber] the stand broke", broken);
            ClientSmoke.check(false, "резина: " + broken);
            ClientSmoke.finish();
        } else if (done && pending == 0) ClientSmoke.finish();
    }

    private static void write(NativeImage image, Path file) {
        try (image) {
            image.writeToFile(file);
        } catch (Exception e) {
            ClientSmoke.check(false, "резина: кадр " + file + ": " + e);
        }
        pending--;
    }

    private static void tick() {
        // the steps go by the server's ticks: a client catching up after a long frame ticks many times to its one, and
        // one behind once to its many, which are then made up for (but not a whole loading of a world)
        int ticked = Minecraft.getInstance().getSingleplayerServer().getTickCount();
        int passed = Math.min(ticked - served, 10);
        served = ticked;
        for (int i = 0; i < passed && !done; i++) one();
    }

    private static void one() {
        if (now == null) {
            now = STEPS.poll();
            if (now == null) {
                done = true;
                return;
            }
            since = 0;
            now.run.run();
            return;
        }
        now.each.accept(++since);
        if (since >= now.ticks) now = null;
    }

    private static void then(Runnable run, int ticks, IntConsumer each) {
        STEPS.add(new Step(run, ticks, each));
    }

    private static void rest(int ticks) {
        then(() -> { }, ticks, t -> { });
    }

    private static void check(boolean ok, String what) {
        ClientSmoke.check(ok, "резина: " + what);
    }

    private static String f(double v) {
        return String.format(Locale.ROOT, "%.2f", v);
    }

    // ------------------------------------------------------------------ the server's side, waited for

    private static ServerPlayer player() {
        return Minecraft.getInstance().getSingleplayerServer().getPlayerList().getPlayers().stream().filter(p -> !(p instanceof Other)).findFirst().orElseThrow();
    }

    private static <T> T server(Function<ServerPlayer, T> what) {
        return Minecraft.getInstance().getSingleplayerServer().submit(() -> what.apply(player())).join();
    }

    private static void command(String line) {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.submit(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), line)).join();
    }

    private static void fill(ServerLevel level, int x0, int y0, int z0, int x1, int y1, int z1, Block b) {
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) for (int y = y0; y <= y1; y++) level.setBlock(new BlockPos(x, Y + y, z), b.defaultBlockState(), 2);
    }

    private static void build(ServerLevel level, ServerPlayer p) {
        fill(level, -18, 0, 0, 18, 6, FAR, Blocks.AIR);
        fill(level, -18, -1, 0, 18, -1, FAR, Blocks.SMOOTH_STONE);
        for (int z = 0; z <= FAR; z += 5) fill(level, -18, -1, z, 18, -1, z, Blocks.COBBLESTONE);
        fill(level, -18, 0, 0, -18, 3, FAR, Blocks.STONE);
        fill(level, 18, 0, 0, 18, 3, FAR, Blocks.STONE);
        fill(level, -18, 0, 0, 18, 3, 0, Blocks.STONE);
        fill(level, -18, 0, FAR, 18, 3, FAR, Blocks.STONE);
        // the pool: two deep, a wall about it
        fill(level, 11, 0, 11, 13, 1, 13, Blocks.GLASS);
        fill(level, 12, 0, 12, 12, 1, 12, Blocks.WATER);
        level.getEntitiesOfClass(LivingEntity.class, new AABB(-30, Y - 10, -10, 30, Y + 20, FAR + 10), e -> e != p).forEach(LivingEntity::discard);
        GuardSettings.fix(GuardSettings.DEFAULTS);
        p.setGameMode(GameType.SURVIVAL);
        strong(p);
        put(p, X, Z, 0F);
        shooter = join(level, p, "rubberShooter", X, Z + 6, 180F);
        other = join(level, p, "rubberOther", X, 60.5, 0F);
    }

    private static void strong(LivingEntity e) {
        e.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        e.setHealth(1000);
    }

    private static Other join(ServerLevel level, ServerPlayer p, String name, double x, double z, float yaw) {
        Other o = new Other(level, name);
        o.setGameMode(GameType.SURVIVAL);
        strong(o);
        put(o, x, z, yaw);
        // the client makes no player it has no word of
        p.connection.send(ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(o)));
        level.addNewPlayer(o);
        //? if >=26 {
        o.connection.markClientLoaded();
        //?}
        return o;
    }

    private static void put(LivingEntity e, double x, double z, float yaw) {
        if (e instanceof ServerPlayer p && !(p instanceof Other)) {
            ServerLevel level = p.level() instanceof ServerLevel l ? l : null;
            //? if >=26 {
            p.teleportTo(level, x, Y, z, java.util.Set.of(), yaw, 0F, false);
            //?} else {
            /*p.teleportTo(level, x, Y, z, yaw, 0F);
            *///?}
        } else {
            //? if >=26 {
            e.snapTo(x, Y, z, yaw, 0F);
            //?} else {
            /*e.moveTo(x, Y, z, yaw, 0F);
            *///?}
        }
        e.setYBodyRot(yaw);
        e.setYHeadRot(yaw);
        e.setDeltaMovement(Vec3.ZERO);
        e.setOnGround(true);
    }

    private static Entity make(ServerLevel level, String id, double x, double z) {
        Identifier of = Identifier.parse(id);
        //? if >=26 {
        Entity e = BuiltInRegistries.ENTITY_TYPE.getValue(of).create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
        e.snapTo(x, Y, z, 0F, 0F);
        //?} else {
        /*Entity e = BuiltInRegistries.ENTITY_TYPE.get(of).create(level);
        e.moveTo(x, Y, z, 0F, 0F);
        *///?}
        level.addFreshEntity(e);
        return e;
    }

    /** a round from {@code by}'s eyes at {@code height} of the target over its feet */
    private static void shoot(LivingEntity by, BulletConfig round, LivingEntity at, double height) {
        Vec3 eye = by.getEyePosition(), d = at.position().add(at instanceof ServerPlayer && height < 0.5 ? 0.12 : 0, height, 0).subtract(eye).normalize();
        by.level().addFreshEntity(new BulletBaseMK4Entity(by.level(), by, round, 10F, 0F, eye.x, eye.y, eye.z, d.x, d.y, d.z));
    }

    /** the slug at the player from {@code away} blocks before it, where it stands */
    private static void slug(double away, double height) {
        server(p -> {
            put(shooter, p.getX(), p.getZ() + away, 180F);
            shoot(shooter, RubberSlug.config(), p, height);
            return null;
        });
    }

    /** as if never hit, and where the test begins; the server's word of it is waited for by a rest after it */
    private static void anew(float yaw) {
        server(p -> {
            RubberServer.clear();
            put(p, X, Z, yaw);
            p.setHealth(p.getMaxHealth());
            return null;
        });
    }

    // ------------------------------------------------------------------ what is seen

    private static LocalPlayer me() {
        return Minecraft.getInstance().player;
    }

    /** l lying in its box, . standing in its box, c crouched in its box (the keys pressed as it gets up), ? anything else */
    private static char pose(Player p) {
        if (p == null) return '?';
        double h = p.getBoundingBox().getYsize();
        return Prone.lying(p) && Math.abs(h - 0.6) < 1e-3 ? 'l' : !Prone.lying(p) && Math.abs(h - 1.8) < 1e-3 ? '.'
                : !Prone.lying(p) && Math.abs(h - 1.5) < 1e-3 ? 'c' : '?';
    }

    private static int count(CharSequence s, char c) {
        return (int) s.chars().filter(x -> x == c).count();
    }

    private static String ends(CharSequence s) {
        return s.length() == 0 ? "" : s.charAt(s.length() - 1) + "";
    }

    /** it lay about a second, once, and stands */
    private static boolean fell(CharSequence s) {
        int l = count(s, 'l');
        return Math.abs(l - RubberRule.DOWN_TICKS) <= 4 && count(s, '?') == 0 && ("." + s).split("\\.l", -1).length == 2 && ends(s).equals(".");
    }

    /** up, and nothing holds it down, for the client and the server */
    private static void stands(String after) {
        String s = server(p -> pose(p) + " " + Prone.serverLying(p) + " " + p.getForcedPose());
        String c = pose(me()) + " " + (ProneClient.down() || ProneClient.localLying()) + " " + me().getForcedPose();
        check(s.equals(". false null") && c.equals(s), after + " игрок стоит: сервер «" + s + "», клиент «" + c + "»");
    }

    // ------------------------------------------------------------------ the steps

    private static void plan() {
        rest(60);
        then(() -> {
            command("difficulty normal");
            command("time set 6000");
            //? if >=26 {
            command("gamerule spawn_mobs false");
            //?} else {
            /*command("gamerule doMobSpawning false");
            *///?}
            command("kill @e[type=!player]");
        }, 40, t -> { });
        push(5, 3.5, 6.5);
        push(25, 1.6, 3.4);
        ownFall();
        othersFall();
        exits();
        reloads();
        flight();
    }

    private static void push(double away, double least, double most) {
        double[] from = new double[1];
        StringBuilder stood = new StringBuilder();
        then(() -> anew(0F), 20, t -> { });
        then(() -> {
            from[0] = server(ServerPlayer::getZ);
            slug(away, 1.1);
        }, 40, t -> {
            stood.append(pose(me()));
            if (t < 40) return;
            double d = from[0] - server(ServerPlayer::getZ);
            check(d >= least && d <= most, "с " + f(away) + " блоков игрока отбросило на " + f(d) + " (" + f(least) + "–" + f(most) + ")");
            check(count(stood, 'l') == 0, "попадание в тело не роняет");
        });
    }

    private static void ownFall() {
        for (CameraType view : new CameraType[] {CameraType.THIRD_PERSON_BACK, CameraType.FIRST_PERSON}) {
            boolean keys = view == CameraType.FIRST_PERSON;
            String name = keys ? "eyes" : "own";
            StringBuilder mine = new StringBuilder();
            Minecraft mc = Minecraft.getInstance();
            then(() -> {
                mc.options.setCameraType(view);
                anew(0F);
            }, 20, t -> {
                if (t == 18) shot = name + "-00";
            });
            then(() -> {
                watch(server(p -> p));
                slug(6, 0.3);
            }, 50, t -> {
                mine.append(pose(me()));
                if (t == 4 || t == 10 || t == 18 || t == 26 || t == 34) shot = String.format(Locale.ROOT, "%s-%02d", name, t);
                if (keys) {
                    // jump, forward and the prone key while it lies, and the crouch, which the confusion makes a jump
                    boolean held = ProneClient.down();
                    mc.options.keyJump.setDown(held && t % 4 < 2);
                    mc.options.keyShift.setDown(held && t % 4 >= 2);
                    mc.options.keyUp.setDown(held);
                    if (held && t % 3 == 0) KeyMapping.click(CrawlKey.CRAWL_KEY.getKey());
                }
                if (t < 50) return;
                String servers = watched();
                check(fell(mine), (keys ? "прыжок, присед и X не поднимают раньше" : "попадание в ногу роняет на секунду") + ", у клиента: " + mine);
                check(fell(servers) && Math.abs(count(mine, 'l') - count(servers, 'l')) <= 2, "и на сервере: " + servers);
            });
            then(() -> stands("после падения"), 40, t -> { });
        }
        then(() -> {
            check(!RubberClient.confused(), "запутанность прошла");
            Minecraft.getInstance().options.setCameraType(CameraType.FIRST_PERSON);
        }, 40, t -> { });
    }

    // another player falls in this one's sight, side on; this one's bullets meet it as it lies, and pass over it
    private static void othersFall() {
        StringBuilder seen = new StringBuilder();
        long[] refused = new long[1];
        float[] had = new float[2];
        then(() -> {
            anew(0F);
            server(p -> {
                put(other, X + 2, Z + 6, -90F);
                put(shooter, X + 8, Z + 6, 90F);
                return null;
            });
        }, 30, t -> {
            if (t == 28) shot = "other-00";
        });
        then(() -> {
            refused[0] = ClientHitsBase.refused;
            watch(other);
            server(p -> {
                shoot(shooter, RubberSlug.config(), other, 0.3);
                return null;
            });
        }, 50, t -> {
            seen.append(Minecraft.getInstance().level.getEntity(other.getId()) instanceof Player o ? pose(o) : '?');
            if (t == 4 || t == 10 || t == 18 || t == 26 || t == 34) shot = String.format(Locale.ROOT, "other-%02d", t);
            if (t == 11) server(p -> {
                had[0] = other.getHealth();
                shoot(p, XFactory50.bmg50_fmj, other, 1.4);
                return null;
            });
            // (its slide from the push is over)
            if (t == 17) server(p -> {
                had[1] = other.getHealth();
                // at several heights: one alone may go by under a chest held up on its arms
                for (double h : new double[] {0.15, 0.27, 0.39, 0.51}) shoot(p, XFactory50.bmg50_fmj, other, h);
                return null;
            });
            if (t == 15) check(had[0] == server(p -> other.getHealth()), "пуля на высоте груди проходит над лежащим");
            if (t < 50) return;
            check(server(p -> other.getHealth()) < had[1], "пуля в лежащего попадает");
            check(ClientHitsBase.refused == refused[0], "отказов защиты " + (ClientHitsBase.refused - refused[0]));
            check(fell(seen), "сосед видит падение и подъём: " + seen);
            String servers = watched();
            check(fell(servers), "у соседа на сервере: " + servers);
        });
    }

    private static void exits() {
        exit("после лодки", t -> {
            //? if >=26 {
            String boat = "minecraft:oak_boat";
            //?} else {
            /*String boat = "minecraft:boat";
            *///?}
            if (t == 1) server(p -> p.startRiding(make((ServerLevel) p.level(), boat, p.getX(), p.getZ())));
            if (t == 6) {
                String held = server(p -> p.isPassenger() + " " + Prone.serverLying(p) + " " + p.getForcedPose()) + ", клиент " + ProneClient.down();
                check(held.equals("true false null, клиент false"), "в лодке не лежит: " + held);
            }
            if (t == 12) server(p -> {
                Entity boatIn = p.getVehicle();
                p.stopRiding();
                if (boatIn != null) boatIn.discard();
                return null;
            });
        }, 30);
        exit("в воде", t -> {
            if (t == 1) server(p -> {
                put(p, POOL, POOL, 0F);
                return null;
            });
        }, 8);
        exit("после смерти", t -> {
            if (t == 1) command("kill " + me().getScoreboardName());
            if (t == 8) me().respawn();
            if (t == 20) server(p -> {
                p.setGameMode(GameType.SURVIVAL);
                strong(p);
                put(p, X, Z, 0F);
                return null;
            });
        }, 50);
        exit("в другом мире", t -> {
            if (t == 1) command("execute in minecraft:the_end run tp " + me().getScoreboardName() + " 200 300 200");
        }, 40);
        then(() -> command("execute in minecraft:overworld run tp " + me().getScoreboardName() + " " + X + " " + Y + " " + Z), 80, t -> { });
        then(() -> stands("вернувшись"), 2, t -> { });
    }

    /** thrown down, then {@code each} with the ticks since it lies; and it stands at the end, in the time a fall has or after it */
    private static void exit(String after, IntConsumer each, int ticks) {
        int[] lay = {-1};
        then(() -> anew(0F), 25, t -> { });
        then(() -> slug(6, 0.3), ticks + 6, t -> {
            if (lay[0] < 0 && ProneClient.down() && server(Prone::serverLying)) lay[0] = t;
            if (lay[0] >= 0 && t > lay[0] && t - lay[0] <= ticks) each.accept(t - lay[0]);
            if (t < ticks + 6) return;
            check(lay[0] >= 0, after + ": сначала упал");
            stands(after);
        });
    }

    private static int rounds(ServerPlayer p) {
        ItemStack gun = p.getMainHandItem();
        int n = NtmApi.receivers(((GunBaseNTItem) gun.getItem()).getConfig(gun, 0), gun)[0].getMagazine(gun).getAmount(gun, p.getInventory());
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s.is(RubberSlug.ITEM.get())) n += s.getCount();
        }
        return n;
    }

    private static void reloads() {
        List<String> told = new ArrayList<>();
        boolean[] good = {true};
        then(() -> {
            anew(0F);
            server(p -> {
                Identifier id = Identifier.fromNamespaceAndPath("hbm", "gun_spas12");
                //? if >=26 {
                ItemStack gun = new ItemStack(BuiltInRegistries.ITEM.getValue(id));
                //?} else {
                /*ItemStack gun = new ItemStack(BuiltInRegistries.ITEM.get(id));
                *///?}
                var mag = NtmApi.receivers(((GunBaseNTItem) gun.getItem()).getConfig(gun, 0), gun)[0].getMagazine(gun);
                mag.setAmount(gun, 0);
                p.getInventory().clearContent();
                p.setItemInHand(InteractionHand.MAIN_HAND, gun);
                p.getInventory().add(new ItemStack(RubberSlug.ITEM.get(), 32));
                return null;
            });
        }, 60, t -> { });
        for (int wait : new int[] {3, 12, 21, 30, 39, 48, 57}) {
            String[] state = new String[2];
            then(() -> server(p -> {
                RubberServer.clear();
                p.setHealth(p.getMaxHealth());
                put(p, X, Z, 0F);
                // empty again: a full one takes no reload
                ItemStack gun = p.getMainHandItem();
                NtmApi.receivers(((GunBaseNTItem) gun.getItem()).getConfig(gun, 0), gun)[0].getMagazine(gun).setAmount(gun, 0);
                for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (p.getInventory().getItem(i).is(RubberSlug.ITEM.get())) p.getInventory().setItem(i, ItemStack.EMPTY);
                p.getInventory().add(new ItemStack(RubberSlug.ITEM.get(), 32));
                StandNtm.key(p, p.getMainHandItem(), KeybindType.RELOAD, true);
                StandNtm.key(p, p.getMainHandItem(), KeybindType.RELOAD, false);
                return null;
            }), wait + 70, t -> {
                if (t == wait) {
                    state[0] = server(p -> GunBaseNTItem.getState(p.getMainHandItem(), 0).toString());
                    slug(5, 1.1);
                }
                if (t == wait + 4) state[1] = server(p -> GunBaseNTItem.getState(p.getMainHandItem(), 0).toString());
                if (t < wait + 70) return;
                int n = server(RubberStand::rounds);
                good[0] &= n == 32 && state[0].equals("RELOADING") && !state[1].equals("RELOADING");
                told.add(wait + ": " + state[0] + " -> " + state[1] + ", " + n);
            });
        }
        then(() -> {
            check(good[0], "перезарядка прервана на разных тактах, патронов всего 32: " + told);
            server(p -> {
                RubberServer.clear();
                StandNtm.key(p, p.getMainHandItem(), KeybindType.RELOAD, true);
                StandNtm.key(p, p.getMainHandItem(), KeybindType.RELOAD, false);
                return null;
            });
        }, 260, t -> {
            if (t < 260) return;
            String s = server(p -> {
                ItemStack gun = p.getMainHandItem();
                int in = NtmApi.receivers(((GunBaseNTItem) gun.getItem()).getConfig(gun, 0), gun)[0].getMagazine(gun).getAmount(gun, p.getInventory());
                return (in > 0) + " " + rounds(p) + " (в магазине " + in + ")";
            });
            check(s.startsWith("true 32 "), "следующая перезарядка идёт до конца: " + s);
        });
    }

    private static void flight() {
        // the world's time it was first and last seen afraid, and the ticks it had a target meanwhile
        long[] seen = {-1, 0, 0};
        then(() -> {
            anew(0F);
            server(p -> {
                put(shooter, X - 15, 5.5, 0F);
                put(other, X + 15, 5.5, 0F);
                // no one but the player for it to go after
                shooter.setGameMode(GameType.CREATIVE);
                other.setGameMode(GameType.CREATIVE);
                zombie = (Mob) make((ServerLevel) p.level(), "minecraft:zombie", X, Z + 6);
                strong(zombie);
                // no sun on it
                zombie.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(net.minecraft.world.item.Items.IRON_HELMET));
                zombie.setPersistenceRequired();
                zombie.setTarget(p);
                return null;
            });
        }, 25, t -> {
            if (t == 24) shot = "zombie-000";
        });
        then(() -> server(p -> {
            shoot(p, RubberSlug.config(), zombie, 1.0);
            return null;
        }), RubberRule.FEAR_TICKS + 20, t -> {
            double[] is = server(p -> new double[] {RubberServer.afraid(zombie) ? 1 : 0, zombie.getTarget() == null ? 0 : 1, zombie.distanceTo(p), p.level().getGameTime()});
            if (is[0] > 0) {
                if (seen[0] < 0) seen[0] = (long) is[3];
                seen[1] = (long) is[3];
                seen[2] += (long) is[1];
            }
            // eyes on it
            LocalPlayer me = me();
            Entity z = Minecraft.getInstance().level.getEntity(zombie.getId());
            if (z != null) {
                Vec3 d = z.getEyePosition().subtract(me.getEyePosition());
                me.setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
                me.setXRot((float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())));
            }
            for (int at : new int[] {10, 40, 100, 200}) if (t == at) {
                shot = String.format(Locale.ROOT, "zombie-%03d", t);
                if (t == 100) check(is[2] > 12, "за 5 с зомби ушёл на " + f(is[2]) + " блоков");
            }
            if (t < RubberRule.FEAR_TICKS + 20) return;
            long feared = seen[1] - seen[0] + 1;
            check(Math.abs(feared - RubberRule.FEAR_TICKS) <= 6 && seen[2] == 0, "зомби боялся " + feared + " тактов, с целью из них " + seen[2]);
            check(server(p -> zombie.getLastHurtByMob() == null), "и забыл, кто стрелял");
        });
        then(() -> server(p -> {
            // before it, wherever it has got to
            Vec3 a = zombie.position();
            put(p, a.x, a.z - 8, 0F);
            return null;
        }), 160, t -> {
            if (t == 60) shot = "zombie-660";
            if (t == 160) check(server(p -> zombie.getTarget() == p), "увидев игрока снова, зомби опять идёт на него");
        });
    }
}
