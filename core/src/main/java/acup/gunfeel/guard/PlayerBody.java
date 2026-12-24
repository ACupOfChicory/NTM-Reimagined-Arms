package acup.gunfeel.guard;

import java.util.ArrayList;
import java.util.List;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import acup.gunfeel.HeadProfiles;
import acup.gunfeel.ModelBox;

/**
 * A player's body as the server itself knows it: the parts are those kept of the human model (HeadProfiles), the
 * joints turn as the game turns them (HumanoidModel, the player's renderer). For a player no other client has drawn:
 * their own client is not asked, and the plain box is larger than the body. Neither skin nor armour changes it.
 */
public final class PlayerBody {
    public enum Stance {
        STAND, CROUCH,
        /** swimming or crawling */
        LIE,
        GLIDE, SPIN, SLEEP
    }

    public enum Arm {
        EMPTY, ITEM,
        /** a gun, held as a drawn bow */
        GUN
    }

    /**
     * @param bodyYaw  the body's turn, {@code headYaw} the head's from it, {@code pitch} the look up and down, degrees
     * @param walk     how far along the legs' swing is, {@code speed} how wide it is, 0..1 ({@link Walk})
     * @param lying    how far it has lain down, 0..1 (the game's swimAmount)
     * @param water    it swims: the body goes along the look
     * @param glide    how far it has turned face down on its elytra, 0..1
     * @param bed      the turn it lies in its bed at, degrees, {@code bedX}, {@code bedZ} how far from its place the feet are
     * @param right    what the right arm holds
     */
    public record Look(Stance stance, float bodyYaw, float headYaw, float pitch, float walk, float speed, float lying, boolean water, float glide,
            float bed, float bedX, float bedZ, boolean rides, Arm right, Arm left, float scale) {
    }

    private static final float PI = (float) Math.PI, RAD = PI / 180;
    /** the renderer's: a player is drawn a little smaller, the model's feet are this far under its origin */
    private static final float SMALLER = 0.9375F, FEET = 1.501F;

    private PlayerBody() {
    }

    // a part's joint, model px, and its turn
    private static final class Joint {
        final float restX, restY;
        float x, y, z, xRot, yRot, zRot;

        Joint(float x, float y) {
            restX = this.x = x;
            restY = this.y = y;
        }

        Matrix4f on(Matrix4f m) {
            return new Matrix4f(m).translate(x / 16, y / 16, z / 16).rotateZYX(zRot, yRot, xRot);
        }
    }

    /** the boxes from its place, along the world's axes, as ModelHits keeps them */
    public static List<ModelBox> boxes(Look l) {
        Joint head = new Joint(0, 0), body = new Joint(0, 0), rightArm = new Joint(-5, 2), leftArm = new Joint(5, 2),
                rightLeg = new Joint(-1.9F, 12), leftLeg = new Joint(1.9F, 12);
        pose(l, head, body, rightArm, leftArm, rightLeg, leftLeg);
        Matrix4f root = root(l);
        List<ModelBox> out = new ArrayList<>();
        for (var part : HeadProfiles.get("minecraft:player").parts()) {
            String name = part.name();
            Joint j = name.startsWith("root/head") ? head : name.startsWith("root/body") ? body : name.startsWith("root/right_arm") ? rightArm
                    : name.startsWith("root/left_arm") ? leftArm : name.startsWith("root/right_leg") ? rightLeg : leftLeg;
            float w = (float) part.size()[0] / SMALLER, h = (float) part.size()[1] / SMALLER, d = (float) part.size()[2] / SMALLER;
            // kept as it stands facing +z, y up; the model's y is down and its face at -z
            float x = (float) part.center().x() / SMALLER - j.restX / 16, y = FEET - (float) part.center().y() / SMALLER - j.restY / 16,
                    z = (float) -part.center().z() / SMALLER;
            Matrix4f m = j.on(root);
            Vector3f at = m.transformPosition(new Vector3f(x - w / 2, y - h / 2, z - d / 2));
            Vector3f u = m.transformDirection(new Vector3f(w, 0, 0)), v = m.transformDirection(new Vector3f(0, h, 0)), n = m.transformDirection(new Vector3f(0, 0, d));
            out.add(new ModelBox(name, at.x, at.y, at.z, u.x, u.y, u.z, v.x, v.y, v.z, n.x, n.y, n.z));
        }
        return List.copyOf(out);
    }

    // the renderer's: LivingEntityRenderer.render, the player's setupRotations
    private static Matrix4f root(Look l) {
        Matrix4f m = new Matrix4f();
        if (l.stance == Stance.CROUCH) m.translate(0, -0.125F * l.scale, 0);
        if (l.stance == Stance.SLEEP) m.translate(l.bedX, 0, l.bedZ);
        m.scale(l.scale);
        if (l.stance == Stance.SLEEP) m.rotateY(l.bed * RAD).rotateZ(PI / 2).rotateY(1.5F * PI);
        else m.rotateY((180 - l.bodyYaw) * RAD);
        if (l.stance == Stance.GLIDE) m.rotateX(l.glide * (-90 - l.pitch) * RAD);
        else if (l.stance == Stance.SPIN) m.rotateX((-90 - l.pitch) * RAD);
        else if (l.stance != Stance.SLEEP && l.lying > 0) {
            m.rotateX(l.lying * (l.water ? -90 - l.pitch : -90) * RAD);
            if (l.stance == Stance.LIE) m.translate(0, -1, 0.3F);
        }
        return m.scale(-SMALLER, -SMALLER, SMALLER).translate(0, -FEET, 0);
    }

