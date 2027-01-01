package acup.ntmarms;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import com.hbm.entity.effect.FireLingeringEntity;
import com.hbm.handler.KeybindType;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.items.weapon.sedna.factory.XFactory556mm;
import com.hbm.items.weapon.sedna.factory.XFactory762mm;
import com.hbm.items.weapon.sedna.factory.XFactoryAccelerator;
import com.hbm.items.weapon.sedna.factory.XFactoryEnergy;
import com.hbm.items.weapon.sedna.factory.XFactoryFlamer;
import com.hbm.items.weapon.sedna.mags.Magazine;
import com.mojang.blaze3d.platform.NativeImage;

import acup.ntmarms.smoke.SmokeClouds;
import acup.ntmarms.smoke.SmokeKind;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * runCheckClient -Pframes=[dir]: the same scenes in every Minecraft version the mod is built for, for tools/frame_diff.py
 * to find what a port draws otherwise. One room, one camera, the frame timer fixed (FixedStep: five frames a tick) and
 * the server held in step with the client: a server tick is let go on a client tick's frame, and the client goes on
 * when its packets are in, so an effect is as old on the same frame of every run, however slow the machine is.
 *
 * A scene: the room made anew, the gun in hand, a frame of each view before anything happens ("bg"), the trigger, then
 * frames at set times. An effect is what differs from its own version's bg, so the versions' light and block shading do
 * not count. Each scene runs -PframeRuns times with other seeds: how much the runs differ is the scene's noise.
 *
 * [dir]/[scene]-r[run]-[view]-bg.png and -f[frame].png, [dir]/frames.tsv last (no file: the run did not finish).
 * -PframeScenes=[name,...]: these scenes only; "all-*": those whose names begin so, "all-*#2/5": every fifth of them from the
 * second, for a run is over in eight minutes. -PframeFault=[key]=[value],...: settings of the mod changed for the run,
 * a fault made on purpose to see that the comparison finds it.
 */
final class FrameStand {
    private static final String DIR = System.getProperty("ntmarms.frames", "");
    static final boolean ENABLED = !DIR.isBlank();
    static final long TIMEOUT = 3_000_000_000_000L;
    private static final int RUNS = Integer.getInteger("ntmarms.frameRuns", 3);
    static final int Y = 100, WALL_Z = 16, PER_TICK = (int) (50L / FixedStep.STEP_MS);
    private static final long SEED = 71294L;
    // nothing moves the camera or the gun but the scene: what is left in the picture is the effect
    private static final String[] STILL = {"cameraScale=0", "cameraShake=0", "modelKick=0", "ntmRecoilAnim=0"};

    record View(String name, double x, double y, double z, float yaw, float pitch) {
    }

    /** Something the server does on that frame of a scene (a tick's first), or, with here, the client. */
    record Act(int frame, Consumer<ServerLevel> what, Runnable here) {
        Act(int frame, Consumer<ServerLevel> what) {
            this(frame, what, null);
        }

        static Act here(int frame, Runnable what) {
            return new Act(frame, null, what);
        }
    }

    /**
     * A scene. gun null: empty hands. ammo null: what the gun's magazine takes first. before: put in the room before the
     * "bg" frames; acts: what happens after them; frames: those taken of the gun's view, which is from, then wallFrames of
     * the wall's. sky: noon, midnight, rain, clouds (noon with them). hud: drawn.
     */
    record Scene(String name, String gun, BulletConfig ammo, Consumer<ServerLevel> before, List<Act> acts,
            int[] frames, int[] wallFrames, String sky, boolean hud, View from) {
        Scene(String name, String gun, BulletConfig ammo, Consumer<ServerLevel> before, List<Act> acts, int[] frames,
                int[] wallFrames, String sky, boolean hud) {
            this(name, gun, ammo, before, acts, frames, wallFrames, sky, hud, GUN);
        }
    }

    private static final View GUN = new View("gun", 0.5, Y, 0.5, 0F, 0F);
    // the same way as GUN with a narrow field of view (look): small things near
    private static final View ZOOM = new View("zoom", 1, Y, 0.5, 0F, 0F);
    private static final View WALL = new View("wall", 0.5, Y, WALL_Z - 2.5, 0F, 0F);
    private static final View DOWN = new View("down", 0.5, Y + 2, 0.5, 0F, 25F), RIGHT = new View("right", 0.5, Y, 0.5, -50F, 30F);

    private static List<Scene> scenes() {
        int[] shot = {1, 2, 3, 4, 6, 7, 8, 9, 10, 12, 20, 40}, burn = {10, 25, 50, 100, 150, 200, 300}, slow = {100, 200, 300, 400}, none = {};
        Consumer<ServerLevel> nothing = l -> { };
        List<Scene> all = new ArrayList<>();
        all.add(new Scene("shot", "hbm:gun_g3", XFactory762mm.r762_fmj, nothing, pull(0, 5), shot, new int[] {150}, "noon", false));
        BulletConfig[] fuels = {XFactoryFlamer.flame_diesel, XFactoryFlamer.flame_gas, XFactoryFlamer.flame_napalm, XFactoryFlamer.flame_balefire};
        String[] names = {"diesel", "gas", "napalm", "balefire"};
        for (int k = 0; k < fuels.length; k++)
            all.add(new Scene("flamer-" + names[k], "hbm:gun_flamer", fuels[k], nothing, spray(0, 150), burn, new int[] {330}, "noon", false));

        // fire, smoke and what is behind them; each alone first, so a fault of the pair is told from a fault of one
        Act fire = new Act(0, l -> fire(l, 0.5, Y, 8.5)), smoke = new Act(0, l -> smoke(l, 0.5, Y + 1.5, 11.5));
        all.add(new Scene("fire", null, null, nothing, List.of(fire), slow, none, "noon", false));
        all.add(new Scene("fire-night", null, null, FrameStand::lit, List.of(fire), slow, none, "midnight", false));
        all.add(new Scene("smoke", null, null, nothing, List.of(smoke), slow, none, "noon", false));
        int[] late = {350, 400, 500};
        all.add(new Scene("fire-before-smoke", null, null, nothing, List.of(smoke, new Act(200, l -> fire(l, 0.5, Y, 4.5))), late, none, "noon", false));
        all.add(new Scene("fire-behind-smoke", null, null, nothing, List.of(new Act(0, l -> puff(l, SmokeKind.SMOKE, Y + 1.5, 7)),
                new Act(200, l -> fire(l, 0.5, Y, 13.5))), late, none, "noon", false));
        all.add(new Scene("fire-in-smoke", null, null, nothing, List.of(smoke, new Act(200, l -> fire(l, 0.5, Y, 9.5))), late, none, "noon", false));
        // on a ledge, so that the flames stand in the bullet's way and before what is behind them
        List<Act> through = new ArrayList<>(List.of(new Act(0, l -> fire(l, 0.5, Y + 1, 8.5))));
        through.addAll(pull(200, 5));
        all.add(new Scene("shot-through-fire", "hbm:gun_g3", XFactory762mm.r762_fmj, l -> ledge(l, 8), through,
                new int[] {201, 202, 203, 204, 206, 207, 208, 209, 210, 220, 260, 300}, none, "noon", false));
        all.add(new Scene("things-behind-fire", null, null, l -> {
            ledge(l, 8);
            ledge(l, 11);
            things(l);
        }, List.of(new Act(0, l -> fire(l, 0.5, Y + 1, 8.5))), slow, none, "noon", false));
        all.add(new Scene("smoke-glass-particles", null, null, l -> {
            // stained: plain glass is translucent on 26.2 only, on 1.21.1 it is cut out and drawn with the solid blocks
            for (int x = -9; x <= 9; x++) for (int y = Y; y < Y + 8; y++) l.setBlock(new BlockPos(x, y, 6), stainedGlass(), 2);
        }, List.of(smoke, new Act(300, l -> l.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, 0.5, Y + 1.5, 4.0, 40, 1.0, 0.5, 0.3, 0.0))),
                new int[] {250, 320, 350, 400}, none, "noon", false));
        // the smoke is marched at a part of the screen's size: what is left of it beside the edges of what is cut out before it
        all.add(new Scene("smoke-edges", null, null, l -> {
            BlockState bars = Blocks.IRON_BARS.defaultBlockState().setValue(IronBarsBlock.EAST, true).setValue(IronBarsBlock.WEST, true);
            BlockState leaves = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
            for (int x = -4; x <= 4; x++) for (int y = Y; y < Y + 5; y++)
                l.setBlock(new BlockPos(x, y, 6), x < -1 ? bars : x > 1 ? leaves : Blocks.GLASS.defaultBlockState(), 2);
        }, List.of(smoke), new int[] {250, 300}, none, "noon", false));
        all.add(new Scene("smoke-rain", null, null, nothing, List.of(smoke), slow, none, "rain", false));
        // a creative player is never shocked
        all.add(new Scene("shock-hud", "hbm:gun_g3", XFactory762mm.r762_fmj, l -> player(l.getServer()).setGameMode(GameType.SURVIVAL),
                List.of(new Act(0, l -> {
                    if (!acup.ntmarms.shock.ShockServer.shock(player(l.getServer()))) throw new IllegalStateException("шок не начался");
                })), new int[] {10, 20, 40, 60, 100}, none, "noon", true));

        // the gas's clouds
        for (SmokeKind k : List.of(SmokeKind.WP, SmokeKind.WP_SHELL))
            all.add(new Scene("cloud-" + k.name(), null, null, nothing, List.of(new Act(0, l -> cloud(l, k))), slow, none, "noon", false));
        for (var k : acup.ntmarms.gl54.GrenadeKind.values()) {
            SmokeKind gas = acup.ntmarms.gas.GasGrenades.cloudOf(k);
            if (gas != null && gas != SmokeKind.SMOKE && gas != SmokeKind.WP && gas != SmokeKind.WP_SHELL)
                all.add(new Scene("gas-" + gas.name(), null, null, nothing, List.of(new Act(0, l -> cloud(l, gas))), slow, none, "noon", false));
        }

        // a pool shot from above: the splash, the rings, the round sinking; then the marks fire leaves on the floor
        all.add(new Scene("water-shot", "hbm:gun_g3", XFactory762mm.r762_fmj, FrameStand::pool, pull(0, 5),
                new int[] {4, 8, 12, 20, 40, 80, 140}, none, "noon", false, DOWN));
        all.add(new Scene("water-las", "hbm:gun_lasrifle", XFactoryEnergy.energy_las, FrameStand::pool, pull(0, 5),
                new int[] {2, 4, 8, 20, 60}, none, "noon", false, DOWN));
        all.add(new Scene("scorch", null, null, nothing, List.of(new Act(0, l -> fire(l, 0.5, Y, 5.5)), new Act(300, FrameStand::noFire)),
                new int[] {600}, none, "noon", false, DOWN));

        // beams, and tracers of a long burst; the casings lie to the right of the shooter
        all.add(new Scene("beam-las", "hbm:gun_lasrifle", XFactoryEnergy.energy_las, nothing, pull(0, 5), shot, new int[] {150}, "noon", false));
        all.add(new Scene("beam-tau", "hbm:gun_tau", XFactoryAccelerator.tau_uranium, nothing, pull(0, 5), shot, new int[] {150}, "noon", false));
        all.add(new Scene("beam-tesla", "hbm:gun_tesla_cannon", null, nothing, pull(0, 5), shot, new int[] {150}, "noon", false));
        all.add(new Scene("burst", "hbm:gun_minigun", null, nothing, pull(0, 150), burn, new int[] {330}, "noon", false));
        all.add(new Scene("casings", "hbm:gun_g3", XFactory762mm.r762_fmj, nothing, pull(0, 100), new int[] {20, 60, 100, 200, 400},
                none, "noon", false, RIGHT));

