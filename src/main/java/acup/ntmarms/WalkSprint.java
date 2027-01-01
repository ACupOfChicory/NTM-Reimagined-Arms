package acup.ntmarms;

import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.render.item.weapon.sedna.WeaponItemRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import acup.ntmarms.tacz.JumpingSway;
import acup.ntmarms.tacz.MoveState;

/**
 * The gun bobbing in step with walking and swaying a little while the player stands (walkSway), and lowered to the side
 * while sprinting (sprintPose), by the reference measurements (notes/measure.md is local). Applied in view space before NTM places the gun, so the arms go
 * with it; NTM's own walking bob is left out for a gun that has walkSway on (MixinItemRenderWeaponBase).
 *
 * <p>What it decides (the measured moves, the phase by the steps on the ground, the weights coming in and out, the
 * frame's poses and shift) is core's WalkSprintBase, the standing sway is core's IdleSway, the player's reads for tacz.MoveState and tacz.JumpingSway are
 * ports of theirs. Here: the reads of the player, NTM and the gun at a wall (GunAtWall), the frame's clock, the turns
 * on the PoseStack around the gun's middle, and the gun measured after NTM placed it (gunPlaced).
 */
public final class WalkSprint {
    /**
     * The gun at a wall's pose (GunAtWall.pose), as core's WalkSprintBase.Pose. One pose: degrees (pitch + = muzzle up, yaw + = muzzle left, roll + = top to the left), turned around the gun's
     * middle as roll, then yaw, then pitch (outermost first), and a shift in the gun's length (x right, y up, z back,
     * toward the eye).
     */
    public record Pose(float pitch, float yaw, float roll, float x, float y, float z) {
    }

    // the walk and the run: their weights, the steps, the frame's poses (core)
    private static final WalkSprintBase.Walker WALKER = new WalkSprintBase.Walker();
    private static final WalkSprintBase.Frames FRAMES = new WalkSprintBase.Frames();
    // the gun's sway while the player stands
    private static final IdleSway IDLE = new IdleSway();
    private static final WallMove WALL = new WallMove();
    // the sprint pose's weight as applied the last frame, for the stand
    private static float sprintShare;
    // run, walk or idle for the player, from the last client tick
    private static MoveState state = MoveState.IDLE;
    // the player the distances belong to (a new world or a respawn starts over)
    private static Object lastPlayer;
    private static final GunPlaceFrame<Item> FRAME = new GunPlaceFrame<>();
    private static final GunPlaceFrame.Guns<Item> GUNS = new GunPlaceFrame.Guns<Item>() {
        public boolean ends(Item item, Vector3f back, Vector3f front) { return Arms.F.gunEndsRendered(item, back, front); }
        public boolean middle(Item item, Vector3f mid) { return Arms.F.gunMiddleRendered(item, mid); }
        public void placed(Item item, Vector3f back, Vector3f front, Vector3f drawn, Vector3f localFront, float length) {
            GunAtWall.placed(item, back, front, drawn, localFront, length);
        }
    };

    private WalkSprint() {
    }

    /**
     * WalkSprint bobs the gun drawn, so NTM's own walking bob is left out (MixinItemRenderWeaponBase). Not for an akimbo
     * pair (as last drawn) or a left main hand: NTM draws those through the other hand's pass, which WalkSprint leaves
     * alone, so they keep NTM's bob.
     */
    public static boolean bobOff() {
        if (!Config.enabled || Config.walkSway <= 0F || Arms.aside() || NtmArms.currentAkimbo) return false;
        var mc = net.minecraft.client.Minecraft.getInstance();
        return mc.options.mainHand().get() != net.minecraft.world.entity.HumanoidArm.LEFT;
    }

    /** An NTM gun with walkSway is in the main hand: the vanilla bob of the hands is left out too (MixinHandBob). */
    public static boolean handBobOff() {
        if (!bobOff()) return false;
        var mc = net.minecraft.client.Minecraft.getInstance();
        return mc.player != null && mc.player.getMainHandItem().getItem() instanceof GunBaseNTItem;
    }

