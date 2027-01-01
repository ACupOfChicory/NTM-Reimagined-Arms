package acup.ntmarms;

import org.joml.Matrix3f;
import org.joml.Vector3f;

/**
 * What WalkSprint decides, without the game: the measured walk, run and flight (Move, Wave), our pose out of them, the
 * cycle's phase by the steps on the ground, the weights coming in and out over time (Walker), and the frame's shift. The
 * version reads the player, NTM and the gun at a wall, and turns the PoseStack (26.2: WalkSprint.apply).
 *
 * <p>Run, walk or idle is picked by the sprint and the movement keys, once a tick (tacz.MoveState), not by the speed.
 * The phase is vanilla's walk distance, but only the part walked on the ground: in the air (flying, gliding, falling)
 * it stands still, and so does the gun. One cycle is two steps, counted from where the walk or the run began, as the
 * measurements count it; the gun dips at each step. A jump and a landing move the gun by the jumping sway
 * (tacz.JumpingSway, with walkSway). Weights ramp in and out over time and are eased, so nothing jumps.
 *
 * <p>Each measured signal is a mean and two harmonics over the cycle (Wave). The turn is measured as a rotation vector
 * in view space; it is turned into our three angles through its matrix (fromVector), so the big turns of the run come
 * out as measured. The shift is in the gun's length L. One curve per class: a pistol or a revolver, or a long gun (the
 * measured turns are the same within a class; the shifts in L differ a little, the middle of the two guns is taken).
 */
public final class WalkSprintBase {
    /**
     * One pose: degrees (pitch + = muzzle up, yaw + = muzzle left, roll + = top to the left), turned around the gun's
     * middle as roll, then yaw, then pitch (outermost first), and a shift in the gun's length (x right, y up, z back,
     * toward the eye).
     */
    public record Pose(float pitch, float yaw, float roll, float x, float y, float z) {
    }

    /** One measured signal over the cycle u: mean + a1·cos(2π(u − u1)) + a2·cos(4π(u − u2)). */
    public record Wave(float mean, float a1, float u1, float a2, float u2) {
        public static Wave of(float mean) {
            return new Wave(mean, 0F, 0F, 0F, 0F);
        }

        public float at(float u) {
            return mean + a1 * (float) Math.cos(2.0 * Math.PI * (u - u1)) + a2 * (float) Math.cos(4.0 * Math.PI * (u - u2));
        }
    }

    /** A measured move against the rest: the rotation vector rx, ry, rz (degrees, view space) and the shift (in L). */
    public record Move(Wave rx, Wave ry, Wave rz, Wave tx, Wave ty, Wave tz) {
        public static Move still(float rx, float ry, float rz, float tx, float ty, float tz) {
            return new Move(Wave.of(rx), Wave.of(ry), Wave.of(rz), Wave.of(tx), Wave.of(ty), Wave.of(tz));
        }
    }

