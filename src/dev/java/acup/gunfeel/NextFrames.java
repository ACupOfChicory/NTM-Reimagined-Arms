package acup.gunfeel;

import com.hbm.entity.effect.EntityNukeTorex;
import com.hbm.handler.HbmKeybinds.EnumKeybind;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import com.hbm.items.weapon.sedna.mags.IMagazine;
import com.hbm.main.ResourceManager;
import com.hbm.particle.ParticleDebris;
import com.hbm.particle.ParticleHaze;
import com.hbm.particle.helper.ExplosionCreator;
import com.hbm.render.loader.GroupObject;
import com.hbm.render.loader.HFRWavefrontObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import acup.gunfeel.FrameStand.Act;
import acup.gunfeel.FrameStand.Scene;
import acup.gunfeel.FrameStand.View;
import acup.gunfeel.nuke.MiniNukeCloud;
import acup.gunfeel.smoke.SmokeKind;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

/**
 * FrameStand's scenes of what NTM itself draws, for one NTM version against another; 26.2 only.
 * all-[gun]: every gun there is, in the hand, aimed, fired and reloading. bl-*: NTM's own blasts. mb-*: the mushroom, the
 * mod's small one and a bomb's, by day before the sky's clouds and at night, behind glass, water and smoke. wp-*: the
 * phosphorus haze. NTM's classes are named as classes, never in strings: a renamed one must not compile.
 *
 * What is drawn by lot here comes from the level's random, which each scene seeds, but for the mushroom's own random, its
 * number (the flare) and the debris' count: {@link #seed}.
 *
 * Faults (-PframeFault): gun=1cm, every gun a hundredth of a block to the side; part=hidden, no model has its second
 * largest part; early=10, blasts and mushrooms two ticks early. For what goes through Flywheel -PmobCpuGeometry, which has
 * it drawn the other way.
 */
final class NextFrames {
    static final String GUN_MOVED = "gun=1cm", PART_HIDDEN = "part=hidden", EARLY = "early=10";
    static final List<String> FAULTS = List.of(GUN_MOVED, PART_HIDDEN, EARLY);

    // the field the blasts are over: ahead of the room and above it, so its shadow is not on the room, within the chunks
    // loaded for the room, so that no scene waits for land
    private static final int FIELD = 150, NEAR = 20, END = 84, HALF = 40, DEEP = 4;
    private static final View OUT = new View("field", 0.5, FIELD, 0.5, 0F, -12F);
    private static final int START = 20;
    private static final int[] NONE = {};
    private static long seed;

    private NextFrames() {
    }

