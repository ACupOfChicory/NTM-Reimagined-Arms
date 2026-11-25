// SPDX-License-Identifier: GPL-3.0-only
// Copied from TaCZ (Timeless and Classics Zero), MCModderAnchor/TACZ and contributors, GPL-3.0.
// https://github.com/MCModderAnchor/TACZ, revision 19f14c8, src/main/java/com/tacz/guns/client/event/TickAnimationEvent.java:
// the choice of the state in tickAnimation(ClientTickEvent). Changes: the package and class; the state is returned
// instead of being triggered on TaCZ's animation state machine (INPUT_RUN, INPUT_WALK, INPUT_IDLE); the player is read
// through Keys (a port: 26.2's WalkSprint reads the LocalPlayer), in the same calls and order.
package acup.gunfeel.tacz;

/** Run, walk or idle by the player's state and movement keys, as TaCZ picks its gun animation: not by the speed. */
public enum MoveState {
    RUN, WALK, IDLE;

    /** The player's reads TaCZ's choice makes. */
    public interface Keys {
        /** player.input == null */
        boolean noInput();

        /** player.isMovingSlowly() */
        boolean movingSlowly();

        /** player.isSprinting() */
        boolean sprinting();

        /** player.input.getMoveVector().length() */
        float moveLength();
    }

    public static MoveState of(Keys player) {
        // 群组服切世界导致的特殊 BUG 处理，正常情况不会遇到此问题
        if (player.noInput()) {
            return IDLE;
        }
        if (!player.movingSlowly() && player.sprinting()) {
            // 如果玩家正在移动，播放移动动画，否则播放 idle 动画
            return RUN;
        } else if (!player.movingSlowly() && player.moveLength() > 0.01) {
            return WALK;
        } else {
            return IDLE;
        }
    }
}