        // armour on mobs, by day and at night; the guns in first person before a shot, in it and after
        for (String set : List.of("t51", "hazmat", "trenchmaster", "dieselsuit"))
            all.add(new Scene("armor-" + set, null, null, l -> dressed(l, set), List.of(), new int[] {5}, none, "noon", false));
        all.add(new Scene("armor-t51-night", null, null, l -> dressed(l, "t51"), List.of(), new int[] {5}, none, "midnight", false));
        for (String gun : List.of("light_revolver", "heavy_revolver", "maresleg", "spas12", "uzi", "greasegun", "carbine", "m2", "minigun",
                "flamer_topaz", "panzerschreck", "lasrifle", "tau", "maresleg_akimbo"))
            all.add(new Scene("hand-" + gun, "hbm:gun_" + gun, null, nothing, pull(0, 5), new int[] {4, 8, 40}, none, "noon", false));

        // the HUD with the crosshair; the ammunition's menu; the sights; a hit's mark
        all.add(new Scene("hud", "hbm:gun_g3", XFactory762mm.r762_fmj, nothing, pull(0, 5), new int[] {4, 8, 20, 60}, none, "noon", true));
        all.add(new Scene("hud-uzi", "hbm:gun_uzi", null, nothing, pull(0, 40), new int[] {10, 40, 80}, none, "noon", true));
        all.add(new Scene("menu", "hbm:gun_g3", XFactory556mm.r556_fmj, nothing, List.of(new Act(0, FrameStand::rounds), Act.here(20, FrameStand::menu)),
                new int[] {25, 30, 80}, none, "noon", true));
        for (String gun : List.of("g3", "carbine", "heavy_revolver", "lasrifle"))
            all.add(new Scene("aim-" + gun, "hbm:gun_" + gun, null, nothing, List.of(new Act(0, l -> aim(l, true))), new int[] {5, 20, 80}, none,
                    "noon", true));
        all.add(new Scene("hit", "hbm:gun_g3", XFactory762mm.r762_fmj, l -> zombie(l, 0.5, 9.5), pull(0, 5), new int[] {4, 6, 8, 12, 20, 40}, none,
                "noon", true));
        overlays(all);
        QualityFrames.scenes(all);
        BotFrames.scenes(all);
        //? if >=26 {
        NextFrames.scenes(all, FAULTS);
        //?}
        return all;
    }

    // ---- What is drawn over what: one thing of the mod's, alone, with a row of see-through things before or behind it, and
    // the row alone, on the same frames of the same seed. tools/overlay_check.py asks of each cell what must hold in any
    // version: nothing is seen through stone, what stands behind glass is seen, what stands before it covers it, and the row
    // is itself wherever the thing is not. "0" at a name's end: without the row; "D": the room's walls and floor dark, which
    // tells how much of what is behind it a pane lets through, and a thing too: two grounds, two sums, and what the picture
    // of both must be is known to the pixel.
    private static final int ROW = 8;
    private static final View SKY = new View("sky", 0.5, Y, 0.5, 0F, -60F), WET = new View("wet", 0.5, Y + 1, 0.5, 0F, -10F);
    private static final int[] QUICK = {3, 5, 7, 8, 9, 10, 11}, FIRE = {100, 101}, CLOUD = {200, 201}, EVERY = {3, 5, 7, 8, 9, 10, 11, 100, 101, 200, 201};

    private static void overlays(List<Scene> all) {
        Consumer<ServerLevel> nothing = l -> { };
        SmokeKind gas = java.util.Arrays.stream(acup.ntmarms.gl54.GrenadeKind.values()).map(acup.ntmarms.gas.GasGrenades::cloudOf)
                .filter(k -> k != null && k != SmokeKind.SMOKE && k != SmokeKind.WP && k != SmokeKind.WP_SHELL).findFirst().orElseThrow();
        for (String end : List.of("", "0")) {
            boolean with = end.isEmpty();
            Consumer<ServerLevel> row = with ? FrameStand::row : FrameStand::unseenRow, tank = with ? FrameStand::tank : FrameStand::unseenTank;
            Consumer<ServerLevel> pond = with ? FrameStand::pool : FrameStand::unseenPool;
            all.add(over("ov-none" + end, row, nothing, EVERY, "noon", GUN));
            all.add(over("wa-none" + end, tank, nothing, EVERY, "noon", WET));
            all.add(over("su-none" + end, pond, nothing, EVERY, "noon", DOWN));
            for (boolean back : new boolean[] {true, false}) {
                double z = back ? 12.5 : 4.5;
                String at = back ? "-back" : "-front";
                all.add(over("ov-fire" + at + end, row, l -> {
                    for (int k = -1; k <= 1; k++) fire(l, 0.5 + k * (back ? 5 : 2.5), Y, z);
                }, FIRE, "noon", GUN));
                all.add(over("ov-smoke" + at + end, row, l -> puff(l, SmokeKind.SMOKE, Y + 1.5, z), CLOUD, "noon", GUN));
                all.add(over("ov-gas" + at + end, row, l -> puff(l, gas, Y + 1.5, z), CLOUD, "noon", GUN));
                all.add(over("ov-trace" + at + end, row, () -> across(Y + 0.7, z), QUICK, "noon", GUN));
            }
            all.add(over("wa-fire" + end, tank, l -> {
                for (int k = -1; k <= 1; k++) fire(l, 0.5 + k * 4, Y, 9.5);
            }, FIRE, "noon", WET));
            all.add(over("wa-smoke" + end, tank, l -> puff(l, SmokeKind.SMOKE, Y + 1.5, 10.5), CLOUD, "noon", WET));
            all.add(over("wa-gas" + end, tank, l -> puff(l, gas, Y + 1.5, 10.5), CLOUD, "noon", WET));
            all.add(over("wa-trace" + end, tank, () -> across(Y + 1.7, 9.5), QUICK, "noon", WET));
            all.add(over("su-smoke" + end, pond, l -> puff(l, SmokeKind.SMOKE, Y + 2, 5.5), CLOUD, "noon", DOWN));
            all.add(over("su-gas" + end, pond, l -> puff(l, gas, Y + 2, 5.5), CLOUD, "noon", DOWN));
            all.add(over("su-trace" + end, pond, () -> across(Y + 1.2, 5.5), QUICK, "noon", DOWN));
        }
        for (String of : List.of("ov-none", "ov-none0", "wa-none", "wa-none0", "su-none", "su-none0", "ov-fire-front0",
                "ov-smoke-front0", "ov-gas-front0", "ov-trace-front0", "su-smoke0", "su-gas0", "su-trace0")) {
            Scene s = all.stream().filter(a -> a.name.equals(of)).findFirst().orElseThrow();
            all.add(new Scene(s.name + "D", null, null, ((Consumer<ServerLevel>) FrameStand::dark).andThen(s.before), s.acts, s.frames, s.wallFrames,
                    s.sky, false, s.from));
        }
        more(all);
        all.add(over("sk-none", FrameStand::shelf, nothing, EVERY, "clouds", SKY));
        all.add(over("sk-fire", FrameStand::shelf, l -> fire(l, 0.5, Y + 8, 5.5), FIRE, "clouds", SKY));
        all.add(over("sk-smoke", FrameStand::shelf, l -> puff(l, SmokeKind.SMOKE, Y + 8.5, 5.5), CLOUD, "clouds", SKY));
        all.add(over("sk-gas", FrameStand::shelf, l -> puff(l, gas, Y + 8.5, 5.5), CLOUD, "clouds", SKY));
        all.add(over("sk-trace", FrameStand::shelf, () -> across(Y + 8, 5.5), QUICK, "clouds", SKY));
    }

    // ---- The second set. The thing before or behind may be a bullet hole, which has no picture without the block it is on:
    // there "neither" is the bare wall of glass, and the thing alone is that wall with its holes. Rooms, two letters:
    // h5 a wall of glass with the row behind it, h8 with the row before it; s5, s8 with smoke for the row; hc with the clouds
    // behind it; cb, ci, ca the clouds from below, inside and above; cr small things with the row, fl the flash with it;
    // pf, ps, pt, ph, pc a thing before fire, smoke, tracers, holes in glass, a blast cloud; pw a wake under water before
    // smoke; gw, sw fire over water behind glass, in smoke; nt fire at night.
    private static final int[] HOLES = {10, 200}, LATE = {197, 198, 199, 200, 201}, FLASH = {1, 2, 3, 4, 6};
    private static final int[] ZOOMED = {10, 200, 300};
    private static final int CLOUDS = 192, FAR = 17;
    private static final View LOW = new View("low", 0.5, CLOUDS - 8, 0.5, 0F, 0F);

    private static void more(List<Scene> all) {
        Consumer<ServerLevel> nothing = l -> { };
        Consumer<ServerLevel> near = l -> window(l, Y, 5), far = l -> window(l, Y, 8);
        Consumer<ServerLevel> behind = near.andThen(l -> row(l, 8, 2, 8)), before = far.andThen(l -> row(l, 5, 1, 8));
        Consumer<ServerLevel> smokeBehind = l -> puff(l, SmokeKind.SMOKE, Y + 2.5, 12), smokeBefore = l -> puff(l, SmokeKind.SMOKE, Y + 2, 4.5);
        for (String what : List.of("none", "hole", "back")) {
            Runnable near5 = () -> holes(what, Y, 5, 0.6, 2), far8 = () -> holes(what, Y, 8, 7.5 / 4.5, 1);
            all.add(seen("h5-" + what, behind, nothing, near5, HOLES, "noon", GUN));
            all.add(seen("h5-" + what + "0", near, nothing, near5, HOLES, "noon", GUN));
            all.add(seen("h5-" + what + "0D", darkened(near), nothing, near5, HOLES, "noon", GUN));
            all.add(seen("h8-" + what, before, nothing, far8, HOLES, "noon", GUN));
            all.add(seen("h8-" + what + "0", far, nothing, far8, HOLES, "noon", GUN));
            all.add(seen("s5-" + what, near, smokeBehind, near5, HOLES, "noon", GUN));
            all.add(seen("s8-" + what, far, smokeBefore, far8, HOLES, "noon", GUN));
            Runnable high = () -> holes(what, CLOUDS - 8, 5, 0.6, 2);
            all.add(seen("hc-" + what, l -> high(l, Blocks.AIR, true), nothing, high, HOLES, "clouds", LOW));
            all.add(seen("hc-" + what + "0", l -> high(l, Blocks.SMOOTH_STONE, true), nothing, high, HOLES, "clouds", LOW));
            all.add(seen("hc-" + what + "0D", l -> high(l, Blocks.COAL_BLOCK, true), nothing, high, HOLES, "clouds", LOW));
        }
        all.add(seen("h8-noneD", darkened(before), nothing, () -> { }, HOLES, "noon", GUN));
        all.add(seen("h8-none0D", darkened(far), nothing, () -> { }, HOLES, "noon", GUN));
        all.add(seen("s8-noneD", darkened(far), smokeBefore, () -> { }, HOLES, "noon", GUN));
        // the holes large in the picture: zn, zf a near and a far window alone, zs smoke behind the near one, zh a haze before
        // the far one: smoke there would hide a hole whether drawn or not
        Consumer<ServerLevel> nearPanes = l -> columns(l, 5), farPanes = l -> columns(l, 8);
        Consumer<ServerLevel> fill = l -> { for (double x : new double[] {-0.6, 2.6}) cloud(l, SmokeKind.SMOKE, x, Y + 1.9, 11); };
        Consumer<ServerLevel> haze = l -> cloud(l, SmokeKind.WP, ZOOM.x, Y + 1, 4.5);
        for (String what : List.of("none", "hole", "back")) for (String end : List.of("", "D")) {
            Consumer<ServerLevel> n = end.isEmpty() ? nearPanes : darkened(nearPanes), f = end.isEmpty() ? farPanes : darkened(farPanes);
            Runnable near5 = () -> columnHoles(what, 5), far8 = () -> columnHoles(what, 8);
            all.add(seen("zn-" + what + "0" + end, n, nothing, near5, ZOOMED, "noon", ZOOM));
            all.add(seen("zf-" + what + "0" + end, f, nothing, far8, ZOOMED, "noon", ZOOM));
            if (!end.isEmpty() && !what.equals("none")) continue;
            all.add(seen("zs-" + what + end, n, fill, near5, ZOOMED, "noon", ZOOM));
            all.add(seen("zh-" + what + end, f, haze, far8, ZOOMED, "noon", ZOOM));
        }

        SmokeKind gas = java.util.Arrays.stream(acup.ntmarms.gl54.GrenadeKind.values()).map(acup.ntmarms.gas.GasGrenades::cloudOf)
                .filter(k -> k != null && k != SmokeKind.SMOKE && k != SmokeKind.WP && k != SmokeKind.WP_SHELL).findFirst().orElseThrow();
        // the eye 6 below the clouds, among them, 9 above them; the thing five blocks along the view
        List<View> views = List.of(new View("cb", 0.5, CLOUDS - 8, 0.5, 0F, -25F), new View("ci", 0.5, CLOUDS + 0.8, 0.5, 0F, 0F), new View("ca", 0.5, CLOUDS + 12, 0.5, 0F, 25F));
        for (View v : views) for (String end : List.of("", "0", "0D")) {
            Consumer<ServerLevel> room = l -> high(l, end.isEmpty() ? Blocks.AIR : end.equals("0") ? Blocks.SMOOTH_STONE : Blocks.COAL_BLOCK, false);
            double y = v.y + 1.62 - 5 * Math.tan(Math.toRadians(v.pitch));
            all.add(over(v.name + "-none" + end, room, nothing, EVERY, "clouds", v));
            all.add(over(v.name + "-smoke" + end, room, l -> puff(l, SmokeKind.SMOKE, y, 5.5), CLOUD, "clouds", v));
            all.add(over(v.name + "-gas" + end, room, l -> puff(l, gas, y, 5.5), CLOUD, "clouds", v));
            all.add(over(v.name + "-trace" + end, room, () -> across(y - 1.2, 5.5), QUICK, "clouds", v));
        }

        // a strip of coal in the floor for the crumbs to be of: black before grey walls
        Consumer<ServerLevel> strips = l -> {
            for (int x = -9; x <= 9; x++) for (int z : new int[] {6, 10}) l.setBlock(new BlockPos(x, Y - 1, z), Blocks.COAL_BLOCK.defaultBlockState(), 18);
        };
        Consumer<ServerLevel> rowed = strips.andThen(FrameStand::row), bare = strips.andThen(FrameStand::unseenRow);
        for (String what : List.of("none", "casing", "crumb", "blast", "trail", "frag", "trace", "gas", "fire"))
            for (String at : what.equals("none") ? List.of("") : what.equals("trace") || what.equals("gas") || what.equals("fire") ? List.of("-front") : List.of("-back", "-front")) {
                double z = at.equals("-back") ? 10.5 : at.equals("-front") && (what.equals("casing") || what.equals("crumb")) ? 6.5 : 4.5;
                List<Act> acts = bits(what, z, gas);
                all.add(late("cr-" + what + at, rowed, acts, GUN));
                all.add(late("cr-" + what + at + "0", bare, acts, GUN));
                if (!at.equals("-back")) all.add(late("cr-" + what + at + "0D", darkened(bare), acts, GUN));
            }
        all.add(late("cr-noneD", darkened(rowed), List.of(), GUN));
        // two things of the mod's or NTM's, the first behind: fire, smoke, tracers, holes in glass
        Consumer<ServerLevel> pane = strips.andThen(l -> window(l, Y, 8));
        java.util.Map<String, List<Act>> behind2 = java.util.Map.of(
                "pf", List.of(new Act(0, l -> {
                    for (int k = -1; k <= 1; k++) fire(l, 0.5 + k * 5, Y, 12.5);
                })), "ps", List.of(new Act(0, l -> puff(l, SmokeKind.SMOKE, Y + 1.5, 12))),
                "pt", List.of(Act.here(195, () -> across(Y + 0.7, 12.5))), "ph", List.of(Act.here(0, () -> holes("hole", Y, 8, 7.5 / 4.5, 1))));
        for (String room : List.of("pf", "ps", "pt", "ph")) for (String what : List.of("none", "blast", "trail", "frag", "trace", "gas")) {
            List<Act> acts = new ArrayList<>(behind2.get(room));
            acts.addAll(bits(what, 4.5, gas));
            all.add(late(room + "-" + what, room.equals("ph") ? pane : bare, acts, GUN));
        }
        // fire before NTM's blast cloud: over it, and the cloud seen through its half gone cubes.
        for (String what : List.of("none", "fire")) {
            List<Act> acts = new ArrayList<>(bits("blast", 12.5, gas));
            acts.addAll(bits(what, 4.5, gas));
            all.add(late("pc-" + what, bare, acts, GUN));
        }
        // fire over water with a third thing, there with it and without it: gw stained glass before both, sw smoke round it; a
        // tracer there too, behind most of the smoke (sw) or of gas (sg) and before the water
        for (String room : List.of("gw", "sw", "sg")) for (String what : List.of("none", "fire", "trace")) for (String end : List.of("", "0", "0D", "D")) {
            if (end.equals("D") && !what.equals("none") || what.equals("trace") && room.equals("gw") || what.equals("fire") && room.equals("sg")) continue;
            Consumer<ServerLevel> third = l -> {
                if (room.equals("gw")) for (int x = -9; x <= 9; x++) for (int y = Y; y < Y + 5; y++) l.setBlock(new BlockPos(x, y, 3), stainedGlass(), 18);
            }, built = third.andThen(end.startsWith("0") ? nothing : FrameStand::curtain);
            List<Act> acts = new ArrayList<>(bits(what, what.equals("trace") ? 8 : 6.5, gas));
            if (!room.equals("gw")) acts.add(new Act(0, l -> puff(l, room.equals("sw") ? SmokeKind.SMOKE : gas, Y + 1.5, 6.5)));
            all.add(late(room + "-" + what + end, end.endsWith("D") ? darkened(built) : built, acts, GUN));
        }
        // tw: tracers flat before a wall of stripes, water, ice, stained glass and slime, each behind one tracer's whole length:
        // the faint tail, which the row's narrow pieces hardly get behind them, is over each of them. ts: a little smoke
        // between the two. wb: a sheet of water before NTM's cloud, a case's smoke and gas. White walls and black ones, for
        // all four pictures: over the one water and glass show best, over the other ice.
        for (String end : List.of("", "0", "0D", "D")) {
            Consumer<ServerLevel> walls = l -> walls(l, (end.endsWith("D") ? Blocks.COAL_BLOCK : Blocks.SNOW_BLOCK).defaultBlockState());
            Consumer<ServerLevel> striped = end.startsWith("0") ? walls : walls.andThen(FrameStand::stripes);
            Consumer<ServerLevel> sheet = walls.andThen(end.startsWith("0") ? FrameStand::unseenCurtain : FrameStand::curtain);
            for (String what : List.of("none", "trace")) {
                List<Act> acts = what.equals("none") ? List.of() : List.of(Act.here(191, () -> across(Y + 1.5, 4.5)));
                all.add(late("tw-" + what + end, striped, acts, GUN));
                if (end.startsWith("0")) continue;
                List<Act> smoky = new ArrayList<>(acts);
                smoky.add(new Act(0, l -> puff(l, SmokeKind.SMOKE, Y + 3.5, 9, 0.12F)));
                all.add(late("ts-" + what + end, striped, smoky, GUN));
            }
            for (String what : List.of("none", "blast", "trail", "gas")) all.add(late("wb-" + what + end, sheet, bits(what, 12.5, gas), GUN));
        }
        // at night, to be looked at and laid by another build's: fire before the sky, behind water, behind and before the row
        all.add(over("nt-sky", FrameStand::shelf, l -> fire(l, 0.5, Y + 8, 5.5), FIRE, "midnight", SKY));
        all.add(over("nt-water", FrameStand::tank, l -> fires(l, 9.5, 4), FIRE, "midnight", WET));
        all.add(over("nt-back", FrameStand::row, l -> fires(l, 12.5, 5), FIRE, "midnight", GUN));
        all.add(over("nt-front", FrameStand::row, l -> fires(l, 4.5, 2.5), FIRE, "midnight", GUN));
        // a bullet's wake under water, the smoke in the air beyond
        for (String what : List.of("none", "wake")) {
            List<Act> wake = what.equals("none") ? List.of() : List.of(Act.here(180, () -> across(Y + 1.2, 4))), both = new ArrayList<>(wake);
            both.add(new Act(0, l -> puff(l, SmokeKind.SMOKE, Y + 1.5, 10.5)));
            all.add(late("pw-" + what, FrameStand::tank, both, WET));
            all.add(late("pw-" + what + "0", FrameStand::tank, wake, WET));
            all.add(late("pw-" + what + "0D", darkened(FrameStand::tank), wake, WET));
        }
        View below = views.get(0);
        for (String end : List.of("", "0", "0D"))
            all.add(new Scene("cb-blast" + end, null, null, l -> high(l, end.isEmpty() ? Blocks.AIR : end.equals("0") ? Blocks.SMOOTH_STONE : Blocks.COAL_BLOCK, false),
                    List.of(Act.here(100, () -> blast(below.y + 1.62 + 5 * Math.tan(Math.toRadians(25)), 5.5))), CLOUD, new int[0], "clouds", false, below));

        for (String what : List.of("none", "shot")) for (String end : List.of("", "0", "0D", "D")) {
            if (end.equals("D") && !what.equals("none")) continue;
            Consumer<ServerLevel> room = end.startsWith("0") ? nothing : FrameStand::row;
            all.add(new Scene("fl-" + what + end, "hbm:gun_g3", XFactory762mm.r762_fmj, end.endsWith("D") ? darkened(room) : room,
                    what.equals("shot") ? pull(0, 5) : List.of(), FLASH, new int[0], "noon", false));
        }
    }

    private static Scene seen(String name, Consumer<ServerLevel> before, Consumer<ServerLevel> there, Runnable here, int[] frames, String sky, View from) {
        return new Scene(name, null, null, before, List.of(new Act(0, there), Act.here(0, here)), frames, new int[0], sky, false, from);
    }

    private static Consumer<ServerLevel> darkened(Consumer<ServerLevel> room) {
        return ((Consumer<ServerLevel>) FrameStand::dark).andThen(room);
    }

    private static BlockState pane() {
        return Blocks.GLASS_PANE.defaultBlockState().setValue(IronBarsBlock.EAST, true).setValue(IronBarsBlock.WEST, true);
    }

    // from the first block above the floor up: glass, stained glass, a pane, ice, each the room's width
    // the four panes side by side, down to the floor: smoke must not come out under them
    private static void columns(ServerLevel level, int z) {
        BlockState[] of = {Blocks.GLASS.defaultBlockState(), stainedGlass(), pane(), Blocks.ICE.defaultBlockState()};
        for (int x = -9; x <= 9; x++) for (int y = Y; y < Y + 5; y++) level.setBlock(new BlockPos(x, y, z), of[Math.floorMod(x + 1, 4)], 18);
    }
    // two holes in each of the panes ahead of ZOOM, on the side to it or (back) on the far one, in the same place as seen
    private static void columnHoles(String what, int z) {
        if (what.equals("none")) return;
        Minecraft mc = Minecraft.getInstance();
        Vec3 eye = new Vec3(ZOOM.x, Y + 1.62, ZOOM.z);
        boolean back = what.equals("back");
        for (int k = 0; k < 4; k++) for (int r = 0; r < 2; r++) {
            Vec3 way = new Vec3(k - 0.5, Y + 1.4 + r, z).subtract(eye);
            Vec3 at = eye.add(way.scale(back ? (z + 1 - eye.z) / way.z : 1));
            way = back ? new Vec3(0, 0, -1) : way.normalize();
            Vec3 from = at.subtract(way.scale(0.4));
            var hit = mc.level.clip(new net.minecraft.world.level.ClipContext(from, from.add(way.scale(1.3)), net.minecraft.world.level.ClipContext.Block.OUTLINE,
                    net.minecraft.world.level.ClipContext.Fluid.NONE, mc.player));
            if (hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) throw new IllegalStateException("дыра вблизи " + k + "/" + r + ": луч мимо стекла");
            Tracers.standHole(mc.level, hit, XFactory762mm.r762_fmj, way, 910_000 + k * 2 + r);
        }
    }
    static void window(ServerLevel level, int y, int z) {
        BlockState[] of = {Blocks.GLASS.defaultBlockState(), stainedGlass(), pane(), Blocks.ICE.defaultBlockState()};
        for (int k = 0; k < of.length; k++) for (int x = -9; x <= 9; x++) level.setBlock(new BlockPos(x, y + 1 + k, z), of[k], 18);
    }

    // Up by the clouds: a wall far behind the thing or, of air, none, and the wall of glass or none. No other scene looks here
    private static void high(ServerLevel level, net.minecraft.world.level.block.Block wall, boolean glass) {
        for (int x = -34; x <= 34; x++) for (int y = CLOUDS - 32; y <= CLOUDS + 48; y++) level.setBlock(new BlockPos(x, y, FAR), wall.defaultBlockState(), 18);
        if (glass) window(level, CLOUDS - 8, 5);
        else for (int x = -9; x <= 9; x++) for (int y = CLOUDS - 7; y <= CLOUDS - 4; y++) level.setBlock(new BlockPos(x, y, 5), Blocks.AIR.defaultBlockState(), 18);
    }

    // A hole in each of the wall's four glasses on the line of sight to each of the row's nine things; "back": shot from the
    // far side, seen through the glass. step: from one thing to the next, on the wall
    private static void holes(String what, int y, int z, double scale, int width) {
        if (what.equals("none")) return;
        Minecraft mc = Minecraft.getInstance();
        Vec3 eye = new Vec3(0.5, y + 1.62, 0.5);
        // the last a little low: on the wall's far side the same line of sight is higher, and must not pass over the ice
        double[] up = {1.6, 2.5, 3.5, 4.2};
        for (int k = 0; k < 9; k++) for (int r = 0; r < up.length; r++) {
            double x = 0.5 + (width == 2 ? 8.5 - 2 * k : 4 - k) * scale + (width == 2 ? 0.15 : 0);
            Vec3 at = new Vec3(x, y + up[r], z), way = at.subtract(eye).normalize(), from = at.subtract(way.scale(0.9));
            if (what.equals("back")) {
                from = eye.add(way.scale((z + 0.5) / way.z)).add(0, 0, 0.9);
                way = new Vec3(0, 0, -1);
            }
            var hit = mc.level.clip(new net.minecraft.world.level.ClipContext(from, from.add(way.scale(1.9)), net.minecraft.world.level.ClipContext.Block.OUTLINE,
                    net.minecraft.world.level.ClipContext.Fluid.NONE, mc.player));
            if (hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) throw new IllegalStateException("дыра " + k + "/" + r + ": луч мимо стекла");
            Tracers.standHole(mc.level, hit, XFactory762mm.r762_fmj, way, 900_000 + k * 4 + r);
        }
    }

    private static Scene late(String name, Consumer<ServerLevel> before, List<Act> acts, View from) {
        return new Scene(name, null, null, before, acts, LATE, new int[0], "noon", false, from);
    }

    // the thing at that depth, by the frames of LATE: a heap of casings in the air on the line of sight to each of the row's
    // things, a bullet's hits on the floor there, NTM's blast cloud, casings with their smoke, GL-54 fragments' streaks
    private static List<Act> bits(String what, double z, SmokeKind gas) {
        return switch (what) {
            case "casing" -> List.of(Act.here(195, () -> casings(z, false)));
            case "trail" -> List.of(Act.here(100, () -> casings(z, true)));
            case "crumb" -> List.of(Act.here(195, () -> crumbs(z)));
            case "blast" -> List.of(Act.here(100, () -> blast(Y + 1.8, z)));
            case "frag" -> List.of(Act.here(195, () -> fragments(Y + 1.6, z)));
            // early enough for the faint ends of the streaks to come by: only there is it seen what lies behind them
            case "trace" -> List.of(Act.here(191, () -> across(Y + 0.7, z)));
            case "gas" -> List.of(new Act(0, l -> puff(l, gas, Y + 1.5, z)));
            case "fire" -> List.of(new Act(0, l -> fires(l, z, 2.5)));
            default -> List.of();
        };
    }

    // two blocks high each, 10.5 from the eye: the tracers of across() at Y + 1.5, 4 from it, are each seen over one's middle
    private static void stripes(ServerLevel level) {
        BlockState[] of = {Blocks.WATER.defaultBlockState(), Blocks.ICE.defaultBlockState(), stainedGlass(), Blocks.SLIME_BLOCK.defaultBlockState()};
        for (int x = -9; x <= 9; x++) for (int y = 0; y < 8; y++) {
            if (y < 2) for (int z = 10; z <= 12; z += 2) level.setBlock(new BlockPos(x, Y + y, z), Blocks.BARRIER.defaultBlockState(), 18);
            level.setBlock(new BlockPos(x, Y + y, 11), of[y / 2], 18);
        }
    }

    private static double[] sights(double z) {
        return java.util.stream.IntStream.range(0, 9).mapToDouble(k -> 0.5 + (8.5 - 2 * k) * (z - 0.5) / 7.5).filter(x -> Math.abs(x) < 9).toArray();
    }

    private static void casings(double z, boolean smoking) {
        Minecraft mc = Minecraft.getInstance();
        var kinds = StandNtm.casingKinds();
        for (double x : sights(z)) for (int n = 0; n < (smoking ? 3 : 20); n++) {
            mc.particleEngine.add(StandNtm.casing(mc.level, x - 0.4 + n % 5 * 0.2, Y + 1 + n / 5 * 0.25, z, smoking ? 0.25 : 0, n * 37F, n * 23F, kinds.get(0),
                    smoking, SEED + n));
        }
    }

    private static void crumbs(double z) {
        Minecraft mc = Minecraft.getInstance();
        // the crumbs are the game's particles, which this setting else keeps out (see play)
        mc.options.particles().set(net.minecraft.server.level.ParticleStatus.ALL);
        for (double x : sights(z)) for (int n = -1; n <= 1; n++)
            BulletFx.blockHit(mc.level, new net.minecraft.world.phys.BlockHitResult(new Vec3(x + n * 0.3, Y, z), net.minecraft.core.Direction.UP,
                    BlockPos.containing(x + n * 0.3, Y - 0.5, z), false), new Vec3(0, -1, 0), false);
        mc.options.particles().set(net.minecraft.server.level.ParticleStatus.MINIMAL);
    }

    // NTM's blast cloud, a puff before every other thing of the row; what it draws by lot, by a random no seed reaches, is set
    private static void blast(double y, double z) {
        Minecraft mc = Minecraft.getInstance();
        try {
            var turn = com.hbm.particle.ExplosionSmallParticle.class.getDeclaredField("spinSeq");
            turn.setAccessible(true);
            turn.setInt(null, 0);
            int n = 0;
            for (double x : sights(z)) for (int k = 0; k < 3; k++) {
                var p = new com.hbm.particle.ExplosionSmallParticle(mc.level, x, y - 0.6 + k * 0.6, z, 1.5F, 1F);
                set(p, "baseScale", 1F);
                set(p, "hue", 20F + 5 * (n++ % 4));
                set(p, "xd", 0D);
                set(p, "zd", 0D);
                set(p, "gravity", 0F);
                set(p, "lifetime", 60);
                mc.particleEngine.add(p);
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void set(Object of, String field, Object value) throws ReflectiveOperationException {
        for (Class<?> c = of.getClass(); c != null; c = c.getSuperclass()) for (var f : c.getDeclaredFields()) if (f.getName().equals(field)) {
            f.setAccessible(true);
            f.set(of, value);
            return;
        }
        throw new NoSuchFieldException(field);
    }

    // the streaks alone, without the holes and the puff
    private static void fragments(double y, double z) {
        var kind = java.util.Arrays.stream(acup.ntmarms.gl54.GrenadeKind.values()).filter(k -> acup.ntmarms.gl54.frag.FragSpec.of(k) != null).findFirst().orElseThrow();
        boolean holes = Config.bulletHoles, fx = Config.bulletFx;
        Config.bulletHoles = Config.bulletFx = acup.ntmarms.gl54.frag.FragFx.puffs = false;
        acup.ntmarms.gl54.frag.FragFx.holdAge = 0.05;
        acup.ntmarms.gl54.frag.FragFx.handle(new acup.ntmarms.gl54.frag.FragPayload(kind, new Vec3(0.5, y, z), new Vec3(1, 0, 0), SEED, false));
        Config.bulletHoles = holes;
        Config.bulletFx = fx;
        acup.ntmarms.gl54.frag.FragFx.puffs = true;
    }

    private static Scene over(String name, Consumer<ServerLevel> before, Consumer<ServerLevel> thing, int[] frames, String sky, View from) {
        return new Scene(name, null, null, before, List.of(new Act(0, thing)), frames, new int[0], sky, false, from);
    }

    private static Scene over(String name, Consumer<ServerLevel> before, Runnable thing, int[] frames, String sky, View from) {
        return new Scene(name, null, null, before, List.of(Act.here(0, thing)), frames, new int[0], sky, false, from);
    }

    // The row and the tank as smoke, light and particles meet them, not seen: smoke goes round what is in its way, and
    // without them it would lie elsewhere than in the picture it is compared with
    private static void unseenRow(ServerLevel level) {
        row(level);
        for (int x = -9; x <= 9; x++) for (int y = Y; y < Y + 4; y++) for (int z = ROW - 1; z <= ROW + 1; z++) {
            BlockPos at = new BlockPos(x, y, z);
            BlockState is = level.getBlockState(at);
            if (is.is(Blocks.NETHER_PORTAL)) level.setBlock(at, Blocks.LIGHT.defaultBlockState().setValue(net.minecraft.world.level.block.LightBlock.LEVEL, 11), 18);
            else if (!is.isAir()) level.setBlock(at, (acup.ntmarms.smoke.SmokeMask.closed(level, at) ? Blocks.BARRIER : Blocks.AIR).defaultBlockState(), 18);
        }
    }

    private static void unseenTank(ServerLevel level) {
        for (int x = -9; x <= 9; x++) for (int y = Y; y < Y + 5; y++) for (int z = -5; z <= 6; z++)
            if (z == 6 || y == Y + 4) level.setBlock(new BlockPos(x, y, z), Blocks.BARRIER.defaultBlockState(), 18);
    }

    private static void unseenPool(ServerLevel level) {
        for (int x = -5; x <= 5; x++) for (int z = 2; z <= 9; z++) level.setBlock(new BlockPos(x, Y, z), Blocks.BARRIER.defaultBlockState(), 18);
    }

    // two blocks wide and four high each, from the left: stone, glass, stained glass, a pane, ice, slime, leaves, water, a portal
    static void row(ServerLevel level) {
        row(level, ROW, 2, 4);
    }

    private static void row(ServerLevel level, int depth, int width, int height) {
        BlockState[] of = {Blocks.STONE.defaultBlockState(), Blocks.GLASS.defaultBlockState(), stainedGlass(), pane(),
                Blocks.ICE.defaultBlockState(), Blocks.SLIME_BLOCK.defaultBlockState(),
                Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true), Blocks.WATER.defaultBlockState(),
                Blocks.NETHER_PORTAL.defaultBlockState()};
        // the view is along +z, where +x is on the left; barriers, not seen, keep the water in
        for (int k = 0; k < of.length; k++) for (int x = 0; x < width; x++) for (int y = Y; y < Y + height; y++) {
            BlockPos at = new BlockPos((width == 2 ? 9 : 4) - width * k - x, y, depth);
            if (of[k].is(Blocks.WATER)) for (int z = -1; z <= 1; z += 2) level.setBlock(at.offset(0, 0, z), Blocks.BARRIER.defaultBlockState(), 18);
            level.setBlock(at, of[k], 18);
        }
    }

    static void dark(ServerLevel level) {
        walls(level, Blocks.COAL_BLOCK.defaultBlockState());
    }

    private static void walls(ServerLevel level, BlockState of) {
        for (int x = -10; x <= 10; x++) for (int z = -6; z <= WALL_Z; z++) for (int y = Y - 1; y <= Y + 12; y++)
            if (y < Y || x == -10 || x == 10 || z == -6 || z == WALL_Z) level.setBlock(new BlockPos(x, y, z), of, 18);
    }

    // the camera's half of the room under water, held by barriers
    private static void tank(ServerLevel level) {
        for (int x = -9; x <= 9; x++) for (int y = Y; y < Y + 5; y++) for (int z = -5; z <= 6; z++)
            level.setBlock(new BlockPos(x, y, z), (z == 6 ? Blocks.BARRIER : Blocks.WATER).defaultBlockState(), 18);
    }

    // for the fire in the sky to lie on
    private static void shelf(ServerLevel level) {
        for (int x = -1; x <= 2; x++) level.setBlock(new BlockPos(x, Y + 7, 5), Blocks.SMOOTH_STONE.defaultBlockState(), 18);
    }

    static void puff(ServerLevel level, SmokeKind kind, double y, double z) {
        puff(level, kind, y, z, 1F);
    }

    static void cloud(ServerLevel level, SmokeKind kind, double x, double y, double z) {
        if (SmokeClouds.spawn(level, new Vec3(x, y, z), new Vec3(0, 0, 1), kind, 1F) < 0) throw new IllegalStateException("облако не пошло: " + kind.name());
    }
    private static void puff(ServerLevel level, SmokeKind kind, double y, double z, float scale) {
        if (SmokeClouds.spawn(level, new Vec3(0.5, y, z), new Vec3(0, 0, 1), kind, scale) < 0) throw new IllegalStateException("облако не пошло: " + kind.name());
    }

    // four rounds across the view, one over another, told to the client as the server does: at once, on the scene's own frame
    private static void across(double y, double z) {
        BulletConfig round = XFactory762mm.r762_fmj;
        for (int k = 0; k < 4; k++)
            Tracers.handle(new ShotPayload(round.id, -1, 9.4, y + k * 0.8, z, -round.velocity, 0, 0, 0F, round.expires, 1F, Double.NaN, Double.NaN, Double.NaN,
                    shotId--), null);
    }

    private static int shotId = -1000;

    // One colour each, still and grey: the game's own water and portal move by themselves, and their noise would hide a fault
    private static java.util.concurrent.CompletableFuture<Void> flat(Minecraft mc) {
        Path pack = GameDirs.get().config().resolveSibling("resourcepacks").resolve("flat"), blocks = pack.resolve("assets/minecraft/textures/block");
        try {
            Files.createDirectories(blocks);
            //? if >=26 {
            Files.writeString(pack.resolve("pack.mcmeta"), "{\"pack\":{\"description\":\"\",\"min_format\":65,\"max_format\":999}}");
            //?} else {
            /*Files.writeString(pack.resolve("pack.mcmeta"), "{\"pack\":{\"description\":\"\",\"pack_format\":34}}");
            *///?}
            var colours = java.util.Map.of("stone", 0xFF707070, "smooth_stone", 0xFF9A9A9A, "coal_block", 0xFF101010, "water_still", 0xB4B0B0B0, "water_flow", 0xB4B0B0B0,
                    "nether_portal", 0xB4606060);
            // two rows of cells of cloud, two of sky, along x: the way they drift, so the drift does not show
            Path sky = pack.resolve("assets/minecraft/textures/environment");
            Files.createDirectories(sky);
            try (NativeImage image = new NativeImage(256, 256, true)) {
                for (int z = 0; z < 256; z += 4) image.fillRect(0, z, 256, 2, 0xFFFFFFFF);
                image.writeToFile(sky.resolve("clouds.png"));
            }
            for (var c : colours.entrySet()) try (NativeImage image = new NativeImage(16, 16, false)) {
                image.fillRect(0, 0, 16, 16, c.getValue());
                image.writeToFile(blocks.resolve(c.getKey() + ".png"));
            }
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        var packs = mc.getResourcePackRepository();
        // chosen before the launch (options.txt): nothing to load
        if (packs.getSelectedIds().contains("file/flat")) {
            ClientSmoke.check(true, "кадры: одноцветные текстуры взяты до запуска");
            return java.util.concurrent.CompletableFuture.completedFuture(null);
        }
        packs.reload();
        List<String> ids = new ArrayList<>(packs.getSelectedIds());
        ids.remove("file/flat");
        ids.add("file/flat");
        packs.setSelected(ids);
        ClientSmoke.check(packs.getSelectedIds().contains("file/flat"), "кадры: одноцветные текстуры взяты");
        return mc.reloadResourcePacks();
    }

    private static void cloud(ServerLevel level, SmokeKind kind) {
        if (SmokeClouds.spawn(level, new Vec3(0.5, Y + 1.5, 11.5), new Vec3(0, 0, 1), kind, 1F) < 0)
            throw new IllegalStateException("облако не пошло: " + kind.name());
    }

    // a basin a block deep on the floor: its near edge is below the line of fire
    private static void pool(ServerLevel level) {
        for (int x = -5; x <= 5; x++) for (int z = 2; z <= 9; z++) {
            boolean edge = x == -5 || x == 5 || z == 2 || z == 9;
            level.setBlock(new BlockPos(x, Y, z), (edge ? Blocks.SMOOTH_STONE : Blocks.WATER).defaultBlockState(), 2);
        }
    }

    // water standing the room's width; barriers, not seen, keep it in
    private static void curtain(ServerLevel level) {
        curtain(level, false);
    }

    /** The curtain's place without its water: what spreads by blocks (smoke, gas) must go the same way. */
    private static void unseenCurtain(ServerLevel level) {
        curtain(level, true);
    }

    private static void curtain(ServerLevel level, boolean unseen) {
        for (int x = -9; x <= 9; x++) for (int y = Y; y < Y + 5; y++) {
            for (int z = 9; z <= 11; z += 2) level.setBlock(new BlockPos(x, y, z), Blocks.BARRIER.defaultBlockState(), 18);
            level.setBlock(new BlockPos(x, y, 10), Blocks.WATER.defaultBlockState(), 18);
            BlockPos at = new BlockPos(x, y, 10);
            if (unseen) level.setBlock(at, (acup.ntmarms.smoke.SmokeMask.closed(level, at) ? Blocks.BARRIER : Blocks.AIR).defaultBlockState(), 18);
        }
    }

    private static void fires(ServerLevel level, double z, double apart) {
        for (int k = -1; k <= 1; k++) fire(level, 0.5 + k * apart, Y, z);
    }

    private static void noFire(ServerLevel level) {
        List<Entity> gone = new ArrayList<>();
        for (Entity e : level.getAllEntities()) if (e instanceof FireLingeringEntity) gone.add(e);
        gone.forEach(Entity::discard);
    }

    private static Mob zombie(ServerLevel level, double x, double z) {
        //? if >=26 {
        Mob mob = net.minecraft.world.entity.EntityTypes.ZOMBIE.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
        //?} else {
        /*Mob mob = net.minecraft.world.entity.EntityType.ZOMBIE.create(level);
        *///?}
        mob.setNoAi(true);
        mob.setSilent(true);
        mob.setPersistenceRequired();
        mob.setPos(x, Y, z);
        mob.setYRot(180F);
        mob.setYBodyRot(180F);
        mob.setYHeadRot(180F);
        level.addFreshEntity(mob);
        return mob;
    }

    // two in the set, one of them sideways
    private static void dressed(ServerLevel level, String set) {
        for (int k = 0; k < 2; k++) {
            Mob mob = zombie(level, k == 0 ? -0.7 : 1.7, 4.5);
            float yaw = k == 0 ? 180F : 120F;
            mob.setYRot(yaw);
            mob.setYBodyRot(yaw);
            mob.setYHeadRot(yaw);
            mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(item("hbm:" + set + "_helmet")));
            mob.setItemSlot(EquipmentSlot.CHEST, new ItemStack(item("hbm:" + set + "_plate")));
            mob.setItemSlot(EquipmentSlot.LEGS, new ItemStack(item("hbm:" + set + "_legs")));
            mob.setItemSlot(EquipmentSlot.FEET, new ItemStack(item("hbm:" + set + "_boots")));
        }
    }

    // some of each round the menu can offer for the gun in hand
    private static void rounds(ServerLevel level) {
        ServerPlayer p = player(level.getServer());
        int slot = 9;
        for (BulletConfig c : List.of(XFactory556mm.r556_sp, XFactory556mm.r556_fmj, XFactory556mm.r556_jhp, XFactory556mm.r556_ap,
                XFactory556mm.r556_inc_fmj, XFactory556mm.r556_inc_ap)) p.getInventory().setItem(slot++, c.ammoStack().copyWithCount(64));
    }

    private static void menu() {
        ClientSmoke.check(RadialMenu.open(Minecraft.getInstance().player.getMainHandItem()), "кадры: меню патронов открылось");
        RadialMenu.move(400, 0);
    }

    private static void aim(ServerLevel level, boolean on) {
        GunBaseNTItem.setIsAiming(player(level.getServer()).getMainHandItem(), on);
    }

    // the trigger held from that frame for so many
    private static List<Act> pull(int from, int frames) {
        return List.of(new Act(from, l -> trigger(l.getServer(), true)), new Act(from + frames, l -> trigger(l.getServer(), false)));
    }

    // the same with the client's own key held: a flamer's stream is drawn while it is
    private static List<Act> spray(int from, int frames) {
        List<Act> all = new ArrayList<>(pull(from, frames));
        all.add(Act.here(from, () -> Minecraft.getInstance().options.keyAttack.setDown(true)));
        all.add(Act.here(from + frames, () -> Minecraft.getInstance().options.keyAttack.setDown(false)));
        return all;
    }

    static void fire(ServerLevel level, double x, double y, double z) {
        var fire = new FireLingeringEntity(level).setArea(3F, 2F).setDuration(1200).setType(FireLingeringEntity.TYPE_DIESEL);
        fire.setPos(x, y, z);
        level.addFreshEntity(fire);
    }

    static void smoke(ServerLevel level, double x, double y, double z) {
        if (SmokeClouds.spawn(level, new Vec3(x, y, z), new Vec3(0, 0, 1), SmokeKind.SMOKE, 1F) < 0) throw new IllegalStateException("дым не пошёл");
    }

    private static BlockState stainedGlass() {
        //? if >=26 {
        return Blocks.STAINED_GLASS.pick(net.minecraft.world.item.DyeColor.WHITE).defaultBlockState();
        //?} else {
        /*return Blocks.WHITE_STAINED_GLASS.defaultBlockState();
        *///?}
    }

    private static void ledge(ServerLevel level, int z) {
        for (int x = -4; x <= 4; x++) level.setBlock(new BlockPos(x, Y, z), Blocks.SMOOTH_STONE.defaultBlockState(), 2);
    }

    // what 1.21.1 draws after the blocks' entities: a banner, a shield, enchanted armour and an enchanted item
    private static void things(ServerLevel level) {
        //? if >=26 {
        BlockState banner = Blocks.BANNER.pick(net.minecraft.world.item.DyeColor.RED).defaultBlockState();
        //?} else {
        /*BlockState banner = Blocks.RED_BANNER.defaultBlockState();
        *///?}
        level.setBlock(new BlockPos(-1, Y + 1, 11), banner.setValue(net.minecraft.world.level.block.BannerBlock.ROTATION, 8), 2);
        ArmorStand stand = new ArmorStand(level, 0.5, Y + 1, 11.5);
        stand.setShowArms(true);
        stand.setYRot(180F);
        stand.setYBodyRot(180F);
        stand.setItemSlot(EquipmentSlot.CHEST, glint(Items.DIAMOND_CHESTPLATE));
        stand.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
        stand.setItemSlot(EquipmentSlot.MAINHAND, glint(Items.DIAMOND_SWORD));
        level.addFreshEntity(stand);
        BlockPos post = new BlockPos(2, Y + 1, 11);
        level.setBlock(post, Blocks.SMOOTH_STONE.defaultBlockState(), 2);
        ItemFrame frame = new ItemFrame(level, post.north(), net.minecraft.core.Direction.NORTH);
        frame.setItem(glint(Items.DIAMOND_PICKAXE), false);
        level.addFreshEntity(frame);
    }

    // beside the fire, for its light on an entity and on an item lying about: each has a shader of its own
    private static void lit(ServerLevel level) {
        ArmorStand stand = new ArmorStand(level, -3.5, Y, 7.5);
        stand.setYRot(180F);
        stand.setYBodyRot(180F);
        level.addFreshEntity(stand);
        var item = new net.minecraft.world.entity.item.ItemEntity(level, 3.5, Y, 6.5, new ItemStack(Items.IRON_BLOCK), 0, 0, 0);
        item.setNeverPickUp();
        item.setUnlimitedLifetime();
        level.addFreshEntity(item);
    }

    private static ItemStack glint(Item item) {
        ItemStack stack = new ItemStack(item);
        stack.set(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        return stack;
    }

    // what is left to do, a step a frame; a step stays until it says it is done
    private static final Queue<BooleanSupplier> TODO = new ArrayDeque<>();
    private static final List<String> ROWS = new ArrayList<>();
    private static View view = GUN;
    private static int pending, saved;
    private static boolean hud;

    // ---- the server in step: it waits before each tick for the client's word, then does what the scene asks of it
    private static final Semaphore GO = new Semaphore(0), DONE = new Semaphore(0);
    private static final Queue<Runnable> ON_SERVER = new ConcurrentLinkedQueue<>();
    private static volatile boolean step;
    private static boolean ticking; // the server's thread only
    private static volatile Throwable failure;

    private FrameStand() {
    }

    static void start() {
        Minecraft mc = Minecraft.getInstance();
        options(mc);
        try {
            Files.createDirectories(Path.of(DIR));
            Files.deleteIfExists(Path.of(DIR, "frames.tsv"));
            settings();
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        //? if >=26 {
        NextFrames.start(FAULTS);
        //?}
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Pre.class, e -> before());
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> after());
        // the HUD is not these scenes' subject; hiding it with F1 would take the hand and the gun with it
        NeoForge.EVENT_BUS.addListener(RenderGuiEvent.Pre.class, e -> {
            if (!hud) e.setCanceled(true);
        });
        ROWS.add("scene\trun\tview\tframe\tholes\trounds");

        MinecraftServer server = mc.getSingleplayerServer();
        server.submit(() -> prepare(server)).join();
        String asked = System.getProperty("ntmarms.frameScenes", "");
        if (!FAULTS.contains(PLAIN) && java.util.regex.Pattern.compile("(^|,)" + FLAT).matcher(asked).find()) {
            var flat = flat(mc);
            // the loading screen, up a while after the reload too, pauses the server: a step asked of it then never ends
            TODO.add(() -> flat.isDone() && !mc.isPaused());
        }
        FixedStep.start();
        TODO.add(() -> !FixedStep.fresh());
        TODO.add(() -> {
            clocks();
            step = true;
            return true;
        });
        // the first chunks and their light come in real time, not in the game's
        long until = System.nanoTime() + 10_000_000_000L;
        TODO.add(() -> System.nanoTime() > until);
        lookFirst();

        String only = System.getProperty("ntmarms.frameScenes", "");
        List<String> names = only.isBlank() ? List.of() : List.of(only.split(","));
        for (String n : names) ClientSmoke.check(scenes().stream().anyMatch(s -> asked(List.of(n), s.name)), "кадры: есть сцена " + n);
        for (Scene s : scenes()) if (names.isEmpty() || asked(names, s.name)) for (int r = 0; r < RUNS; r++) play(s, r);
        TODO.add(() -> pending == 0);
        TODO.add(() -> {
            end();
            return true;
        });
    }

    // Before any scene: the row of blocks, and whether its colours are where they must be. A game that draws no blocks still
    // takes every picture asked of it, and such a run must fail at once.
    private static void lookFirst() {
        Scene row = scenes().stream().filter(s -> s.name.equals("ov-none")).findFirst().orElseThrow();
        TODO.add(() -> {
            look(FAULTS.contains(BLIND) ? new View("blind", 0.5, Y, 0.5, 0F, -90F) : GUN);
            clearClient();
            onServer(server -> reset(server, row));
            return true;
        });
        sleep(120 * PER_TICK);
        lookNow();
        if (FAULTS.contains(SWAP)) for (int k = 0; k < 40; k++) swap(k);
        if (FAULTS.contains(DISTANCE)) for (int k = 0; k < 20; k++) {
            int round = k + 1;
            TODO.add(() -> {
                Minecraft.getInstance().options.renderDistance().set(3);
                return true;
            });
            sleep(40 * PER_TICK);
            TODO.add(() -> {
                Minecraft.getInstance().options.renderDistance().set(8);
                return true;
            });
            sleep(120 * PER_TICK);
            // the sections are built in real time, not in the game's
            long[] until = {0};
            TODO.add(() -> {
                if (until[0] == 0) until[0] = System.nanoTime() + 2_000_000_000L;
                return System.nanoTime() > until[0];
            });
            lookNow();
            TODO.add(() -> {
                ClientSmoke.check(true, "кадры: дальность 3 и 8, раз " + round);
                return true;
            });
        }
    }

    // the row laid and taken away in the dark room, the picture against the client's own block; a row still seen after five
    // seconds more, with the block gone, is a section the game (or a mod) never built anew
    private static void swap(int k) {
        boolean laid = k % 2 == 0;
        Scene next = scenes().stream().filter(s -> s.name.equals(laid ? "ov-noneD" : "ov-none0D")).findFirst().orElseThrow();
        TODO.add(() -> {
            onServer(server -> reset(server, next));
            return true;
        });
        sleep(120 * PER_TICK);
        for (int look = 0; look < 2; look++) {
            boolean last = look == 1;
            long[] until = {0};
            boolean[] asked = {false}, done = {false};
            TODO.add(() -> {
                if (until[0] == 0) until[0] = System.nanoTime() + (last ? 5_000_000_000L : 500_000_000L);
                if (last && !swapWrong) return true;
                if (System.nanoTime() < until[0]) return false;
                if (!asked[0]) {
                    asked[0] = true;
                    //? if >=26 {
                    net.minecraft.client.Screenshot.takeScreenshot(Minecraft.getInstance().gameRenderer.mainRenderTarget(), image -> done[0] = swapped(image, k, laid, last));
                    //?} else {
                    /*done[0] = swapped(net.minecraft.client.Screenshot.takeScreenshot(Minecraft.getInstance().getMainRenderTarget()), k, laid, last);
                    *///?}
                }
                return done[0];
            });
        }
    }

    private static boolean swapWrong;

    private static boolean swapped(NativeImage image, int k, boolean laid, boolean last) {
        try (image) {
            int[] ice = at(image, 565, 330);
            boolean seen = ice[2] > ice[0] + 20;
            swapWrong = seen != laid;
            String block = Minecraft.getInstance().level.getBlockState(new BlockPos(0, Y + 1, ROW)).getBlock().toString();
            ClientSmoke.check(!swapWrong, "смена " + k + (last ? " ещё через 5 с" : "") + ": ряд " + (laid ? "стоит" : "убран") + ", в кадре "
                    + (seen ? "есть" : "нет") + ", блок у клиента " + block);
            if (swapWrong) {
                image.writeToFile(Path.of(DIR, "swap-" + k + (last ? "-late" : "") + ".png"));
                Files.writeString(Path.of(DIR, "swap-" + k + (last ? "-late" : "") + ".txt"), worldState());
            }
        } catch (java.io.IOException e) {
            ClientSmoke.check(false, "смена " + k + ": " + e);
        }
        return true;
    }

    private static void lookNow() {
        boolean[] done = {false};
        TODO.add(() -> {
            Minecraft mc = Minecraft.getInstance();
            //? if >=26 {
            net.minecraft.client.Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> done[0] = lookedAt(image));
            //?} else {
            /*done[0] = lookedAt(net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget()));
            *///?}
            return true;
        });
        // blocks missing: every section built anew and a second picture; the blocks back in it were lost in the drawing alone
        int[] wait = {0};
        long[] until = {0};
        TODO.add(() -> {
            if (!done[0]) return false;
            if (missing.isEmpty()) return true;
            Minecraft mc = Minecraft.getInstance();
            if (wait[0]++ == 0) {
                //? if >=26 {
                mc.levelExtractor.allChanged();
                //?} else {
                /*mc.levelRenderer.allChanged();
                *///?}
                until[0] = System.nanoTime() + 5_000_000_000L;
            }
            if (wait[0] < 120 * PER_TICK || System.nanoTime() < until[0]) return false;
            anew[0] = false;
            //? if >=26 {
            net.minecraft.client.Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> anew[0] = after(image));
            //?} else {
            /*anew[0] = after(net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget()));
            *///?}
            return true;
        });
        TODO.add(() -> {
            if (missing.isEmpty()) return true;
            if (!anew[0]) return false;
            throw new IllegalStateException("в кадре нет: " + missing + ", съёмка остановлена");
        });
    }

    private static final List<String> missing = new ArrayList<>();

    private static final boolean[] anew = {false};

    private static boolean after(NativeImage image) {
        try (image) {
            image.writeToFile(Path.of(DIR, "check-anew.png"));
            Files.writeString(Path.of(DIR, "empty-anew.txt"), worldState());
        } catch (java.io.IOException e) {
            missing.add(e.toString());
        }
        return true;
    }

    private static boolean lookedAt(NativeImage image) {
        try (image) {
            image.writeToFile(Path.of(DIR, "check.png"));
            int[] floor = at(image, 115, 690), wall = at(image, 565, 60), stained = at(image, 340, 330), ice = at(image, 565, 330),
                    slime = at(image, 715, 330), water = at(image, 1015, 330);
            boolean glass = false;
            for (int x = 130; x < 290; x++) {
                int[] c = at(image, x, 330);
                glass |= c[2] > c[0] + 20 && c[2] < 200;
            }
            seen("пол", grey(floor) && floor[0] > 100 && floor[0] < 200, floor);
            seen("стена", grey(wall) && wall[0] > 40 && wall[0] < 130, wall);
            seen("стекло", glass, at(image, 190, 330));
            seen("цветное стекло", stained[0] > wall[0] + 25 && grey(stained), stained);
            seen("лёд", ice[2] > ice[0] + 20 && ice[2] < 200, ice);
            seen("слизь", slime[1] > slime[0] + 20 && slime[1] > slime[2] + 20, slime);
            seen("вода", water[2] > water[0] + 40 && water[2] < 200, water);
            if (!missing.isEmpty()) Files.writeString(Path.of(DIR, "empty.txt"), worldState());
        } catch (java.io.IOException e) {
            missing.add(e.toString());
        }
        return true;
    }

    // What a run that found no blocks in its picture leaves behind: whether the client has the blocks, whether their sections are
    // built and seen, and what every thread was at. shoot.sh keeps it with the log.
    private static String worldState() {
        Minecraft mc = Minecraft.getInstance();
        StringBuilder b = new StringBuilder("missing " + missing + "\nplayer " + mc.player.position() + " yaw " + mc.player.getYRot()
                + " pitch " + mc.player.getXRot() + "\nchunks " + mc.level.getChunkSource().gatherStats() + "\n");
        java.util.Map<String, Integer> near = new java.util.TreeMap<>();
        for (net.minecraft.core.BlockPos at : net.minecraft.core.BlockPos.betweenClosed(mc.player.blockPosition().offset(-8, -4, -8),
                mc.player.blockPosition().offset(8, 6, 8))) near.merge(mc.level.getBlockState(at).getBlock().toString(), 1, Integer::sum);
        b.append("blocks near ").append(near).append("\nall sections drawn ").append(mc.levelRenderer.hasRenderedAllSections()).append('\n');
        //? if >=26 {
        java.util.Map<String, Integer> built = new java.util.TreeMap<>();
        for (var section : mc.levelRenderer.visibleSections()) {
            var mesh = section.getSectionMesh();
            built.merge(mesh == net.minecraft.client.renderer.chunk.CompiledSectionMesh.UNCOMPILED ? "not built"
                    : mesh.hasRenderableLayers() ? "built" : "empty", 1, Integer::sum);
        }
        b.append("sections seen ").append(built).append(", near ").append(mc.levelRenderer.nearbyVisibleSections().size())
                .append("\nbuilder ").append(mc.levelRenderer.sectionRenderDispatcher().getStats())
                .append("\nchunks waited for ").append(mc.levelRenderer.sectionOcclusionGraph().expectedChunks().size()).append('\n');
        //?} else {
        /*b.append("sections ").append(mc.levelRenderer.getSectionStatistics()).append('\n');
        *///?}
        for (String row : SectionRows.rows()) b.append(row).append('\n');
        Runtime r = Runtime.getRuntime();
        b.append("memory ").append(r.totalMemory() - r.freeMemory() >> 20).append(" of ").append(r.maxMemory() >> 20).append(" MB\n");
        Thread.getAllStackTraces().forEach((thread, stack) -> {
            b.append('\n').append(thread.getName()).append(' ').append(thread.getState()).append('\n');
            for (StackTraceElement e : stack) b.append("    ").append(e).append('\n');
        });
        return b.toString();
    }

    private static void seen(String what, boolean is, int[] colour) {
        if (FAULTS.contains(SHADED)) {
            ClientSmoke.check(true, "кадры: под шейдером, не судится: " + what + " " + java.util.Arrays.toString(colour));
            return;
        }
        ClientSmoke.check(is, "кадры: видно " + what + " " + java.util.Arrays.toString(colour));
        if (!is) missing.add(what);
    }

    private static boolean grey(int[] c) {
        return Math.abs(c[0] - c[2]) < 15 && Math.abs(c[0] - c[1]) < 15;
    }

    // red, green, blue of a point of a picture 1280 by 720
    private static int[] at(NativeImage image, int x, int y) {
        x = x * image.getWidth() / 1280;
        y = y * image.getHeight() / 720;
        //? if >=26 {
        int c = image.getPixel(x, y);
        return new int[] {c >> 16 & 255, c >> 8 & 255, c & 255};
        //?} else {
        /*int c = image.getPixelRGBA(x, y);
        return new int[] {c & 255, c >> 8 & 255, c >> 16 & 255};
        *///?}
    }

    // the scenes of one thing over another
    private static final String FLAT = "(ov|wa|su|sk|h5|h8|s5|s8|hc|cb|ci|ca|cr|fl|pf|ps|pt|ph|pw)-";

    // ov-*: every scene whose name begins so
    private static boolean asked(List<String> names, String name) {
        return names.stream().anyMatch(n -> {
            int cut = n.indexOf('#');
            if (cut < 0) return n.endsWith("*") ? name.startsWith(n.substring(0, n.length() - 1)) : name.equals(n);
            List<String> whole = List.of(n.substring(0, cut));
            if (!asked(whole, name)) return false;
            if (known == null) known = scenes().stream().map(Scene::name).toList();
            int slash = n.indexOf('/', cut), of = Integer.parseInt(n.substring(slash + 1));
            return known.stream().filter(k -> asked(whole, k)).toList().indexOf(name) % of == Integer.parseInt(n.substring(cut + 1, slash)) - 1;
        });
    }

    // every scene's name, in order
    private static List<String> known;

    // Only the run's own keys: what the file has not is the mod's default. A file the mod makes itself would hold the
    // values of the gun in the player's hand, left there by the run before, and give them to every other gun.
    // a fault made here, not a setting of the mod's
    private static boolean own(String fault) {
        //? if >=26 {
        if (NextFrames.FAULTS.contains(fault)) return true;
        //?}
        return OWN.contains(fault);
    }

    private static void settings() throws java.io.IOException {
        List<String> all = new ArrayList<>(List.of(STILL));
        for (String s : System.getProperty("ntmarms.frameFault", "").split(",")) if (!s.isBlank() && !own(s)) all.add(s);
        for (String s : all) {
            String key = s.substring(0, s.indexOf('=')).trim();
            ClientSmoke.check(Config.isKey(key), "кадры: есть настройка " + key);
        }
        Files.write(GameDirs.get().config().resolve("ntmarms.properties"), all);
    }

    // -PframeFault=fabulous=true: the game's best graphics, not one of the mod's settings
    private static final String FABULOUS = "fabulous=true";
    // -PframeFault=again=true: every run with the first one's seeds, to tell whether a scene repeats
    private static final String SAME = "again=true";
    // plain=true: the overlays with the game's own textures; blind=true: the first look goes past the row, up, which must fail
    // the run (see lookedAt); distance=20: the view distance from 3 to 8 again and again, a look after each; swap=40: the row laid
    // and taken away again and again (see swap)
    private static final String PLAIN = "plain=true", BLIND = "blind=true", DISTANCE = "distance=20", SWAP = "swap=40";
    // the fire's cubes without their depth: slime, ice and water, drawn later, then lie over a fire before them
    private static final String NO_DEPTH = "firedepth=off";
    // under a shader pack the colours are the pack's: the known points are written down, and the picture is for the eyes
    private static final String SHADED = "shaded=true";
    private static final List<String> OWN = List.of(FABULOUS, SAME, PLAIN, BLIND, DISTANCE, SWAP, NO_DEPTH, SHADED);
    private static final List<String> FAULTS = List.of(System.getProperty("ntmarms.frameFault", "").split(","));
    private static final boolean AGAIN = FAULTS.contains(SAME);

    private static void options(Minecraft mc) {
        var o = mc.options;
        if (List.of(System.getProperty("ntmarms.frameFault", "").split(",")).contains(FABULOUS)) {
            //? if >=26 {
            o.improvedTransparency().set(true);
            //?} else {
            /*o.graphicsMode().set(net.minecraft.client.GraphicsStatus.FABULOUS);
            *///?}
        }
        o.pauseOnLostFocus = false;
        o.enableVsync().set(false);
        o.framerateLimit().set(260);
        o.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
        // options.txt has it already: 26.2 sometimes draws no block at all after it is changed in the world
        o.renderDistance().set(10);
        o.fov().set(70);
        o.fovEffectScale().set(0.0);
        o.bobView().set(false);
        o.gamma().set(0.5);
        o.entityShadows().set(true);
        o.particles().set(net.minecraft.server.level.ParticleStatus.ALL);
    }

    // the mod's and NTM's clocks from the frames, as TraceScenario has them
    private static void clocks() {
        long origin = FixedStep.now(), ntm = com.hbm.util.GameTime.now() - origin;
        if (ntmNow == null) {
            ntmNow = com.hbm.util.GameTime.CLIENT_NOW;
            ntmMillis = com.hbm.util.GameTime.CLIENT_MILLIS;
        }
        com.hbm.util.GameTime.CLIENT_NOW = () -> FixedStep.now() + ntm;
        com.hbm.util.GameTime.CLIENT_MILLIS = () -> FixedStep.now() + ntm - Math.floorMod(FixedStep.now() - origin, 50L);
        GunClock.use(() -> FixedStep.now() * 1_000_000L);
    }

    // ---- the server's side ----

    private static void before() {
        if (!step) return;
        try {
            // the client gone or stuck: the server must not hang with it
            if (!GO.tryAcquire(120, TimeUnit.SECONDS)) {
                step = false;
                return;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        }
        ticking = true;
        try {
            for (Runnable r; (r = ON_SERVER.poll()) != null; ) r.run();
        } catch (Throwable t) {
            failure = t;
        }
    }

    private static void after() {
        if (!ticking) return;
        ticking = false;
        DONE.release();
    }

    // one server tick, and its packets in the client's queue before the client goes on
    private static void serverTick(Minecraft mc) throws InterruptedException {
        GO.release();
        if (!DONE.tryAcquire(120, TimeUnit.SECONDS)) throw new IllegalStateException("тик сервера не кончился за 120 с");
        if (failure != null) throw new IllegalStateException("на сервере: " + failure, failure);
        var there = player(mc.getSingleplayerServer()).connection.getConnection().channel();
        var here = mc.getConnection().getConnection().channel();
        // sent from the server's loop to the client's, a pass of each in turn
        for (int k = 0; k < 2; k++) {
            there.eventLoop().submit(() -> { }).syncUninterruptibly();
            here.eventLoop().submit(() -> { }).syncUninterruptibly();
        }
    }

    private static ServerPlayer player(MinecraftServer server) {
        return server.getPlayerList().getPlayers().getFirst();
    }

    private static void prepare(MinecraftServer server) {
        var quiet = server.createCommandSourceStack().withSuppressedOutput();
        ServerLevel level = server.overworld();
        for (String c : List.of("time set noon", "weather clear", "kill @e[type=!player]"))
            server.getCommands().performPrefixedCommand(quiet, c);
        // the world is a copy of the bullet check's, whose seed is another one in every tree, and with about a third of them
        // the wind never blows away from the camera (windTime): the seed 1.21.1's stand makes its world with
        //? if >=26 {
        try {
            set(server.getWorldGenSettings().options(), "seed", 0L);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        if (level.getSeed() != 0) throw new IllegalStateException("the stand's world has the seed " + level.getSeed());
        //?}
        var rules = level.getGameRules();
        //? if >=26 {
        rules.set(net.minecraft.world.level.gamerules.GameRules.ADVANCE_TIME, false, server);
        rules.set(net.minecraft.world.level.gamerules.GameRules.ADVANCE_WEATHER, false, server);
        rules.set(net.minecraft.world.level.gamerules.GameRules.SPAWN_MOBS, false, server);
        rules.set(net.minecraft.world.level.gamerules.GameRules.RANDOM_TICK_SPEED, 0, server);
        //?} else {
        /*rules.getRule(net.minecraft.world.level.GameRules.RULE_DAYLIGHT).set(false, server);
        rules.getRule(net.minecraft.world.level.GameRules.RULE_WEATHER_CYCLE).set(false, server);
        rules.getRule(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING).set(false, server);
        rules.getRule(net.minecraft.world.level.GameRules.RULE_RANDOMTICKING).set(0, server);
        *///?}
        ServerPlayer p = player(server);
        p.setGameMode(GameType.CREATIVE);
        room(level);
        p.teleportTo(GUN.x, GUN.y, GUN.z);
        // water and leaves take their colour from the biome: the same one in both worlds
        server.getCommands().performPrefixedCommand(quiet, "fillbiome -12 96 -8 12 112 20 minecraft:plains");
    }

    // a floor and four walls, open to the noon sky
    private static void room(ServerLevel level) {
        BlockState floor = Blocks.SMOOTH_STONE.defaultBlockState(), air = Blocks.AIR.defaultBlockState();
        BlockState wall = Blocks.STONE.defaultBlockState();
        for (int x = -10; x <= 10; x++) for (int z = -6; z <= WALL_Z; z++) for (int y = Y - 1; y <= Y + 12; y++) {
            boolean side = x == -10 || x == 10 || z == -6 || z == WALL_Z;
            level.setBlock(new BlockPos(x, y, z), y < Y ? floor : side ? wall : air, 2);
        }
    }

    // the wind goes by the world's seed and the game's time: the time it blows straight away from the camera at
    private static long windTime(long seed) {
        long best = 0;
        double miss = 9;
        for (long t = 0; t < 720_000; t += 20) {
            double d = Math.abs(Math.IEEEremainder(acup.ntmarms.smoke.SmokeWind.way(seed, t) - Math.PI / 2, 2 * Math.PI));
            if (d < miss) {
                miss = d;
                best = t;
            }
        }
        if (miss > 0.02) throw new IllegalStateException("ветер от камеры не дует ни в какое время: " + miss);
        return best;
    }

    private static void reset(MinecraftServer server, Scene s) {
        ServerLevel level = server.overworld();
        List<Entity> gone = new ArrayList<>();
        for (Entity e : level.getAllEntities()) if (!(e instanceof Player)) gone.add(e);
        gone.forEach(Entity::discard);
        var quiet = server.createCommandSourceStack().withSuppressedOutput();
        for (String c : List.of("gunsmoke clear", "time set " + (s.sky.equals("midnight") ? "midnight" : "noon"),
                "weather " + (s.sky.equals("rain") ? "rain" : "clear"))) server.getCommands().performPrefixedCommand(quiet, c);
        acup.ntmarms.shock.ShockServer.clear();
        ((net.minecraft.world.level.storage.ServerLevelData) level.getLevelData()).setGameTime(windTime(level.getSeed()));
        room(level);
        ServerPlayer p = player(server);
        p.setGameMode(GameType.CREATIVE);
        p.clearFire();
        p.setHealth(p.getMaxHealth());
        p.getInventory().clearContent();
        //? if >=26 {
        p.getInventory().setSelectedSlot(0);
        //?} else {
        /*p.getInventory().selected = 0;
        *///?}
        if (s.gun != null) p.getInventory().setItem(0, gun(s));
        s.before.accept(level);
    }

    static Item item(String id) {
        //? if >=26 {
        Item item = net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
        //?} else {
        /*Item item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(Identifier.parse(id));
        *///?}
        if (item == Items.AIR) throw new IllegalStateException("нет предмета " + id);
        return item;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static ItemStack gun(Scene s) {
        ItemStack stack = StandNtm.bound(new ItemStack(item(s.gun)));
        Magazine mag = AmmoLock.primary(stack);
        // among all the guns there are some without
        if (mag == null && !s.name.startsWith("all-")) throw new IllegalStateException("нет пушки с магазином " + s.gun);
        if (s.ammo != null) mag.setType(stack, s.ammo);
        if (mag != null) mag.setAmount(stack, mag.getCapacity(stack));
        GunBaseNTItem.setIsDrawn(stack, true);
        GunBaseNTItem.setIsEquipped(stack, true);
        GunBaseNTItem.setState(stack, 0, GunBaseNTItem.GunState.IDLE);
        GunBaseNTItem.setTimer(stack, 0, 0);
        return stack;
    }

    private static void trigger(MinecraftServer server, boolean down) {
        ServerPlayer p = player(server);
        ItemStack stack = p.getMainHandItem();
        StandNtm.key(p, stack, KeybindType.GUN_PRIMARY, down);
    }

    private static void onServer(Consumer<MinecraftServer> what) {
        MinecraftServer server = Minecraft.getInstance().getSingleplayerServer();
        ON_SERVER.add(() -> what.accept(server));
    }

    // ---- the client's side ----

    private static boolean minimal(String scene) {
        //? if >=26 {
        return NextFrames.minimalParticles(scene);
        //?} else {
        /*return false;
        *///?}
    }

    private static void play(Scene s, int run) {
        long seed = SEED + (AGAIN ? 0 : run * 1000L);
        TODO.add(() -> {
            look(s.from);
            RadialMenu.close();
            Minecraft.getInstance().options.keyAttack.setDown(false);
            clearClient();
            if (Quality.now() != Quality.HIGH) QualityFrames.step(Quality.HIGH); // the step a scene before left
            hud = s.hud;
            // a portal and leaves shed particles of their own by a random no seed reaches
            Minecraft.getInstance().options.particles().set(java.util.regex.Pattern.compile("^" + FLAT).matcher(s.name).find() || minimal(s.name)
                    ? net.minecraft.server.level.ParticleStatus.MINIMAL : net.minecraft.server.level.ParticleStatus.ALL);
            Minecraft.getInstance().options.cloudStatus().set(s.sky.equals("clouds") ? net.minecraft.client.CloudStatus.FANCY : net.minecraft.client.CloudStatus.OFF);
            onServer(server -> reset(server, s));
            return true;
        });
        // the draw and the item's name over, the room's chunks drawn anew
        sleep(120 * PER_TICK);
        TODO.add(() -> {
            clearClient();
            return true;
        });
        for (View v : s.wallFrames.length > 0 ? List.of(WALL, s.from) : List.of(s.from)) {
            TODO.add(() -> look(v));
            sleep(10 * PER_TICK);
            TODO.add(() -> take(s, run, "bg"));
        }
        // the scene begins on a tick's first frame: its frame 0
        TODO.add(FixedStep::aligned);
        int last = Math.max(max(s.frames), max(s.wallFrames));
        int[] at = {-1};
        TODO.add(() -> {
            int f = ++at[0];
            if (f == 0) {
                Rng.seed(seed);
                seedFire();
                //? if >=26 {
                if (NextFrames.ours(s.name)) NextFrames.seed(seed);
                //?}
                stopClouds();
                seed(Minecraft.getInstance().level.getRandom(), Minecraft.getInstance().player.getRandom(), seed);
                onServer(server -> {
                    seed(server.overworld().getRandom(), player(server).getRandom(), seed);
                });
            }
            for (Act a : s.acts) if (a.frame == f) {
                if (a.here != null) a.here.run();
                else onServer(server -> a.what.accept(server.overworld()));
            }
            // the gun's view is done: over to the wall, some ticks before its first frame
            if (s.wallFrames.length > 0 && f == max(s.frames) + 1) look(WALL);
            if (has(s.frames, f) || has(s.wallFrames, f)) take(s, run, String.format("f%03d", f));
            return f >= last;
        });
        TODO.add(() -> look(GUN));
    }

    // the fire's clock and randoms, which nothing else resets: the same scene burns the same each time
    private static void seedFire() {
        if (FAULTS.contains(NO_DEPTH)) acup.ntmarms.fire.VoxelFire.standDepth(false);
        try {
            Class<?> fire = acup.ntmarms.fire.VoxelFire.class;
            long k = 0;
            for (String name : List.of("RNG", "GROUND_RNG", "STREAM_RNG")) {
                var of = fire.getDeclaredField(name);
                of.setAccessible(true);
                var state = of.getType().getDeclaredField("s");
                state.setAccessible(true);
                state.setLong(of.get(null), SEED + ++k);
            }
            var clock = fire.getDeclaredField("clock");
            clock.setAccessible(true);
            clock.setFloat(null, 0F);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    // The fire goes by the real time, 50 ms a frame at most, none after 0: here that most on a tick's first frame, none on
    // the others, so as much of it burns by a scene's frame whatever the computer had to do
    private static java.lang.reflect.Field fireLast, sight;

    private static void fireTime() {
        try {
            if (fireLast == null) {
                fireLast = acup.ntmarms.fire.VoxelFire.class.getDeclaredField("lastNs");
                fireLast.setAccessible(true);
            }
            fireLast.setLong(null, FixedStep.aligned() ? System.nanoTime() - 1_000_000_000L : 0L);
            // the eyes used to the water, or the water is a little clearer in each scene than in the one before
            if (sight == null) {
                sight = net.minecraft.client.player.LocalPlayer.class.getDeclaredField("waterVisionTime");
                sight.setAccessible(true);
            }
            sight.setInt(Minecraft.getInstance().player, 600);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    // 26.2 has the clouds go by the game's time, which each scene sets; the version before, by the renderer's own count
    private static void stopClouds() {
        //? if <26 {
        /*try {
            var ticks = net.minecraft.client.renderer.LevelRenderer.class.getDeclaredField("ticks");
            ticks.setAccessible(true);
            ticks.setInt(Minecraft.getInstance().levelRenderer, 1000);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        *///?}
    }

    private static void seed(net.minecraft.util.RandomSource level, net.minecraft.util.RandomSource player, long seed) {
        level.setSeed(seed);
        player.setSeed(seed + 1);
    }

    private static void sleep(int frames) {
        int[] left = {frames};
        TODO.add(() -> --left[0] <= 0);
    }

    private static int max(int[] of) {
        int m = 0;
        for (int f : of) m = Math.max(m, f);
        return m;
    }

    private static boolean has(int[] of, int f) {
        for (int k : of) if (k == f) return true;
        return false;
    }

    private static void clearClient() {
        Minecraft mc = Minecraft.getInstance();
        Tracers.clearHoles();
        acup.ntmarms.fire.VoxelFire.clear();
        acup.ntmarms.water.WaterFx.clear();
        acup.ntmarms.gl54.frag.FragFx.clear();
        mc.particleEngine.setLevel(mc.level); // takes every particle away
    }

    private static boolean look(View v) {
        Minecraft.getInstance().options.fov().set(v == ZOOM ? 30 : 70);
        view = v;
        onServer(server -> player(server).teleportTo(v.x, v.y, v.z));
        return true;
    }

    // the player held where the view is, whatever pushes or turns it
    private static void hold(Minecraft mc) {
        var p = mc.player;
        p.setPos(view.x, view.y, view.z);
        p.xo = p.xOld = view.x;
        p.yo = p.yOld = view.y;
        p.zo = p.zOld = view.z;
        p.setDeltaMovement(Vec3.ZERO);
        p.setYRot(view.yaw);
        p.setXRot(view.pitch);
        p.yRotO = p.yHeadRot = p.yHeadRotO = p.yBodyRot = p.yBodyRotO = p.yBob = p.yBobO = view.yaw;
        p.xRotO = p.xBob = p.xBobO = view.pitch;
        StandNtm.recoil(0F);
    }

    static void frame() throws InterruptedException {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        hold(mc);
        fireTime();
        acup.ntmarms.smoke.client.SmokeRender.standSeconds = 1234.5F;
        //? if >=26 {
        mc.gui.toastManager().clear();
        //?} else {
        /*mc.getToasts().clear();
        *///?}
        BooleanSupplier next = TODO.peek();
        if (next == null) return;
        if (next.getAsBoolean()) TODO.remove();
        if (step && FixedStep.aligned()) serverTick(mc);
    }

    // the frame drawn last, still in the game's own target
    private static boolean take(Scene s, int run, String label) {
        Minecraft mc = Minecraft.getInstance();
        Path file = Path.of(DIR, s.name + "-r" + run + "-" + view.name + "-" + label + ".png");
        ROWS.add(s.name + "\t" + run + "\t" + view.name + "\t" + label + "\t" + Tracers.holeCount() + "\t" + left(mc));
        pending++;
        //? if >=26 {
        net.minecraft.client.Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> write(image, file));
        //?} else {
        /*write(net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget()), file);
        *///?}
        return true;
    }

    // the rounds in the gun: how often it fired, which a picture does not tell
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static int left(Minecraft mc) {
        ItemStack stack = mc.player.getMainHandItem();
        Magazine mag = stack.getItem() instanceof GunBaseNTItem ? AmmoLock.primary(stack) : null;
        return mag == null ? -1 : mag.getAmount(stack, mc.player.getInventory());
    }

    private static void write(NativeImage image, Path file) {
        try (image) {
            image.writeToFile(file);
            saved++;
        } catch (Exception e) {
            ClientSmoke.check(false, "кадры: " + file + ": " + e);
        }
        pending--;
    }

    private static java.util.function.LongSupplier ntmNow, ntmMillis;

    private static void end() {
        boolean inStep = step;
        step = false;
        GO.release();
        FixedStep.stop();
        GunClock.use(null);
        // put back by hand: NTM's own install() is for once a game, CrankShaft throws at a second
        com.hbm.util.GameTime.CLIENT_NOW = ntmNow;
        com.hbm.util.GameTime.CLIENT_MILLIS = ntmMillis;
        ClientSmoke.check(inStep, "кадры: сервер шёл шаг в шаг до конца");
        ClientSmoke.check(saved == ROWS.size() - 1 && saved > 0, "кадры: снято " + saved + " из " + (ROWS.size() - 1));
        try {
            Files.write(Path.of(DIR, "frames.tsv"), ROWS);
        } catch (java.io.IOException e) {
            ClientSmoke.check(false, "кадры: запись " + e);
        }
        ClientSmoke.finish();
    }
}
