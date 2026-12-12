package acup.gunfeel;

import org.jspecify.annotations.Nullable;

/**
 * What the game tells the client's checks, stands and editors (src/dev), and the little they answer, as 26.2's port of
 * this name; a call comes here with the part that makes it. The jar has none: {@link #NONE} hears nothing and answers as
 * if no check ran. The game takes it at each call ({@link Wiring#checks()}), never keeps it.
 */
public interface ClientChecks {
    /** No checks: the jar's. */
    ClientChecks NONE = new ClientChecks() {
    };

    /** The branch a hand was drawn with (Arms). */
    default void armBranch(boolean right, String branch) {
    }

    /** The corner HUD is being drawn (Hud). */
    default void hudDrawn() {
    }

    /** A part of the HUD the measuring leaves out (HudPainter, RadialMenuEntries); 0: none. */
    default int hudSkip() {
        return 0;
    }

    /** The gun's sway this frame (WeaponSway). */
    default void weaponSway(WeaponSwayMath.Turn turn, float aiming) {
    }

    /** NTM's lag of the gun model, as the mod set it (MixinItemRenderWeaponBase). */
    default void weaponLag(float value) {
    }

    /** The arms editor plays an animation of the held gun: NTM's animations answer with it. */
    default boolean armPreview() {
        return false;
    }

    /** The preview's animation, NTM's HbmAnimations.Animation (asked only while {@link #armPreview()}). */
    default @Nullable Object armPreviewAnimation() {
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

    // ---- the bullets (K3)

    /** A bullet told by the server (Tracers.handle), for the stand that follows the mobs' shots. */
    default void mobTracer(int shot) {
    }

    /** A bullet told by the server whose path is followed here. */
    default void shotPacket() {
    }

    /** The bullets' time in ticks: a stand may hold it. */
    default double flightTime(double now) {
        return now;
    }

    /** A tracer's stretch in a frame, and whether its bullet was over. */
    default void tracerSegment(double t, boolean expired) {
    }

    /** Tracers drawn in a batch. */
    default void tracersDrawn(int count) {
    }

    /** A batch of holes drawn. */
    default void holesDrawn() {
    }

    /** The next batch of holes is to be drawn twice and compared ({@link #holeProbe}). */
    default boolean holePixelProbe() {
        return false;
    }

    /** The two drawings of a batch to compare. */
    default void holeProbe(Runnable reference, Runnable cached) {
    }

    /** The holes' measurements take their way for this frame (HoleBenchMetrics). */
    default void holeBenchMode() {
    }

    /** A round's hole was made, this large. */
    default void explosiveHole(com.hbm.items.weapon.sedna.BulletConfig round, float size) {
    }

    /** A hit's crumb was given to the game. */
    default void particleAdded() {
    }

    /** The gun editor feeds CameraRecoil a test shot: not a real kick to remember. */
    default boolean editorReplaying() {
        return false;
    }
}
