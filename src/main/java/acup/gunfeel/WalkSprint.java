package acup.gunfeel;

import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import com.hbm.render.anim.HbmAnimations;
import com.hbm.render.item.weapon.sedna.ItemRenderWeaponBase;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import acup.gunfeel.tacz.JumpingSway;
import acup.gunfeel.tacz.MoveState;

/**
 * The gun bobbing in step with walking (walkSway) and lowered to the side while sprinting (sprintPose), by the
 * reference measurements (notes/measure.md is local). Applied in view space before NTM places the gun, so the arms go
 * with it; NTM's own walking bob is left out for a gun that has walkSway on (MixinItemRenderWeaponBase).
 *
 * <p>What it decides (the measured moves, the phase by the steps on the ground, the weights coming in and out, the
 * frame's poses and shift) is core's WalkSprintBase, the player's reads for tacz.MoveState and tacz.JumpingSway are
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
    private static long last;
    // the gun at a wall (GunAtWall): how far in, eased toward the rays' share, and its muzzle lowered by a fire key or aiming
    private static float wall, wallLow, wallPitch;
    // the sprint pose's weight as applied the last frame, for the stand
    private static float sprintShare;
    // run, walk or idle for the player, from the last client tick
    private static MoveState state = MoveState.IDLE;
    // the player the distances belong to (a new world or a respawn starts over)
    private static Object lastPlayer;
    // view-space pivot of the turns, from the last frame: the middle of the gun's cloud of vertices (their mean across,
    // halfway along), as the measurements turn the gun around its middle; the ends' axis (x = y = 0 of the model) may
    // be far from it, and a turn of the run around it would carry the middle away
    private static final Vector3f PIVOT = new Vector3f(0.35F, -0.45F, -0.7F);
    // the gun's length in the view space, from the last frame: the L the shifts are measured in
    private static float length = 1F;
    private static final Matrix4f APPLIED = new Matrix4f();
    // this frame's move in view space from the start of NTM's first-person transform to its setupFirstPerson: the
    // turn's sway (WeaponSway), WalkSprint and NTM's own bob, all but NTM's half turn about y (identity at rest).
    // PistolHold places the gun from the hip in the frame before them, and the move goes on top (moved). BASE is the
    // pose at that start, before WeaponSway
    private static final Matrix4f MOVED = new Matrix4f(), IDENTITY = new Matrix4f(), BASE = new Matrix4f();
    private static boolean based;
    private static boolean haveApplied;
    private static Item appliedItem;
    // the gun PIVOT and length were measured on; another gun starts from rest and is measured first
    private static Item measuredItem;

    private WalkSprint() {
    }

    /**
     * WalkSprint bobs the gun drawn, so NTM's own walking bob is left out (MixinItemRenderWeaponBase). Not for an akimbo
     * pair (as last drawn) or a left main hand: NTM draws those through the other hand's pass, which WalkSprint leaves
     * alone, so they keep NTM's bob.
     */
    public static boolean bobOff() {
        if (!Config.enabled || Config.walkSway <= 0F || Arms.measuring || GunFeel.currentAkimbo) return false;
        var mc = net.minecraft.client.Minecraft.getInstance();
        return mc.options.mainHand().get() != net.minecraft.world.entity.HumanoidArm.LEFT;
    }

    /** An NTM gun with walkSway is in the main hand: the vanilla bob of the hands is left out too (MixinHandBob). */
    public static boolean handBobOff() {
        if (!bobOff()) return false;
        var mc = net.minecraft.client.Minecraft.getInstance();
        return mc.player != null && mc.player.getMainHandItem().getItem() instanceof ItemGunBaseNT;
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

    /** A new shot of the held gun (GunFeel.checkShot). */
    public static void onShot() {
        WALKER.shot = true;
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
        long now = System.nanoTime();
        // the gun out of the hands (no apply for a while): the wall's pose starts over
        if (last != 0 && now - last > 200_000_000L) wall = wallPitch = wallLow = 0F;
        float dt = WalkSprintBase.dt(now, last);
        last = now;
        float partial = ItemRenderWeaponBase.interp;
        float aiming = Mth.lerp(partial, ItemGunBaseNT.prevAimingProgress, ItemGunBaseNT.aimingProgress);
        boolean busy = HbmAnimations.getRelevantAnim(0) != null;
        boolean ground = player.onGround();
        boolean moving = state == MoveState.WALK;
        boolean running = state == MoveState.RUN;
        float dist = player.avatarState().getBackwardsInterpolatedWalkDistance(partial);
        WALKER.ground(ground, dist);
        // every frame while walkSway is on: its timing counts from the last call (off, its filter's threads are not
        // even started). Its speed is the frame's height change over partialTicks, which is the tick's whole change
        // for any partialTicks above 0; at 0 it would be 0 / 0
        float jump = Config.walkSway > 0F ? jumpingSway(partial) : 0F;
        // a fire key held brings the gun up at once, as a shot does (a sprint may go on: NTM fires while sprinting)
        boolean firing = firing(player);
        WALKER.weights(dt, aiming, busy, ground, moving, running, firing, player.getAbilities().flying || player.isFallFlying());
        // the gun at a wall comes in by how far into it the gun would go, its muzzle lowered while firing or aiming; an
        // NTM animation other than a shot's takes it out while it plays (the animation shows whole, nothing held back)
        boolean givesWay = busy && GunAtWall.givesWay(HbmAnimations.getGunAnimation(0));
        float wallTo = givesWay ? 0F : GunAtWall.into(player, item);
        wall = WalkSprintBase.toward(wall, wallTo, dt / GunAtWall.IN, dt / GunAtWall.OUT);
        wallLow = WalkSprintBase.approach(wallLow, firing || aiming >= 0.05F, dt, GunAtWall.LOWER, GunAtWall.OUT);
        // a gun not yet measured would turn around the last gun's middle: it stays at rest until gunPlaced measures it,
        // then comes in as usual
        if (measuredItem != item) {
            WALKER.rest();
            wall = wallPitch = 0F;
        }
        // the muzzle turned up as far as it takes to stay before the wall, drawn back by how far in
        float wallBack = GunAtWall.back(ease(wall), length, PIVOT.length()) * (1F - Math.clamp(aiming, 0F, 1F));
        float pitchTo = measuredItem == item && !givesWay ? GunAtWall.pitchNow(item, PIVOT, wallBack * length) : 0F;
        float rate = GunAtWall.MAX_PITCH * dt;
        wallPitch = WalkSprintBase.toward(wallPitch, pitchTo, rate / GunAtWall.IN, rate / GunAtWall.OUT);
        if (TestLog.frames()) TestLog.c(-1, "gunAtWall", "item", item, "wall", wall, "wallTo", wallTo, "low", wallLow, "pitch", wallPitch, "pitchTo", pitchTo,
                "limit", GunAtWall.limitNow(), "blocksPerUnit", GunAtWall.blocksPerUnitNow(), "muzzle", GunAtWall.muzzle(item),
                "back", GunAtWall.backEnd(item), "length", length, "middle", PIVOT.length());
        // the gun is measured every frame, moving or not (gunPlaced)
        float js = WalkSprintBase.jumpSway(measuredItem == item, jump);
        if (WALKER.still(wall, wallPitch, js)) {
            sprintShare = 0F;
            applied(pose, item);
            return;
        }
        // the wall's pose takes the place of the walk's and the sprint's, all of it pressed against the wall
        boolean pistol = pistol(Config.kickPreset);
        WALKER.frame(GunAtWall.others(wall), pistol, aiming);
        sprintShare = WALKER.ss;
        WalkSprintBase.Pose w = WALKER.w, s = WALKER.s;
        Pose a = GunAtWall.pose(wallPitch, ease(wallLow), wallBack);
        // a pistol in pistolHold is where the measured pistols are: it takes the full drop
        float down = pistol && PistolHold.on() && !PistolHold.scoped(stack) ? 1F : WalkSprintBase.DROP;
        float jumpL = WalkSprintBase.Walker.jumpL(pistol, js);
        if (TestLog.frames()) TestLog.c(-1, "walkSprint", "walk", WALKER.walk, "sprint", WALKER.sprint, "fly", WALKER.fly, "uWalk", WALKER.uw, "uSprint", WALKER.us,
                "aiming", aiming, "busy", busy, "calm", WALKER.calm, "firing", firing, "sprinting", running, "pistol", pistol, "down", down,
                "walkTurn", new Vector3f(w.pitch(), w.yaw(), w.roll()), "walkPos", new Vector3f(w.x(), w.y(), w.z()),
                "sprintTurn", new Vector3f(s.pitch(), s.yaw(), s.roll()), "sprintPos", new Vector3f(s.x(), s.y(), s.z()),
                "pivot", PIVOT, "length", length, "state", state.name(), "ground", ground, "dist", WALKER.groundDist, "jump", jumpL);
        // the shifts are in the gun's length
        WALKER.shift(down, jumpL, a.z(), length);
        pose.translate(WALKER.x, WALKER.y, WALKER.z);
        // all turn around the gun's middle, as the measurements turn it
        turn(pose, a.pitch(), a.yaw(), a.roll());
        turn(pose, s.pitch(), s.yaw(), s.roll());
        turn(pose, w.pitch(), w.yaw(), w.roll());
        applied(pose, item);
    }

    /** For the stand: the gun at a wall's weight now, and its muzzle lowered. */
    static float wallNow() {
        return wall;
    }

    /** For the stand: the gun the last apply was for (its wall's weight and turn are that gun's). */
    static Item appliedNow() {
        return appliedItem;
    }

    static float sprintShareNow() {
        return sprintShare;
    }

    static float wallPitchNow() {
        return wallPitch;
    }

    static float wallLowNow() {
        return wallLow;
    }

    /** The pose before the turn's sway (WeaponSway) and apply, at the start of NTM's first-person transform. */
    public static void base(PoseStack pose) {
        BASE.set(pose.last().pose());
        based = true;
    }

    /**
     * At NTM's setupFirstPerson: the move since base, past NTM's half turn about y (its only fixed step there), for
     * moved; identity when base was not called for this pass (the rest pose's measuring pass, our code off).
     */
    public static void setup(PoseStack pose) {
        MOVED.identity();
        if (!based) return;
        based = false;
        Matrix4f rest = new Matrix4f(BASE).rotateY((float) Math.PI);
        if (Math.abs(rest.determinant()) > 1e-12F) new Matrix4f(pose.last().pose()).mul(rest.invert(), MOVED);
    }

    /** The pose past apply for the gun drawn, for gunPlaced; moved belongs to this gun from now. */
    static void applied(PoseStack pose, Item item) {
        appliedItem = item;
        haveApplied = true;
        APPLIED.set(pose.last().pose());
    }

    /**
     * This frame's move of the gun drawn in view space before NTM places it: the turn's sway, WalkSprint (its shift
     * and turns around the gun's middle) and NTM's own bob, identity while none moves it; for PistolHold.hip, called
     * between setup and gunPlaced.
     */
    public static Matrix4f moved(Item item) {
        return haveApplied && appliedItem == item ? MOVED : IDENTITY;
    }

    private static boolean firing(LocalPlayer player) {
        var props = com.hbm.extprop.HbmPlayerProps.getData(player);
        return props.getKeyPressed(com.hbm.handler.HbmKeybinds.EnumKeybind.GUN_PRIMARY)
                || props.getKeyPressed(com.hbm.handler.HbmKeybinds.EnumKeybind.GUN_SECONDARY);
    }

    // a pose's turn around the gun's middle (PIVOT): roll, then yaw, then pitch, outermost first
    private static void turn(PoseStack pose, float pitch, float yaw, float roll) {
        if (pitch == 0F && yaw == 0F && roll == 0F) return;
        float px = PIVOT.x, py = PIVOT.y, pz = PIVOT.z;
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
        if (!haveApplied || appliedItem != item) return;
        // once per apply: a second pass of the same gun (the other hand) is not measured against this one's matrix
        haveApplied = false;
        Vector3f back = new Vector3f(), front = new Vector3f(), mid = new Vector3f();
        if (!Arms.gunEndsRendered(item, back, front) || !Arms.gunMiddleRendered(item, mid)) return;
        // APPLIED = view·T; a point in view space is view⁻¹·p, and before T it is T⁻¹ of that
        Matrix4f inv = new Matrix4f(APPLIED).invert();
        Vector3f drawn = new Vector3f(front);
        inv.transformPosition(back);
        inv.transformPosition(front);
        inv.transformPosition(mid);
        // the ends at rest (without the sway and our poses: BASE is the pose before both) for the gun at a wall
        float len = back.distance(front);
        GunAtWall.placed(item, BASE.transformPosition(back, new Vector3f()), BASE.transformPosition(front, new Vector3f()), drawn, front, len);
        if (!WalkSprintBase.measurable(len, mid)) {
            // a gun not measured stays still: say so in a trace
            if (TestLog.frames()) TestLog.c(-1, "walkSprintSkip", "item", item, "length", len, "middle", mid);
            return;
        }
        PIVOT.set(mid);
        length = len;
        measuredItem = item;
    }
}