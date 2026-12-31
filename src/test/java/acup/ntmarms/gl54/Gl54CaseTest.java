package acup.ntmarms.gl54;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

// The spent case leaves by the ejection port of the gun as it is held: in the hands at the hip and aimed, and in the hand of a
// player seen from the side.
class Gl54CaseTest {
    private static final Gl54Casing CASE = Gl54Casing.get();

    // as ItemRenderGl54 puts the model into the hands
    private static Matrix4f hands(double x, double y, double z) {
        return new Matrix4f().translate(0F, 0F, 0.875F).translate((float) x, (float) y, (float) z).scale(0.5F);
    }

    private static void near(double x, double y, double z, Vector3f at) {
        assertEquals(x, at.x, 1e-5);
        assertEquals(y, at.y, 1e-5);
        assertEquals(z, at.z, 1e-5);
    }

    @Test
    void fromTheHipAndAimedTheCaseLeavesByThePort() {
        // the hip place with the settings' share and the gun's own depth (hipZ), any of them; the aimed one
        for (double depth : new double[] {0.75, 1.0, 1.34, 2.0}) {
            double x = -1.5 * 0.8 * 0.6, y = -2.2 * 0.8, z = 1.25 * 0.8 * depth;
            near(x + CASE.portX() * 0.5, y + CASE.portY() * 0.5, 0.875 + z + CASE.portZ() * 0.5, CASE.port(hands(x, y, z)));
        }
        near(CASE.portX() * 0.5, -1.05 + CASE.portY() * 0.5, 0.875 + 0.3373 + CASE.portZ() * 0.5, CASE.port(hands(0, -1.05, 0.3373)));
    }

    @Test
    void movingTheGunMovesTheCaseAsMuch() {
        for (double[] place : new double[][] {{-0.72, -1.76, 1.34}, {0, -1.05, 0.3373}}) {
            Vector3f was = CASE.port(hands(place[0], place[1], place[2])), now = CASE.port(hands(place[0], place[1], place[2] + 0.59));
            near(0, 0, 0.59, now.sub(was));
        }
    }

    private static final Vector3f MUZZLE = new Vector3f(0F, 1.3687F, 4.1552F);

    private static Vector3f forward(Matrix4f gun) {
        return gun.transformDirection(new Vector3f(0F, 0F, 1F)).normalize();
    }

    private static Gl54Held.Stance stance(boolean left, boolean crouching, float swim, float pitch) {
        return new Gl54Held.Stance(0F, 0F, pitch, left, false, crouching, swim, -90F, swim > 0F, 0F, 0F, 1F);
    }

    @Test
    void inTheHandSeenFromTheSideTheGunPointsWhereThePlayerLooks() {
        for (int yaw = -180; yaw < 180; yaw += 45)
            for (int pitch = -60; pitch <= 60; pitch += 30) {
                Vector3f f = forward(Gl54Held.gun(Gl54Held.Stance.standing(yaw, pitch)));
                double y = Math.toRadians(yaw), p = Math.toRadians(pitch);
                double cos = f.x * -Math.sin(y) * Math.cos(p) + f.y * -Math.sin(p) + f.z * Math.cos(y) * Math.cos(p);
                assertTrue(cos > Math.cos(Math.toRadians(12)), yaw + " " + pitch + ": " + f);
            }
    }

    @Test
    void inTheHandThePortIsByTheShoulderOnTheHandsSide() {
        // yaw 0: the right hand is at -x, ahead is +z
        Matrix4f gun = Gl54Held.gun(Gl54Held.Stance.standing(0F, 0F));
        Vector3f port = CASE.port(gun), muzzle = gun.transformPosition(new Vector3f(MUZZLE));
        assertTrue(port.x < -0.1F && port.x > -0.8F, "" + port);
        assertTrue(port.y > 1.0F && port.y < 1.8F, "" + port);
        assertTrue(port.z > 0F && port.z < 1.2F, "" + port);
        assertTrue(muzzle.z > port.z + 0.5F, muzzle + " " + port);
        // the gun is upright: up in the model is up in the world
        assertTrue(gun.transformDirection(new Vector3f(0F, 1F, 0F)).normalize().y > 0.95F);
        // the left hand's gun is on the other side
        assertTrue(CASE.port(Gl54Held.gun(stance(true, false, 0F, 0F))).x > 0F);
    }

    @Test
    void crouchingAndLyingThePortGoesDownWithTheGun() {
        float standing = CASE.port(Gl54Held.gun(stance(false, false, 0F, 0F))).y;
        float crouching = CASE.port(Gl54Held.gun(stance(false, true, 0F, 0F))).y;
        Vector3f lying = CASE.port(Gl54Held.gun(stance(false, false, 1F, 0F)));
        assertTrue(crouching < standing - 0.1F, crouching + " " + standing);
        assertTrue(lying.y < 0.8F && lying.y > -0.3F, "" + lying);
        assertTrue(lying.z > 0.5F, "the arms are ahead of a lying player: " + lying);
    }

    @Test
    void aBiggerPlayerHoldsItFartherFromTheFeet() {
        Vector3f one = CASE.port(Gl54Held.gun(Gl54Held.Stance.standing(30F, 10F)));
        Vector3f two = CASE.port(Gl54Held.gun(new Gl54Held.Stance(30F, 0F, 10F, false, false, false, 0F, -90F, false, 0F, 0F, 2F)));
        assertEquals(0F, one.mul(2F).sub(two).length(), 1e-4F);
    }
}
