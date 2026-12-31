package acup.ntmarms.ai.client;

import java.util.function.IntFunction;

import org.jspecify.annotations.Nullable;

import acup.ntmarms.GameMath;

/**
 * A mob's gait clips put in place of the mod's: its own from recordings (BotGaits), or a
 * stand's (BotGalleryStand: the gait candidates side by side): going ahead BotClips.WALK, JOG and SPRINT; going back
 * BotClips.BACK; aside STRAFE_LEFT and STRAFE_RIGHT; crouched on the move CROUCH_WALK. A null clip keeps the mod's own.
 *
 * @param walk        the walk's clip, a name for BotClips.get (such as "mocap/run_cmu16_45_lower")
 * @param walkSpeed   the clip's own pace, blocks a second (mocap.clips.json speed_m_s): played the mob's speed over it
 *                    times as fast, so its feet stand; 0: the mod's own tempo
 * @param drop        how far the hips go down, px (the clips' legs are made for it, 0.45); 0: as the mod has them
 * @param bare        no plant and no stoop's bent knees over the clip: its foot down is on the floor already
 * @param back        going back
 * @param left        going to its left; {@code right} to its right
 * @param crouch      crouched on the move (going back, played backwards, as the mod's): its legs are made for hips its
 *                    drop under a standing mob's, the trunk leaned over them from where vanilla's crouch has its top
 * @param stroll      going ahead slower than the walk's clip is made for (a run's: BotPoser.strolling), a walk's in
 *                    its place; null: the walk's clip at any speed
 * @param aim         with the gun up (aiming or shooting: AiPose.AIM's arms) as slow as the stroll goes, a soldier's
 *                    walk each way in place of the stroll's and the clips back and aside (BotPoser.aimed); null: none
 * @param low         crouched on the move, a clip each way (all with the one drop) in place of {@code crouch}; null: none
 */
public record BotGaitOverride(@Nullable String walk, @Nullable String jog, @Nullable String sprint, float walkSpeed,
        float jogSpeed, float sprintSpeed, float drop, boolean bare, @Nullable Way back, @Nullable Way left,
        @Nullable Way right, @Nullable Way crouch, @Nullable Way stroll, @Nullable Aim aim, @Nullable Aim low) {
    /**
     * A clip for one way: its name for BotClips.get, its own pace (blocks a second, its clips.json speed_m_s; 0: the
     * mod's tempo) and how far its hips go down (px, its drop_px)
     *
     * @param middle the middle of its right foot's time on the ground, a share of the clip: its step is put by it with
     *               the other ways' (BotPoserBase.phase); NaN: by its legs' own swing ahead and back
     */
    public record Way(String clip, float speed, float drop, float middle) {
        public Way(String clip, float speed, float drop) {
            this(clip, speed, drop, Float.NaN);
        }
    }

    /** a walk with the gun up, or crouched, each way: ahead, to its left, to its right and back */
    public record Aim(Way ahead, Way left, Way right, Way back) {
        /** the clip aside, to the side it goes at this heading (as BotPoser.gaitClips) */
        public Way side(float heading) {
            return GameMath.sin(heading) > 0F ? right : left;
        }
    }

    /** each mob's own (BotGaits.own) */
    private static volatile IntFunction<@Nullable BotGaitOverride> source = entity -> {
        throw new IllegalStateException("The gait source has not been installed");
    };
    public static final IntFunction<@Nullable BotGaitOverride> OWN = entity -> source.apply(entity);

    /** Installs the game's own gait source; stand overrides keep using BY_ENTITY independently. */
    public static void source(IntFunction<@Nullable BotGaitOverride> own) {
        source = java.util.Objects.requireNonNull(own);
    }
    /** by the mob's entity id: its own, or a stand's in place of it (null: the mod's own clips) */
    public static volatile IntFunction<@Nullable BotGaitOverride> BY_ENTITY = OWN;

    /** ahead only */
    public BotGaitOverride(@Nullable String walk, @Nullable String jog, @Nullable String sprint, float walkSpeed,
            float jogSpeed, float sprintSpeed, float drop, boolean bare) {
        this(walk, jog, sprint, walkSpeed, jogSpeed, sprintSpeed, drop, bare, null, null, null, null, null, null, null);
    }

    /** one clip for every pace ahead */
    public static BotGaitOverride all(String clip, float speed, float drop, boolean bare) {
        return new BotGaitOverride(clip, clip, clip, speed, speed, speed, drop, bare);
    }

    /** none put in (the mod's own every way) till withBack, withAside, withCrouch, withStroll or withAim put one in */
    public static BotGaitOverride none(boolean bare) {
        return new BotGaitOverride(null, null, null, 0F, 0F, 0F, 0F, bare);
    }

    public BotGaitOverride withBack(@Nullable Way back) {
        return new BotGaitOverride(walk, jog, sprint, walkSpeed, jogSpeed, sprintSpeed, drop, bare, back, left, right, crouch, stroll, aim, low);
    }

    public BotGaitOverride withAside(@Nullable Way left, @Nullable Way right) {
        return new BotGaitOverride(walk, jog, sprint, walkSpeed, jogSpeed, sprintSpeed, drop, bare, back, left, right, crouch, stroll, aim, low);
    }

    public BotGaitOverride withCrouch(@Nullable Way crouch) {
        return new BotGaitOverride(walk, jog, sprint, walkSpeed, jogSpeed, sprintSpeed, drop, bare, back, left, right, crouch, stroll, aim, low);
    }

    public BotGaitOverride withStroll(@Nullable Way stroll) {
        return new BotGaitOverride(walk, jog, sprint, walkSpeed, jogSpeed, sprintSpeed, drop, bare, back, left, right, crouch, stroll, aim, low);
    }

    public BotGaitOverride withAim(@Nullable Aim aim) {
        return new BotGaitOverride(walk, jog, sprint, walkSpeed, jogSpeed, sprintSpeed, drop, bare, back, left, right, crouch, stroll, aim, low);
    }

    public BotGaitOverride withLow(@Nullable Aim low) {
        return new BotGaitOverride(walk, jog, sprint, walkSpeed, jogSpeed, sprintSpeed, drop, bare, back, left, right, crouch, stroll, aim, low);
    }

    /** clips of its own back and to both sides, bare: its legs may be turned the way it goes (BotAnimatorBase.steer) */
    public boolean everyWay() {
        return bare && back != null && left != null && right != null;
    }

    /** the clip aside, to the side it goes at this heading (as BotPoser.gaitClips: sin heading over nought its right) */
    public @Nullable Way side(float heading) {
        return GameMath.sin(heading) > 0F ? right : left;
    }

    public static @Nullable BotGaitOverride of(int entity) {
        return BY_ENTITY.apply(entity);
    }
}
