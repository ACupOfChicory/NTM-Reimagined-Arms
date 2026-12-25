package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import acup.gunfeel.ModelHitsSameTest.Fresh;
import acup.gunfeel.ModelHitsSameTest.Key;
import acup.gunfeel.ModelHitsSameTest.Level;
import acup.gunfeel.ModelHitsSameTest.ServerPlayer;
import acup.gunfeel.ModelHitsSameTest.Vec3;
import acup.gunfeel.guard.GuardSettings;

/** A player's pose stays on the server as another client drew it, whichever way the player goes. */
class BodyTurnTest {
    final ModelHitsSameTest old = new ModelHitsSameTest();

    @BeforeEach
    void noGuard() {
        GuardPoseTest.mode(GuardSettings.Mode.OFF);
    }

    final Level level = new Level(1);
    final ServerPlayer observer = level.add(new ServerPlayer(), 900), runner = level.add(new ServerPlayer(), 17);
    BodyTurn.Rules rules = BodyTurn.Rules.NOW;
    boolean swings;
    final Fresh game = new Fresh() {
        @Override
        protected BodyTurn.Rules turnRules() {
            return rules;
        }
    };

    @AfterEach
    void done() {
        old.putStateBack();
    }

    /** the runner looks along +z and goes this way for a second; the body of the server's own player follows only the head */
    void run(double dx, double dz) {
        runner.type = observer.type = new Key("minecraft", "player");
        for (int i = 0; i < 20; i++) {
            runner.position = new Vec3(runner.position.x + dx, 0, runner.position.z + dz);
            level.tick++;
            game.walked(runner, Float.NaN, swings);
        }
    }

    /** how far the server turns a pose drawn at this turn of the body, degrees */
    double turned(float drawn) {
        var p = runner.position;
        game.receive(observer, runner.id, runner.uuid, p.x, p.y, p.z, drawn, List.of(new ModelBox("root/right_arm", 0.3, 0.7, -0.1, 0.2, 0, 0, 0, 0.7, 0, 0, 0, 0.2)));
        var b = game.worldBoxes(runner).getFirst();
        return Math.toDegrees(Math.atan2(b.uz(), b.ux()));
    }

    @Test
    void aStrafersPoseStaysAsDrawn() {
        run(0.2, 0);
        // the way is at -90, the head at 0: the client's body stops 50 degrees off the head
        assertEquals(0, turned(-50), 0.1);
    }

    @Test
    void aslantItStaysToo() {
        run(0.15, 0.15);
        assertEquals(0, turned(-45), 0.1);
    }

    @Test
    void backwardsTheBodyFacesAhead() {
        run(-0.1, -0.1);
        assertEquals(0, turned(-45), 0.1);
    }

    @Test
    void aSwingTurnsTheBodyToTheLook() {
        swings = true;
        run(0.2, 0);
        assertEquals(0, turned(0), 0.1);
    }

    // 1.7.10: the head goes up to 75 degrees off, over 50 a fifth is given back; backwards the body turns round
    @Test
    void theOldGameTurnsItFurther() {
        rules = BodyTurn.Rules.OLD;
        run(0.2, 0);
        // each tick 0.3 of the way to -90, then a fifth back: rests where y = 0.8 (0.7 y - 27)
        assertEquals(0, turned(-49.09F), 0.1);
    }

    @Test
    void theOldGameTurnsItRoundBackwards() {
        rules = BodyTurn.Rules.OLD;
        run(-0.1, -0.1);
        assertEquals(0, turned(60), 0.1);
    }

    @Test
    void aTeleportIsNoStep() {
        run(0, 0);
        runner.position = new Vec3(20, 0, 0);
        game.walked(runner, Float.NaN, swings);
        assertEquals(0, turned(0), 0.1);
    }

    @Test
    void aRidersBodyIsItsMounts() {
        runner.yRot = 30;
        game.walked(runner, 10, false);
        assertEquals(0, turned(10), 0.1);
    }

    @Test
    void oneNotWatchedKeepsTheGamesTurn() {
        runner.type = observer.type = new Key("minecraft", "player");
        runner.yBodyRot = 20;
        assertEquals(20, Math.abs(turned(0)), 0.1);
    }
}
