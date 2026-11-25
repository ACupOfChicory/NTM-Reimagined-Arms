// SPDX-License-Identifier: GPL-3.0-only
// SPDX-FileCopyrightText: MCModderAnchor and contributors to TaCZ
// SPDX-FileCopyrightText: 2026 ACupOfChicory
// The old JumpingSway and MoveState below are 26.2's copies from TaCZ (MCModderAnchor/TACZ and contributors, GPL-3.0,
// revision 19f14c8) as main 48a7109 had them, with the LocalPlayer as a logged stand-in.
package acup.gunfeel.tacz;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import java.util.function.LongSupplier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * tacz.MoveState and tacz.JumpingSway through their ports against main's copies on the LocalPlayer: the same answers,
 * the same reads of the player in the same order and number, the same reads of the time.
 */
class TaczPortsSameTest {
    /** The player as the old code read it, each read logged; the same answers for the ports. */
    static final class Player implements MoveState.Keys, JumpingSway.Player {
        final List<String> log;
        boolean present = true, noInput, slow, sprinting, onGround;
        float move;
        double yOld, y;

        Player(List<String> log) {
            this.log = log;
        }

        // the old code's reads: player.input == null, isMovingSlowly(), ...
        @Override
        public boolean noInput() {
            log.add("input");
            return noInput;
        }

        @Override
        public boolean movingSlowly() {
            log.add("slow");
            return slow;
        }

        @Override
        public boolean sprinting() {
            log.add("sprinting");
            return sprinting;
        }

        @Override
        public float moveLength() {
            log.add("move");
            return move;
        }

        @Override
        public boolean present() {
            log.add("player");
            return present;
        }

        @Override
        public double yOld() {
            log.add("yOld");
            return yOld;
        }

        @Override
        public double y() {
            log.add("y");
            return y;
        }

        @Override
        public boolean onGround() {
            log.add("onGround");
            return onGround;
        }
    }

    // main's MoveState.of(LocalPlayer), word for word but for the reads' names
    static MoveState oldOf(Player player) {
        if (player.noInput()) {
            return MoveState.IDLE;
        }
        if (!player.movingSlowly() && player.sprinting()) {
            return MoveState.RUN;
        } else if (!player.movingSlowly() && player.moveLength() > 0.01) {
            return MoveState.WALK;
        } else {
            return MoveState.IDLE;
        }
    }

    // main's JumpingSway without the filter (its target is JUMPING_Y_SWAY · progress), word for word but for the reads
    static final class OldSway {
        static final float JUMPING_SWAY_TIME = 0.3f;
        static final float LANDING_SWAY_TIME = 0.15f;
        float jumpingSwayProgress = 0;
        boolean lastOnGround = false;
        long jumpingTimeStamp = -1;
        LongSupplier nowMillis;

        void apply(float partialTicks, Player mc) {
            if (jumpingTimeStamp == -1) {
                jumpingTimeStamp = nowMillis.getAsLong();
            }
            Player player = mc.present() ? mc : null;
            if (player != null) {
                double posY = lerp(partialTicks, mc.yOld(), mc.y());
                float velocityY = (float) (posY - mc.yOld()) / partialTicks;
                if (player.onGround()) {
                    if (!lastOnGround) {
                        jumpingSwayProgress = velocityY / -0.1f;
                        if (jumpingSwayProgress > 1) {
                            jumpingSwayProgress = 1;
                        }
                        lastOnGround = true;
                    } else {
                        jumpingSwayProgress -= (nowMillis.getAsLong() - jumpingTimeStamp) / (LANDING_SWAY_TIME * 1000);
                        if (jumpingSwayProgress < 0) {
                            jumpingSwayProgress = 0;
                        }
                    }
                } else {
                    if (lastOnGround) {
                        jumpingSwayProgress = velocityY / 0.42f;
                        if (jumpingSwayProgress > 1) {
                            jumpingSwayProgress = 1;
                        }
                        lastOnGround = false;
                    } else {
                        jumpingSwayProgress -= (nowMillis.getAsLong() - jumpingTimeStamp) / (JUMPING_SWAY_TIME * 1000);
                        if (jumpingSwayProgress < 0) {
                            jumpingSwayProgress = 0;
                        }
                    }
                }
            }
            jumpingTimeStamp = nowMillis.getAsLong();
        }