    // Walking against the rest at the hip (the middle of the two guns of each class). A pistol leans to the left and
    // swings with the steps, a long gun leans less; both swing the muzzle ±2° once a cycle and dip at each step.
    public static final Move WALK_PISTOL = new Move(
            new Wave(0.01F, 0.15F, 0.23F, 0.02F, 0.42F),
            new Wave(0.12F, 1.98F, 0.74F, 0.15F, 0.42F),
            new Wave(8.93F, 3.14F, 0.605F, 0.18F, 0.175F),
            new Wave(-0.0229F, 0.0127F, 0.20F, 0.0006F, 0.235F),
            new Wave(-0.0534F, 0.0016F, 0.155F, 0.0126F, 0.275F),
            new Wave(0.0311F, 0.0001F, 0.75F, 0.00005F, 0.25F));
    public static final Move WALK_LONG = new Move(
            new Wave(0.025F, 0.04F, 0.23F, 0.01F, 0.44F),
            new Wave(0.12F, 2.00F, 0.74F, 0.15F, 0.42F),
            new Wave(2.265F, 0.98F, 0.635F, 0.05F, 0.13F),
            new Wave(-0.0053F, 0.0077F, 0.23F, 0.0005F, 0.19F),
            new Wave(-0.0064F, 0.0003F, 0.185F, 0.0053F, 0.28F),
            new Wave(0.0163F, 0F, 0F, 0.0001F, 0.205F));
    // Walking while aimed, against the aimed rest: almost still
    public static final Move WALK_AIMED_PISTOL = new Move(
            Wave.of(0.08F),
            new Wave(-0.03F, 0.13F, 0.76F, 0F, 0F),
            new Wave(-0.05F, 0.04F, 0.065F, 0.01F, 0.305F),
            new Wave(-0.0003F, 0.0014F, 0.76F, 0F, 0F),
            new Wave(0.0028F, 0F, 0F, 0.0020F, 0.28F),
            new Wave(0.0067F, 0.0001F, 0.29F, 0.00065F, 0.295F));
    public static final Move WALK_AIMED_LONG = new Move(
            Wave.of(0.065F),
            new Wave(-0.005F, 0.13F, 0.76F, 0F, 0F),
            new Wave(-0.04F, 0.09F, 0.07F, 0.02F, 0.31F),
            new Wave(-0.0001F, 0.0003F, 0.79F, 0F, 0F),
            new Wave(0.0004F, 0F, 0F, 0.0003F, 0.285F),
            new Wave(0.0010F, 0F, 0F, 0.0001F, 0.30F));
    // Sprinting: the gun raised, turned to the left and leaned over, swinging once a cycle (yaw) and twice (pitch,
    // roll, the dip)
    public static final Move SPRINT_PISTOL = new Move(
            new Wave(29.785F, 3.99F, 0.715F, 2.87F, 0.18F),
            new Wave(28.80F, 8.055F, 0.005F, 1.295F, 0.215F),
            new Wave(13.54F, 4.40F, 0.675F, 2.32F, 0.17F),
            new Wave(-0.1261F, 0.1523F, 0.61F, 0.0038F, 0.44F),
            new Wave(-0.1651F, 0.0027F, 0.08F, 0.0596F, 0.195F),
            new Wave(0.0576F, 0.0139F, 0.865F, 0.0091F, 0.185F));
    public static final Move SPRINT_LONG = new Move(
            new Wave(20.305F, 3.69F, 0.67F, 2.12F, 0.19F),
            new Wave(51.37F, 7.67F, 0.02F, 1.16F, 0.23F),
            new Wave(14.505F, 3.92F, 0.65F, 1.54F, 0.18F),
            new Wave(-0.1128F, 0.0587F, 0.61F, 0.0069F, 0.16F),
            new Wave(-0.1045F, 0.0038F, 0.945F, 0.0346F, 0.20F),
            new Wave(0.0744F, 0.0145F, 0.965F, 0.0057F, 0.205F));
    // Flying with the sprint held (creative flight, gliding): the sprint pose without the swing, a little higher
    public static final Move FLY_PISTOL = Move.still(30.8F, 27.7F, 15.95F, -0.059F, -0.0365F, 0.0575F);
    public static final Move FLY_LONG = Move.still(18.5F, 55.1F, 12.3F, -0.1035F, -0.059F, 0.0795F);

    // NTM holds its guns lower on the screen than the measured ones: the full drop (and push) would take more of ours
    // off the edge. Not for a pistol in pistolHold: that puts it where the measured pistols are, as deep in L
    public static final float DROP = 0.6F;
    // the jump's sway (tacz.JumpingSway, -2 at most, through its filter: about -1.21 at a take-off and -0.95 at a
    // landing) -> the gun's length: the measured dip of the gun's middle, take-off -0.106 L and landing -0.085 L for a
    // pistol, -0.032 L and -0.025 L for a long gun
    public static final float JUMP_PISTOL = 0.088F, JUMP_LONG = 0.026F;
    // seconds to come in / go out, by the measured 10 / 50 / 90 % times (the state changes on the next tick)
    public static final float WALK_IN = 0.18F, WALK_OUT = 0.25F, SPRINT_IN = 0.45F, SPRINT_OUT = 0.25F;
    // a shot, aiming or an NTM animation take the gun out of the sprint pose quicker
    public static final float SPRINT_DROP = 0.1F;
    // the run comes in only once it has held this long: the measured run starts late (10 % at 0.13..0.19 s) and is
    // in at the same 90 %
    public static final float SPRINT_DELAY = 0.04F;
    // seconds for the sprint's swing to go and come back as the player starts or stops flying: chosen, not measured
    // (the measurements have the still pose in flight, not how long it takes to come in)
    public static final float FLY_IN = 0.25F;
    // after a shot the walking bob calms down for a moment
    public static final float SHOT_CALM = 0.3F;
    // a gun that fires on the run stays out of the sprint pose this long after a shot, not to swing there and back between two
    public static final float RUN_READY = 1F;

