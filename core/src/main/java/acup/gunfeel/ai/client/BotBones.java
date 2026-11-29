package acup.gunfeel.ai.client;

import org.jspecify.annotations.Nullable;

/** A model bone's current pivot and turn, and the default pose captured when its parts are made. */
public final class BotBones {
    public float x, y, z, xRot, yRot, zRot;
    public final float x0, y0, z0, xRot0, yRot0, zRot0, xScale0, yScale0, zScale0;

    public BotBones() {
        this(0F, 0F, 0F, 0F, 0F, 0F, 1F, 1F, 1F);
    }

    public BotBones(float x, float y, float z, float xRot, float yRot, float zRot,
            float xScale, float yScale, float zScale) {
        this.x = x0 = x;
        this.y = y0 = y;
        this.z = z0 = z;
        this.xRot = xRot0 = xRot;
        this.yRot = yRot0 = yRot;
        this.zRot = zRot0 = zRot;
        xScale0 = xScale;
        yScale0 = yScale;
        zScale0 = zScale;
    }

    public void setRotation(float x, float y, float z) {
        xRot = x;
        yRot = y;
        zRot = z;
    }

    public void setPos(float x, float y, float z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public record Parts(BotBones head, BotBones body, BotBones rightArm, BotBones leftArm, BotBones rightLeg,
            BotBones leftLeg, @Nullable BotBones rightForearm,
            @Nullable BotBones leftForearm, @Nullable BotBones rightShin,
            @Nullable BotBones leftShin) {
        public @Nullable BotBones get(String bone) {
            return switch (bone) {
                case "head" -> head;
                case "body" -> body;
                case "right_arm" -> rightArm;
                case "left_arm" -> leftArm;
                case "right_leg" -> rightLeg;
                case "left_leg" -> leftLeg;
                case "right_forearm" -> rightForearm;
                case "left_forearm" -> leftForearm;
                case "right_shin" -> rightShin;
                case "left_shin" -> leftShin;
                default -> null;
            };
        }
    }
}