        // Mth.lerp(double, double, double) of 26.2
        static double lerp(double delta, double start, double end) {
            return start + delta * (end - start);
        }
    }

    private final LongSupplier millis = JumpingSway.millis;

    @AfterEach
    void restore() {
        JumpingSway.millis = millis;
        JumpingSway.jumpingSwayProgress = 0;
        JumpingSway.lastOnGround = false;
        JumpingSway.jumpingTimeStamp = -1;
    }

    @Test
    void sameMoveState() {
        SplittableRandom r = new SplittableRandom(3L);
        int[] by = new int[3];
        for (int i = 0; i < 20_000; i++) {
            List<String> a = new ArrayList<>(), b = new ArrayList<>();
            Player pa = new Player(a), pb = new Player(b);
            boolean noInput = r.nextInt(10) == 0, slow = r.nextInt(4) == 0, sprinting = r.nextBoolean();
            float move = switch (r.nextInt(4)) {
                case 0 -> 0F;
                case 1 -> 0.01F;
                case 2 -> Math.nextUp(0.01F);
                default -> (float) r.nextDouble(0, 1.5);
            };
            for (Player p : new Player[] {pa, pb}) {
                p.noInput = noInput;
                p.slow = slow;
                p.sprinting = sprinting;
                p.move = move;
            }
            MoveState old = oldOf(pa), now = MoveState.of(pb);
            assertEquals(old, now, "state " + i);
            assertEquals(a, b, "reads " + i);
            by[now.ordinal()]++;
        }
        assertTrue(by[0] > 3000 && by[1] > 3000 && by[2] > 3000, java.util.Arrays.toString(by));
    }

    @Test
    void sameJumpingSway() {
        SplittableRandom r = new SplittableRandom(11L);
        int jumps = 0, landings = 0;
        for (int run = 0; run < 200; run++) {
            long[] clock = {r.nextLong(1L << 30)};
            List<Long> oldTimes = new ArrayList<>(), newTimes = new ArrayList<>();
            OldSway old = new OldSway();
            old.nowMillis = () -> {
                oldTimes.add(clock[0]);
                return clock[0];
            };
            JumpingSway.jumpingSwayProgress = 0;
            JumpingSway.lastOnGround = false;
            JumpingSway.jumpingTimeStamp = -1;
            JumpingSway.millis = () -> {
                newTimes.add(clock[0]);
                return clock[0];
            };
            double y = r.nextDouble(-60, 300);
            boolean ground = r.nextBoolean(), present = true;
            for (int f = 0; f < 600; f++) {
                if (r.nextInt(200) == 0) present = !present;
                double yOld = y;
                if (r.nextInt(25) == 0) ground = !ground;
                y += ground ? 0 : r.nextDouble(-0.8, 0.5);
                if (r.nextInt(50) == 0) y += r.nextDouble(-5, 5);
                float partial = r.nextInt(10) == 0 ? 1e-3F : (float) r.nextDouble(1e-3, 1);
                List<String> a = new ArrayList<>(), b = new ArrayList<>();
                Player pa = new Player(a), pb = new Player(b);
                for (Player p : new Player[] {pa, pb}) {
                    p.present = present;
                    p.onGround = ground;
                    p.yOld = yOld;
                    p.y = y;
                }
                boolean wasGround = old.lastOnGround;
                old.apply(partial, pa);
                float ySway = JumpingSway.applyJumpingSway(partial, pb);
                String where = "run " + run + " frame " + f;
                assertEquals(a, b, where + " reads");
                assertEquals(oldTimes, newTimes, where + " times");
                assertEquals(Float.floatToRawIntBits(old.jumpingSwayProgress), Float.floatToRawIntBits(JumpingSway.jumpingSwayProgress),
                        where + " progress");
                assertEquals(old.lastOnGround, JumpingSway.lastOnGround, where + " lastOnGround");
                assertEquals(old.jumpingTimeStamp, JumpingSway.jumpingTimeStamp, where + " stamp");
                assertTrue(Float.isFinite(ySway) || Float.isNaN(ySway));
                if (present && wasGround && !ground) jumps++;
                if (present && !wasGround && ground) landings++;
                clock[0] += r.nextInt(8) == 0 ? 0 : r.nextInt(1, 60);
            }
        }
        assertTrue(jumps > 1000 && landings > 1000, jumps + " jumps, " + landings + " landings");
    }
}
