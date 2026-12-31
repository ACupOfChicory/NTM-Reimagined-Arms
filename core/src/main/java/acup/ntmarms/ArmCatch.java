package acup.ntmarms;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * An arm the change of the gun's animation finds away from where the new one has it (a shot in the middle of a reload): it
 * goes there over {@link #MS} from where it was drawn last, not at once. The hand's place is kept on the gun, so it stays
 * with a gun that kicks; the turn is kept as seen, so the shoulder's end does not swing into view with a gun put straight
 * at once. Thickness and length go from one to the other together: the arm is not drawn out. One for each hand.
 *
 * <p>An animation begins on a tick and is first drawn up to a tick later, with its hand already on its way. That way is no
 * jump: whether there is one is told by where the animation's first moment has the arm ({@link Start}), and the arm goes
 * to its place over the animation's own first {@link #MS}, however late the first frame came.
 */
final class ArmCatch {
    static final float MS = 200F;
    /** Less than this is no jump to the eye: the hands of a gun being fired are not touched. */
    static final float FAR = 0.12F, TURN = 25F, SIZE = 0.06F;
    /** An arm not drawn for this long starts anew where it is. */
    static final long AWAY = 100L;

    /** The gun and the arm (camera space) at an animation's first moment. */
    record Start(Matrix4f body, Matrix4f arm) {
    }

    private @Nullable Object gun;
    private String playing = "";
    private @Nullable Matrix4f body, last;
    private int lastCrop;
    private long lastAt;
    private final Vector3f fromHand = new Vector3f(), fromScale = new Vector3f();
    private final Quaternionf fromTurn = new Quaternionf();
    private int fromCrop;
    private long since;
    private boolean on;
    int crop;

    /** The hand is not drawn: it comes back where the animation has it. */
    void lost() {
        last = null;
        on = false;
    }

    /** This frame is the first of another animation for an arm drawn just now: {@link #draw} asks for its Start. */
    boolean changes(@Nullable Object gun, String playing, long now) {
        return last != null && gun == this.gun && now >= lastAt && now - lastAt <= AWAY && !playing.equals(this.playing);
    }

    /** An animation first drawn this late was not late, it was found in the middle: its start tells nothing. */
    static boolean late(long now, long began) {
        return now >= began && now - began <= AWAY;
    }

    /**
     * The arm to draw (camera space) and its {@link #crop}. gun: the item held; playing: the animation, another text for
     * each start; now: its clock; began: when it started; body: the gun in camera space; arm: where the animation has the
     * arm; start: the same at its first moment, null = not known, this frame is taken for it; grips: it must be at its
     * place now (the hand on the trigger, as the gun fires).
     */
    Matrix4f draw(@Nullable Object gun, String playing, long now, long began, Matrix4f body, Matrix4f arm, @Nullable Start start, int shown,
            boolean right, boolean slim, boolean grips) {
        crop = shown;
        if (gun != this.gun || now < lastAt || now - lastAt > AWAY) lost();
        Vector3f pivot = new Vector3f((right ? -1F : 1F) * (slim ? 5.5F : 6F) / 16F, 12F / 16F, 0F);
        Vector3f hand = arm.transformPosition(pivot, new Vector3f());
        Quaternionf turn = ArmMath.rotation(arm);
        if (last != null && !playing.equals(this.playing)) {
            boolean late = late(now, began);
            Start first = late && start != null ? start : new Start(body, arm);
            Vector3f firstHand = first.arm.transformPosition(pivot, new Vector3f());
            Quaternionf firstTurn = ArmMath.rotation(first.arm);
            Vector3f was = last.transformPosition(pivot, new Vector3f());
            Vector3f onGun = new Matrix4f(this.body).invert().transformPosition(was, new Vector3f());
            Vector3f with = first.body.transformPosition(onGun, new Vector3f());
            Quaternionf wasTurn = ArmMath.rotation(last);
            // a gun that jumps itself takes its hands along: only what the hand does both on the gun and to the eye counts
            float far = Math.min(with.distance(firstHand), was.distance(firstHand));
            on = !grips && (far > FAR || Math.min(degrees(wasTurn, firstTurn), degreesOn(this.body, wasTurn, first.body, firstTurn)) > TURN
                    || Math.abs(last.getScale(new Vector3f()).x / first.arm.getScale(new Vector3f()).x - 1F) > SIZE);
            if (on) {
                fromHand.set(onGun);
                fromTurn.set(wasTurn);
                last.getScale(fromScale);
                fromCrop = lastCrop;
                since = late ? began : now;
            }
        }
        Matrix4f out = arm;
        float u = (now - since) / MS;
        if (on && u < 1F) {
            float w = u * u * (3F - 2F * u);
            Vector3f at = body.transformPosition(fromHand, new Vector3f()).lerp(hand, w);
            Vector3f scale = new Vector3f(fromScale).lerp(arm.getScale(new Vector3f()), w);
            crop = Math.clamp(Math.round(fromCrop + (shown - fromCrop) * w), 1, 12);
            out = new Matrix4f().translate(at).rotate(new Quaternionf(fromTurn).slerp(turn, w)).scale(scale).translate(pivot.negate());
        } else {
            on = false;
        }
        this.gun = gun;
        this.playing = playing;
        this.body = new Matrix4f(body);
        last = new Matrix4f(out);
        lastCrop = crop;
        lastAt = now;
        return out;
    }

    private static float degrees(Quaternionf a, Quaternionf b) {
        return (float) Math.toDegrees(2.0 * Math.acos(Math.min(1.0, Math.abs(a.dot(b)))));
    }

    // the same between the turns each has on its gun
    private static float degreesOn(Matrix4f bodyA, Quaternionf a, Matrix4f bodyB, Quaternionf b) {
        return degrees(ArmMath.rotation(bodyA).conjugate().mul(a), ArmMath.rotation(bodyB).conjugate().mul(b));
    }
}