    private WalkSprintBase() {
    }

    /**
     * Walking: u = cycle phase 0..1 (two steps, from where the walk began), aiming 0..1. From the hip the gun leans to
     * the left and swings, the muzzle goes left and right once a cycle and the gun dips at each step; aimed it stays
     * almost still (the measured walk while aimed). By the weight w: the measured turn's vector and the shift times w,
     * so all of the turn comes in together.
     */
    public static Pose walk(float u, float aiming, boolean pistol, float w) {
        return pose(pistol ? WALK_PISTOL : WALK_LONG, pistol ? WALK_AIMED_PISTOL : WALK_AIMED_LONG, Math.clamp(aiming, 0F, 1F), u, w);
    }

    /**
     * Sprinting: u = cycle phase 0..1 (from where the run began), flying 0..1. The gun raised, turned to the left and
     * leaned over, swinging with the run; flying, the same pose without the swing. By the weight w (see walk).
     */
    public static Pose sprint(float u, float flying, boolean pistol, float w) {
        return pose(pistol ? SPRINT_PISTOL : SPRINT_LONG, pistol ? FLY_PISTOL : FLY_LONG, Math.clamp(flying, 0F, 1F), u, w);
    }

    /**
     * The move a at u, going over to b by t, by the weight w, as our pose. The weight scales the rotation vector, not
     * our three angles: scaled, the angles of a big turn would bring its parts in at different paces (at the long
     * gun's run the pitch 90 % in at 0.75 of the weight).
     */
    public static Pose pose(Move a, Move b, float t, float u, float w) {
        return fromVector(w * GameMath.lerp(t, a.rx().at(u), b.rx().at(u)), w * GameMath.lerp(t, a.ry().at(u), b.ry().at(u)),
                w * GameMath.lerp(t, a.rz().at(u), b.rz().at(u)), w * GameMath.lerp(t, a.tx().at(u), b.tx().at(u)),
                w * GameMath.lerp(t, a.ty().at(u), b.ty().at(u)), w * GameMath.lerp(t, a.tz().at(u), b.tz().at(u)));
    }

    /**
     * A measured turn, the rotation vector rx, ry, rz (axis × angle, degrees, view space), as our three angles: the
     * same matrix, Rz(roll)·Ry(yaw)·Rx(pitch) as turn makes it. Its last row is (-sin yaw, cos yaw·sin pitch,
     * cos yaw·cos pitch), its first column (cos roll·cos yaw, sin roll·cos yaw, -sin yaw). Not the vector's parts
     * themselves: at the run's 20..50° they would point the gun several degrees off.
     */
    public static Pose fromVector(float rx, float ry, float rz, float x, float y, float z) {
        float angle = (float) Math.sqrt(rx * rx + ry * ry + rz * rz);
        if (angle < 1e-6F) return new Pose(0F, 0F, 0F, x, y, z);
        Matrix3f m = new Matrix3f().rotation((float) Math.toRadians(angle), rx / angle, ry / angle, rz / angle);
        // JOML's mCR: column C, row R
        float yaw = (float) Math.asin(Math.clamp(-m.m02, -1F, 1F));
        float pitch = (float) Math.atan2(m.m12, m.m22);
        float roll = (float) Math.atan2(m.m01, m.m00);
        return new Pose((float) Math.toDegrees(pitch), (float) Math.toDegrees(yaw), (float) Math.toDegrees(roll), x, y, z);
    }

    /** The cycle's phase 0..1 at the walk distance d from where the move began: two steps a cycle. */
    public static float phase(float d) {
        return d / 2F - GameMath.floor(d / 2F);
    }

    /**
     * The walk distance on the ground after a frame: vanilla's walk distance went from last to now, and only on the
     * ground it counts (in the air the phase, and the gun, stand still). A jump of 2 or more in one frame (a new world,
     * a respawn) is not a step.
     */
    public static float groundStep(float acc, boolean ground, float last, float now) {
        if (!ground || !Float.isFinite(last) || !Float.isFinite(now) || Math.abs(now - last) >= 2F) return acc;
        return acc + now - last;
    }

    public static float ease(float w) {
        return w * w * (3F - 2F * w);
    }