    /** Once a client tick: run / walk / idle for the player, by its sprint and movement keys (tacz.MoveState). */
    public static void tick() {
        var player = net.minecraft.client.Minecraft.getInstance().player;
        if (player == null) {
            state = MoveState.IDLE;
        } else {
            KEYS.player = player;
            try {
                state = MoveState.of(KEYS);
            } finally {
                KEYS.player = null;
            }
        }
        if (player != lastPlayer) {
            lastPlayer = player;
            WALKER.newPlayer();
        }
    }

    /** A new shot of the held gun, `age` ns ago (NtmArms.checkShot): the walk calms for a moment, unless that is over. */
    public static void onShot(long age) {
        if (age / 1e9F < WalkSprintBase.SHOT_CALM) WALKER.shot = true;
    }

    /** A pistol or a revolver (kickPreset): the measured pistols are held, turned and swung otherwise than long guns. */
    static boolean pistol(String kickPreset) {
        return PistolPlace.pistol(kickPreset);
    }

    /** For the gun at a wall (GunAtWall) and the stand: WalkSprintBase.ease. */
    static float ease(float w) {
        return WalkSprintBase.ease(w);
    }

    /** Called with Config selected for the gun drawn, at the start of NTM's first-person transform. */
    public static void apply(PoseStack pose, LocalPlayer player, ItemStack stack) {
        Item item = stack.getItem();
        float dt = FRAMES.next(WALL);
        float partial = NtmClient.partial();
        float aiming = NtmClient.aim(partial);
        boolean busy = NtmClient.playing();
        boolean ground = player.onGround();
        boolean moving = state == MoveState.WALK;
        boolean running = state == MoveState.RUN;
        //? if >=26 {
        float dist = player.avatarState().getBackwardsInterpolatedWalkDistance(partial);
        //?} else {
        /*float dist = -(player.walkDist + (player.walkDist - player.walkDistO) * partial); // as 1.21.1's bobView
        *///?}
        WALKER.ground(ground, dist);
        // every frame while walkSway is on: its timing counts from the last call (off, its filter's threads are not
        // even started). Its speed is the frame's height change over partialTicks, which is the tick's whole change
        // for any partialTicks above 0; at 0 it would be 0 / 0
        float jump = Config.walkSway > 0F ? jumpingSway(partial) : 0F;
        // a fire key held brings the gun up at once, as a shot does (a sprint may go on: NTM fires while sprinting)
        boolean firing = firing(player);
        WALKER.fromTheRun = SprintFire.fromTheRun(player.getMainHandItem());
        WALKER.weights(dt, aiming, busy, ground, moving, running, firing, player.getAbilities().flying || player.isFallFlying());
        // the gun at a wall comes in by how far into it the gun would go, its muzzle lowered while firing or aiming; an
        // NTM animation other than a shot's takes it out while it plays (the animation shows whole, nothing held back)
        boolean givesWay = busy && GunAtWall.givesWay(NtmClient.lastAnimation(0));
        float wallTo = givesWay ? 0F : GunAtWall.into(player, item);
        WALL.step(wallTo, dt, firing, aiming, GunAtWall.IN, GunAtWall.OUT, GunAtWall.LOWER);
        // a gun not yet measured would turn around the last gun's middle: it stays at rest until gunPlaced measures it,
        // then comes in as usual
        if (FRAME.measuredItem != item) {
            WALKER.rest();
            WALL.rest();
        }
        IDLE.step(dt, Config.walkSway > 0F && FRAME.measuredItem == item, WALKER.walk, WALKER.sprint);
        // the muzzle turned up as far as it takes to stay before the wall, drawn back by how far in
        float wallBack = WALL.wallBack(GunAtWall.back(ease(WALL.wall), FRAME.length, FRAME.PIVOT.length()), aiming);
        float pitchTo = FRAME.measuredItem == item && !givesWay ? GunAtWall.pitchNow(item, FRAME.PIVOT, wallBack * FRAME.length) : 0F;
        WALL.pitch(pitchTo, GunAtWall.MAX_PITCH, dt, GunAtWall.IN, GunAtWall.OUT);
        if (TestLog.frames()) TestLog.c(-1, "gunAtWall", "item", item, "wall", WALL.wall, "wallTo", wallTo, "low", WALL.wallLow, "pitch", WALL.wallPitch, "pitchTo", pitchTo,
                "limit", GunAtWall.limitNow(), "blocksPerUnit", GunAtWall.blocksPerUnitNow(), "muzzle", GunAtWall.muzzle(item),
                "back", GunAtWall.backEnd(item), "length", FRAME.length, "middle", FRAME.PIVOT.length());
        // the gun is measured every frame, moving or not (gunPlaced)
        float js = WalkSprintBase.jumpSway(FRAME.measuredItem == item, jump);
        if (IDLE.share() == 0F && WALKER.still(WALL.wall, WALL.wallPitch, js)) {
            sprintShare = 0F;
            applied(pose, item);
            return;
        }
        // the wall's pose takes the place of the walk's and the sprint's, all of it pressed against the wall
        boolean pistol = pistol(Config.kickPreset);
        float others = GunAtWall.others(WALL.wall);
        WALKER.frame(others, pistol, aiming);
        sprintShare = WALKER.ss;
        WalkSprintBase.Pose w = WALKER.w, s = WALKER.s, i = IDLE.pose(pistol, aiming, Config.walkSway * others);
        Pose a = GunAtWall.pose(WALL.wallPitch, ease(WALL.wallLow), wallBack);
        // a pistol in pistolHold is where the measured pistols are: it takes the full drop
        float down = pistol && PistolHold.on() ? 1F : WalkSprintBase.DROP;
        float jumpL = WalkSprintBase.Walker.jumpL(pistol, js);
        if (TestLog.frames()) TestLog.c(-1, "walkSprint", "walk", WALKER.walk, "sprint", WALKER.sprint, "fly", WALKER.fly, "uWalk", WALKER.uw, "uSprint", WALKER.us,
                "aiming", aiming, "busy", busy, "calm", WALKER.calm, "firing", firing, "sprinting", running, "pistol", pistol, "down", down,
                "walkTurn", new Vector3f(w.pitch(), w.yaw(), w.roll()), "walkPos", new Vector3f(w.x(), w.y(), w.z()),
                "sprintTurn", new Vector3f(s.pitch(), s.yaw(), s.roll()), "sprintPos", new Vector3f(s.x(), s.y(), s.z()),
                "pivot", FRAME.PIVOT, "length", FRAME.length, "runPivot", FRAME.RUN_PIVOT, "runLength", FRAME.runLength, "state", state.name(), "ground", ground, "dist", WALKER.groundDist, "jump", jumpL,
                "idle", IDLE.share(), "idleTime", IDLE.time(), "idleTurn", new Vector3f(i.pitch(), i.yaw(), i.roll()), "idlePos", new Vector3f(i.x(), i.y(), i.z()));
        // the shifts are in the gun's length
        WALKER.shift(down, jumpL, a.z(), FRAME.length, FRAME.runLength);
        pose.translate(WALKER.x + i.x() * FRAME.length, WALKER.y + i.y() * down * FRAME.length, WALKER.z + i.z() * FRAME.length);
        // all turn around the gun's middle, as the measurements turn it
        turn(pose, FRAME.PIVOT, a.pitch(), a.yaw(), a.roll());
        turn(pose, FRAME.RUN_PIVOT, s.pitch(), s.yaw(), s.roll());
        turn(pose, FRAME.PIVOT, w.pitch(), w.yaw(), w.roll());
        turn(pose, FRAME.PIVOT, i.pitch(), i.yaw(), i.roll());
        applied(pose, item);
    }

