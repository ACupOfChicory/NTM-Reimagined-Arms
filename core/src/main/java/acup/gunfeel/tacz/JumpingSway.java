// SPDX-License-Identifier: GPL-3.0-only
// Copied from TaCZ (Timeless and Classics Zero), MCModderAnchor/TACZ and contributors, GPL-3.0.
// https://github.com/MCModderAnchor/TACZ, revision 19f14c8, src/main/java/com/tacz/guns/client/event/FirstPersonRenderGunEvent.java:
// the jumping sway (its fields and applyJumpingSway). Changes: the package and class; the method returns the sway
// instead of moving TaCZ's model root (see the note at its end); the player is read through Player (a port: 26.2's
// WalkSprint reads the LocalPlayer), in the same calls and order; the time is read through millis, GunTime.nowMillis
// (a seam for the tests).
package acup.gunfeel.tacz;

import java.util.function.LongSupplier;

import acup.gunfeel.GameMath;

/** The gun lags down when the player jumps and dips when they land (TaCZ's applyJumpingSway). */
public final class JumpingSway {
    // 用于跳跃延滞动画的平滑
    private static final SecondOrderDynamics JUMPING_DYNAMICS = new SecondOrderDynamics(0.28f, 1f, 0.65f, 0);
    private static final float JUMPING_Y_SWAY = -2f;
    private static final float JUMPING_SWAY_TIME = 0.3f;
    private static final float LANDING_SWAY_TIME = 0.15f;
    static float jumpingSwayProgress = 0;
    static boolean lastOnGround = false;
    static long jumpingTimeStamp = -1;
    static LongSupplier millis = GunTime::nowMillis;

    /** The player's reads the sway makes. */
    public interface Player {
        /** Minecraft.getInstance().player != null */
        boolean present();

        /** player.yOld */
        double yOld();

        /** player.getY() */
        double y();

        /** player.onGround() */
        boolean onGround();
    }

    private JumpingSway() {
    }

    public static float applyJumpingSway(float partialTicks, Player player) {
        if (jumpingTimeStamp == -1) {
            jumpingTimeStamp = millis.getAsLong();
        }
        if (player.present()) {
            double posY = GameMath.lerp(partialTicks, player.yOld(), player.y());
            float velocityY = (float) (posY - player.yOld()) / partialTicks;
            if (player.onGround()) {
                if (!lastOnGround) {
                    jumpingSwayProgress = velocityY / -0.1f;
                    if (jumpingSwayProgress > 1) {
                        jumpingSwayProgress = 1;
                    }
                    lastOnGround = true;
                } else {
                    jumpingSwayProgress -= (millis.getAsLong() - jumpingTimeStamp) / (LANDING_SWAY_TIME * 1000);
                    if (jumpingSwayProgress < 0) {
                        jumpingSwayProgress = 0;
                    }
                }
            } else {
                if (lastOnGround) {
                    // 0.42 是玩家自然起跳的速度
                    jumpingSwayProgress = velocityY / 0.42f;
                    if (jumpingSwayProgress > 1) {
                        jumpingSwayProgress = 1;
                    }
                    lastOnGround = false;
                } else {
                    jumpingSwayProgress -= (millis.getAsLong() - jumpingTimeStamp) / (JUMPING_SWAY_TIME * 1000);
                    if (jumpingSwayProgress < 0) {
                        jumpingSwayProgress = 0;
                    }
                }
            }
        }
        jumpingTimeStamp = millis.getAsLong();
        float ySway = JUMPING_DYNAMICS.update(JUMPING_Y_SWAY * jumpingSwayProgress);
        // port: TaCZ adds -ySway / 16 to its upside-down bedrock root bone's offsetY; here the sway is returned, in
        // TaCZ's model pixels, up positive, for WalkSprint to move the gun by
        return ySway;
    }
}
