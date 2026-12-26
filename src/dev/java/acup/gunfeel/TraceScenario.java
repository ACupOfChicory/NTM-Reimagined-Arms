package acup.gunfeel;

import java.util.ArrayList;
import java.util.List;

import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.render.anim.AnimationEnums.GunAnimation;

import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;

// A trace scenario on the real client (runCheckClient -Ptrace -Pscenario=arms): each gun is put in hand by the
// server, then played on the client alone, frame by frame with the timer fixed (FixedStep): draw, rest, a turn of the
// view, aiming in and out, one shot, three (no faster than the gun fires), reload and inspect; a gun that
// does not aim is not aimed. NTM plays each animation as from the
// server's packet (StandNtm.animation, which also runs the gun's recoil); the mod draws arms, kick and
// camera as in a game. Only the client's lines while a part plays go into the trace, with the time since the part
// began: two runs give the same trace (tools/trace_diff.py), and a port's run the same numbers.
//   -Dntmgunfeel.scenario=arms            on (with -Dntmgunfeel.trace); draws: the guns taken by the slot (DrawScenario);
//                                         ends: only RELOAD_CYCLE, RELOAD_END and JAMMED, which some guns play after RELOAD;
//                                         work: what is worked by hand after a shot, a dry one and a jam: from the hip and aimed;
//                                         hold: the gun only held and aimed by a player who moves on the ground (walks,
//                                         runs, sneaks, jumps, turns the view fast, aims out of a run) and fired for
//                                         three seconds at its own rate, at the hip and aimed, for
//                                         tools/hand_check.py's "cut"; the jump's sway goes by the real clock on a
//                                         thread of its own (JumpingSway), so two runs differ after a jump
//                                         game: the keys pressed on the server, all in real time (GameScenario);
//                                         aimed: of the same, only the part in the sights, for guns that aim;
//                                         ports: two versions of the game held against each other: arms, the trigger held
//                                         for three seconds at the hip and aimed, and the gun at a wall;
//   -Dntmgunfeel.scenarioGuns=<id,...>    the guns (default: GUNS); "all": every NTM gun of the game
//                                         and the mod's own;
//                                         <id>#<n>: loaded with the n-th ammo its magazine takes (0 the first), one round;
//                                         <id>#<n>*<k>: with k rounds, as many in it as its reload began too (a gun not empty)
//   TRACE_FAULT=<key>=<value>             (environment) a setting slightly off, for trace_diff.py to find: the check of
//                                         the comparison itself
//   -Dntmgunfeel.scenarioSkin=wide        the player has a skin with wide arms (the run's own has narrow ones)
//   -Dntmgunfeel.scenarioArmor=<set>[:off][:short] the armour stand (ArmLayers, PowerArmor): the player in a set
//                                         (none; vanilla: dyed leather, a gold trim, a glint; hazmat; trench: NTM's
//                                         Trenchmaster; t51: power armour), held still at the hip, at a turned camera
//                                         both ways, aiming, one shot. ":off": armArmor off; ":short": armLength 0.5 at
//                                         a fixed thickness of 1, so the arm is cut. The time of each part's frames
//                                         and of the arm layers goes to the log ("armbench").
final class TraceScenario {
    private static final String NAME = System.getProperty("ntmgunfeel.scenario");
    static final String GUNS = "hbm:gun_uzi,hbm:gun_g3,hbm:gun_henry,hbm:gun_light_revolver,hbm:gun_spas12,hbm:gun_maresleg";
    private static final boolean WIDE = "wide".equals(System.getProperty("ntmgunfeel.scenarioSkin"));
    private static final String ARMOR = System.getProperty("ntmgunfeel.scenarioArmor");
    private static final String FAULT = System.getenv("TRACE_FAULT");
    private static final String[] PARTS = ARMOR != null ? new String[] {"equip", "idle", "yawL", "yawR", "ads", "shot"}
            : "ends".equals(NAME) ? new String[] {"reload_cycle", "reload_end", "jammed"}
            : "work".equals(NAME) ? new String[] {"shot", "dry", "jammed", "aimshot", "aimdry"}
            : "hold".equals(NAME) ? new String[] {"idle", "walk", "run", "sneak", "jump", "flick", "ads", "adswalk", "adsflick", "runads", "shot", "burst", "double", "spray", "adsspray"}
            : "ports".equals(NAME) ? new String[] {"equip", "idle", "turn", "ads", "shot", "burst", "reload", "inspect", "spray", "adsspray", "wall"}
            : new String[] {"equip", "idle", "turn", "ads", "shot", "burst", "reload", "inspect"};
    // the parts with the gun in the sights: not for a gun that does not aim (NTM gives it no key for it)
    private static final java.util.Set<String> AIMED = java.util.Set.of("ads", "adswalk", "adsflick", "runads", "adsspray", "aimshot", "aimdry");
    private static final int MAX_FRAMES = 1500, SETTLE_FRAMES = 250;
    // hold: the strip the player walks along (its top at the height every scenario plays at), blocks along z
    private static final int STRIP = 90;

