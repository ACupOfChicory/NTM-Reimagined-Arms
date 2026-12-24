package acup.gunfeel;

import java.util.ArrayList;
import java.util.List;

import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import com.hbm.render.anim.AnimationEnums.GunAnimation;
import com.hbm.render.anim.HbmAnimations;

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
// view, aiming in and out, one shot, a burst of three, reload and inspect. NTM plays each animation as from the
// server's packet (HbmAnimationPayload.handleSedna, which also runs the gun's recoil); the mod draws arms, kick and
// camera as in a game. Only the client's lines while a part plays go into the trace, with the time since the part
// began: two runs give the same trace (tools/trace_diff.py), and a port's run the same numbers.
//   -Dntmgunfeel.scenario=arms            on (with -Dntmgunfeel.trace); draws: the guns taken by the slot (DrawScenario);
//                                         ends: only RELOAD_CYCLE, RELOAD_END and JAMMED, which some guns play after RELOAD;
//                                         work: what is worked by hand after a shot, a dry one and a jam: from the hip and aimed;
//                                         hold: the gun only held and aimed by a player who moves on the ground (walks,
//                                         runs, sneaks, jumps, turns the view fast, aims out of a run), for
//                                         tools/hand_check.py's "cut"; the jump's sway goes by the real clock on a
//                                         thread of its own (JumpingSway), so two runs differ after a jump
//                                         game: the keys pressed on the server, all in real time (GameScenario);
//   -Dntmgunfeel.scenarioGuns=<id,...>    the guns (default: GUNS); "all": every NTM gun of the game;
//                                         <id>#<n>: loaded with the n-th ammo its magazine takes (0 the first), one round;
//                                         <id>#<n>*<k>: with k rounds, as many in it as its reload began too (a gun not empty)
//   -Dntmgunfeel.scenarioArmor=<set>[:off][:short] the armour stand (ArmLayers, PowerArmor): the player in a set
//                                         (none; vanilla: dyed leather, a gold trim, a glint; hazmat; trench: NTM's
//                                         Trenchmaster; t51: power armour), held still at the hip, at a turned camera
//                                         both ways, aiming, one shot. ":off": armArmor off; ":short": armLength 0.5 at
//                                         a fixed thickness of 1, so the arm is cut. The time of each part's frames
//                                         and of the arm layers goes to the log ("armbench").
final class TraceScenario {
    private static final String NAME = System.getProperty("ntmgunfeel.scenario");
    static final String GUNS = "hbm:gun_uzi,hbm:gun_g3,hbm:gun_henry,hbm:gun_light_revolver,hbm:gun_spas12,hbm:gun_maresleg";
    private static final String ARMOR = System.getProperty("ntmgunfeel.scenarioArmor");
    private static final String[] PARTS = ARMOR != null ? new String[] {"equip", "idle", "yawL", "yawR", "ads", "shot"}
            : "ends".equals(NAME) ? new String[] {"reload_cycle", "reload_end", "jammed"}
            : "work".equals(NAME) ? new String[] {"shot", "dry", "jammed", "aimshot", "aimdry"}
            : "hold".equals(NAME) ? new String[] {"idle", "walk", "run", "sneak", "jump", "flick", "ads", "adswalk", "adsflick", "runads", "shot", "burst"}
            : new String[] {"equip", "idle", "turn", "ads", "shot", "burst", "reload", "inspect"};
    private static final int MAX_FRAMES = 1500, SETTLE_FRAMES = 250;
    // hold: the strip the player walks along (its top at the height every scenario plays at), blocks along z
    private static final int STRIP = 90;

    private static final boolean HOLD = "hold".equals(NAME);

    private static final List<Item> guns = new ArrayList<>();
    private static final List<Integer> ammo = new ArrayList<>(); // beside guns: which ammo it is loaded with, -1 = as given
    private static final List<Integer> rounds = new ArrayList<>(); // beside guns: how many of them, 0 = one, the reload's count left alone
    private static int gun, part, frame, wait, next = -1;
    private static long origin, last, frameNanos, layerNanos;
    private static boolean given, done;

    private TraceScenario() {
    }

    static boolean enabled() {
        return Trace.ON && NAME != null && !NAME.isBlank();
    }

