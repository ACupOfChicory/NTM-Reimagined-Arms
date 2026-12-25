package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/** How far from its start a player's bullet may hit (ClientHitRules.reach): the same on either NTM, its speed taken once. */
class ClientHitReachTest {
    private static final Vec3d AIM = new Vec3d(0.6, 0.48, -0.64);
    // 10 blocks a tick, times the mod's 1.6, for 30 ticks
    private static final double SPEED = 16;
    private static final int LIFE = 30;

    /** as 26.2's ClientHits.announced has it, of the motion NTM gave the bullet */
    private static double reach(BulletMotion ntm) {
        return ClientHitRules.reach(ntm.perTick(ntm.motion(AIM, SPEED), SPEED).length(), LIFE);
    }

    @Test
    void theSameOnBothNtms() {
        assertEquals(SPEED * LIFE * 2 + 16, reach(BulletMotion.HEADING), 1e-9);
        assertEquals(reach(BulletMotion.HEADING), reach(BulletMotion.SPEED), 1e-9);
        assertEquals(ClientHitRules.reach(AIM.length(), SPEED, LIFE), reach(BulletMotion.HEADING), 1e-9);
    }

    // the length of the motion times the speed, right for a heading, is the speed squared where the motion is the speed
    @Test
    void aHitFarPastTheBulletsWayIsRefused() {
        double was = ClientHitRules.reach(BulletMotion.SPEED.motion(AIM, SPEED).length(), SPEED, LIFE);
        Vec3d far = AIM.scale(SPEED * LIFE * 3);
        assertTrue(far.length() < was, "the old reckoning would let it through");
        for (BulletMotion ntm : BulletMotion.values()) {
            assertFalse(taken(far, reach(ntm)), ntm + ": three times its way");
            assertTrue(taken(AIM.scale(SPEED * LIFE), reach(ntm)), ntm + ": the end of its way");
        }
        assertTrue(taken(far, was));
    }

    private static boolean taken(Vec3d at, double reach) {
        var level = new HitFakes.Level();
        var shooter = new HitFakes.Player(1, level);
        var target = new HitFakes.Ent(2, level) {
            @Override boolean within(double x, double y, double z) { return true; }
        };
        var bullet = new HitFakes.Bullet(3, level);
        for (var e : new HitFakes.Ent[] {shooter, target}) level.entities.put(e.getId(), e);
        level.entities.put(3, bullet);
        bullet.expires = LIFE;
        bullet.state.shooter = shooter;
        bullet.state.start = Vec3d.ZERO;
        bullet.state.reach = reach;
        var why = new java.util.HashMap<>(ClientHitsBase.WHY);
        // its reach alone, not where the server had the target
        acup.gunfeel.guard.GuardSettings.fix(new acup.gunfeel.guard.GuardSettings(acup.gunfeel.guard.GuardSettings.Mode.OFF, 0, 0, 0, 0));
        try {
            return ClientHitsBase.check(new ClientHitsSameTest().game, shooter, bullet, bullet.state, new HitReport.Claim(2, 5F, at, ClientHitRules.BODY));
        } finally {
            acup.gunfeel.guard.GuardSettings.fix(null);
            ClientHitsBase.WHY.clear();
            ClientHitsBase.WHY.putAll(why);
        }
    }
}
