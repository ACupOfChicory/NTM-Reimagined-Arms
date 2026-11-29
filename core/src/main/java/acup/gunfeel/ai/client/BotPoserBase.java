package acup.gunfeel.ai.client;

import acup.gunfeel.GameMath;
import acup.gunfeel.ai.AiPoseBase;
import org.jspecify.annotations.Nullable;

/** The gait arithmetic shared by the animator and the model poser; model parts stay in the game's poser. */
public class BotPoserBase {
    protected BotPoserBase() {
    }

    /** vanilla's walk: a leg's swing is cos(walkPos 0.6662): a full step of both legs this much walkPos */
    static final float CYCLE = GameMath.TWO_PI / 0.6662F;

    /** the clips' legs come in from this speed to this, blocks a tick (vanilla's straight swing below) */
    static final float MOVE_FROM = 0.01F, MOVE_FULL = 0.05F;

    /**
     * from a walk to a jog, from a jog to a sprint, blocks a tick. An AI mob walks at 0.19, marches at 0.27 (a jog) and
     * runs at 0.32 (a sprint): the paces' modifiers (AiSoldier) go twice into the game's push. The jog is whole under
     * the march and the sprint goes from half way between the march and the run, so a pace's speed going up and down
     * a little does not swing the legs from one clip to the other.
     */
    static final float JOG_FROM = 0.20F, JOG_FULL = 0.24F, SPRINT_FROM = 0.29F, SPRINT_FULL = 0.305F;

    /**
     * the run's legs (Config.botRunGait) come in from a walk's speed to a march's, whole at a march and a run, where
     * vanilla's pace goes no faster (4 times the step, a block a tick at most: from 0.25 blocks a tick): tempo slows the
     * steps to this share (a step of both legs in 0.6 s, the sprint clip's own 0.67 s; vanilla's 0.47), stride swings
     * the thighs this much wider about the run clips' middle (the jog's and the sprint's thighs go from -79 and -73 to
     * 41 degrees: about -17)
     */
    static final float RUN_FROM = 0.22F, RUN_FULL = 0.26F, TEMPO_RUN = 0.78F, STRIDE_RUN = 1.3F, STRIDE_MIDDLE = -17F;

    /**
     * going ahead under the walk's clip put in (BotGaitOverride.stroll: the mob's own runs from people, made for 3 to 4
     * blocks a second), a walk's clip in its place: whole up to this speed, blocks a tick, gone from this. A creep
     * (AiSoldier.CREEP, 0.09) walks, a walk (0.19) runs as people do at its speed
     */
    static final float STROLL_FROM = 0.10F, STROLL_FULL = 0.15F;

    /** the stroll's share of the walk's at this speed, 1 .. 0 */
    static float strolling(float speed) {
        return 1F - BotAnimatorBase.smooth((speed - STROLL_FROM) / (STROLL_FULL - STROLL_FROM));
    }

    /** how far the run's legs are in at this speed, 0 .. 1 */
    static float running(float speed) {
        return BotAnimatorBase.smooth((speed - RUN_FROM) / (RUN_FULL - RUN_FROM));
    }

    /**
     * The legs' pace (walkPos a tick) with a stand's gait clips in place of the mod's ({@code o}, BotGaitOverride;
     * {@code own} the mod's own pace): each clip with its own pace (blocks a second) goes as far through its step as
     * the mob goes along (speed, blocks a tick), so its foot down stands
     */
    static float pace(float own, float speed, float heading, @Nullable BotGaitOverride o) {
        return pace(own, speed, gaitOf(speed), heading, o);
    }

    /** ... at a gait drawn of its own (Frame.gait) */
    static float pace(float own, float speed, float gait, float heading, @Nullable BotGaitOverride o) {
        return pace(own, speed, gait, heading, 0F, o);
    }

    /** ... crouched this far (0 .. 1): the walk bent low's clip (BotGaitOverride.crouch) in place of them all */
    static float pace(float own, float speed, float gait, float heading, float crouch, @Nullable BotGaitOverride o) {
        return pace(own, speed, gait, heading, crouch, 0F, o);
    }