    public static float approach(float w, boolean on, float dt, float in, float out) {
        return on ? Math.min(1F, w + dt / in) : Math.max(0F, w - dt / out);
    }

    // the bounds of a measure that is not taken: NTM's longest gun, the Stinger, is 30.4 long in this space and its
    // middle 7.6 to 9.7 from the eye (the Panzerschreck 16.7 and 2.9, a G3 9.4 and 2.6); a gun not measured does not
    // bob at all. They only keep out a broken matrix
    public static final float MAX_LENGTH = 100F, MAX_MIDDLE = 50F;

    public static boolean measurable(float len, Vector3f mid) {
        return Float.isFinite(len) && len >= 1e-3F && len <= MAX_LENGTH && mid.isFinite() && mid.lengthSquared() <= MAX_MIDDLE * MAX_MIDDLE;
    }

    /**
     * The run swings a gun by its length, as it was measured on guns held well before the eye. One held close, with half of
     * it behind the eye (a carbine 8 long, its middle 1.7 off), would be thrown to the edge of the screen: the run counts
     * no more of its length than this many distances from the eye to its middle. Most of NTM's guns are shorter.
     */
    public static final float RUN_LENGTH = 2.2F;

    /** The length the run's shifts are in: the gun's, its middle (runMiddle) at mid. */
    public static float runLength(float length, Vector3f mid) {
        return Math.min(length, RUN_LENGTH * mid.length());
    }

    /**
     * What the run turns the gun around: its middle mid. One behind the eye (a Stinger on the shoulder, 30 long) would take
     * the muzzle off the screen: then the middle of the part before the eye. front: the muzzle.
     */
    public static Vector3f runMiddle(Vector3f mid, Vector3f front, Vector3f out) {
        if (mid.z < 0F || front.z >= 0F) return out.set(mid);
        return mid.lerp(front, (front.z / 2F - mid.z) / (front.z - mid.z), out);
    }

    /** The frame's step, seconds since the last frame (none at the first), at most 0.1 (Frames gives both). */
    public static float dt(long now, long last) {
        return last == 0 ? 0F : Math.clamp((now - last) / 1e9F, 0F, 0.1F);
    }

    /**
     * The frames the gun is drawn in, by the mod's clock (GunClock): real time in a game, a trace's own in a trace. One for
     * the client, asked once a frame. A clock that goes back (another world's, in a trace) is a step of 0, one far
     * ahead a step of 0.1; the next frame is an ordinary one again.
     */
    public static final class Frames {
        private long last;

        /** The step of a new frame, seconds (dt); the gun out of the hands for a while: the wall's pose starts over. */
        public float next(WallMove wall) {
            long now = GunClock.nanos();
            wall.reset(now, last);
            float dt = dt(now, last);
            last = now;
            return dt;
        }
    }

    /** v moved toward to by up (below it) or down (above it), not past it: the gun at a wall's weight and turn. */
    public static float toward(float v, float to, float up, float down) {
        return v < to ? Math.min(to, v + up) : Math.max(to, v - down);
    }

    /** The jump's sway this frame (tacz.JumpingSway's, 0 off, not yet measured or not a number) times walkSway. */
    public static float jumpSway(boolean measured, float jump) {
        return Config.walkSway > 0F && measured && Float.isFinite(jump) ? jump * Config.walkSway : 0F;
    }

    /**
     * The walk and the run of the player drawing a gun, frame to frame: their weights, the calm after a shot, the flight,
     * the steps on the ground and where each move began, and the frame's poses and shift. One for the client; the
     * version calls ground, weights, (rest), frame and shift in this order, reading the game between them.
     */
    public static final class Walker {
        public float walk, sprint, calm, fly, sprintHeld;
        // the walk distance walked on the ground (the phase), and vanilla's walk distance at the last frame
        public float groundDist, lastDist = Float.NaN;
        // groundDist where the walk and the run began (the player last stood before their weights left 0): the cycle is
        // counted from there; and groundDist at the last frame the player stood
        public float walkFrom, sprintFrom, restDist;
        // the player on the ground at the last frame (a step counts between two frames on the ground)
        public boolean lastGround;
        public boolean shot;
        // the gun in hand fires on the run (the version says so before weights), and how long it still stays up after a shot
        public boolean fromTheRun;
        public float ready;
        // the frame's phases, weights, poses and shift (frame, shift)
        public float uw, us, ws, ss;
        public Pose w, s;
        public float x, y, z;