    // HumanoidModel.setupAnim
    private static void pose(Look l, Joint head, Joint body, Joint rightArm, Joint leftArm, Joint rightLeg, Joint leftLeg) {
        float look = l.pitch * RAD, lying = l.stance == Stance.GLIDE ? 0 : l.lying;
        head.yRot = l.headYaw * RAD;
        head.xRot = l.stance == Stance.GLIDE ? -PI / 4 : l.stance == Stance.LIE ? lerp(lying, look, -PI / 4) : look;
        float speed = l.rides ? 0 : l.speed, swing = (float) Math.cos(l.walk * 0.6662F);
        rightArm.xRot = -swing * speed;
        leftArm.xRot = swing * speed;
        rightLeg.xRot = swing * 1.4F * speed;
        leftLeg.xRot = -swing * 1.4F * speed;
        if (l.rides) {
            rightArm.xRot -= PI / 5;
            leftArm.xRot -= PI / 5;
            rightLeg.xRot = leftLeg.xRot = -1.4137167F;
            rightLeg.yRot = PI / 10;
            leftLeg.yRot = -PI / 10;
            rightLeg.zRot = 0.07853982F;
            leftLeg.zRot = -0.07853982F;
        }
        if (l.right == Arm.ITEM) rightArm.xRot = rightArm.xRot * 0.5F - PI / 10;
        if (l.left == Arm.ITEM) leftArm.xRot = leftArm.xRot * 0.5F - PI / 10;
        if (l.right == Arm.GUN || l.left == Arm.GUN) {
            rightArm.yRot = -0.1F + head.yRot - (l.right == Arm.GUN ? 0 : 0.4F);
            leftArm.yRot = 0.1F + head.yRot + (l.right == Arm.GUN ? 0.4F : 0);
            rightArm.xRot = leftArm.xRot = -PI / 2 + head.xRot;
        }
        if (l.stance == Stance.CROUCH) {
            body.xRot = 0.5F;
            rightArm.xRot += 0.4F;
            leftArm.xRot += 0.4F;
            rightLeg.z = leftLeg.z = 4;
            rightLeg.y = leftLeg.y = 12.2F;
            head.y = 4.2F;
            body.y = 3.2F;
            rightArm.y = leftArm.y = 5.2F;
        }
        if (lying <= 0) return;
        // the swimmer's stroke, crawling too: together ahead, out to the sides, back
        float t = l.walk % 26, x, z;
        if (t < 14) {
            x = 0;
            z = 1.8707964F * (t * t - 65 * t) / (14 * 14 - 65 * 14);
        } else if (t < 22) {
            x = PI / 2 * (t - 14) / 8;
            z = 1.8707964F * (1 - (t - 14) / 8);
        } else {
            x = PI / 2 * (1 - (t - 22) / 4);
            z = 0;
        }
        rightArm.xRot = lerp(lying, rightArm.xRot, x);
        leftArm.xRot = lerp(lying, leftArm.xRot, x);
        rightArm.yRot = lerp(lying, rightArm.yRot, PI);
        leftArm.yRot = lerp(lying, leftArm.yRot, PI);
        rightArm.zRot = lerp(lying, rightArm.zRot, PI - z);
        leftArm.zRot = lerp(lying, leftArm.zRot, PI + z);
        float kick = 0.3F * (float) Math.cos(l.walk / 3);
        leftLeg.xRot = lerp(lying, leftLeg.xRot, -kick);
        rightLeg.xRot = lerp(lying, rightLeg.xRot, kick);
    }

    private static float lerp(float t, float a, float b) {
        return a + t * (b - a);
    }

    /**
     * How a player's legs go and which way their body is turned, by their places a tick apart. The game reckons both
     * on the clients that see them (LivingEntity.tick, WalkAnimationState); on the server a player stands still within
     * their own tick, their packets move them between.
     */
    public static final class Walk {
        private double x, z;
        private boolean known;
        private float yaw, speed, walk;

        /** @param mount the turn of the living one they ride, NaN: none */
        public void tick(double x, double z, float look, float mount) {
            double dx = known ? x - this.x : 0, dz = known ? z - this.z : 0, far = Math.sqrt(dx * dx + dz * dz);
            // a teleport is no step
            if (far > Places.TELEPORT) dx = dz = far = 0;
            if (!known) yaw = look;
            known = true;
            this.x = x;
            this.z = z;
            speed += (Math.min((float) far * 4, 1) - speed) * 0.4F;
            walk += speed;
            if (!Float.isNaN(mount)) {
                float f = Math.clamp(wrap(look - mount), -85, 85);
                yaw = look - f + (f * f > 2500 ? f * 0.2F : 0);
                return;
            }
            float to = yaw;
            if (far * far > 0.0025000002F) {
                float way = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90, off = Math.abs(wrap(look) - way);
                to = 95 < off && off < 265 ? way - 180 : way;
            }
            yaw += wrap(to - yaw) * 0.3F;
            float head = wrap(look - yaw);
            if (Math.abs(head) > 50) yaw += head - Math.signum(head) * 50;
        }

        public float yaw() {
            return yaw;
        }

        public float speed() {
            return speed;
        }

        public float walk() {
            return walk;
        }
    }

    static float wrap(float degrees) {
        float f = degrees % 360;
        return f >= 180 ? f - 360 : f < -180 ? f + 360 : f;
    }
}