    /** ... with the gun up this far (0 .. 1, AiPoseBase.AIM's arms): its walk with the gun up as slow as the stroll goes */
    static float pace(float own, float speed, float gait, float heading, float crouch, float aim, @Nullable BotGaitOverride o) {
        if (o == null) return own;
        BotGaitOverride.Way back = o.back(), side = o.side(heading), low = o.crouch(), stroll = o.walk() == null ? null : o.stroll();
        BotGaitOverride.Aim up = o.aim();
        String[] names = { o.walk(), o.jog(), o.sprint(), back == null ? null : back.clip(), side == null ? null : side.clip(),
                stroll == null ? null : stroll.clip(), up == null ? null : up.ahead().clip(), up == null ? null : up.back().clip(),
                up == null ? null : up.side(heading).clip() };
        float[] at = { o.walkSpeed(), o.jogSpeed(), o.sprintSpeed(), back == null ? 0F : back.speed(), side == null ? 0F : side.speed(),
                stroll == null ? 0F : stroll.speed(), up == null ? 0F : up.ahead().speed(), up == null ? 0F : up.back().speed(),
                up == null ? 0F : up.side(heading).speed() }, ws = shares(speed, gait, heading, o, aim);
        float out = own;
        for (int i = 0; i < names.length; i++) {
            BotClip clip = names[i] == null || at[i] <= 0F || ws[i] <= 0F ? null : BotAnimatorBase.clips.get(names[i]);
            if (clip == null || clip.length() <= 0F) continue;
            // a step of the clip a cycle: it goes at[i] * its length blocks
            out += ws[i] * (CYCLE * speed / (at[i] * clip.length()) - own);
        }
        // crouched, the walk bent low's (played backwards going back, as fast): the one put in, or the mod's at its own
        float c = BotAnimatorBase.smooth(crouch);
        if (c <= 0F) return out;
        BotClip bent = low == null || low.speed() <= 0F ? null : BotAnimatorBase.clips.get(low.clip());
        float bentPace = bent != null && bent.length() > 0F ? CYCLE * speed / (low.speed() * bent.length()) : own;
        return out + c * (bentPace - out);
    }

    /** the share of vanilla's pace the steps go at (Config.botRunGait tempo), 1 at a walk */
    static float tempo(float speed) {
        return "tempo".equals(acup.gunfeel.Config.botRunGait) ? 1F - (1F - TEMPO_RUN) * running(speed) : 1F;
    }

    /** how much wider the thighs swing (Config.botRunGait stride), 1 at a walk */
    static float stride(float speed) {
        return "stride".equals(acup.gunfeel.Config.botRunGait) ? 1F + (STRIDE_RUN - 1F) * running(speed) : 1F;
    }

    /** ticks for the reload's clip to come in over the arms */
    static final float RELOAD_IN = 8F;

    static final String[] LEGS = { "right_leg", "right_shin", "left_leg", "left_shin" };

    /**
     * ticks a roll recorded from a person comes in over: its clip starts with the dive begun, the trunk bent 90 degrees
     * forward (people go down from a run over more than the mob's roll: AiDash.TICKS), so the body bends into it from
     * the run over these rather than in BotAnimatorBase.DASH_IN, as the slide does
     */
    static final float ROLL_IN = 4F;

    /**
     * ticks a throw recorded from a person comes in over: its clip starts with the arm drawn back and lets go at 0.13 s
     * (the server sends the grenade off on the throw's first tick: AiSoldier.THROW_TICKS), so the swing is not washed
     * out under the hold; the others' come in over BotAnimatorBase.ACTION_FADE
     */
    static final float THROW_IN = 2F;

    /**
     * where in each clip (a share of its length) to be at walkPos 0: its legs pass each other where vanilla's do, a
     * quarter of a step on (cos(walkPos 0.6662) at nought, the right leg going forward), so the clips and vanilla's
     * swing stand together where a stop ends its step (BotAnimatorBase.toRest). Its legs pass where the right leg's xRot
     * comes down through the left's, the pass nearest a quarter on from the right leg furthest back.
     */
    private static final java.util.Map<String, Float> PHASE = new java.util.concurrent.ConcurrentHashMap<>();