    private static final boolean HOLD = "hold".equals(NAME), WALLS = "ports".equals(NAME);
    private static final boolean LIVE = "game".equals(NAME) || "aimed".equals(NAME);

    private static final List<Item> guns = new ArrayList<>();
    private static final List<Integer> ammo = new ArrayList<>(); // beside guns: which ammo it is loaded with, -1 = as given
    private static final List<Integer> rounds = new ArrayList<>(); // beside guns: how many of them, 0 = one, the reload's count left alone
    private static int gun, part, frame, wait, next = -1;
    private static long origin, last, frameNanos, layerNanos;
    private static boolean given, done;
    // the part "wall": a wall half a block before the eyes, put up when its turn comes and taken away with the next gun;
    // the gun has come to rest at it before the part begins
    private static final net.minecraft.core.BlockPos WALL = new net.minecraft.core.BlockPos(8, 110, 9);
    private static final int AT_WALL = 50;
    private static boolean walled;
    private static int atWall;
    private static boolean wallLost;

    private TraceScenario() {
    }

    static boolean enabled() {
        return Trace.ON && NAME != null && !NAME.isBlank();
    }

    // the whole run's limit (ClientSmoke): a gun plays in about 20 s, all 80 or so in half an hour
    static long timeout() {
        return 900_000_000_000L + (LIVE ? 100_000_000_000L : 60_000_000_000L) * guns.size();
    }

    static void start() {
        String list = System.getProperty("ntmgunfeel.scenarioGuns", GUNS).trim();
        if (list.equals("all")) {
            BuiltInRegistries.ITEM.keySet().stream().filter(k -> k.getNamespace().equals("hbm") || k.getNamespace().equals("ntmgunfeel")).sorted()
                    .map(TraceScenario::item).filter(i -> i instanceof GunBaseNTItem).forEach(i -> {
                        guns.add(i);
                        ammo.add(-1);
                        rounds.add(0);
                    });
        } else {
            for (String id : list.split(",")) {
                String[] named = id.trim().split("#");
                Item item = item(Identifier.parse(named[0]));
                if (item instanceof GunBaseNTItem) {
                    guns.add(item);
                    String[] load = named.length > 1 ? named[1].split("\\*") : new String[] {"-1"};
                    ammo.add(Integer.parseInt(load[0]));
                    rounds.add(load.length > 1 ? Integer.parseInt(load[1]) : 0);
                } else ClientSmoke.check(false, "сценарий: нет пушки " + id);
            }
        }
        if (WIDE) wideArms();
        //? if >=26 {
        if (LIVE) {
            GameScenario.start(guns, NAME.equals("aimed"));
            return;
        }
        if (NAME.equals("draws")) {
            DrawScenario.start(guns);
            return;
        }
        //?}
        // in the run's own settings file: the values are applied again with each gun
        try {
            if (FAULT != null && FAULT.contains("=")) Config.setInFile(FAULT.substring(0, FAULT.indexOf('=')), FAULT.substring(FAULT.indexOf('=') + 1));
            if (ARMOR != null && ARMOR.contains(":off")) Config.setInFile("armArmor", "false");
            if (ARMOR != null && ARMOR.contains(":short")) {
                Config.setInFile("armLength", "0.5");
                Config.setInFile("armBaseRight", "1.0");
                Config.setInFile("armBaseLeft", "1.0");
            }
        } catch (java.io.IOException e) {
            ClientSmoke.check(false, "сценарий: не записать настройки " + e);
        }
        if (HOLD) ground();
        noMobs();
        Trace.scenario = true;
        Trace.recording = false;
        FixedStep.start();
        //? if >=26
        ahead();
        gun = 0;
        wait = -2;
    }