        /** Another player (a new world or a respawn): the distances start over. */
        public void newPlayer() {
            groundDist = walkFrom = sprintFrom = restDist = 0F;
            lastDist = Float.NaN;
            lastGround = false;
        }

        /** The steps: vanilla's walk distance dist now, the player on the ground or not. */
        public void ground(boolean ground, float dist) {
            // the phase goes on only with the steps on the ground
            groundDist = groundStep(groundDist, ground && lastGround, lastDist, dist);
            // the last frame the player stood: a walk or a run counts its cycle from there, from the key, as the
            // measurements do (the state comes a tick later, the first steps already made)
            if (!Float.isFinite(lastDist) || Math.abs(dist - lastDist) < 1e-6F) restDist = groundDist;
            lastDist = dist;
            lastGround = ground;
        }

        /**
         * The weights after dt: moving / running by tacz.MoveState, aiming 0..1, busy (an NTM animation), firing (a fire
         * key held), flying (creative flight, gliding).
         */
        public void weights(float dt, float aiming, boolean busy, boolean ground, boolean moving, boolean running,
                boolean firing, boolean flying) {
            if (shot) {
                shot = false;
                calm = SHOT_CALM;
                ready = fromTheRun ? RUN_READY : 0F;
            } else {
                calm = Math.max(0F, calm - dt);
                ready = fromTheRun ? Math.max(0F, ready - dt) : 0F;
            }
            boolean walkOn = Config.walkSway > 0F && moving && ground && calm <= 0F;
            boolean sprintKeys = Config.sprintPose > 0F && running && !busy && aiming < 0.05F && calm <= 0F && ready <= 0F && !firing;
            sprintHeld = sprintKeys ? sprintHeld + dt : 0F;
            boolean sprintOn = sprintKeys && (sprint > 0F || sprintHeld >= SPRINT_DELAY);
            // a walk or a run coming in from rest counts its cycle from where the player last stood
            if (walk <= 0F && walkOn) walkFrom = restDist;
            if (sprint <= 0F && sprintOn) sprintFrom = restDist;
            walk = approach(walk, walkOn, dt, WALK_IN, WALK_OUT);
            // a shot, aiming or an NTM animation take the gun out of the sprint pose quickly
            boolean drop = calm > 0F || ready > 0F || aiming >= 0.05F || busy || firing;
            sprint = approach(sprint, sprintOn, dt, SPRINT_IN, drop ? SPRINT_DROP : SPRINT_OUT);
            // flying (creative flight, gliding) the sprint pose stands without its swing
            fly = approach(fly, flying, dt, FLY_IN, FLY_IN);
        }

        /** A gun not yet measured would turn around the last gun's middle: it stays at rest until it is measured. */
        public void rest() {
            walk = sprint = 0F;
        }

        /** Nothing moves the gun this frame: the gun at a wall's weight wall and turn wallPitch, the jump's sway js. */
        public boolean still(float wall, float wallPitch, float js) {
            return walk <= 0F && sprint <= 0F && wall <= 0F && wallPitch <= 0F && js == 0F;
        }

        /** The frame's phases, weights and poses: others = the walk's and the run's share beside the wall's. */
        public void frame(float others, boolean pistol, float aiming) {
            float d = groundDist;
            uw = phase(d - walkFrom);
            us = phase(d - sprintFrom);
            ws = ease(walk) * Config.walkSway * (1F - ease(sprint)) * others;
            ss = ease(sprint) * Config.sprintPose * others;
            w = walk(uw, aiming, pistol, ws);
            s = sprint(us, ease(fly), pistol, ss);
        }

        /** The jump's sway in L: js (jumpSway) by the class's measured dip. */
        public static float jumpL(boolean pistol, float js) {
            return (pistol ? JUMP_PISTOL : JUMP_LONG) * js;
        }

        /**
         * The frame's shift in view space: the poses' shifts in the gun's length, the run's in run (runLength), the drop and
         * push by down (DROP, or the full 1), the jump's dip and the gun at a wall's draw back wallZ (in L).
         */
        public void shift(float down, float jumpL, float wallZ, float length, float run) {
            float share = run / length;
            x = (w.x() + s.x() * share) * length;
            y = ((w.y() + s.y() * share) * down + jumpL) * length;
            z = ((w.z() + s.z() * share) * down + wallZ) * length;
        }
    }
}