    static float phase(String name, BotClip c) {
        return PHASE.computeIfAbsent(name, k -> {
            int n = 240;
            float[] r = new float[3], l = new float[3], d = new float[n];
            float best = -Float.MAX_VALUE, back = 0F;
            for (int i = 0; i < n; i++) {
                float t = c.length() * i / n;
                if (!c.rotation("right_leg", t, r)) return 0F;
                if (!c.rotation("left_leg", t, l)) l[0] = 0F;
                d[i] = r[0] - l[0];
                if (r[0] > best) {
                    best = r[0];
                    back = i / (float) n;
                }
            }
            float pass = back + 0.25F, near = Float.MAX_VALUE;
            for (int i = 0; i < n; i++) {
                float a = d[i], b = d[(i + 1) % n];
                if (a <= 0F || b > 0F) continue;
                float at = (i + a / (a - b)) / n;
                float off = Math.abs(((at - back - 0.25F) % 1F + 1.5F) % 1F - 0.5F);
                if (off < near) {
                    near = off;
                    pass = at;
                }
            }
            return ((pass - 0.25F) % 1F + 1F) % 1F;
        });
    }

    /**
     * The gait's legs at walkPos (gait): each of LEGS' rotation, degrees (x, y, z after each other) into out; false if
     * no clip is there. {@code a} a scratch of 3
     */
    static boolean gaitLegs(float speed, float gait, float heading, float walkPos, @Nullable BotGaitOverride o, float[] out, float[] a) {
        return gaitLegs(speed, gait, heading, walkPos, 0F, o, out, a);
    }

    /** ... with the gun up this far (0 .. 1, AiPoseBase.AIM's arms): its walk with the gun up as slow as the stroll goes */
    static boolean gaitLegs(float speed, float gait, float heading, float walkPos, float aim, @Nullable BotGaitOverride o, float[] out,
            float[] a) {
        float u = walkPos / CYCLE;
        float[][] acc = new float[LEGS.length][3];
        float total = 0F;
        String[] names = java.util.Arrays.copyOf(gaitClips(heading), 9);
        BotGaitOverride.Way stroll = o == null || o.walk() == null ? null : o.stroll();
        float[] ws = shares(speed, gait, heading, o, aim);
        if (stroll != null) names[5] = stroll.clip();
        BotGaitOverride.Aim up = o == null ? null : o.aim();
        if (up != null) {
            names[6] = up.ahead().clip();
            names[7] = up.back().clip();
            names[8] = up.side(heading).clip();
        }
        if (o != null) {
            if (o.walk() != null) names[0] = o.walk();
            if (o.jog() != null) names[1] = o.jog();
            if (o.sprint() != null) names[2] = o.sprint();
            if (o.back() != null) names[3] = o.back().clip();
            BotGaitOverride.Way side = o.side(heading);
            if (side != null) names[4] = side.clip();
        }
        for (int i = 0; i < names.length; i++) {
            if (ws[i] <= 1e-4F || names[i] == null) continue;
            BotClip clip = BotAnimatorBase.clips.get(names[i]);
            if (clip == null) continue;
            float t = ((u + phase(names[i], clip)) % 1F + 1F) % 1F * clip.length();
            for (int b = 0; b < LEGS.length; b++)
                if (clip.rotation(LEGS[b], t, a)) for (int k = 0; k < 3; k++) acc[b][k] += ws[i] * a[k];
            total += ws[i];
        }
        if (total <= 0F) return false;
        // ahead only (the walk's, the jog's and the sprint's share): the clips back and aside swing about another middle;
        // a stand's clips at their own stride
        float ahead = (o != null && o.walk() != null ? 0F : ws[0]) + (o != null && o.jog() != null ? 0F : ws[1])
                + (o != null && o.sprint() != null ? 0F : ws[2]);
        float wide = 1F + (stride(speed) - 1F) * ahead;
        for (int b = 0; b < LEGS.length; b++) {
            float x = acc[b][0] / total;
            // the thighs (not the shins) wider on the run
            if (wide != 1F && (b == 0 || b == 2)) x = STRIDE_MIDDLE + (x - STRIDE_MIDDLE) * wide;
            out[b * 3] = x;
            out[b * 3 + 1] = acc[b][1] / total;
            out[b * 3 + 2] = acc[b][2] / total;
        }
        return true;
    }