    // the whole run's limit (ClientSmoke): a gun plays in about 20 s, all 80 or so in half an hour
    static long timeout() {
        return 900_000_000_000L + ("game".equals(NAME) ? 100_000_000_000L : 60_000_000_000L) * guns.size();
    }

    static void start() {
        String list = System.getProperty("ntmgunfeel.scenarioGuns", GUNS).trim();
        if (list.equals("all")) {
            BuiltInRegistries.ITEM.keySet().stream().filter(k -> k.getNamespace().equals("hbm")).sorted()
                    .map(k -> BuiltInRegistries.ITEM.getValue(k)).filter(i -> i instanceof ItemGunBaseNT).forEach(i -> {
                        guns.add(i);
                        ammo.add(-1);
                        rounds.add(0);
                    });
        } else {
            for (String id : list.split(",")) {
                String[] named = id.trim().split("#");
                var item = BuiltInRegistries.ITEM.get(Identifier.parse(named[0]));
                if (item.isPresent() && item.get().value() instanceof ItemGunBaseNT) {
                    guns.add(item.get().value());
                    String[] load = named.length > 1 ? named[1].split("\\*") : new String[] {"-1"};
                    ammo.add(Integer.parseInt(load[0]));
                    rounds.add(load.length > 1 ? Integer.parseInt(load[1]) : 0);
                } else ClientSmoke.check(false, "сценарий: нет пушки " + id);
            }
        }
        if (NAME.equals("game")) {
            GameScenario.start(guns);
            return;
        }
        if (NAME.equals("draws")) {
            DrawScenario.start(guns);
            return;
        }
        // in the run's own settings file: the values are applied again with each gun
        try {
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
        Trace.scenario = true;
        Trace.recording = false;
        FixedStep.start();
        gun = 0;
        wait = -2;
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

    // the timer's first fixed frame has run: the trace's, the mod's and NTM's clocks from it on
    private static void clocks() {
        origin = FixedStep.now();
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
            p.teleportTo(server.overworld(), 8.5, 110, 8.5, java.util.Set.of(), 0, 0, false);
            ItemStack stack = new ItemStack(item);
            //? if <26 {
            /*// 1.21.1: a corrupted gun without its mark is inert: NTM plays its animations but draws nothing, so the trace
            // had no arms and no parts, and passed
            if (stack.getItem() instanceof ItemGunBaseNT g && g.isInert(stack)) ItemGunBaseNT.setCorruptedMeta(stack);
            *///?}
            ItemGunBaseNT.setIsDrawn(stack, true);
            ItemGunBaseNT.setIsEquipped(stack, true);
            ItemGunBaseNT.setState(stack, 0, ItemGunBaseNT.GunState.IDLE);
            ItemGunBaseNT.setTimer(stack, 0, 0);
            if (ammo.get(gun) >= 0) load(stack, ammo.get(gun));
            p.getInventory().setSelectedSlot(0);
            p.setItemInHand(InteractionHand.MAIN_HAND, stack);
            if (ARMOR != null) wear(server, p, ARMOR.split(":")[0]);
            given = true;
        });
        wait = -1;
    }

    // the gun loaded with the n-th ammo its magazine takes
    private static void load(ItemStack stack, int n) {
        var magazine = ((ItemGunBaseNT) stack.getItem()).getConfig(stack, 0).getReceivers(stack)[0].getMagazine(stack);
        if (magazine instanceof com.hbm.items.weapon.sedna.mags.MagazineSingleTypeBase m && n < m.acceptedBullets.size()) {
            m.setType(stack, m.acceptedBullets.get(n));
            int k = rounds.get(gun);
            m.setAmount(stack, Math.max(1, k));
            if (k > 0) m.setAmountBeforeReload(stack, k);
        } else ClientSmoke.check(false, "сценарий: у " + id() + " нет патрона " + n);
    }

