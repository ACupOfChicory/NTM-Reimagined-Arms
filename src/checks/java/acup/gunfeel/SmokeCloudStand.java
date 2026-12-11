package acup.gunfeel;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import acup.gunfeel.smoke.SmokeClouds;
import acup.gunfeel.smoke.SmokeKind;
import acup.gunfeel.smoke.SmokeNet;
import acup.gunfeel.smoke.SmokeSight;
import acup.gunfeel.smoke.client.SmokeClient;
import acup.gunfeel.smoke.client.SmokeFog;
import acup.gunfeel.smoke.client.SmokeStats;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

// runCheckClient -PsmokeStand=<dir>: smoke clouds (acup.gunfeel.smoke) measured in a real client, numbers only.
// A lime floor (smoke is grey, so a pixel of the floor still showing is counted by its colour) with 8 clouds in a row
// 30 blocks ahead; a red wall with one cloud behind it. Each camera pose is shot without clouds first (the reference),
// then with them at every smokeQuality: the frame time over 600 frames (vsync and the frame limit off) and a
// screenshot <dir>/<pose>-<quality>.png. Poses: outside looking at the 8, inside one of them (straight, yaw +135
// pitch +30, yaw -135 pitch -30), and at the wall. <dir>/frames.tsv has the times; the pixels are counted afterwards
// (notes/gl54/smoke-stand.py). The server's time on the clouds goes to the log ("Smoke server cost").
final class SmokeCloudStand {
    static final String DIR = System.getProperty("ntmgunfeel.smokeStand", "");
    static final boolean ENABLED = !DIR.isBlank();
    // -PsmokePoses=glass: the glass scenes (glassFrame) instead of the ordinary poses
    private static final boolean GLASS = "glass".equals(System.getProperty("ntmgunfeel.smokePoses", ""));
    // -PsmokePoses=compare: the same frame drawn each way of SmokeCompare.VARIANTS (compareFrame)
    private static final boolean COMPARE = System.getProperty("ntmgunfeel.smokePoses", "").startsWith("compare");
    private static final int Y = 100;
    private static final String[] QUALITIES = {"off", "slices", "low", "medium", "high", "ultra"};

    // sky: 0 the ordinary poses; 1 and 2 the clouds in the air at the height of the sky's own clouds, seen against them
    // (1: the sky's clouds on, 2: off; same camera, so the pair tells where a sky cloud shows through the smoke)
    // shed: one cloud in a roofed room with a door and a window (the wind's roof, draught and airing, read from the
    // world on both sides: the hash checks hold)
    private record Pose(String name, double x, double y, double z, float yaw, float pitch, boolean wall, int sky, boolean shed) {
        Pose(String name, double x, double y, double z, float yaw, float pitch, boolean wall) {
            this(name, x, y, z, yaw, pitch, wall, 0, false);
        }

        Pose(String name, double x, double y, double z, float yaw, float pitch, boolean wall, int sky) {
            this(name, x, y, z, yaw, pitch, wall, sky, false);
        }
    }

    // the shed: x -80..-72, z 44..52, walls 3 high, the roof on them; a door in the -z wall, a window in the +x wall;
    // out of sight of the other poses (behind the wall's west end)
    private static final int SHED_X0 = -80, SHED_X1 = -72, SHED_Z0 = 44, SHED_Z1 = 52;

    private static final int SKY_Y = 188;
    private static final List<Pose> POSES = GLASS || COMPARE ? List.of() : poses(List.of(
            new Pose("outside", 0.5, Y + 3.2, 4.5, 0F, 8F, false),
            new Pose("inside", 6.5, Y + 1.6, 30.5, 0F, 0F, false),
            new Pose("inside-y135-p30", 6.5, Y + 1.6, 30.5, 135F, 30F, false),
            new Pose("inside-y-135-p-30", 6.5, Y + 1.6, 30.5, -135F, -30F, false),
            new Pose("wall", -59.5, Y + 1.6, 8.5, 0F, -5F, true),
            new Pose("shed", -75.5, Y + 1.6, 36.5, 0F, 0F, false, 0, true),
            new Pose("sky", 0.5, SKY_Y - 6, 4.5, 0F, -16F, false, 1),
            new Pose("skyoff", 0.5, SKY_Y - 6, 4.5, 0F, -16F, false, 2),
            new Pose("skyoff2", 0.5, SKY_Y - 6, 4.5, 0F, -16F, false, 2)));

