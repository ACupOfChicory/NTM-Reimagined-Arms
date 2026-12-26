package acup.gunfeel;

import java.util.List;

import org.jspecify.annotations.Nullable;

import com.mojang.blaze3d.vertex.PoseStack;

import acup.gunfeel.fire.FireStand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/**
 * What the game tells the client's checks, stands and editors (src/dev: ClientSmoke, MobSmoke, the hole bench, the
 * stands, the gun editor), and the little they answer. The jar has no checks: its port is {@link #NONE}, which hears nothing and answers as if
 * no check ran. The check runs' own @Mod gives its own to {@link Wiring} while the mod is made; the game takes the port
 * at each call ({@link Wiring#checks()}), never keeps it. None of these allocates: what a check needs built (a list)
 * the caller builds only when the check asks for it ({@link #mobs()}).
 */
public interface ClientChecks {
    /** No checks: the jar's. */
    ClientChecks NONE = new ClientChecks() {
    };

    // ---- the client's check (ClientSmoke): what was drawn and sent, the arms' branch, the gun's sway
    /** The branch a hand was drawn with (Arms). */
    default void armBranch(boolean right, String branch) {
    }

    /** A bullet effect's particle added (BulletFx). */
    default void particleAdded() {
    }

    /** The mod's corner HUD drawn (Hud). */
    default void hudDrawn() {
    }

    /** A shot's packet came (Tracers). */
    default void shotPacket() {
    }

    /** The tracers' flight time now: {@code real}, unless the check holds it still for a frame or two. */
    default double flightTime(double real) {
        return real;
    }

    /** A tracer's segment worked out at {@code age} (Tracers). */
    default void tracerSegment(double age, boolean expired) {
    }

    /** {@code count} tracers drawn (Tracers). */
    default void tracersDrawn(int count) {
    }

    /** A batch of holes drawn (Tracers). */
    default void holesDrawn() {
    }

    /** The gun's sway this frame (WeaponSway). */
    default void weaponSway(WeaponSwayMath.Turn turn, float aiming) {
    }

    /** NTM's lag of the gun model, as the mod set it (MixinItemRenderWeaponBase). */
    default void weaponLag(float value) {
    }

    // ---- the mob check and review (MobSmoke, HeadLabels)
    /** The mob check runs: the calls below that need something built are made. */
    default boolean mobs() {
        return false;
    }

    /** The mob review runs (runReviewMobs). */
    default boolean mobReview() {
        return false;
    }

    /** The mob check's frames hold still: the partial tick is 0 (MixinTracePartialTick). */
    default boolean mobsFrozen() {
        return false;
    }

    /** A shot's tracer came (Tracers): the check's probe bullets must have none. */
    default void mobTracer(int bullet) {
    }

    /** The GPU outline's probe: a result (ModelDebugRender). */
    default void mobOutline(boolean ok, String text) {
    }

    /** The mob's pose as the GPU had it, the same as the CPU's or not (GpuModelHits). */
    default void mobGpuPose(LivingEntity entity, boolean matches) {
    }

    /** The mob's cached geometry, the same as worked out again or not (GpuModelHits). */
    default void mobGpuGeometry(LivingEntity entity, boolean matches) {
    }

    /** A model's boxes taken on the client (ModelHitClient). */
    default void mobCaptured(LivingEntity entity, float anchor, List<ModelBox> boxes, String source) {
    }

    /** A model's boxes taken by the server (ModelHits), those that show. */
    default void mobAccepted(LivingEntity entity, float anchor, List<ModelBox> boxes) {
    }

    /** A hitbox drawn by F3+B (ModelHitDebug): the model's or the plain one. */
    default void mobHitboxDrawn(Entity entity, boolean model) {
    }

    /** F3+B's frame drawn: the check's picture of the contour (ModelHitDebug). */
    default void mobContourShot() {
    }

    /** The head and limb labelling runs (HeadLabels). */
    default boolean headLabels() {
        return false;
    }

    /** The boxes F3+B draws for {@code entity}: {@code current}, or the labelling's. */
    default List<ModelBox> headLabelBoxes(Entity entity, List<ModelBox> current) {
        return current;
    }

    /** The labelling's marks over the shapes F3+B draws. */
    default void headLabelOverlay(List<ModelDebugRender.Shape> shapes, int id, Entity entity) {
    }

    // ---- the hole bench and the stands
    /** The hole bench's mode for this frame (Tracers.submit). */
    default void holeBenchMode() {
    }

    /** The hole bench wants the holes' pixels compared this frame. */
    default boolean holePixelProbe() {
        return false;
    }

    /** The holes drawn both ways for the bench to compare. */
    default void holeProbe(Runnable reference, Runnable cached) {
    }

    /**
     * A hole made by an explosive round (Tracers), for the explosives' check: {@code config} NTM's BulletConfig, named
     * here as an Object so that this port takes nothing of NTM's (a class of NTM's in no system would be CORE's: Feature)
     */
    default void explosiveHole(Object config, float size) {
    }

    /** The gun hit stand runs: the gun's tilt is kept for it (GunHitClient). */
    default boolean gunHitStand() {
        return false;
    }

    /** What the HUD's pictures leave out (HudShots): 0 nothing. */
    default int hudSkip() {
        return 0;
    }

    /** The GL-54 drawn in first person: the stand's look at its parts (Gl54Probe); {@code mesh} NTM's HFRWavefrontObject. */
    default void gl54Drawn(PoseStack pose, Object mesh, String[] names) {
    }

    /** The GL-54's spent case put into the world here (Gl54CaseStand). */
    default void gl54Case(net.minecraft.world.phys.Vec3 at) {
    }

    /** A gun's muzzle flash as it is drawn, the pose at its root (Gl54CaseStand). */
    default void flashDrawn(PoseStack pose) {
    }

    /** The particle stand (ParticleStand): what the particle engine's mixins time and count. */
    default ParticleStandHooks.Probe particles() {
        return ParticleStandHooks.Probe.NONE;
    }

    /** The fire's stand (ParticleStand's probes of the stream and drips). */
    default FireStand fire() {
        return FireStand.NONE;
    }

    // ---- the editors (GunEditor, ArmEditorScreen)
    /** The arms editor plays an animation of the held gun (ArmAnimationPreview): NTM's animations answer with it. */
    default boolean armPreview() {
        return false;
    }

    // (NTM's types are Object here, cast where NTM's animations are answered: the port names none of NTM, so NTM's API
    // it would name is not the mod's core's)
    /**
     * The preview's animation, NTM's AnimationPlayback with its channels (1.21.1: HbmAnimations.Animation); asked only
     * while {@link #armPreview()}.
     */
    default @Nullable Object armPreviewAnimation() {
        return null;
    }

    /** The preview's cue, NTM's AnimationEnums.GunAnimation. */
    default @Nullable Object armPreviewType() {
        return null;
    }

    /** Where the preview is, in milliseconds. */
    default int armPreviewMillis() {
        return 0;
    }

    /** A bus of the preview's animation where it is now. */
    default double @Nullable [] armPreviewTransform(String bus) {
        return null;
    }

    /** The gun editor feeds CameraRecoil a test shot: not a real kick to remember. */
    default boolean editorReplaying() {
        return false;
    }
}