    /** the clips gait blends: walk, jog, sprint, back, and the strafe to the side it goes */
    public static String[] gaitClips(float heading) {
        return new String[] { BotAnimatorBase.Names.WALK, BotAnimatorBase.Names.JOG, BotAnimatorBase.Names.SPRINT, BotAnimatorBase.Names.BACK,
                GameMath.sin(heading) > 0F ? BotAnimatorBase.Names.STRAFE_RIGHT : BotAnimatorBase.Names.STRAFE_LEFT };
    }

    /**
     * gaitShares with a sixth, the stroll's (BotGaitOverride.stroll): this share of the walk's going to it (none: 0)
     */
    static float[] strolled(float[] ws, float stroll) {
        float[] out = java.util.Arrays.copyOf(ws, 6);
        out[5] = ws[0] * stroll;
        out[0] = ws[0] - out[5];
        return out;
    }

    /**
     * strolled's with three more, the walk with the gun up's (BotGaitOverride.aim) ahead, back and aside: this share
     * of the walk's and the stroll's ahead (the stroll's first), of the back's and of the side's going to them (none: 0)
     */
    static float[] aimed(float[] ws, float aim) {
        float[] out = java.util.Arrays.copyOf(ws, 9);
        float ahead = (ws[0] + ws[5]) * aim, ofStroll = Math.min(ws[5], ahead);
        out[5] = ws[5] - ofStroll;
        out[0] = ws[0] - (ahead - ofStroll);
        out[6] = ahead;
        out[7] = ws[3] * aim;
        out[3] = ws[3] - out[7];
        out[8] = ws[4] * aim;
        out[4] = ws[4] - out[8];
        return out;
    }

    /**
     * each slot's weight with {@code o}'s clips (pace's and gaitLegs' nine: gaitClips', the stroll's, the walk with the
     * gun up's ahead, back and aside), summing to 1: the stroll's as slow as it goes (strolling), the gun up's as slow
     * as that too, as far as the gun is up (aim, 0 .. 1)
     */
    static float[] shares(float speed, float gait, float heading, @Nullable BotGaitOverride o, float aim) {
        boolean stroll = o != null && o.walk() != null && o.stroll() != null;
        float slow = strolling(speed);
        float[] ws = strolled(gaitShares(gait, heading), stroll ? slow : 0F);
        return aimed(ws, o == null || o.aim() == null ? 0F : GameMath.clamp(aim, 0F, 1F) * slow);
    }

    /** each of gaitClips' weights at this speed and heading, summing to 1 */
    public static float[] gaitWeights(float speed, float heading) {
        return gaitShares(gaitOf(speed), heading);
    }

    /**
     * the gait at this speed: 0 a walk .. 1 a jog (JOG_FROM .. JOG_FULL) .. 2 a sprint (SPRINT_FROM .. SPRINT_FULL),
     * the bands apart
     */
    public static float gaitOf(float speed) {
        return BotAnimatorBase.smooth((speed - JOG_FROM) / (JOG_FULL - JOG_FROM))
                + BotAnimatorBase.smooth((speed - SPRINT_FROM) / (SPRINT_FULL - SPRINT_FROM));
    }

    /** each of gaitClips' weights at this gait (gaitOf) and heading, summing to 1 */
    public static float[] gaitShares(float gait, float heading) {
        float c = GameMath.cos(heading), s = GameMath.sin(heading);
        float ahead = Math.max(c, 0F), back = Math.max(-c, 0F), side = Math.abs(s), sum = ahead + back + side;
        float jog = GameMath.clamp(gait, 0F, 1F), sprint = GameMath.clamp(gait - 1F, 0F, 1F);
        return new float[] { ahead / sum * (1F - jog), ahead / sum * jog * (1F - sprint), ahead / sum * jog * sprint, back / sum, side / sum };
    }

    /** an action of the whole body */
    static boolean dash(byte kind) {
        return kind == AiPoseBase.SLIDE || kind == AiPoseBase.ROLL;
    }

}