    static void start(List<String> faults) {
        NeoForge.EVENT_BUS.addListener(EntityJoinLevelEvent.class, e -> {
            if (e.getLevel().isClientSide() && e.getEntity() instanceof EntityNukeTorex t) t.getRandom().setSeed(seed);
        });
        if (faults.contains(GUN_MOVED)) NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, RenderHandEvent.class, e -> {
            if (e.getHand() == InteractionHand.MAIN_HAND) e.getPoseStack().translate(0.01F, 0F, 0F);
        });
        if (faults.contains(PART_HIDDEN)) hideParts();
    }

    /** A scene begins: what no seed of the level's reaches. */
    static void seed(long of) {
        seed = of;
        try {
            var debris = ParticleDebris.class.getDeclaredField("seedSeq");
            debris.setAccessible(true);
            debris.setInt(null, 0);
            var count = ServerLevel.class.getDeclaredField("ENTITY_COUNTER");
            count.setAccessible(true);
            ((AtomicInteger) count.get(null)).set(1_000_000);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Of these scenes the ones that need it: the lava sparks of NTM's haze fall by a random no seed reaches. */
    static boolean minimalParticles(String scene) {
        return scene.startsWith("wp-");
    }

    static boolean ours(String scene) {
        return scene.startsWith("bl-") || scene.startsWith("mb-");
    }

    static void scenes(List<Scene> all, List<String> faults) {
        int start = faults.contains(EARLY) ? START - 10 : START;
        guns(all);
        blasts(all, start);
        mushrooms(all, start);
        haze(all);
    }

    // ---- every gun: frame 5 at rest, 90 aimed, 154 and 158 the shot, 190 after it, from 325 on the reload

    private static void guns(List<Scene> all) {
        List<String> ids = new ArrayList<>();
        for (var item : BuiltInRegistries.ITEM) if (item instanceof ItemGunBaseNT) ids.add(BuiltInRegistries.ITEM.getKey(item).toString());
        ids.sort(Comparator.naturalOrder());
        for (String id : ids) {
            List<Act> acts = List.of(new Act(10, l -> aim(l, true)), new Act(95, l -> aim(l, false)),
                    new Act(150, l -> press(l, EnumKeybind.GUN_PRIMARY, true)), new Act(155, l -> press(l, EnumKeybind.GUN_PRIMARY, false)),
                    new Act(300, NextFrames::reload), new Act(310, l -> press(l, EnumKeybind.RELOAD, false)));
            all.add(new Scene("all-" + id.substring(id.indexOf(':') + 1).replaceFirst("^gun_", ""), id, null, NextFrames::rounds, acts,
                    new int[] {5, 90, 154, 158, 190, 325, 350, 400, 500}, NONE, "noon", true));
        }
    }

    private static ItemStack held(ServerLevel level) {
        return player(level).getMainHandItem();
    }

    private static ServerPlayer player(ServerLevel level) {
        return level.getServer().getPlayerList().getPlayers().getFirst();
    }

    private static void aim(ServerLevel level, boolean on) {
        ItemGunBaseNT.setIsAiming(held(level), on);
    }

    private static void press(ServerLevel level, EnumKeybind key, boolean down) {
        ItemStack stack = held(level);
        ((ItemGunBaseNT) stack.getItem()).handleKeybind(player(level), stack, key, down);
    }

    // what the gun in hand takes, for the reload
    private static void rounds(ServerLevel level) {
        List<BulletConfig> takes = AmmoLock.accepted(AmmoLock.primary(held(level)));
        if (takes.isEmpty()) return;
        for (int slot = 2; slot < 6; slot++) {
            ItemStack ammo = takes.getFirst().ammoStack().copy();
            ammo.setCount(ammo.getMaxStackSize());
            player(level).getInventory().setItem(slot, ammo);
        }
    }

    // half a magazine, and the gun ready for the key however long its shot takes
    private static void reload(ServerLevel level) {
        ItemStack stack = held(level);
        IMagazine<?> mag = AmmoLock.primary(stack);
        if (mag != null) mag.setAmount(stack, mag.getCapacity(stack) / 2);
        ItemGunBaseNT.setState(stack, 0, ItemGunBaseNT.GunState.IDLE);
        ItemGunBaseNT.setTimer(stack, 0, 0);
        press(level, EnumKeybind.RELOAD, true);
    }

    // ---- NTM's blasts

    private interface Blast {
        void at(ServerLevel level, double x, double y, double z);
    }

    private static void blasts(List<Scene> all, int start) {
        blast(all, start, "bl-small", 26.5, ExplosionCreator::composeEffectSmall);
        blast(all, start, "bl-standard", 32.5, ExplosionCreator::composeEffectStandard);
        blast(all, start, "bl-large", 40.5, ExplosionCreator::composeEffectLarge);
    }

    private static void blast(List<Scene> all, int start, String name, double z, Blast blast) {
        List<Act> acts = List.of(new Act(start, l -> blast.at(l, 0.5, FIELD, z)), Act.here(start + 2, NextFrames::settle));
        for (String sky : List.of("clouds", "midnight"))
            all.add(new Scene(name + (sky.equals("clouds") ? "" : "-night"), null, null, NextFrames::field, acts, new int[] {30, 60, 120, 250, 400}, NONE,
                    sky, false, OUT));
    }

    // NTM shapes the debris on another thread, in real time: done before the game's next tick, whatever the computer does
    private static void settle() {
        try {
            Thread.sleep(400);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // ---- the mushroom at 0.2, 1, 3 and 10 seconds

    private static void mushrooms(List<Scene> all, int start) {
        Blast mini = (l, x, y, z) -> MiniNukeCloud.spawn(l, x, y, z, 8F, false), big = (l, x, y, z) -> EntityNukeTorex.statFac(l, x, y, z, 50F);
        Consumer<ServerLevel> field = NextFrames::field;
        for (String sky : List.of("clouds", "midnight")) {
            String end = sky.equals("clouds") ? "" : "-night";
            mushroom(all, start, "mb-mini" + end, field, mini, sky, false);
            mushroom(all, start, "mb-big" + end, field, big, sky, false);
        }
        mushroom(all, start, "mb-mini-glass", field.andThen(l -> FrameStand.window(l, FIELD, 5)), mini, "clouds", false);
        mushroom(all, start, "mb-mini-water", field.andThen(NextFrames::sheet), mini, "clouds", false);
        mushroom(all, start, "mb-mini-smoke", field, mini, "clouds", true);
    }

    private static void mushroom(List<Scene> all, int start, String name, Consumer<ServerLevel> room, Blast blast, String sky, boolean smoke) {
        List<Act> acts = new ArrayList<>(List.of(new Act(start, l -> blast.at(l, 0.5, FIELD, 45.5)), Act.here(START + 90, () -> there(name))));
        if (smoke) acts.add(new Act(0, l -> FrameStand.puff(l, SmokeKind.SMOKE, FIELD + 3, 12)));
        all.add(new Scene(name, null, null, room, acts, new int[] {START + 20, START + 100, START + 300, START + 1000}, NONE, sky, false, OUT));
    }

    // a mushroom that never came is one picture of an empty field like another
    private static void there(String scene) {
        int n = 0;
        for (var e : Minecraft.getInstance().level.entitiesForRendering()) if (e instanceof EntityNukeTorex t && !t.cloudlets.isEmpty()) n++;
        ClientSmoke.check(n == 1, "кадры: " + scene + ": грибов " + n);
    }

    // the ground once for the run: none of these blasts breaks it. What stands before the camera, and the walls the scenes
    // by the clouds leave ahead of it, away each time
    private static void field(ServerLevel level) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        if (!level.getBlockState(at.set(HALF, FIELD - DEEP, END)).is(Blocks.DIRT))
            for (int x = -HALF; x <= HALF; x++) for (int z = NEAR; z <= END; z++) for (int y = FIELD - DEEP; y < FIELD; y++)
                put(level, at.set(x, y, z), y == FIELD - 1 ? Blocks.SMOOTH_STONE : Blocks.DIRT);
        for (int x = -34; x <= 34; x++) for (int y = FIELD; y <= 240; y++) put(level, at.set(x, y, 17), Blocks.AIR);
        for (int x = -9; x <= 9; x++) for (int y = FIELD; y <= FIELD + 8; y++) for (int z = 3; z <= 7; z++) put(level, at.set(x, y, z), Blocks.AIR);
    }

    private static void put(ServerLevel level, BlockPos at, Block of) {
        if (!level.getBlockState(at).is(of)) level.setBlock(at, of.defaultBlockState(), 18);
    }

    // a sheet of water before the camera, held by barriers, which are not seen
    private static void sheet(ServerLevel level) {
        for (int x = -9; x <= 9; x++) for (int y = FIELD; y <= FIELD + 8; y++) {
            for (int z = 4; z <= 6; z += 2) level.setBlock(new BlockPos(x, y, z), Blocks.BARRIER.defaultBlockState(), 18);
            level.setBlock(new BlockPos(x, y, 5), Blocks.WATER.defaultBlockState(), 18);
        }
    }

    // ---- the phosphorus haze: faint, at its thickest at 200 ticks; before dark walls, and with the row of see-through things

    private static void haze(List<Scene> all) {
        Consumer<ServerLevel> nothing = l -> { };
        for (String room : List.of("", "-row", "-dark")) for (String what : List.of("none", "back", "front")) {
            if (room.isEmpty() && what.equals("back")) continue;
            List<Act> acts = what.equals("none") ? List.of() : List.of(Act.here(0, () -> {
                Minecraft mc = Minecraft.getInstance();
                mc.particleEngine.add(new ParticleHaze(mc.level, 0.5, FrameStand.Y + 1, what.equals("back") ? 12.5 : 4.5));
            }));
            all.add(new Scene("wp-" + what + room, null, null, room.equals("-row") ? FrameStand::row : room.equals("-dark") ? FrameStand::dark : nothing, acts,
                    new int[] {500, 1000}, NONE, "noon", false));
        }
    }

    // ---- a fault: a part gone from every model of NTM's

    private static void hideParts() {
        int hidden = 0;
        try {
            for (var f : ResourceManager.class.getDeclaredFields()) {
                if (!HFRWavefrontObject.class.isAssignableFrom(f.getType()) || !java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                f.setAccessible(true);
                GroupObject[] of = f.get(null) instanceof HFRWavefrontObject model ? model.groups : new GroupObject[0];
                if (of.length < 2) continue;
                GroupObject part = Arrays.stream(of).sorted(Comparator.comparingInt(GroupObject::faceCount).reversed()).toList().get(1);
                // one quad of no size, not none: a mesh of nothing is a case of its own for what draws it
                of[Arrays.asList(of).indexOf(part)] = new GroupObject(part.name, new float[GroupObject.QUAD], new float[3]);
                hidden++;
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        ClientSmoke.check(hidden > 0, "кадры: часть спрятана у " + hidden + " моделей");
    }
}
