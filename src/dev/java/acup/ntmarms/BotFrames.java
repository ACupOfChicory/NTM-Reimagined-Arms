package acup.ntmarms;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;

import acup.ntmarms.ai.AiPose;
import acup.ntmarms.ai.client.BotAnimation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * FrameStand's scenes of the bots' look: a row of mobs of several kinds, each set the pose the mob AI's server side would
 * give it (the attachment, as it is synced), through all the poses one after the other. The first of a row is NTM's FBI
 * agent, whose arms have elbows: the others' guns must point as its does.
 *
 * bot-old and bot-wild hold only NTM's own two, whose look must stay to the pixel from one version of the mod to the
 * next; bot-plain is mobs the AI does not drive, which must look as without the mod's bots.
 */
final class BotFrames {
    private static final int Y = FrameStand.Y, FIRST = 9000;
    private static final double Z = 4.3, APART = 1.75, RUN = 0.27, WALK = 0.12;
    private static final String FBI = "hbm:entity_fbi", DUMMY = "hbm:entity_test_dummy";
    private static final String[] A = {FBI, "zombie", "skeleton", "piglin", "drowned"},
            B = {FBI, DUMMY, "hbm:entity_undead_soldier", "stray", "zombified_piglin"}, OLD = {FBI, FBI, DUMMY, FBI, DUMMY};
    private static final String[] T51 = {"hbm:t51_helmet", "hbm:t51_plate", "hbm:t51_legs", "hbm:t51_boots"},
            IRON = {"iron_helmet", "iron_chestplate", "iron_leggings", "iron_boots"};
    private static final EquipmentSlot[] WORN = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final List<Mob> ROW = new ArrayList<>();
    private static final int[] NONE = {};

    private BotFrames() {
    }

