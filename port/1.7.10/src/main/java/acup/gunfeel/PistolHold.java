package acup.gunfeel;

import java.util.function.Function;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.hbm.render.anim.HbmAnimations;

import acup.gunfeel.host.Hook;
import acup.gunfeel.host.HookPoint;
import acup.gunfeel.render.HandGl;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * A pistol or a revolver held and aimed as the reference measurements show it (pistolHold, aimHold; 26.2: PistolHold
 * has the numbers). The places are core's (PistolPlace, PistolPlaces); here the guns' measures and GL's modelview. The
 * hands' modelview starts at the eye here, so the camera's view the places are asked through is none.
 */
public final class PistolHold {
    private static final Function<Object, Matrix4f> GL = p -> HandGl.pose();
    private static final Object NOW = new Object();
    private static final PistolPlaces<Item> PLACES = new PistolPlaces<>(new PistolPlaces.Guns<Item>() {
        @Override
        public boolean animating() {
            return HbmAnimations.getRelevantAnim(0) != null;
        }

        @Override
        public boolean ends(Item item, Vector3f back, Vector3f front) {
            return Arms.F.gunEndsAimed(item, back, front);
        }

        @Override
        public boolean middle(Item item, Vector3f out) {
            return Arms.F.gunMiddleAimed(item, out);
        }

        @Override
        public Vector3f[] corners(Item item) {
            return Arms.F.gunExtremesAimed(item);
        }

        @Override
        public Matrix4f moved(Item item) {
            return WalkSprint.moved(item);
        }
    });

    static {
        PLACES.view(new Matrix4f());
    }

    private PistolHold() {
    }

    /** The hold is on for the gun drawn (Config selected for it): a pistol or a revolver by its kickPreset. */
    public static boolean on() {
        return PistolPlace.on();
    }

    /** The aimed place by the measurements is on for the gun drawn (aimHold). */
    public static boolean aimOn() {
        return PistolPlace.aimOn();
    }

    /** The gun is aimed through a scope: NTM's own hold is kept for it. */
    public static boolean scoped(ItemStack stack) {
        return GunScope.scoped(stack);
    }

    public static float curve(float p) {
        return PistolPlace.curve(p);
    }

    /** The hip place in the frame of standardAimingTransform, from NTM's aimed place; false: not measured yet. */
    @Hook(HookPoint.PISTOL_PLACE)
    public static boolean hip(Item item, double aX, double aY, double aZ, Vector3f out) {
        return PLACES.hip(NOW, item, aX, aY, aZ, out, GL);
    }

    /** The aimed place in that frame, from NTM's; false: not measured yet. */
    @Hook(HookPoint.PISTOL_PLACE)
    public static boolean aim(Item item, double aX, double aY, double aZ, Vector3f out) {
        return PLACES.aim(NOW, item, aX, aY, aZ, out, GL);
    }

    public static Vector3f blend(float w, double aX, double aY, double aZ, Vector3f measured) {
        return PistolPlace.blend(w, aX, aY, aZ, measured);
    }

    /** NTM is about to call setupFirstPerson for the gun drawn. */
    public static void setup() {
        PLACES.setup();
    }

    /** This standardAimingTransform is the first since setupFirstPerson began: the one placing the gun. */
    public static boolean placing() {
        return PLACES.placing();
    }

    /** The frame the gun is drawn in from the placing call on (its hip shift and tilt done). */
    public static void framed(Item item) {
        PLACES.framed(HandGl.pose(), item);
    }

    /** After NTM drew the gun: its ends and middle measured, while no animation moves it. */
    public static void placed(Item item) {
        PLACES.placed(item);
    }
}
