package acup.gunfeel;

import java.util.function.Function;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

import com.hbm.extprop.HbmPlayerProps;
import com.hbm.handler.HbmKeybinds.EnumKeybind;
import com.hbm.render.anim.HbmAnimations;
import com.hbm.render.item.weapon.sedna.ItemRenderWeaponBase;

import acup.gunfeel.render.HandGl;
import acup.gunfeel.tacz.JumpingSway;
import acup.gunfeel.tacz.MoveState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * The gun bobbing in step with walking (walkSway) and lowered to the side while sprinting (sprintPose), and held back at
 * a wall: 26.2's WalkSprint. What it decides is core's (WalkSprintBase, WallMove, GunPlaceFrame); here the player's and
 * NTM's reads and the turns, put on GL's modelview in the eye's space before NTM's half turn and placing.
 */
public final class WalkSprint {
    /**
     * The gun at a wall's pose (GunAtWall.pose): degrees (pitch + = muzzle up, yaw + = muzzle left, roll + = top to the
     * left) around the gun's middle, roll outermost, then yaw, then pitch; a shift in the gun's length (x right, y up,
     * z back, toward the eye).
     */
    public record Pose(float pitch, float yaw, float roll, float x, float y, float z) {
    }

    private static final WalkSprintBase.Walker WALKER = new WalkSprintBase.Walker();
    private static final WallMove WALL = new WallMove();
    private static final GunPlaceFrame<Item> FRAME = new GunPlaceFrame<>();
    // GL's modelview, read when the frame asks for it
    private static final Function<Object, Matrix4f> GL = p -> HandGl.pose();
    private static final Object NOW = new Object();
    private static final GunPlaceFrame.Guns<Item> GUNS = new GunPlaceFrame.Guns<Item>() {
        @Override
        public boolean ends(Item item, Vector3f back, Vector3f front) {
            return Arms.F.gunEndsRendered(item, back, front);
        }

        @Override
        public boolean middle(Item item, Vector3f mid) {
            return Arms.F.gunMiddleRendered(item, mid);
        }

        @Override
        public void placed(Item item, Vector3f back, Vector3f front, Vector3f drawn, Vector3f localFront, float length) {
            GunAtWall.placed(item, back, front, drawn, localFront, length);
        }
    };
    private static final Keys KEYS = new Keys();
    private static final Jumper JUMPER = new Jumper();

    private static long last;
    // the sprint pose's weight as applied the last frame, for the stand
    private static float sprintShare;
    private static MoveState state = MoveState.IDLE;
    // the player the distances belong to (a new world or a respawn starts over)
    private static Object lastPlayer;

    private WalkSprint() {
    }

    /** WalkSprint bobs the gun drawn, so NTM's own walking bob is left out; an akimbo pair keeps NTM's. */
    public static boolean bobOff() {
        return Config.enabled && Config.walkSway > 0F && !Arms.measuring && !GunFeelClient.currentAkimbo;
    }

