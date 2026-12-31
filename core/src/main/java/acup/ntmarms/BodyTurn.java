package acup.ntmarms;

/**
 * Which way a player's body is turned, by their places a tick apart. The game reckons it on the clients that see them
 * (LivingEntity.tick, tickHeadTurn); on the server a player stands still within their own tick, their packets move them
 * between, so the server's own turn follows only the head.
 */
public final class BodyTurn {
    /** a longer way in a tick is a teleport, no step */
    static final double TELEPORT = 8;

    /**
     * How the game turns it.
     *
     * @param ahead  one who walks backwards keeps their front ahead; else the body turns to the way
     * @param head   how far the head turns from the body, degrees
     * @param slack  the body lags behind a head turned more than 50 degrees by a fifth of that less
     */
    public record Rules(boolean ahead, float head, boolean slack) {
        public static final Rules NOW = new Rules(true, 50, false), OLD = new Rules(false, 75, true);
    }

    private final Rules rules;
    private double x, z;
    private boolean known;
    private float yaw;

    public BodyTurn(Rules rules) {
        this.rules = rules;
    }

    /**
     * @param mount  the turn of the living one they ride, NaN: none
     * @param swings their arm swings: the body turns to the look then, not to the way
     */
    public void tick(double x, double z, float look, float mount, boolean swings) {
        double dx = known ? x - this.x : 0, dz = known ? z - this.z : 0, far = dx * dx + dz * dz;
        if (!known) yaw = look;
        known = true;
        this.x = x;
        this.z = z;
        if (!Float.isNaN(mount)) {
            float f = Math.clamp(ModelTurns.wrapDegrees(look - mount), -85, 85);
            yaw = look - f + (f * f > 2500 ? f * 0.2F : 0);
            return;
        }
        float to = yaw;
        if (far > 0.0025000002F && far <= TELEPORT * TELEPORT) {
            float way = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90, off = Math.abs(ModelTurns.wrapDegrees(look) - way);
            to = rules.ahead && 95 < off && off < 265 ? way - 180 : way;
        }
        if (swings) to = look;
        yaw += ModelTurns.wrapDegrees(to - yaw) * 0.3F;
        float head = ModelTurns.wrapDegrees(look - yaw);
        if (Math.abs(head) > rules.head) {
            yaw += head - Math.signum(head) * rules.head;
            head = Math.signum(head) * rules.head;
        }
        if (rules.slack && Math.abs(head) > 50) yaw += head * 0.2F;
    }

    public float yaw() {
        return yaw;
    }
}
