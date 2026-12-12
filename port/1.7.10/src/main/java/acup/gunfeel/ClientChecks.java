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

    /** The gun editor feeds CameraRecoil a test shot: not a real kick to remember. */
    default boolean editorReplaying() {
        return false;
    }
}