    static void scenes(List<FrameStand.Scene> all) {
        for (boolean side : new boolean[] {true, false}) {
            String at = side ? "side" : "front";
            float yaw = side ? 105F : 160F;
            all.add(poses("bot-a-" + at, A, yaw, null));
            all.add(poses("bot-b-" + at, B, yaw, null));
        }
        all.add(poses("bot-t51", A, 140F, T51));
        all.add(poses("bot-iron", B, 140F, IRON));
        all.add(poses("bot-old", OLD, 120F, null));
        all.add(poses("bot-old-t51", OLD, 120F, T51));
        all.add(hits("bot-hits-a", A));
        all.add(hits("bot-hits-b", B));
        all.add(boxes("bot-boxes-a", A));
        all.add(boxes("bot-boxes-b", B));
        all.add(moving("bot-run", A, RUN, AiPose.HOLD, true));
        all.add(moving("bot-run-b", B, RUN, AiPose.HOLD, true));
        all.add(moving("bot-walk", A, WALK, AiPose.AIM, true));
        all.add(moving("bot-old-run", OLD, RUN, AiPose.HOLD, true));
        // not the AI's: NTM's own two as they walk without it, and mobs that must look as the game has them
        all.add(moving("bot-wild", OLD, WALK, AiPose.HOLD, false));
        all.add(moving("bot-plain", new String[] {"zombie", "skeleton", "piglin", "drowned", "stray"}, WALK, AiPose.HOLD, false));
        all.add(scene("bot-plain-still", l -> {
            row(l, new String[] {"zombie", "skeleton", "piglin", "drowned", "stray"}, 140F, IRON, 0);
            ROW.get(1).setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(FrameStand.item("bow")));
            ROW.get(2).setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(FrameStand.item("crossbow")));
            ROW.get(3).setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(FrameStand.item("trident")));
        }, List.of(at(50, l -> ROW.forEach(m -> m.setAggressive(true)))), 40, 100));
    }

    private static FrameStand.Scene scene(String name, Consumer<ServerLevel> before, List<FrameStand.Act> acts, int... frames) {
        return new FrameStand.Scene(name, null, null, before, acts, frames, NONE, "noon", false);
    }

    private static FrameStand.Act at(int frame, Consumer<ServerLevel> what) {
        return new FrameStand.Act(frame, what);
    }

    // every pose in turn; a pose is over its coming in by the frame it is taken on
    private static FrameStand.Scene poses(String name, String[] kinds, float yaw, String[] worn) {
        List<FrameStand.Act> a = new ArrayList<>();
        a.add(at(0, l -> set(l, AiPose.STAND, 0, AiPose.HOLD, AiPose.NONE, 0)));
        a.add(at(100, l -> set(l, AiPose.STAND, 0, AiPose.AIM, AiPose.NONE, 0)));
        a.add(at(200, l -> set(l, AiPose.CROUCH, 0, AiPose.AIM, AiPose.NONE, 0)));
        a.add(at(300, l -> set(l, AiPose.STAND, 100, AiPose.AIM, AiPose.NONE, 0)));
        a.add(at(400, l -> set(l, AiPose.STAND, -100, AiPose.AIM, AiPose.NONE, 0)));
        a.add(at(500, l -> set(l, AiPose.CROUCH, 0, AiPose.BLIND, AiPose.NONE, 0)));
        a.add(at(600, l -> set(l, AiPose.STAND, 0, AiPose.STACK, AiPose.NONE, 0)));
        a.add(at(700, l -> set(l, AiPose.PRONE, 0, AiPose.AIM, AiPose.NONE, 0)));
        a.add(at(850, l -> set(l, AiPose.STAND, 0, AiPose.HOLD, AiPose.NONE, 0)));
        a.add(at(950, l -> set(l, AiPose.STAND, 0, AiPose.HOLD, AiPose.RELOAD, 60)));
        a.add(at(1250, l -> set(l, AiPose.STAND, 0, AiPose.HOLD, AiPose.THROW, 0)));
        a.add(at(1450, l -> set(l, AiPose.STAND, 0, AiPose.AIM, AiPose.NONE, 0)));
        a.add(at(1550, l -> set(l, AiPose.STAND, 0, AiPose.AIM, AiPose.SHOT, 0)));
        a.add(at(1600, BotFrames::hurt));
        a.add(at(1700, l -> set(l, AiPose.STAND, 0, AiPose.HOLD, AiPose.SIGNAL_POINT, 0)));
        // let go by the AI: each its own look again
        a.add(at(1800, l -> ROW.forEach(m -> m.removeData(AiPose.Sync.TYPE))));
        return scene(name, l -> row(l, kinds, yaw, worn, 0), a, 90, 190, 290, 390, 490, 590, 690, 840, 1010, 1090, 1180, 1275, 1300, 1330,
                1540, 1552, 1556, 1606, 1616, 1740, 1900);
    }

    // one model draws every mob of a kind, over and over: what ten hits have pushed is back where it was once they are over
    private static FrameStand.Scene hits(String name, String[] kinds) {
        List<FrameStand.Act> a = new ArrayList<>();
        a.add(FrameStand.Act.here(0, () -> BotAnimation.standStill = true));
        a.add(at(0, l -> set(l, AiPose.STAND, 0, AiPose.AIM, AiPose.NONE, 0)));
        a.add(FrameStand.Act.here(100, () -> watch(BEFORE)));
        a.add(FrameStand.Act.here(105, () -> watch(null)));
        for (int i = 0; i < 10; i++) a.add(at(120 + 110 * i, BotFrames::hurt));
        a.add(FrameStand.Act.here(1500, () -> watch(AFTER)));
        a.add(FrameStand.Act.here(1505, () -> {
            watch(null);
            BotAnimation.standStill = false;
            judge(name, kinds.length);
        }));
        a.add(at(1550, l -> ROW.forEach(m -> m.removeData(AiPose.Sync.TYPE))));
        return scene(name, l -> row(l, kinds, 140F, null, 0), a, 90, 1130, 1490, 1650);
    }

    // where the parts of each model a mob is drawn with are, px: by the mob and the model
    private static final Map<String, float[]> BEFORE = new TreeMap<>(), AFTER = new TreeMap<>();

    private static void watch(Map<String, float[]> into) {
        if (into == null) {
            BotAnimation.standFeel = null;
            return;
        }
        into.clear();
        BotAnimation.standFeel = (f, p, state) -> {
            ModelPart[] parts = {p.head(), p.body(), p.rightArm(), p.leftArm(), p.rightLeg(), p.leftLeg()};
            float[] at = new float[parts.length * 3];
            for (int i = 0; i < parts.length; i++) {
                at[i * 3] = parts[i].x;
                at[i * 3 + 1] = parts[i].y;
                at[i * 3 + 2] = parts[i].z;
            }
            into.put(f.entity() - FIRST + "/" + System.identityHashCode(p.head()), at);
        };
    }

    private static void judge(String name, int mobs) {
        double most = 0;
        String whose = "";
        for (var was : BEFORE.entrySet()) {
            float[] now = AFTER.get(was.getKey());
            for (int i = 0; i < was.getValue().length; i++) {
                double off = now == null ? 1000 : Math.abs(now[i] - was.getValue()[i]);
                if (off > most) {
                    most = off;
                    whose = " (моб " + was.getKey() + ", часть " + i / 3 + ")";
                }
            }
        }
        long seen = BEFORE.keySet().stream().map(k -> k.substring(0, k.indexOf('/'))).distinct().count();
        ClientSmoke.check(seen == mobs && most < 0.05, name + ": после десяти попаданий части на месте: мобов " + seen + " из " + mobs
                + ", моделей " + BEFORE.size() + ", сдвиг " + String.format(Locale.ROOT, "%.3f", most) + " точки" + whose);
    }

    // the exact hitboxes as F3+B draws them, over the same poses
    private static FrameStand.Scene boxes(String name, String[] kinds) {
        List<FrameStand.Act> a = new ArrayList<>();
        a.add(FrameStand.Act.here(0, () -> outlines(true)));
        a.add(at(0, l -> set(l, AiPose.STAND, 0, AiPose.AIM, AiPose.NONE, 0)));
        a.add(at(100, l -> set(l, AiPose.CROUCH, 100, AiPose.AIM, AiPose.NONE, 0)));
        a.add(at(200, l -> set(l, AiPose.PRONE, 0, AiPose.AIM, AiPose.NONE, 0)));
        a.add(at(350, l -> set(l, AiPose.STAND, 0, AiPose.HOLD, AiPose.RELOAD, 60)));
        a.add(FrameStand.Act.here(500, () -> outlines(false)));
        return scene(name, l -> row(l, kinds, 125F, null, 0), a, 90, 190, 340, 420, 505);
    }

    private static FrameStand.Scene moving(String name, String[] kinds, double speed, byte arms, boolean driven) {
        List<FrameStand.Act> a = new ArrayList<>();
        if (driven) a.add(at(0, l -> set(l, AiPose.STAND, 0, arms, AiPose.NONE, 0)));
        for (int t = 10; t < 40; t++) a.add(at(t * FrameStand.PER_TICK, l -> ROW.forEach(m -> m.setPos(m.getX() + speed, m.getY(), m.getZ()))));
        a.add(at(210, BotFrames::hurt));
        return scene(name, l -> row(l, kinds, -90F, null, -speed * 20), a, 40, 110, 114, 118, 122, 130, 140, 160, 180, 199, 216, 260);
    }

    private static void row(ServerLevel level, String[] kinds, float yaw, String[] worn, double x) {
        ROW.clear();
        for (int k = 0; k < kinds.length; k++) {
            Mob m = mob(level, kinds[k]);
            // the same one every run: a bot's breathing goes by it
            m.setId(FIRST + k);
            m.setNoAi(true);
            m.setSilent(true);
            m.setPersistenceRequired();
            m.setLeftHanded(false);
            m.setBaby(false);
            if (m instanceof AbstractPiglin p) p.setImmuneToZombification(true);
            // seen from +z's other side: the first is on the left
            double at = 0.5 + x + ((kinds.length - 1) / 2.0 - k) * APART;
            m.setPos(at, Y, Z);
            m.setYRot(yaw);
            m.setYBodyRot(yaw);
            m.setYHeadRot(yaw);
            if (worn != null) for (int i = 0; i < 4; i++) m.setItemSlot(WORN[i], new ItemStack(FrameStand.item(worn[i])));
            m.setItemSlot(EquipmentSlot.MAINHAND, StandNtm.bound(new ItemStack(FrameStand.item("hbm:gun_g3"))));
            level.addFreshEntity(m);
            ROW.add(m);
        }
        // the noon sun burns half of them: a shade out of sight
        for (int bx = -9; bx <= 9; bx++) level.setBlock(new BlockPos(bx, Y + 11, (int) Z), Blocks.SMOOTH_STONE.defaultBlockState(), 2);
    }

    private static Mob mob(ServerLevel level, String id) {
        Identifier of = Identifier.parse(id);
        //? if >=26 {
        EntityType<?> type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getValue(of);
        Entity e = type.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
        //?} else {
        /*EntityType<?> type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.get(of);
        Entity e = type.create(level);
        *///?}
        if (!(e instanceof Mob m) || !net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(type).equals(of))
            throw new IllegalStateException("нет моба " + id);
        return m;
    }

    private static void set(ServerLevel level, byte stance, int lean, byte arms, byte action, int ticks) {
        int now = (int) level.getGameTime();
        for (Mob m : ROW) {
            m.setPose(stance == AiPose.PRONE ? Pose.SWIMMING : stance == AiPose.CROUCH ? Pose.CROUCHING : Pose.STANDING);
            m.setData(AiPose.Sync.TYPE, new AiPose(stance, (byte) lean, (byte) 0, now, arms, action, now, (short) ticks, AiPose.FIGHT));
        }
    }

    private static void hurt(ServerLevel level) {
        for (Mob m : ROW) {
            //? if >=26 {
            m.hurtServer(level, level.damageSources().generic(), 1F);
            //?} else {
            /*m.hurt(level.damageSources().generic(), 1F);
            *///?}
            m.setDeltaMovement(Vec3.ZERO);
        }
    }

    private static void outlines(boolean on) {
        Minecraft mc = Minecraft.getInstance();
        //? if >=26 {
        mc.debugEntries.setStatus(net.minecraft.client.gui.components.debug.DebugScreenEntries.ENTITY_HITBOXES,
                on ? net.minecraft.client.gui.components.debug.DebugScreenEntryStatus.ALWAYS_ON : net.minecraft.client.gui.components.debug.DebugScreenEntryStatus.NEVER);
        //?} else {
        /*mc.getEntityRenderDispatcher().setRenderHitBoxes(on);
        *///?}
    }
}