    /** For the stand: the gun at a wall's weight now, and its muzzle lowered. */
    static float wallNow() {
        return WALL.wall;
    }

    /** For the stand: the gun the last apply was for (its wall's weight and turn are that gun's). */
    static Item appliedNow() {
        return FRAME.appliedItem;
    }

    static float sprintShareNow() {
        return sprintShare;
    }

    static float wallPitchNow() {
        return WALL.wallPitch;
    }

    static float wallLowNow() {
        return WALL.wallLow;
    }

    public static void base(PoseStack pose) { FRAME.base(pose.last().pose()); }
    private static final java.util.function.Function<PoseStack, Matrix4f> MATRIX = pose -> pose.last().pose();
    public static void setup(PoseStack pose) { FRAME.setup(pose, MATRIX); }
    static void applied(PoseStack pose, Item item) { FRAME.applied(pose, item, MATRIX); }
    public static Matrix4f moved(Item item) { return FRAME.moved(item); }

    private static boolean firing(LocalPlayer player) {
        var props = NtmApi.player(player);
        return NtmApi.held(props, com.hbm.handler.KeybindType.GUN_PRIMARY)
                || NtmApi.held(props, com.hbm.handler.KeybindType.GUN_SECONDARY);
    }

    // a pose's turn around the gun's middle: roll, then yaw, then pitch, outermost first
    private static void turn(PoseStack pose, Vector3f middle, float pitch, float yaw, float roll) {
        if (pitch == 0F && yaw == 0F && roll == 0F) return;
        float px = middle.x, py = middle.y, pz = middle.z;
        pose.translate(px, py, pz);
        pose.mulPose(Axis.ZP.rotationDegrees(roll));
        pose.mulPose(Axis.YP.rotationDegrees(yaw));
        pose.mulPose(Axis.XP.rotationDegrees(pitch));
        pose.translate(-px, -py, -pz);
    }