    // -PsmokePoses=a,b: only the poses whose names start with one of these
    private static List<Pose> poses(List<Pose> all) {
        String only = System.getProperty("ntmgunfeel.smokePoses", "");
        if (only.isBlank()) return all;
        List<Pose> out = new ArrayList<>();
        for (Pose p : all) for (String s : only.split(",")) if (p.name.startsWith(s.trim())) {
            out.add(p);
            break;
        }
        return out;
    }

    private static int pose, quality = -1, frames, phase, drifted;
    private static final float[] wind = new float[2];
    private static long last, spawnedAt;
    private static long[] cardAt = {0, 0}, partsAt = SmokeStats.cardMark();
    private static boolean reference = true;
    private static final List<Long> TIMES = new ArrayList<>();
    private static final List<String> ROWS = new ArrayList<>();
    private static String savedQuality;
    private static int savedMax;
    private static net.minecraft.client.CloudStatus savedClouds;

    private SmokeCloudStand() {
    }

    static void start() {
        Minecraft mc = Minecraft.getInstance();
        mc.options.pauseOnLostFocus = false;
        mc.options.enableVsync().set(false);
        String fabulous = System.getProperty("ntmgunfeel.smokeFabulous", "false");
        if (!fabulous.equals("false")) mc.options.improvedTransparency().set(true);
        if (fabulous.equals("chain")) flywheelTerrainOff();
        mc.options.framerateLimit().set(260);
        if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle();
        savedQuality = Config.smokeQuality;
        savedMax = Config.smokeMaxClouds;
        savedClouds = mc.options.cloudStatus().get();
        var server = mc.getSingleplayerServer();
        server.submit(() -> {
            ServerLevel level = server.overworld();
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "time set noon");
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "weather clear");
            var rules = level.getGameRules();
            rules.set(net.minecraft.world.level.gamerules.GameRules.ADVANCE_TIME, false, server);
            rules.set(net.minecraft.world.level.gamerules.GameRules.ADVANCE_WEATHER, false, server);
            rules.set(net.minecraft.world.level.gamerules.GameRules.SPAWN_MOBS, false, server);
            for (int x = -80; x <= 60; x++) for (int z = -12; z <= 64; z++) {
                level.setBlock(new BlockPos(x, Y - 1, z), Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.LIME).defaultBlockState(), 2);
                for (int y = Y; y <= Y + 16; y++) level.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), 2);
            }
            // the wall: x -70..-50 at z 20, 6 high; its cloud just behind it
            for (int x = -70; x <= -50; x++) for (int y = Y; y < Y + 6; y++) level.setBlock(new BlockPos(x, y, 20), Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.RED).defaultBlockState(), 2);
            // the shed
            var shed = Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.GRAY).defaultBlockState();
            for (int x = SHED_X0; x <= SHED_X1; x++) for (int z = SHED_Z0; z <= SHED_Z1; z++) for (int y = Y; y <= Y + 3; y++) {
                boolean side = x == SHED_X0 || x == SHED_X1 || z == SHED_Z0 || z == SHED_Z1;
                boolean door = z == SHED_Z0 && Math.abs(x - (SHED_X0 + SHED_X1) / 2) <= 1 && y <= Y + 1;
                boolean window = x == SHED_X1 && Math.abs(z - (SHED_Z0 + SHED_Z1) / 2) <= 1 && y == Y + 1;
                if (y == Y + 3 || side && !door && !window) level.setBlock(new BlockPos(x, y, z), shed, 2);
            }
            var p = server.getPlayerList().getPlayers().getFirst();
            p.setGameMode(GameType.SPECTATOR);
        }).join();
        try {
            Files.createDirectories(Path.of(DIR));
        } catch (Exception e) {
            ClientSmoke.check(false, "дым: папка " + DIR + ": " + e);
        }
        ROWS.add(COMPARE ? "pose\tvariant\tclouds_drawn\tframe_ms\tp95_ms\tfps\tcard_ms\tat_camera\tcard_parts_ms\tglass"
                : "pose\tquality\tclouds_drawn\tframe_ms\tp95_ms\tfps\tcard_ms\tat_camera\tcard_parts_ms");
        phase = 0;
        last = System.nanoTime();
    }

    private static void spawn(Pose p) {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.submit(() -> {
            ServerLevel level = server.overworld();
            endAll(level);
            Vec3 dir = new Vec3(0, -0.3, 1).normalize();
            if (p.wall) SmokeClouds.spawn(level, new Vec3(-59.5, Y + 0.5, 24.5), dir, SmokeKind.SMOKE, 1F);
            else if (p.shed) SmokeClouds.spawn(level, new Vec3((SHED_X0 + SHED_X1) / 2 + 0.5, Y + 0.5, (SHED_Z0 + SHED_Z1) / 2 + 0.5), dir, SmokeKind.SMOKE, 1F);
            else for (int i = 0; i < 8; i++) SmokeClouds.spawn(level, new Vec3(-41.5 + 12 * i, (p.sky > 0 ? SKY_Y : Y) + 0.5, 30.5), dir, SmokeKind.SMOKE, 1F);
        }).join();
        spawnedAt = System.nanoTime();
    }

    private static void clear() {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.submit(() -> endAll(server.overworld())).join();
    }

    private static void endAll(ServerLevel level) {
        SmokeClouds all = SmokeClouds.get(level);
        if (all != null) for (var c : all.clouds()) {
            all.remove(c.id);
            SmokeNet.ended(level, c);
        }
    }

    private static void place(Pose p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        mc.player.setPos(p.x, p.y - mc.player.getEyeHeight(), p.z);
        mc.player.setYRot(p.yaw);
        mc.player.setXRot(p.pitch);
        mc.player.yRotO = p.yaw;
        mc.player.xRotO = p.pitch;
        mc.player.setDeltaMovement(Vec3.ZERO);
    }

    /**
     * -PsmokeFabulous=chain: Flywheel's terrain mode OFF for this run only (in memory, its config file is not written: the
     * game corrects a file set to OFF back to the default at start). Without its translucent terrain OIT Flywheel leaves
     * improved transparency to the vanilla transparency chain.
     */
    static void flywheelTerrainOff() {
        try {
            Class<?> cfg = Class.forName("dev.engine_room.flywheel.impl.NeoForgeFlwConfig");
            Object client = cfg.getField("client").get(cfg.getField("INSTANCE").get(null));
            Object value = client.getClass().getField("terrainMode").get(client);
            Class<?> mode = Class.forName("dev.engine_room.flywheel.backend.TerrainMode");
            value.getClass().getMethod("set", Object.class).invoke(value, mode.getField("OFF").get(null));
            GunFeel.LOGGER.info("[smokestand] Flywheel terrain mode OFF");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            ClientSmoke.check(false, "дым: Flywheel terrain OFF не поставлен: " + e);
        }
    }

    private static void teleport(Pose p) {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.submit(() -> {
            var sp = server.getPlayerList().getPlayers().getFirst();
            sp.teleportTo(server.overworld(), p.x, p.y - sp.getEyeHeight(), p.z, Set.of(), p.yaw, p.pitch, false);
        }).join();
    }

    static void frame() {
        if (GLASS) {
            glassFrame();
            return;
        }
        if (COMPARE) {
            compareFrame();
            return;
        }
        long now = System.nanoTime();
        long dt = now - last;
        last = now;
        Pose p = pose < POSES.size() ? POSES.get(pose) : null;
        if (p != null) place(p);
        switch (phase) {
            case 0 -> {
                // a pose begins: reference without clouds, then the clouds at each quality
                if (p == null) {
                    sightStart();
                    phase = 10;
                    return;
                }
                teleport(p);
                // the sky's own clouds: on for the pose that looks for them, off for its pair
                Minecraft.getInstance().options.cloudStatus().set(p.sky == 2 ? net.minecraft.client.CloudStatus.OFF : net.minecraft.client.CloudStatus.FANCY);
                Config.smokeMaxClouds = 16;
                clear();
                reference = true;
                quality = -1;
                frames = 0;
                phase = 1;
            }
            case 1 -> {
                // the reference waits until the fog of the last clouds is gone; then settle, then 120 frames
                SmokeClouds known = SmokeClient.current();
                if (reference && (SmokeFog.atCamera() > 0.002F || known != null && !known.clouds().isEmpty())) {
                    frames = 0;
                    return;
                }
                frames++;
                if (frames == 61) {
                    cardAt = new long[]{SmokeStats.cardNanos, SmokeStats.cardFrames};
                    partsAt = SmokeStats.cardMark();
                }
                if (frames > 60) TIMES.add(dt);
                if (frames == 660) {
                    shoot(p, reference ? "none" : QUALITIES[quality]);
                    row(p, reference ? "none" : QUALITIES[quality]);
                    TIMES.clear();
                    frames = 0;
                    phase = 2;
                }
            }
            case 2 -> {
                // the shot is taken a few frames after it was asked for; then the next quality
                if (++frames < 10) return;
                if (reference) {
                    reference = false;
                    spawn(p);
                    phase = 3;
                    frames = 0;
                    return;
                }
                quality++;
                // the sky poses only at high
                if (p.sky > 0) quality = quality <= 4 ? 4 : QUALITIES.length;
                if (quality >= QUALITIES.length) {
                    pose++;
                    phase = 0;
                    return;
                }
                nextQuality(p);
            }
            case 3 -> {
                // the clouds grow for 3.5 s (dense, before they thin at ~22 s)
                if ((now - spawnedAt) / 1e9 < 3.5) return;
                SmokeClouds all = SmokeClient.current();
                int n = all == null ? 0 : all.clouds().size();
                int want = p.wall || p.shed ? 1 : 8;
                if (n < want && (now - spawnedAt) / 1e9 < 10) return;
                if (n < want) ClientSmoke.check(false, "дым: клиент получил " + n + " облаков");
                quality = p.sky > 0 ? 4 : 0;
                nextQuality(p);
            }
            case 10 -> {
                // the key is read from the file at most once a second
                if ((now - sightAt) / 1e9 < 1.5) return;
                sightEnd();
                done();
            }
            default -> {
            }
        }
    }

    // smokeBlocksMobSight (SmokeSight): a zombie and a villager with a dense cloud between them, the key off and on
    private static long sightAt;
    private static boolean seenOff, seenNear;
    private static net.minecraft.world.entity.Mob zombie;
    private static net.minecraft.world.entity.LivingEntity villager;
    private static final Path SERVER_FILE = net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get().resolve(ReaimTimes.FILE);

    private static void sightStart() {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.submit(() -> {
            ServerLevel level = server.overworld();
            endAll(level);
            int id = SmokeClouds.spawn(level, new Vec3(6.5, Y + 0.5, 30.5), new Vec3(0, -0.3, 1).normalize(), SmokeKind.SMOKE, 1F);
            SmokeClouds.Cloud c = SmokeClouds.get(level).cloud(id);
            for (int i = 0; i < 100; i++) c.grid.step();
            zombie = net.minecraft.world.entity.EntityTypes.ZOMBIE.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            villager = net.minecraft.world.entity.EntityTypes.VILLAGER.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            zombie.setNoAi(true);
            ((net.minecraft.world.entity.Mob) villager).setNoAi(true);
            zombie.setPos(6.5, Y, 18.5);
            villager.setPos(6.5, Y, 42.5);
            level.addFreshEntity(zombie);
            level.addFreshEntity(villager);
            seenOff = zombie.hasLineOfSight(villager);
            try {
                Files.writeString(SERVER_FILE, SmokeSight.KEY + " = true\n");
            } catch (Exception e) {
                ClientSmoke.check(false, "дым: файл сервера " + e);
            }
        }).join();
        sightAt = System.nanoTime();
    }

    private static void sightEnd() {
        var server = Minecraft.getInstance().getSingleplayerServer();
        boolean[] seen = new boolean[2];
        server.submit(() -> {
            seen[0] = zombie.hasLineOfSight(villager);
            villager.setPos(6.5, Y, 20.5);
            seenNear = zombie.hasLineOfSight(villager);
            zombie.discard();
            villager.discard();
            try {
                Files.deleteIfExists(SERVER_FILE);
            } catch (Exception e) {
                ClientSmoke.check(false, "дым: файл сервера " + e);
            }
            endAll(server.overworld());
        }).join();
        ClientSmoke.check(seenOff, "дым: без ключа зомби видит жителя сквозь облако");
        ClientSmoke.check(!seen[0], "дым: с smokeBlocksMobSight зомби не видит жителя сквозь облако");
        ClientSmoke.check(seenNear, "дым: жителя в двух блоках зомби видит и в дыму");
        ROWS.add("# sight: key off " + seenOff + ", key on " + seen[0] + ", 2 blocks away " + seenNear);
    }

    private static void nextQuality(Pose p) {
        // a cloud thins after ~22 s: a fresh set when the old one is 14 s old
        if ((System.nanoTime() - spawnedAt) / 1e9 > 14) {
            spawn(p);
            phase = 3;
            frames = 0;
            return;
        }
        Config.smokeQuality = QUALITIES[quality];
        frames = 0;
        phase = 1;
    }

    private static void row(Pose p, String q) {
        List<Long> t = new ArrayList<>(TIMES);
        t.sort(Long::compare);
        double avg = t.stream().mapToLong(Long::longValue).average().orElse(0) / 1e6;
        double p95 = t.isEmpty() ? 0 : t.get(Math.min(t.size() - 1, (int) (t.size() * 0.95))) / 1e6;
        int drawn = Math.max(acup.gunfeel.smoke.client.SmokeAtlas.drawn().size(), acup.gunfeel.smoke.client.SmokeSlices.drawnLast());
        long cardFrames = SmokeStats.cardFrames - cardAt[1];
        double card = cardFrames > 0 ? (SmokeStats.cardNanos - cardAt[0]) / 1e6 / cardFrames : 0;
        String r = String.format(Locale.ROOT, "%s\t%s\t%d\t%.3f\t%.3f\t%.0f\t%.3f\t%.2f\t%s", p.name, q, q.equals("none") || q.equals("off") ? 0 : drawn, avg, p95,
                avg > 0 ? 1000 / avg : 0, card, SmokeFog.atCamera(), SmokeStats.cardParts(partsAt));
        // compare: how the smoke told glass from the rest (none, alpha, chain = the transparency chain)
        if (COMPARE) r += "\t" + acup.gunfeel.smoke.client.SmokeRender.glassMode();
        ROWS.add(r);
        SmokeClouds known = SmokeClient.current();
        if (known != null) for (SmokeClouds.Cloud c : known.clouds()) {
            drifted = Math.max(drifted, Math.abs(c.grid.shiftX()) + Math.abs(c.grid.shiftZ()));
            wind[0] = c.windX;
            wind[1] = c.windZ;
        }
        GunFeel.LOGGER.info("[smokestand] {}", r);
    }

    private static void shoot(Pose p, String q) {
        Path file = Path.of(DIR, p.name + "-" + q + ".png");
        net.minecraft.client.Screenshot.takeScreenshot(Minecraft.getInstance().gameRenderer.mainRenderTarget(), image -> {
            try (image) {
                image.writeToFile(file);
            } catch (Exception e) {
                GunFeel.LOGGER.error("[smokestand] {}", file, e);
            }
        });
    }


    // ---- glass scenes (-PsmokePoses=glass): smoke seen from outside with glass, water and opaque blocks in the view.
    // Camera (0.5, 101.6, 4.5) looking +z; 8 clouds at z 30.5. Per scene, in one life of the clouds, six shots:
    // R0 no smoke, no blocks; A0 smoke, no blocks (twice: A0b is the noise floor); A1 smoke with the blocks; R1 no smoke
    // with the blocks. Scenes: a stained glass, b stained glass and an opaque wall, c an opaque wall behind stained glass,
    // d stained glass behind the smoke, e stained glass and water, f plain glass. notes: <dir>/<scene>-<shot>.png and
    // frames.tsv (frame ms per shot, and how the smoke told glass from the rest).
    private record Scene(String name, int kind) {
    }

    private static final List<Scene> SCENES = List.of(new Scene("a", 0), new Scene("b", 1), new Scene("c", 2), new Scene("d", 3), new Scene("e", 4), new Scene("f", 5));
    // shot: name, smoke quality ("off" draws nothing from outside), blocks on
    private static final Object[][] SHOTS = {{"R0", "off", false}, {"A0", "high", false}, {"A0b", "high", false}, {"A1", "high", true}, {"A1b", "high", true},
            {"R1", "off", true}};
    private static final Pose GLASS_POSE = new Pose("glass", 0.5, 101.6, 4.5, 0F, 0F, false);
    private static int gScene, gShot, gStage, gFrames, gWait;
    private static final List<Long> GTIMES = new ArrayList<>();

    private static void glassBlocks(int kind, boolean on) {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.submit(() -> {
            ServerLevel level = server.overworld();
            var air = Blocks.AIR.defaultBlockState();
            // stained: a saturated tint shows against the grey smoke, where plain glass's light frame does not
            var glass = on ? Blocks.STAINED_GLASS.pick(net.minecraft.world.item.DyeColor.BLUE).defaultBlockState() : air;
            var red = on ? Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.RED).defaultBlockState() : air;
            var blue = on ? Blocks.STAINED_GLASS.pick(net.minecraft.world.item.DyeColor.BLUE).defaultBlockState() : air;
            var water = on ? Blocks.WATER.defaultBlockState() : air;
            var plain = on ? Blocks.GLASS.defaultBlockState() : air;
            var barrier = on ? Blocks.BARRIER.defaultBlockState() : air;
            switch (kind) {
                case 0 -> fill(level, -14, 14, Y, Y + 7, 12, 12, glass);
                case 1 -> {
                    fill(level, -14, -1, Y, Y + 7, 12, 12, red);
                    fill(level, 0, 14, Y, Y + 7, 12, 12, glass);
                }
                case 2 -> {
                    fill(level, -14, 14, Y, Y + 7, 8, 8, glass);
                    fill(level, -14, -1, Y, Y + 7, 16, 16, red);
                }
                case 3 -> fill(level, -50, 50, Y, Y + 10, 46, 46, glass);
                case 5 -> fill(level, -14, 14, Y, Y + 7, 12, 12, plain);
                default -> {
                    fill(level, -14, -1, Y, Y + 7, 12, 12, blue);
                    // a tank: barriers round it keep the water in
                    fill(level, 0, 14, Y, Y + 5, 11, 15, barrier);
                    fill(level, 1, 13, Y, Y + 4, 12, 14, water);
                }
            }
        }).join();
    }

    private static void fill(ServerLevel level, int x0, int x1, int y0, int y1, int z0, int z1, net.minecraft.world.level.block.state.BlockState s) {
        for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) level.setBlock(new BlockPos(x, y, z), s, 2);
    }

    private static void glassFrame() {
        long now = System.nanoTime();
        long dt = now - last;
        last = now;
        place(GLASS_POSE);
        if (gScene >= SCENES.size()) {
            done();
            return;
        }
        Scene sc = SCENES.get(gScene);
        switch (gStage) {
            case 0 -> {
                // a scene begins: no blocks, no clouds, wait for the old fog to go
                teleport(GLASS_POSE);
                GunFeel.LOGGER.info("[smokestand] scene {} improved transparency {}, shader transparency {}", sc.name,
                        Minecraft.getInstance().options.improvedTransparency().get(), Minecraft.getInstance().gameRenderer.gameRenderState().useShaderTransparency());
                for (Scene o : SCENES) glassBlocks(o.kind, false);
                clear();
                Config.smokeMaxClouds = 16;
                Config.smokeQuality = "off";
                Minecraft.getInstance().options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
                gStage = 1;
                gFrames = 0;
            }
            case 1 -> {
                SmokeClouds known = SmokeClient.current();
                if (SmokeFog.atCamera() > 0.002F || known != null && !known.clouds().isEmpty()) {
                    gFrames = 0;
                    return;
                }
                if (++gFrames < 60) return;
                spawn(new Pose("glass", 0, 0, 0, 0, 0, false));
                gStage = 2;
            }
            case 2 -> {
                if ((now - spawnedAt) / 1e9 < 3.5) return;
                SmokeClouds all = SmokeClient.current();
                int n = all == null ? 0 : all.clouds().size();
                if (n < 8 && (now - spawnedAt) / 1e9 < 10) return;
                gShot = 0;
                gStage = 3;
                gFrames = -1;
            }
            case 3 -> {
                // a shot: set the quality and the blocks, settle 25 frames, measure 40, the camera turns 20 (wobble), shoot, 10
                // frames more
                Object[] sh = SHOTS[gShot];
                if (gFrames == -1) {
                    Config.smokeQuality = (String) sh[1];
                    glassBlocks(sc.kind, (Boolean) sh[2]);
                    gFrames = 0;
                    gWait = 0;
                    GTIMES.clear();
                }
                gFrames++;
                place(wobble(GLASS_POSE, 85 - gFrames));
                // a shot with smoke waits (10 s at most) until a cloud's volume is really drawn: once the first shot
                // of a scene found nothing marched yet
                if (gFrames == 25 && !"off".equals(sh[1]) && !acup.gunfeel.smoke.client.SmokeRender.drawingVolume() && gWait++ < 2600) {
                    gFrames = 24;
                    return;
                }
                if (gFrames > 25 && gFrames <= 85 - WOBBLE) GTIMES.add(dt);
                if (gFrames == 86) {
                    String name = sc.name + "-" + sh[0];
                    shootNamed(name);
                    List<Long> t = new ArrayList<>(GTIMES);
                    // the last column: how the smoke told glass from the rest (none, alpha, chain = the transparency chain)
                    ROWS.add(String.format(Locale.ROOT, "%s\t%s\t%d\t%.3f\t%s", sc.name, sh[0], SmokeClient.current() == null ? 0 : SmokeClient.current().clouds().size(),
                            t.stream().mapToLong(Long::longValue).average().orElse(0) / 1e6, acup.gunfeel.smoke.client.SmokeRender.glassMode()));
                }
                if (gFrames >= 96) {
                    if (++gShot >= SHOTS.length) {
                        glassBlocks(sc.kind, false);
                        gScene++;
                        gStage = 0;
                    } else gFrames = -1;
                }
            }
            default -> {
            }
        }
    }

    // ---- compare (-PsmokePoses=compare): per pose, the clouds let grow, then the game's ticks frozen (/tick freeze) and
    // the noise's time held (SmokeRender.standSeconds), so every frame is the same; then each way of drawing them
    // (SmokeCompare.VARIANTS, the first one twice more at the end: the noise floor, then "none": no smoke) set, 30 frames
    // to settle, 279 timed, 20 with the camera turning (wobble; the card's time takes them in), a shot
    // <dir>/<pose>-<variant>.png and a row. High quality, the sky's clouds on.
    // In the first 10 frames of each the camera is turned aside (TURN) with the whole frame copied, then back: a copy
    // of the clouds' part of the screen that is not made again leaves that turned view in it, and the shot differs
    // from old-rect's (whole copies each frame). The same frame each time could not show that (X1699's copies on OpenGL).
    // glass-front: stained glass between the eye and the clouds; glass-behind: behind them
    private static final List<Pose> COMPARE_POSES = List.of(
            new Pose("outside", 0.5, Y + 3.2, 4.5, 0F, 8F, false),
            new Pose("inside", 6.5, Y + 1.6, 30.5, 0F, 0F, false),
            new Pose("inside-y135-p30", 6.5, Y + 1.6, 30.5, 135F, 30F, false),
            new Pose("inside-y-135-p-30", 6.5, Y + 1.6, 30.5, -135F, -30F, false),
            new Pose("wall", -59.5, Y + 1.6, 8.5, 0F, -5F, true),
            new Pose("shed", -75.5, Y + 1.6, 36.5, 0F, 0F, false, 0, true),
            new Pose("sky", 0.5, SKY_Y - 6, 4.5, 0F, -16F, false, 1),
            new Pose("glass-front", 0.5, 101.6, 4.5, 0F, 0F, false),
            new Pose("glass-behind", 0.5, 101.6, 4.5, 0F, 0F, false)).stream()
            .filter(p -> !System.getProperty("ntmgunfeel.smokePoses", "").startsWith("compare:")
                    || List.of(System.getProperty("ntmgunfeel.smokePoses").substring(8).split("\\+")).contains(p.name)).toList();
    private static int cPose, cVariant, cStage, cFrames;
    // how far the camera is turned aside before each variant, degrees (and a third of it down)
    private static final float TURN = 20F;

    private static int glassKind(Pose p) {
        return p.name.equals("glass-front") ? 0 : p.name.equals("glass-behind") ? 3 : -1;
    }

    private static void command(String c) {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.submit(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), c)).join();
    }

    private static void compareFrame() {
        long now = System.nanoTime();
        long dt = now - last;
        last = now;
        if (cPose >= COMPARE_POSES.size()) {
            done();
            return;
        }
        Pose p = COMPARE_POSES.get(cPose);
        place(p);
        List<String> variants = acup.gunfeel.smoke.client.SmokeCompare.VARIANTS;
        // after the variants and the first one twice more: "none", the frame without smoke
        switch (cStage) {
            case 0 -> {
                teleport(p);
                Minecraft.getInstance().options.cloudStatus().set(net.minecraft.client.CloudStatus.FANCY);
                Config.smokeMaxClouds = 16;
                Config.smokeQuality = "high";
                for (Scene o : SCENES) glassBlocks(o.kind, false);
                if (glassKind(p) >= 0) glassBlocks(glassKind(p), true);
                clear();
                cFrames = 0;
                cStage = 1;
            }
            case 1 -> {
                SmokeClouds known = SmokeClient.current();
                if (SmokeFog.atCamera() > 0.002F || known != null && !known.clouds().isEmpty()) {
                    cFrames = 0;
                    return;
                }
                if (++cFrames < 30) return;
                spawn(p);
                cStage = 2;
            }
            case 2 -> {
                if ((now - spawnedAt) / 1e9 < 3.5) return;
                SmokeClouds all = SmokeClient.current();
                int n = all == null ? 0 : all.clouds().size();
                int want = p.wall || p.shed ? 1 : 8;
                if (n < want && (now - spawnedAt) / 1e9 < 10) return;
                if (n < want) ClientSmoke.check(false, "дым: клиент получил " + n + " облаков");
                command("tick freeze");
                acup.gunfeel.smoke.client.SmokeRender.standSeconds = 1234.5F;
                cVariant = 0;
                // the world (chunks, the sky's clouds) settles in the first frames after the clouds are frozen
                cFrames = -200;
                cStage = 3;
            }
            case 3 -> {
                // the variants, then the first one twice more
                int at = cVariant < variants.size() ? cVariant : 0;
                boolean none = cVariant == variants.size() + 2;
                String name = none ? "none" : cVariant < variants.size() ? variants.get(cVariant) : variants.get(0) + (cVariant - variants.size() + 2);
                String way = none ? "none" : variants.get(at);
                if (cFrames == -200 || cFrames == 0 && cVariant > 0) {
                    acup.gunfeel.smoke.client.SmokeCompare.set(way);
                    Config.smokeQuality = none ? "off" : "high";
                }
                if (cFrames >= 0 && cFrames < 10) {
                    var player = Minecraft.getInstance().player;
                    player.setYRot(p.yaw + TURN);
                    player.yRotO = p.yaw + TURN;
                    player.setXRot(p.pitch + TURN / 3);
                    player.xRotO = p.pitch + TURN / 3;
                    acup.gunfeel.smoke.client.SmokeRender.standOld |= acup.gunfeel.smoke.client.SmokeRender.OLD_RECT;
                } else if (cFrames == 10) acup.gunfeel.smoke.client.SmokeCompare.set(way);
                cFrames++;
                // the turn aside above holds in its frames; the wobble only in the last ones
                if (329 - cFrames <= WOBBLE) place(wobble(p, 329 - cFrames));
                if (cFrames == 31) {
                    cardAt = new long[]{SmokeStats.cardNanos, SmokeStats.cardFrames};
                    partsAt = SmokeStats.cardMark();
                    TIMES.clear();
                }
                if (cFrames > 30 && cFrames <= 329 - WOBBLE) TIMES.add(dt);
                if (cFrames == 330) {
                    shootNamed(p.name + "-" + name);
                    row(p, name);
                }
                if (cFrames >= 340) {
                    cFrames = 0;
                    if (++cVariant >= variants.size() + 3) {
                        Config.smokeQuality = "high";
                        acup.gunfeel.smoke.client.SmokeCompare.set(variants.get(0));
                        acup.gunfeel.smoke.client.SmokeCompare.reset();
                        acup.gunfeel.smoke.client.SmokeRender.standSeconds = Float.NaN;
                        command("tick unfreeze");
                        if (glassKind(p) >= 0) glassBlocks(glassKind(p), false);
                        cPose++;
                        cStage = 0;
                    }
                }
            }
            default -> {
            }
        }
    }

    /** Frames before a shot the camera turns in (see wobble). */
    private static final int WOBBLE = 20;

    /**
     * The pose turned a little, by how many frames are left to the shot: the camera turns in the WOBBLE frames before
     * it and is on the pose in the frame shot. A frame that keeps an older frame's part (a copy, a target or a buffer
     * not made again) shows it there, where a frame held still would not (X1713).
     */
    private static Pose wobble(Pose p, int toShot) {
        if (toShot <= 0 || toShot > WOBBLE) return p;
        float k = toShot / (float) WOBBLE;
        return new Pose(p.name, p.x, p.y, p.z, p.yaw + 4F * k * (float) Math.sin(toShot * 0.9), p.pitch + 2F * k * (float) Math.cos(toShot * 1.3),
                p.wall, p.sky, p.shed);
    }

    private static void shootNamed(String name) {
        Path file = Path.of(DIR, name + ".png");
        net.minecraft.client.Screenshot.takeScreenshot(Minecraft.getInstance().gameRenderer.mainRenderTarget(), image -> {
            try (image) {
                image.writeToFile(file);
            } catch (Exception e) {
                GunFeel.LOGGER.error("[smokestand] {}", file, e);
            }
        });
    }

    private static void done() {
        Config.smokeQuality = savedQuality;
        Config.smokeMaxClouds = savedMax;
        Minecraft.getInstance().options.cloudStatus().set(savedClouds);
        clear();
        ROWS.add("# client: " + SmokeStats.last);
        ROWS.add("# server: " + SmokeClouds.serverCost());
        ROWS.add("# checks: matched " + SmokeClient.COPIES.matched + ", apart " + SmokeClient.COPIES.apart + ", grids " + SmokeClient.COPIES.grids);
        ROWS.add(String.format(Locale.ROOT, "# wind: %.4f, %.4f blocks a tick; the most a box moved: %d cells", wind[0], wind[1], drifted));
        try {
            Files.write(Path.of(DIR, "frames.tsv"), ROWS);
        } catch (Exception e) {
            ClientSmoke.check(false, "дым: запись " + e);
        }
        ClientSmoke.check(SmokeClient.COPIES.matched > 0, "дым: хеши клиента сошлись с сервером " + SmokeClient.COPIES.matched + " раз, разошлись " + SmokeClient.COPIES.apart);
        ClientSmoke.finish();
    }
}
