package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class ModelHitTurnTest {
    @Test void renderedLimbRemainsAtItsVisiblePositionDuringAbruptTurn() {
        // Реальный случай из modeldebug: раньше клиент терял модель на этом повороте.
        double angle = ModelTurns.turnAngle(true, 3.75F, 163.59375F, 3.75F);
        var limb = new ModelBox("arm", .6, 1, -.1, .2, 0, 0, 0, .5, 0, 0, 0, .2);
        var from = new Vec3(.7, 1.25, -2).yRot((float) angle);
        var to = new Vec3(.7, 1.25, 2).yRot((float) angle);
        assertTrue(Math.abs(angle) <= Math.PI / 3, "Нарисованная поза не должна переключаться на общую коробку");
        assertTrue(limb.clip(from.x, from.y, from.z, to.x, to.y, to.z) >= 0,
                "Луч через видимую руку должен попадать в ту же руку");
        assertEquals(0, angle);
    }

    @Test void serverCompensatesFromRenderedYawAcrossWrapBoundary() {
        assertEquals(Math.toRadians(2), ModelTurns.turnAngle(false, 1, 359, 0), 1e-9);
        assertEquals(Math.toRadians(-2), ModelTurns.turnAngle(false, 359, 1, 0), 1e-9);
        assertEquals(Math.toRadians(45), ModelTurns.turnAngle(false, 90, 45, 0), 1e-9);
    }

    @Test void retainedClientPoseFollowsRootWithoutRepeatingInterpolationCorrection() {
        assertEquals(Math.toRadians(20), ModelTurns.turnAngle(true, 23.75F, 163.59375F, 3.75F), 1e-9);
        assertEquals(Math.toRadians(2), ModelTurns.turnAngle(true, 1, 270, 359), 1e-9);
    }

    // the numbers the stand measured: a pose kept 1.5 s while the server turned the mob by 40 degrees
    @Test void keptPoseTurnsTheWayItsRendererTurnsTheMob() {
        assertEquals(ModelTurns.Turn.WORM, ModelHits.turn(com.hbm.entity.mob.botprime.EntityBOTPrimeHead.class));
        assertEquals(ModelTurns.Turn.WORM, ModelHits.turn(com.hbm.entity.mob.botprime.EntityBOTPrimeBody.class));
        assertEquals(ModelTurns.Turn.YAW_BACK, ModelHits.turn(com.hbm.entity.mob.EntityPlasticBag.class));
        assertEquals(ModelTurns.Turn.FIXED, ModelHits.turn(com.hbm.entity.mob.EntityFBIDrone.class));
        assertEquals(ModelTurns.Turn.SPIN, ModelHits.turn(com.hbm.entity.mob.EntityUFO.class));
        // the worm's head: body 90 to 130, yRot set back to 0 by its motion; drawn by yRot, it has not turned
        assertEquals(0, ModelTurns.turnAngle(ModelTurns.Turn.WORM, false, 130, 0, 100, 61.65F, 90, 0, 70), 1e-9);
        // a worm's piece that turned with yRot from 90 to 130: the model turns the other way
        assertEquals(Math.toRadians(-40), ModelTurns.turnAngle(ModelTurns.Turn.WORM, false, 90, 130, 100, 90, 90, 90, 70), 1e-6);
        assertEquals(Math.toRadians(-40), ModelTurns.turnAngle(ModelTurns.Turn.WORM, true, 90, 130, 100, 90, 90, 90, 70), 1e-6);
        // the bag in water, its yRot on its body, drawn at 239.45, now at 130: the model turned by +109.45 (the stand: +110)
        assertEquals(Math.toRadians(109.45), ModelTurns.turnAngle(ModelTurns.Turn.YAW_BACK, false, 130, 130, 100, 239.45F, 90, 90, 70), 1e-5);
        // out of water the body stays: yRot +40, body -30 (the stand): the model turned by -40
        assertEquals(Math.toRadians(-40), ModelTurns.turnAngle(ModelTurns.Turn.YAW_BACK, false, 60, 130, 100, 90, 90, 90, 70), 1e-6);
        assertEquals(Math.toRadians(-40), ModelTurns.turnAngle(ModelTurns.Turn.YAW_BACK, true, 60, 130, 100, 90, 90, 90, 70), 1e-6);
        assertEquals(0, ModelTurns.turnAngle(ModelTurns.Turn.FIXED, false, 130, 130, 100, 239.45F, 90, 90, 70), 1e-9);
        // the UFO spins 5 degrees a tick: 30 ticks later the model is 150 degrees on
        assertEquals(Math.toRadians(-150), ModelTurns.turnAngle(ModelTurns.Turn.SPIN, false, 130, 130, 100, 90, 90, 90, 70), 1e-6);
        assertEquals(0, ModelTurns.turnAngle(ModelTurns.Turn.SPIN, true, 130, 130, 142, 90, 90, 90, 70), 1e-9);
    }

    // RenderHunterChopper turns the model by yRot (YP(yRot - 90) under XP(180)); aimAt turns yRot 10 degrees a tick and
    // the body follows yRot only while the chopper moves
    @Test void keptChopperPoseTurnsByItsYRot() {
        assertEquals(ModelTurns.Turn.YAW, ModelHits.turn(com.hbm.entity.mob.EntityHunterChopper.class));
        // hanging in place: the body stays at 90, yRot 90 to 130; the model turned by +40, the body rule says 0
        assertEquals(Math.toRadians(40), ModelTurns.turnAngle(ModelTurns.Turn.YAW, false, 90, 130, 100, 90, 90, 90, 70), 1e-6);
        assertEquals(Math.toRadians(40), ModelTurns.turnAngle(ModelTurns.Turn.YAW, true, 90, 130, 100, 90, 90, 90, 70), 1e-6);
        // the pose is taken at the drawn yRot 90 (ModelHits.takenYaw), this side's yRot was 110 when it came in, now 130:
        // on the server by the drawn yRot (+40), on the client by its own yRot then (+20)
        assertEquals(Math.toRadians(40), ModelTurns.turnAngle(ModelTurns.Turn.YAW, false, 90, 130, 100, 90, 90, 110, 70), 1e-6);
        assertEquals(Math.toRadians(20), ModelTurns.turnAngle(ModelTurns.Turn.YAW, true, 90, 130, 100, 90, 90, 110, 70), 1e-6);
        // the client's body 45 off the yRot the pose was drawn at (a mob that stands; the stand: yRot +40, the client's
        // body held at 135): the body plays no part. A pose taken at that body (yaw 135) was turned by -5 and +5
        assertEquals(Math.toRadians(40), ModelTurns.turnAngle(ModelTurns.Turn.YAW, false, 135, 130, 100, 90, 135, 90, 70), 1e-6);
        assertEquals(Math.toRadians(-40), ModelTurns.turnAngle(ModelTurns.Turn.YAW_BACK, false, 60, 130, 100, 90, 135, 90, 70), 1e-6);
        assertEquals(Math.toRadians(-20), ModelTurns.turnAngle(ModelTurns.Turn.YAW_BACK, true, 60, 130, 100, 90, 135, 110, 70), 1e-6);
        // across 180: drawn at 350, now 10
        assertEquals(Math.toRadians(20), ModelTurns.turnAngle(ModelTurns.Turn.YAW, false, 0, 10, 100, 350, 0, 350, 70), 1e-6);
        assertEquals(Math.toRadians(-20), ModelTurns.turnAngle(ModelTurns.Turn.YAW_BACK, false, 0, 10, 100, 350, 0, 350, 70), 1e-6);
        // the stand: yRot +40, body -30
        assertEquals(Math.toRadians(40), ModelTurns.turnAngle(ModelTurns.Turn.YAW, false, 60, 130, 100, 90, 90, 90, 70), 1e-6);
        // flying, yRot on its body: the body rule, drawn at 239.5 on the client
        assertEquals(ModelTurns.turnAngle(false, 130, 239.5F, 90),
                ModelTurns.turnAngle(ModelTurns.Turn.YAW, false, 130, 130, 100, 239.5F, 90, 90, 70), 1e-6);
    }

    // the mobs whose body rule was right before stay on it: vanilla's, glyphids, Mask Man, the crabs, the ghost
    @Test void mobsTurnedByTheirBodyKeepTheBodyRule() {
        for(var type:java.util.List.of(net.minecraft.world.entity.LivingEntity.class,com.hbm.entity.mob.glyphid.EntityGlyphid.class,
                com.hbm.entity.mob.EntityMaskMan.class,com.hbm.entity.mob.EntityTeslaCrab.class,
                com.hbm.entity.mob.EntityTaintCrab.class,com.hbm.entity.mob.EntityGhost.class,com.hbm.entity.mob.EntityBlockSpider.class,
                com.hbm.entity.mob.EntityCyberCrab.class,com.hbm.entity.mob.EntityDummy.class,com.hbm.entity.mob.EntityPigeon.class))
            assertEquals(ModelTurns.Turn.BODY, ModelHits.turn(type), type.getSimpleName());
        assertEquals(ModelTurns.turnAngle(false, 130, 239.5F, 90),
                ModelTurns.turnAngle(ModelTurns.Turn.BODY, false, 130, 130, 100, 239.5F, 90, 90, 70), 1e-12);
        assertEquals(ModelTurns.turnAngle(true, 130, 239.5F, 90),
                ModelTurns.turnAngle(ModelTurns.Turn.BODY, true, 130, 130, 100, 239.5F, 90, 90, 70), 1e-12);
    }
}