    static void frame() {
        if (NAME.equals("game")) return; // it looks at the frames itself
        if (NAME.equals("draws")) {
            DrawScenario.frame();
            return;
        }
        if (done) return;
        Minecraft mc = Minecraft.getInstance();
        var player = mc.player;
        if (player == null) return;
        // between two parts and while a gun is given the player stands
        if (HOLD && (next >= 0 || wait != 0)) keys(false, false, false, false);
        // a part starts on a tick's first frame, so its ticks fall on the same frames in every run
        if (next >= 0) {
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
            if (wait < 0 && given && player.getMainHandItem().getItem() == guns.get(gun)) wait = SETTLE_FRAMES;
            if (wait > 0 && --wait == 0) next = 0;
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
            if (part + 1 < PARTS.length) next = part + 1;
            else if (++gun < guns.size()) give();
            else end();
        }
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
            case "shot" -> { if (f == 0) sedna(player, GunAnimation.CYCLE, 0); }
            case "burst" -> { if (f == 0 || f == 10 || f == 20) sedna(player, GunAnimation.CYCLE, f); }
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
                ItemGunBaseNT.setIsAiming(player.getMainHandItem(), true);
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
            case "jump", "flick" -> f >= 240;
            case "adsflick" -> f >= 280;
            case "burst" -> f >= 30 && settled();
            default -> f >= 10 && settled();
        };
    }

    // NTM's animation over, the kick and the camera back
    private static boolean settled() {
        HbmAnimations.Animation anim = HbmAnimations.getRelevantAnim(0);
        boolean over = anim == null || anim.animation == null
                || com.hbm.util.GameTime.now() - anim.startMillis > anim.animation.getDuration();
        return over && ModelRecoil.over() && CameraRecoil.idle();
    }

    // NTM's animation as from the server's packet; a shot's random draws (the gun's recoil, NTM's flash) seeded
    private static void sedna(net.minecraft.client.player.LocalPlayer player, GunAnimation type, int k) {
        long seed = Trace.DEFAULT_SEED + gun * 10_000L + part * 100L + k;
        player.getRandom().setSeed(seed);
        player.level().getRandom().setSeed(seed);
        // a gun without animations (the fire extinguisher): NTM sends it none, its packet handler would fail
        ItemStack stack = player.getMainHandItem();
        if (((ItemGunBaseNT) stack.getItem()).getConfig(stack, 0).getAnims(stack) == null) {
            TestLog.c(-1, "anim", "type", type, "none", true);
            return;
        }
        TestLog.c(-1, "anim", "type", type);
        com.hbm.packet.toclient.HbmAnimationPayload.handleSedna(player, player.getMainHandItem(), player.getInventory().getSelectedSlot(), type, 0, 0);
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
                var item = BuiltInRegistries.ITEM.get(Identifier.parse(ids[k]));
                if (item.isEmpty()) ClientSmoke.check(false, "сценарий: нет брони " + ids[k]);
                else stack = new ItemStack(item.get().value());
            }
            if (set.equals("vanilla") && !stack.isEmpty()) {
                stack.set(net.minecraft.core.component.DataComponents.DYED_COLOR, new net.minecraft.world.item.component.DyedItemColor(0xB02E26));
                stack.set(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
                var reg = server.registryAccess();
                stack.set(net.minecraft.core.component.DataComponents.TRIM, new net.minecraft.world.item.equipment.trim.ArmorTrim(
                        reg.lookupOrThrow(net.minecraft.core.registries.Registries.TRIM_MATERIAL).getOrThrow(net.minecraft.world.item.equipment.trim.TrimMaterials.GOLD),
                        reg.lookupOrThrow(net.minecraft.core.registries.Registries.TRIM_PATTERN).getOrThrow(net.minecraft.world.item.equipment.trim.TrimPatterns.SENTRY)));
            }
            p.setItemSlot(slots[k], stack);
        }
        TestLog.c(-1, "armor", "set", set, "power", PowerArmor.worn(p), "armArmor", Config.armArmor);
    }

    private static void look(net.minecraft.client.player.LocalPlayer player, float pitch, float yaw) {
        player.setXRot(pitch);
        player.xRotO = pitch;
        player.setYRot(yaw);
        player.yRotO = yaw;
    }

    private static void aim(float k) {
        ItemGunBaseNT.prevAimingProgress = ItemGunBaseNT.aimingProgress = k;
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
        com.hbm.client.ClientGameTime.install();
        ClientSmoke.check(!guns.isEmpty(), "сценарий " + NAME + ": пушек сыграно " + guns.size());
        ClientSmoke.finish();
    }
}