    /** Once a client tick: run / walk / idle for the player, by its sprint and movement keys (tacz.MoveState). */
    public static void tick() {
        EntityPlayerSP player = Minecraft.getMinecraft().thePlayer;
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

    /** A new shot of the held gun (GunFeelClient.checkShot). */
    public static void onShot() {
        WALKER.shot = true;
    }

    static float ease(float w) {
        return WalkSprintBase.ease(w);
    }

    /** Called with Config selected for the gun drawn, at the start of NTM's first-person transform. */
    public static void apply(EntityClientPlayerMP player, ItemStack stack) {
        Item item = stack.getItem();
        long now = System.nanoTime();
        WALL.reset(now, last);
        float dt = WalkSprintBase.dt(now, last);
        last = now;
        float partial = ItemRenderWeaponBase.interp;
        float aiming = GunFeelClient.aiming(partial);
        boolean busy = HbmAnimations.getRelevantAnim(0) != null;
        boolean ground = player.onGround;
        boolean running = state == MoveState.RUN;
        // 26.2: the walk's distance run backwards and on past the last tick
        float walked = player.distanceWalkedModified;
        float dist = -(walked + (walked - player.prevDistanceWalkedModified) * partial);
        WALKER.ground(ground, dist);
        // every frame while walkSway is on: its timing counts from the last call
        float jump = Config.walkSway > 0F ? jumpingSway(partial) : 0F;
        // a fire key held brings the gun up at once, as a shot does (a sprint may go on: NTM fires while sprinting)
        boolean firing = firing(player);
        WALKER.weights(dt, aiming, busy, ground, state == MoveState.WALK, running, firing, player.capabilities.isFlying);
        // the gun at a wall comes in by how far into it the gun would go, its muzzle lowered while firing or aiming; an
        // NTM animation other than a shot's takes it out while it plays
        boolean givesWay = busy && GunAtWall.givesWay(NtmAnims.type(0));
        float wallTo = givesWay ? 0F : GunAtWall.into(player, item);
        WALL.step(wallTo, dt, firing, aiming, GunAtWall.IN, GunAtWall.OUT, GunAtWall.LOWER);
        // a gun not yet measured would turn around the last gun's middle: at rest until gunPlaced measures it
        if (FRAME.measuredItem != item) {
            WALKER.rest();
            WALL.rest();
        }
        float wallBack = WALL.wallBack(GunAtWall.back(ease(WALL.wall), FRAME.length, FRAME.PIVOT.length()), aiming);
        float pitchTo = FRAME.measuredItem == item && !givesWay ? GunAtWall.pitchNow(item, FRAME.PIVOT, wallBack * FRAME.length) : 0F;
        WALL.pitch(pitchTo, GunAtWall.MAX_PITCH, dt, GunAtWall.IN, GunAtWall.OUT);
        if (TestLog.frames()) TestLog.c(-1, "gunAtWall", "item", GunFeelClient.gunId(item), "wall", WALL.wall, "wallTo", wallTo, "low", WALL.wallLow,
                "pitch", WALL.wallPitch, "pitchTo", pitchTo, "limit", GunAtWall.limitNow(), "blocksPerUnit", GunAtWall.blocksPerUnitNow(),
                "muzzle", GunAtWall.muzzle(item), "back", GunAtWall.backEnd(item), "length", FRAME.length, "middle", FRAME.PIVOT.length());
        float js = WalkSprintBase.jumpSway(FRAME.measuredItem == item, jump);
        if (WALKER.still(WALL.wall, WALL.wallPitch, js)) {
            sprintShare = 0F;
            FRAME.applied(NOW, item, GL);
            return;
        }
        // the wall's pose takes the place of the walk's and the sprint's
        boolean pistol = PistolPlace.pistol(Config.kickPreset);
        WALKER.frame(GunAtWall.others(WALL.wall), pistol, aiming);
        sprintShare = WALKER.ss;
        WalkSprintBase.Pose w = WALKER.w, s = WALKER.s;
        Pose a = GunAtWall.pose(WALL.wallPitch, ease(WALL.wallLow), wallBack);
        // a pistol in pistolHold is where the measured pistols are: it takes the full drop
        float down = pistol && PistolHold.on() && !PistolHold.scoped(stack) ? 1F : WalkSprintBase.DROP;
        float jumpL = WalkSprintBase.Walker.jumpL(pistol, js);
        if (TestLog.frames()) TestLog.c(-1, "walkSprint", "walk", WALKER.walk, "sprint", WALKER.sprint, "fly", WALKER.fly, "uWalk", WALKER.uw, "uSprint", WALKER.us,
                "aiming", aiming, "busy", busy, "calm", WALKER.calm, "firing", firing, "sprinting", running, "pistol", pistol, "down", down,
                "walkTurn", new Vector3f(w.pitch(), w.yaw(), w.roll()), "walkPos", new Vector3f(w.x(), w.y(), w.z()),
                "sprintTurn", new Vector3f(s.pitch(), s.yaw(), s.roll()), "sprintPos", new Vector3f(s.x(), s.y(), s.z()),
                "pivot", FRAME.PIVOT, "length", FRAME.length, "state", state.name(), "ground", ground, "dist", WALKER.groundDist, "jump", jumpL);
        WALKER.shift(down, jumpL, a.z(), FRAME.length);
        GL11.glTranslatef(WALKER.x, WALKER.y, WALKER.z);
        // all turn around the gun's middle, as the measurements turn it
        turn(a.pitch(), a.yaw(), a.roll());
        turn(s.pitch(), s.yaw(), s.roll());
        turn(w.pitch(), w.yaw(), w.roll());
        FRAME.applied(NOW, item, GL);
    }

    // a pose's turn around the gun's middle (PIVOT): roll, then yaw, then pitch, outermost first
    private static void turn(float pitch, float yaw, float roll) {
        if (pitch == 0F && yaw == 0F && roll == 0F) return;
        Vector3f p = FRAME.PIVOT;
        GL11.glTranslatef(p.x, p.y, p.z);
        GL11.glRotatef(roll, 0F, 0F, 1F);
        GL11.glRotatef(yaw, 0F, 1F, 0F);
        GL11.glRotatef(pitch, 1F, 0F, 0F);
        GL11.glTranslatef(-p.x, -p.y, -p.z);
    }

    /** For the stand. */
    static float wallNow() {
        return WALL.wall;
    }

    static float wallPitchNow() {
        return WALL.wallPitch;
    }

    static float sprintShareNow() {
        return sprintShare;
    }

    static Item appliedNow() {
        return FRAME.appliedItem;
    }

    public static void base() {
        FRAME.base(HandGl.pose());
    }

    public static void setup() {
        FRAME.setup(NOW, GL);
    }

    static Matrix4f moved(Item item) {
        return FRAME.moved(item);
    }

    private static boolean firing(EntityClientPlayerMP player) {
        HbmPlayerProps props = HbmPlayerProps.getData(player);
        return props.getKeyPressed(EnumKeybind.GUN_PRIMARY) || props.getKeyPressed(EnumKeybind.GUN_SECONDARY);
    }

    // tacz.MoveState's reads of the player, set for a call (tick)
    private static final class Keys implements MoveState.Keys {
        EntityPlayerSP player;

        @Override
        public boolean noInput() {
            return player.movementInput == null;
        }

        @Override
        public boolean movingSlowly() {
            // 26.2's isMovingSlowly: crawling too
            return player.isSneaking() || Prone.lying(player);
        }

        @Override
        public boolean sprinting() {
            return player.isSprinting();
        }

        @Override
        public float moveLength() {
            float f = player.movementInput.moveForward, s = player.movementInput.moveStrafe;
            return (float) Math.sqrt(f * f + s * s);
        }
    }

    // tacz.JumpingSway's reads of the client's player, taken once a call (present)
    private static final class Jumper implements JumpingSway.Player {
        EntityPlayerSP player;

        @Override
        public boolean present() {
            player = Minecraft.getMinecraft().thePlayer;
            return player != null;
        }

        @Override
        public double yOld() {
            return player.lastTickPosY;
        }

        @Override
        public double y() {
            return player.posY;
        }

        @Override
        public boolean onGround() {
            return player.onGround;
        }
    }

    private static float jumpingSway(float partial) {
        try {
            return JumpingSway.applyJumpingSway(Math.max(partial, 1e-3F), JUMPER);
        } finally {
            JUMPER.player = null;
        }
    }

    /** After NTM placed the gun: the gun's middle in the eye's space before our turn, for the next frame. */
    public static void gunPlaced(Item item) {
        Vector3f hand = new Vector3f();
        if (TestLog.frames() && Arms.F.rightGripRendered(item, hand)) {
            Vector3f back = new Vector3f(), front = new Vector3f();
            if (Arms.F.gunEndsRendered(item, back, front)) TestLog.c(-1, "walkSprintHand", "hand", hand, "back", back, "front", front);
            else TestLog.c(-1, "walkSprintHand", "hand", hand);
        }
        FRAME.gunPlaced(item, GUNS);
    }
}