    //? if >=26 {
    // 26.2 takes the camera ahead of RenderFrameEvent.Pre: a turn made in that event shows a frame late, and 1.21.1's does
    // not. The scenario's frame runs where the mod's recoil has turned the view and the game has not taken it yet, by a
    // camera of the stand's own in place of the game's.
    private static final class Ahead extends net.minecraft.client.Camera {
        @Override
        public void update(net.minecraft.client.DeltaTracker time) {
            frame();
            super.update(time);
        }
    }

    private static boolean ahead;

    private static void ahead() {
        try {
            var renderer = Minecraft.getInstance().gameRenderer;
            var camera = new Ahead();
            for (var field : net.minecraft.client.Camera.class.getDeclaredFields()) {
                if (java.lang.reflect.Modifier.isStatic(field.getModifiers())) continue;
                field.setAccessible(true);
                field.set(camera, field.get(renderer.mainCamera()));
            }
            var field = net.minecraft.client.renderer.GameRenderer.class.getDeclaredField("mainCamera");
            field.setAccessible(true);
            field.set(renderer, camera);
            ahead = renderer.mainCamera() == camera;
        } catch (ReflectiveOperationException e) {
            DebugLog.LOGGER.error("scenario: the camera", e);
        }
        ClientSmoke.check(ahead, "сценарий: кадр сцены идёт до камеры");
    }

    /** The frame event's call (ClientSmoke): the scenes that play in it. */
    static void event() {
        if (!ahead) frame();
    }
    //?}

    // the skin is set on the player's entry in the server's list, which may come a few frames after the player
    static boolean ready() {
        var mc = Minecraft.getInstance();
        if (!StandNtm.shadersReady()) return false;
        return !WIDE || mc.getConnection() != null && mc.getConnection().getPlayerInfo(mc.player.getUUID()) != null;
    }

    private static void wideArms() {
        Minecraft mc = Minecraft.getInstance();
        var skin = java.util.stream.LongStream.range(0, 100).mapToObj(i -> net.minecraft.client.resources.DefaultPlayerSkin.get(new java.util.UUID(0, i)))
                .filter(k -> k.model().name().equals("WIDE")).findFirst().orElseThrow();
        java.util.function.Supplier<?> now = () -> skin;
        try {
            var field = net.minecraft.client.multiplayer.PlayerInfo.class.getDeclaredField("skinLookup");
            field.setAccessible(true);
            field.set(mc.getConnection().getPlayerInfo(mc.player.getUUID()), now);
        } catch (ReflectiveOperationException e) {
            ClientSmoke.check(false, "сценарий: рука " + e);
        }
        ClientSmoke.check(!Arms.slim(), "сценарий: рука широкая");
    }

    // no mob by the player, none to come: one pushes it off its place
    private static void noMobs() {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.submit(() -> {
            //? if >=26 {
            server.overworld().getGameRules().set(net.minecraft.world.level.gamerules.GameRules.SPAWN_MOBS, false, server);
            //?} else {
            /*server.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING).set(false, server);
            *///?}
            var mobs = new ArrayList<net.minecraft.world.entity.Entity>();
            for (var e : server.overworld().getAllEntities()) if (e instanceof net.minecraft.world.entity.Mob) mobs.add(e);
            mobs.forEach(net.minecraft.world.entity.Entity::discard);
            GunFeel.LOGGER.info("scenario: {} mobs taken away", mobs.size());
        }).join();
    }