    // 26.2: tacz.MoveState's reads of the LocalPlayer, set for a call (tick)
    private static final class Keys implements MoveState.Keys {
        LocalPlayer player;

        @Override
        public boolean noInput() {
            return player.input == null;
        }

        @Override
        public boolean movingSlowly() {
            return player.isMovingSlowly();
        }

        @Override
        public boolean sprinting() {
            return player.isSprinting();
        }

        @Override
        public float moveLength() {
            return player.input.getMoveVector().length();
        }
    }

    // 26.2: tacz.JumpingSway's reads of the client's player, as TaCZ's code reads them: the player taken once (present),
    // its heights each from Minecraft's player, its ground from the one taken; set for a call (apply)
    private static final class Jumper implements JumpingSway.Player {
        LocalPlayer player;

        @Override
        public boolean present() {
            player = Minecraft.getInstance().player;
            return player != null;
        }

        @Override
        public double yOld() {
            return Minecraft.getInstance().player.yOld;
        }

        @Override
        public double y() {
            return Minecraft.getInstance().player.getY();
        }

        @Override
        public boolean onGround() {
            return player.onGround();
        }
    }

    private static float jumpingSway(float partial) {
        try {
            return JumpingSway.applyJumpingSway(Math.max(partial, 1e-3F), JUMPER);
        } finally {
            JUMPER.player = null;
        }
    }

    private static final Keys KEYS = new Keys();
    private static final Jumper JUMPER = new Jumper();

    /** After NTM placed the gun: the gun's middle in the view space before our turn, for the next frame. */
    public static void gunPlaced(Item item) {
        Vector3f hand = new Vector3f();
        if (TestLog.frames() && Arms.rightGripRendered(item, hand)) {
            Vector3f back = new Vector3f(), front = new Vector3f();
            if (Arms.gunEndsRendered(item, back, front)) TestLog.c(-1, "walkSprintHand", "hand", hand, "back", back, "front", front);
            else TestLog.c(-1, "walkSprintHand", "hand", hand);
        }
        FRAME.gunPlaced(item, GUNS);
    }
}