    // hold: ground under the player, and nothing in its way
    private static void ground() {
        Minecraft.getInstance().options.pauseOnLostFocus = false;
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.submit(() -> {
            var level = server.overworld();
            for (int x = 6; x <= 10; x++) for (int z = 5; z <= 8 + STRIP; z++) {
                level.setBlock(new net.minecraft.core.BlockPos(x, 109, z), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 2);
                for (int y = 110; y <= 113; y++)
                    level.setBlock(new net.minecraft.core.BlockPos(x, y, z), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
            }
        }).join();
    }

    // hold: the movement keys as this part has them, set anew every frame (the game lets go of them by itself)
    private static void keys(boolean forward, boolean sprint, boolean sneak, boolean jump) {
        var options = Minecraft.getInstance().options;
        options.keyUp.setDown(forward);
        options.keySprint.setDown(sprint);
        options.keyShift.setDown(sneak);
        options.keyJump.setDown(jump);
    }

    // NTM's own clocks, for the end
    private static java.util.function.LongSupplier ntmNow, ntmMillis;

    // the timer's first fixed frame has run: the trace's, the mod's and NTM's clocks from it on
    private static void clocks() {
        origin = FixedStep.now();
        if (ntmNow == null) {
            ntmNow = com.hbm.util.GameTime.CLIENT_NOW;
            ntmMillis = com.hbm.util.GameTime.CLIENT_MILLIS;
        }
        Trace.client(() -> (FixedStep.now() - origin) / 50L, () -> (FixedStep.now() - origin) % 50L / 50.0);
        // NTM's animations run on the same frames: its clock (com.hbm.util.GameTime) from the fixed one, going on from
        // where it was; its tick clock on the ticks' frames
        long ntm = com.hbm.util.GameTime.now() - FixedStep.now();
        com.hbm.util.GameTime.CLIENT_NOW = () -> FixedStep.now() + ntm;
        com.hbm.util.GameTime.CLIENT_MILLIS = () -> FixedStep.now() + ntm - Math.floorMod(FixedStep.now() - origin, 50L);
        GunClock.use(() -> FixedStep.now() * 1_000_000L);
    }

    // the server puts the gun in hand, drawn and idle; the client waits for it and for the server's draw to end
    private static void give() {
        given = false;
        Item item = guns.get(gun);
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
            p.setGameMode(GameType.CREATIVE);
            p.getAbilities().flying = !HOLD;
            p.onUpdateAbilities();
            place(server, p);
            ItemStack stack = StandNtm.bound(new ItemStack(item));
            GunBaseNTItem.setIsDrawn(stack, true);
            GunBaseNTItem.setIsEquipped(stack, true);
            GunBaseNTItem.setState(stack, 0, GunBaseNTItem.GunState.IDLE);
            GunBaseNTItem.setTimer(stack, 0, 0);
            if (ammo.get(gun) >= 0) load(stack, ammo.get(gun));
            //? if >=26 {
            p.getInventory().setSelectedSlot(0);
            //?} else {
            /*p.getInventory().selected = 0;
            *///?}
            p.setItemInHand(InteractionHand.MAIN_HAND, stack);
            if (ARMOR != null) wear(server, p, ARMOR.split(":")[0]);
            if (WALLS) wall(server.overworld(), false);
            given = true;
        });
        walled = false;
        wait = -1;
    }

    private static void place(net.minecraft.server.MinecraftServer server, ServerPlayer p) {
        //? if >=26 {
        p.teleportTo(server.overworld(), 8.5, 110, 8.5, java.util.Set.of(), 0, 0, false);
        //?} else {
        /*p.teleportTo(server.overworld(), 8.5, 110, 8.5, java.util.Set.of(), 0, 0);
        *///?}
    }

    private static void wall(net.minecraft.server.level.ServerLevel level, boolean up) {
        var state = (up ? net.minecraft.world.level.block.Blocks.STONE : net.minecraft.world.level.block.Blocks.AIR).defaultBlockState();
        for (int x = -2; x <= 2; x++) for (int y = -2; y <= 3; y++) level.setBlock(WALL.offset(x, y, 0), state, 2);
    }

    // the client has the wall
    private static boolean wallSeen() {
        var level = Minecraft.getInstance().level;
        return level != null && level.getBlockState(WALL.offset(2, 3, 0)).is(net.minecraft.world.level.block.Blocks.STONE);
    }

    private static boolean readyAtWall(net.minecraft.client.player.LocalPlayer player) {
        look(player, 0F, 0F);
        aim(0F);
        if (!walled) {
            walled = true;
            atWall = 0;
            var server = Minecraft.getInstance().getSingleplayerServer();
            wallLost = false;
            server.execute(() -> {
                place(server, server.getPlayerList().getPlayers().getFirst());
                wall(server.overworld(), true);
            });
        }
        return wallSeen() && ++atWall > AT_WALL;
    }

    // the gun loaded with the n-th ammo its magazine takes
    private static void load(ItemStack stack, int n) {
        var magazine = NtmApi.receivers(((GunBaseNTItem) stack.getItem()).getConfig(stack, 0), stack)[0].getMagazine(stack);
        if (magazine instanceof com.hbm.items.weapon.sedna.mags.MagazineSingleTypeBase m && n < m.acceptedBullets.size()) {
            m.setType(stack, m.acceptedBullets.get(n));
            int k = rounds.get(gun);
            m.setAmount(stack, Math.max(1, k));
            if (k > 0) m.setAmountBeforeReload(stack, k);
        } else ClientSmoke.check(false, "сценарий: у " + id() + " нет патрона " + n);
    }

    static void frame() {
        //? if >=26 {
        if (LIVE) return; // it looks at the frames itself
        if (NAME.equals("draws")) {
            DrawScenario.frame();
            return;
        }
        //?}
        if (done) return;
        Minecraft mc = Minecraft.getInstance();
        var player = mc.player;
        if (player == null) return;
        // between two parts and while a gun is given the player stands
        if (HOLD && (next >= 0 || wait != 0)) keys(false, false, false, false);
        // a part starts on a tick's first frame, so its ticks fall on the same frames in every run
        if (next >= 0) {
            if (PARTS[next].equals("wall") && !readyAtWall(player)) return;
            if (FixedStep.aligned()) {
                int p = next;
                next = -1;
                begin(p);
            }
            return;
        }
        if (wait == -2) {
            if (FixedStep.fresh()) return;
            clocks();
            give();
            return;
        }
        if (wait != 0) {
            // setting up: nothing is written
            if (wait < 0 && given && player.getMainHandItem().getItem() == guns.get(gun) && !(WALLS && wallSeen())) wait = SETTLE_FRAMES;
            if (wait > 0 && --wait == 0) next = from(player, 0);
            return;
        }
        frame++;
        long now = System.nanoTime();
        frameNanos += now - last;
        last = now;
        layerNanos += ArmLayers.takeNanos();
        play(mc, player);
        if (finished() || frame >= MAX_FRAMES) {
            if (frame >= MAX_FRAMES) ClientSmoke.check(false, "сценарий: " + id() + " " + PARTS[part] + " не кончился за " + MAX_FRAMES + " кадров");
            Trace.recording = false;
            if (ARMOR != null) GunFeel.LOGGER.info("armbench armor={} armArmor={} gun={} part={} frames={} frameMs={} layersMs={}", ARMOR,
                    Config.armArmor, id(), PARTS[part], frame, frameNanos / 1e6 / frame, layerNanos / 1e6 / frame);
            next = from(player, part + 1);
            if (next >= 0) return;
            if (++gun < guns.size()) give();
            else end();
        }
    }

    // the first part from p on that the held gun has, -1 = none; the trace and the log name each one left out
    private static int from(net.minecraft.client.player.LocalPlayer player, int p) {
        ItemStack stack = player.getMainHandItem();
        GunBaseNTItem item = (GunBaseNTItem) stack.getItem();
        for (; p < PARTS.length; p++) {
            String why = AIMED.contains(PARTS[p]) && !AimButton.aims(item, stack) ? "does not aim"
                    : PARTS[p].equals("double") && !twoAtOnce(item, stack) ? "no two shots at once" : null;
            if (why == null) return p;
            Trace.recording = true;
            TestLog.c(-1, "skipped", "gun", id(), "part", PARTS[p], "why", why);
            Trace.recording = false;
            GunFeel.LOGGER.info("сценарий: {} {} пропущено: {}", id(), PARTS[p], why);
        }
        return -1;
    }

    // one of its keys fires more than once in a tick (the SPAS-12, the double barrels, the Fliegerfaust)
    private static boolean twoAtOnce(GunBaseNTItem item, ItemStack stack) {
        return KeyShots.secondTrigger(item.getConfig(stack, 0).getPressSecondary(stack));
    }

    // a part begins: the view straight, not aiming, the seeds and the trace's time from zero
    private static void begin(int p) {
        part = p;
        frame = 0;
        var player = Minecraft.getInstance().player;
        look(player, 0F, 0F);
        player.xBob = player.xBobO = player.yBob = player.yBobO = 0F;
        aim(0F);
        Rng.seed(Trace.DEFAULT_SEED + gun * 100L + p);
        origin = FixedStep.now();
        Trace.recording = true;
        last = System.nanoTime();
        frameNanos = layerNanos = 0L;
        ArmLayers.takeNanos();
        if (ammo.get(gun) >= 0) TestLog.c(-1, "segment", "gun", id(), "ammo", ammo.get(gun), "part", PARTS[p]);
        else TestLog.c(-1, "segment", "gun", id(), "part", PARTS[p]);
        play(Minecraft.getInstance(), player);
    }

    private static void play(Minecraft mc, net.minecraft.client.player.LocalPlayer player) {
        int f = frame;
        if (HOLD) {
            String now = PARTS[part];
            boolean runs = now.equals("run") || now.equals("runads");
            keys(runs || now.equals("walk") || now.equals("sneak") || now.equals("jump") || now.equals("adswalk"), runs, now.equals("sneak"),
                    now.equals("jump") && f % 80 >= 20 && f % 80 < 30);
        }
        switch (PARTS[part]) {
            case "equip" -> { if (f == 0) sedna(player, GunAnimation.EQUIP, 0); }
            case "turn" -> {
                // 60 degrees right and 30 up over 30 frames, held, then back: the sway's input
                float k = f < 30 ? f / 30F : f < 60 ? 1F : Math.max(0F, 1F - (f - 60) / 30F);
                look(player, -30F * k, 60F * k);
            }
            // the hand pose of 26.2 is set in the world: the arms and what they wear seen with the camera turned
            case "yawL" -> look(player, 30F, 135F);
            case "yawR" -> look(player, -30F, -135F);
            case "ads" -> aim(f < 20 ? f / 20F : f < 40 ? 1F : Math.max(0F, 1F - (f - 40) / 20F));
            case "adswalk" -> aim(f < 20 ? f / 20F : f < 180 ? 1F : Math.max(0F, 1F - (f - 180) / 20F));
            // into the sights out of a run, the keys still held
            case "runads" -> aim(f < 200 ? 0F : f < 220 ? (f - 200) / 20F : f < 260 ? 1F : Math.max(0F, 1F - (f - 260) / 20F));
            // 120 degrees to a side and 25 up or down in 100 ms, all four ways and back
            case "flick" -> flick(player, f);
            case "adsflick" -> {
                aim(f < 20 ? f / 20F : f < 260 ? 1F : Math.max(0F, 1F - (f - 260) / 20F));
                flick(player, f - 20);
            }
            // at the wall: held, into the sights and out (a gun that aims), then the view turned away from it and back
            case "wall" -> {
                // moved off its place, or the wall gone: the part shows no gun at a wall, the run is no good
                if (!wallLost && (!wallSeen() || Math.abs(player.getX() - 8.5) > 0.01 || Math.abs(player.getZ() - 8.5) > 0.01)) {
                    wallLost = true;
                    ClientSmoke.check(false, "сценарий: " + id() + ": игрок не у стены, " + player.position());
                }
                if (AimButton.aims((GunBaseNTItem) player.getMainHandItem().getItem(), player.getMainHandItem()))
                    aim(f < 40 ? 0F : f < 60 ? (f - 40) / 20F : f < 90 ? 1F : Math.max(0F, 1F - (f - 90) / 20F));
                look(player, 0F, 90F * (f < 130 ? 0F : f < 140 ? (f - 130) / 10F : f < 170 ? 1F : Math.max(0F, 1F - (f - 170) / 10F)));
            }
            case "shot" -> { if (f == 0) sedna(player, GunAnimation.CYCLE, 0); }
            case "burst" -> {
                int g = Math.max(10, gap(player));
                if (f <= 2 * g && f % g == 0) sedna(player, GunAnimation.CYCLE, f);
            }
            case "double" -> {
                if (f == 0) for (int k = 0; k < 2; k++) sedna(player, GunAnimation.CYCLE, k);
            }
            // the trigger held for three seconds: the kick of many shots adds up past what a burst shows
            case "spray" -> { if (f < 300 && f % gap(player) == 0) sedna(player, GunAnimation.CYCLE, f); }
            case "adsspray" -> {
                aim(f < 20 ? f / 20F : f < 320 ? 1F : Math.max(0F, 1F - (f - 320) / 20F));
                if (f >= 20 && f < 320 && (f - 20) % gap(player) == 0) sedna(player, GunAnimation.CYCLE, f);
            }
            case "reload" -> { if (f == 0) sedna(player, GunAnimation.RELOAD, 0); }
            case "inspect" -> { if (f == 0) sedna(player, GunAnimation.INSPECT, 0); }
            case "reload_cycle" -> { if (f == 0) sedna(player, GunAnimation.RELOAD_CYCLE, 0); }
            case "reload_end" -> { if (f == 0) sedna(player, GunAnimation.RELOAD_END, 0); }
            case "jammed" -> { if (f == 0) sedna(player, GunAnimation.JAMMED, 0); }
            case "dry" -> { if (f == 0) sedna(player, GunAnimation.CYCLE_DRY, 0); }
            // NTM moves some bolts less in the sights
            case "aimshot", "aimdry" -> {
                aim(1F);
                // the gun's own mark too: its animation asks that. The last parts of a gun, the next one comes without it
                GunBaseNTItem.setIsAiming(player.getMainHandItem(), true);
                if (f == 0) sedna(player, PARTS[part].equals("aimshot") ? GunAnimation.CYCLE : GunAnimation.CYCLE_DRY, 0);
            }
            default -> { }
        }
    }

    private static boolean finished() {
        int f = frame;
        return switch (PARTS[part]) {
            case "idle" -> f >= 30;
            case "yawL", "yawR" -> f >= 20;
            case "turn" -> f >= 100;
            case "ads" -> f >= 70;
            case "walk", "sneak", "adswalk" -> f >= 200;
            case "run", "runads" -> f >= 300;
            case "jump", "flick", "wall" -> f >= 240;
            case "adsflick" -> f >= 280;
            case "burst" -> f >= 2 * Math.max(10, gap(Minecraft.getInstance().player)) + 10 && settled();
            case "spray" -> f >= 300 && settled();
            case "adsspray" -> f >= 340 && settled();
            default -> f >= 10 && settled();
        };
    }

    // the frames between two shots of the held gun by its own delay (ticks)
    private static int gap(net.minecraft.client.player.LocalPlayer player) {
        ItemStack stack = player.getMainHandItem();
        var receivers = NtmApi.receivers(((GunBaseNTItem) stack.getItem()).getConfig(stack, 0), stack);
        int ticks = receivers == null || receivers.length == 0 ? 1 : Math.max(1, receivers[0].getDelayAfterFire(stack));
        return ticks * (int) (50L / FixedStep.STEP_MS);
    }

    // NTM's animation over, the kick and the camera back
    private static boolean settled() {
        boolean over = NtmClient.clip() == null || NtmClient.writtenMillis() > NtmClient.clipMillis();
        return over && ModelRecoil.over() && CameraRecoil.idle();
    }

    // NTM's animation as from the server's packet; a shot's random draws (the gun's recoil, NTM's flash) seeded
    private static void sedna(net.minecraft.client.player.LocalPlayer player, GunAnimation type, int k) {
        long seed = Trace.DEFAULT_SEED + gun * 10_000L + part * 100L + k;
        player.getRandom().setSeed(seed);
        player.level().getRandom().setSeed(seed);
        // a gun without animations (the fire extinguisher): NTM sends it none, its packet handler would fail
        ItemStack stack = player.getMainHandItem();
        if (((GunBaseNTItem) stack.getItem()).getConfig(stack, 0).getAnims(stack) == null) {
            TestLog.c(-1, "anim", "type", type, "none", true);
            return;
        }
        TestLog.c(-1, "anim", "type", type);
        StandNtm.animation(player, type);
    }

    private static void flick(net.minecraft.client.player.LocalPlayer player, int f) {
        int way = Math.clamp(f / 60, 0, 3), t = Math.clamp(f - way * 60, 0, 59);
        float k = t < 10 ? t / 10F : t < 30 ? 1F : Math.max(0F, 1F - (t - 30) / 10F);
        look(player, (way < 2 ? 25F : -25F) * k, (way % 2 == 0 ? 120F : -120F) * k);
    }

    // the stand's armour, all four pieces
    private static void wear(net.minecraft.server.MinecraftServer server, ServerPlayer p, String set) {
        net.minecraft.world.entity.EquipmentSlot[] slots = {net.minecraft.world.entity.EquipmentSlot.HEAD,
                net.minecraft.world.entity.EquipmentSlot.CHEST, net.minecraft.world.entity.EquipmentSlot.LEGS,
                net.minecraft.world.entity.EquipmentSlot.FEET};
        String[] ids = switch (set) {
            case "vanilla" -> new String[] {"minecraft:leather_helmet", "minecraft:leather_chestplate", "minecraft:leather_leggings", "minecraft:leather_boots"};
            case "hazmat" -> new String[] {"hbm:hazmat_helmet", "hbm:hazmat_plate", "hbm:hazmat_legs", "hbm:hazmat_boots"};
            case "trench" -> new String[] {"hbm:trenchmaster_helmet", "hbm:trenchmaster_plate", "hbm:trenchmaster_legs", "hbm:trenchmaster_boots"};
            case "t51" -> new String[] {"hbm:t51_helmet", "hbm:t51_plate", "hbm:t51_legs", "hbm:t51_boots"};
            default -> new String[4];
        };
        for (int k = 0; k < 4; k++) {
            ItemStack stack = ItemStack.EMPTY;
            if (ids[k] != null) {
                Item item = item(Identifier.parse(ids[k]));
                if (item == net.minecraft.world.item.Items.AIR) ClientSmoke.check(false, "сценарий: нет брони " + ids[k]);
                else stack = new ItemStack(item);
            }
            if (set.equals("vanilla") && !stack.isEmpty()) {
                //? if >=26 {
                stack.set(net.minecraft.core.component.DataComponents.DYED_COLOR, new net.minecraft.world.item.component.DyedItemColor(0xB02E26));
                stack.set(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
                var reg = server.registryAccess();
                stack.set(net.minecraft.core.component.DataComponents.TRIM, new net.minecraft.world.item.equipment.trim.ArmorTrim(
                        reg.lookupOrThrow(net.minecraft.core.registries.Registries.TRIM_MATERIAL).getOrThrow(net.minecraft.world.item.equipment.trim.TrimMaterials.GOLD),
                        reg.lookupOrThrow(net.minecraft.core.registries.Registries.TRIM_PATTERN).getOrThrow(net.minecraft.world.item.equipment.trim.TrimPatterns.SENTRY)));
                //?} else {
                /*stack.set(net.minecraft.core.component.DataComponents.DYED_COLOR, new net.minecraft.world.item.component.DyedItemColor(0xB02E26, true));
                stack.set(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
                var reg = server.registryAccess();
                stack.set(net.minecraft.core.component.DataComponents.TRIM, new net.minecraft.world.item.armortrim.ArmorTrim(
                        reg.lookupOrThrow(net.minecraft.core.registries.Registries.TRIM_MATERIAL).getOrThrow(net.minecraft.world.item.armortrim.TrimMaterials.GOLD),
                        reg.lookupOrThrow(net.minecraft.core.registries.Registries.TRIM_PATTERN).getOrThrow(net.minecraft.world.item.armortrim.TrimPatterns.SENTRY)));
                *///?}
            }
            p.setItemSlot(slots[k], stack);
        }
        TestLog.c(-1, "armor", "set", set, "power", PowerArmor.worn(p), "armArmor", Config.armArmor);
    }

    private static Item item(Identifier id) {
        //? if >=26 {
        return BuiltInRegistries.ITEM.getValue(id);
        //?} else {
        /*return BuiltInRegistries.ITEM.get(id);
        *///?}
    }

    private static void look(net.minecraft.client.player.LocalPlayer player, float pitch, float yaw) {
        player.setXRot(pitch);
        player.xRotO = pitch;
        player.setYRot(yaw);
        player.yRotO = yaw;
    }

    private static void aim(float k) {
        NtmClient.setAim(k, k);
    }

    private static String id() {
        return BuiltInRegistries.ITEM.getKey(guns.get(gun)).toString();
    }

    private static void end() {
        done = true;
        Trace.recording = false;
        if (HOLD) keys(false, false, false, false);
        FixedStep.stop();
        GunClock.use(null);
        // put back by hand: NTM's own install() is for once a game, Crankshaft throws at a second
        if (ntmNow != null) {
            com.hbm.util.GameTime.CLIENT_NOW = ntmNow;
            com.hbm.util.GameTime.CLIENT_MILLIS = ntmMillis;
        }
        ClientSmoke.check(!guns.isEmpty(), "сценарий " + NAME + ": пушек сыграно " + guns.size());
        ClientSmoke.finish();
    }
}
