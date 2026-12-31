package acup.ntmarms;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import acup.ntmarms.host.Hook;
import acup.ntmarms.host.HookPoint;

/**
 * A pistol or a revolver held as the reference measurements show it (pistolHold, notes/measure.md is local): from the
 * hip the gun is a little right of the middle and below it, pointing ahead, and it comes up to the sights on a smooth
 * curve. The aimed place is NTM's own for each gun (its sights on the eye's line), moved along that line (aimHold).
 *
 * <p>The hip place is where the gun's middle (the middle of its cloud of vertices) stands from the eye, in the gun's
 * length L, the same for every pistol: guns of a different shape then stand as far in their lengths and look alike.
 * Not a shift from the aimed place: NTM's eye is nearly at the back of its pistols when aimed, at some (the heavy
 * revolver) almost on it, and a shift by the aimed depths would put them all differently. The place is aimed at the
 * measured pistols' picture from the hip, not at their place in L (theirs is 1.0..1.3 L ahead and NTM's guns are drawn
 * otherwise): to the screen's edge its middle at 0.54..0.60 of the screen's width and 0.77..0.81 of its height,
 * 0.07..0.14 wide and 0.38..0.45 high, the axis at -98..-109°. NTM's LAG, Star F, heavy and light revolvers, through
 * their models, give the middle of that with their middle 0.081 L right, 0.334 L down and 0.965 L ahead.
 *
 * <p>Aimed (aimHold), the measured pistols are small: 0.062..0.066 of the screen's width and 0.449..0.490 of its
 * height, from the middle of the screen nearly down to its edge, where NTM's own aimed place, its sights on the eye's
 * line, puts NTM's pistols up to the eye (0.27..1.0 of the width). The aimed place is moved along that line only, so
 * every point on it stays there and the sights stay on the middle of the screen: as far as the gun's picture is as
 * big as the middle of the measured two (the root of its width by its height, in the tangents of the view, so the
 * same at any field of view and window). NTM's models are not of the measured shape: the Star F lands within both
 * ranges, the heavy revolver is a little too wide and low for them (0.067 by 0.447), the light one and the LAG a
 * little too narrow (0.061 and 0.057 wide). The axis' pitch and the muzzle on the screen (7.5..10.4°, 0.528) are
 * where the models' grips and slides put their middle line under the sights, not where the gun is; only a turn
 * would change them, and a turn takes the front sight off the line.
 */
public final class PistolHold {
    private static final java.util.function.Function<PoseStack, Matrix4f> MATRIX = pose -> pose.last().pose();
    // the places themselves are core's (PistolPlace); here the guns' measures, the camera's view and NTM's calls
    private static final PistolPlaces<Item> PLACES = new PistolPlaces<>(new PistolPlaces.Guns<Item>() {
        public boolean animating() { return NtmClient.playing(); }
        public boolean ends(Item item, Vector3f back, Vector3f front) { return Arms.F.gunEndsAimed(item, back, front); }
        public boolean middle(Item item, Vector3f out) { return Arms.F.gunMiddleAimed(item, out); }
        public Vector3f[] corners(Item item) { return Arms.F.gunExtremesAimed(item); }
        public Matrix4f moved(Item item) { return WalkSprint.moved(item); }
    });

    private PistolHold() {
    }

    /**
     * The hold is on for the gun drawn (Config selected for it): a pistol or a revolver by its kickPreset. Not with
     * the left main hand yet (NTM draws the gun on the other side then, as WalkSprint.bobOff leaves it).
     */
    public static boolean on() {
        return PistolPlace.on();
    }

    /**
     * The aimed place by the measurements is on for the gun drawn (aimHold): a pistol or a revolver, as on(), whether
     * its hip place is ours or NTM's.
     */
    public static boolean aimOn() {
        return PistolPlace.aimOn();
    }

    /**
     * The gun is aimed through a scope: NTM's aimed place puts the scope at the eye, not the sights on the line, and it
     * is kept (no aimHold). From the hip it is held as the same gun without the scope. The Little Macintosh, never
     * without one, has a hip place of its own in the jar's settings and pistolHold = 0. (GunScope's: the server asks
     * it too, and this class is the client's.)
     */
    public static boolean scoped(ItemStack stack) {
        return GunScope.scoped(stack);
    }

    /**
     * NTM's linear aiming progress (0.2 s) on a smooth start and a smooth stop, the same in and out, as the measured
     * pistols aim: 10 / 50 / 90 % at 0.05..0.10 / 0.10..0.18 / 0.18..0.26 s, here (a tick's half late, as NTM starts)
     * at 0.06 / 0.13 / 0.19 s.
     */
    public static float curve(float p) {
        return PistolPlace.curve(p);
    }

    /**
     * The hip place in the frame of standardAimingTransform (the pose as it is there), from NTM's aimed place
     * aX, aY, aZ: false for a gun that could not be measured, then NTM's own hold is kept.
     */
    @Hook(HookPoint.PISTOL_PLACE)
    public static boolean hip(PoseStack pose, Item item, double aX, double aY, double aZ, Vector3f out) {
        return PLACES.hip(pose, item, aX, aY, aZ, out, MATRIX);
    }

    // the settings file read again (PistolHoldReread)
    static void clearHipDefaults() {
        PistolPlace.clearHipDefaults();
    }

    /**
     * The view the hands are drawn through: the eye's space looks along -z with the screen's right +x, half a turn
     * about y from the frame hip works in.
     */
    public static void view(org.joml.Matrix4fc view) {
        PLACES.view(view);
    }

    static Matrix4f eye() {
        return PLACES.eye();
    }

    /**
     * The aimed place in the frame of standardAimingTransform, from NTM's aimed place aX, aY, aZ: false while the gun
     * is not measured yet, then NTM's own place is kept.
     */
    @Hook(HookPoint.PISTOL_PLACE)
    public static boolean aim(PoseStack pose, Item item, double aX, double aY, double aZ, Vector3f out) {
        return PLACES.aim(pose, item, aX, aY, aZ, out, MATRIX);
    }

    /** NTM's aimed place a, w of the way (aimHold, at most 1) to the measured one. */
    public static Vector3f blend(float w, double aX, double aY, double aZ, Vector3f measured) {
        return PistolPlace.blend(w, aX, aY, aZ, measured);
    }

    /**
     * NTM is about to call setupFirstPerson for the gun drawn. Its pose starts from the inverse of the model-view, so the
     * view is that model-view: vanilla's holds the camera's turn, that of Iris' own pass for the hands (a shader pack is
     * on, GameRenderer.renderItemInHand is not run) does not.
     */
    public static void setup() {
        view(com.mojang.blaze3d.systems.RenderSystem.getModelViewStack());
        PLACES.setup();
    }

    /** This standardAimingTransform is the first since setupFirstPerson began: the one placing the gun. */
    public static boolean placing() {
        return PLACES.placing();
    }

    private static final java.util.Set<Item> ASKED = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    // the gun being measured now, null: none
    private static @org.jspecify.annotations.Nullable Item asked;

    /**
     * The gun about to be drawn (Config selected for it) is held by its measures and has none yet: a new one, with
     * nothing on it, is to be run through its renderer at rest (Arms.measuring), once, then {@link #measured}. All of
     * its kind are held by these: what is put on a gun does not move it in the hand, and no animation has to end first.
     */
    public static boolean asksMeasure(Item item) {
        if (ASKED.contains(item) || !on() && !aimOn()) return false;
        ASKED.add(item);
        if (on() || !scoped(new ItemStack(item))) asked = item;
        return asked != null;
    }

    /** That pass is over. */
    public static void measured(Item item) {
        asked = null;
        if (!PLACES.known(item)) DebugLog.LOGGER.warn("{} could not be measured: it is held as NTM holds it", item);
    }

    /** The frame the gun is drawn in from the placing call on (its hip shift and tilt done), for the gun drawn. */
    public static void framed(PoseStack pose, Item item) {
        if (item == asked) PLACES.framed(pose.last().pose(), item);
    }

    /** At that pass' end: the ends and the middle in the frame past the placing call, so as they are when aimed at aX, aY, aZ with no tilt. */
    public static void placed(Item item) {
        if (item == asked) PLACES.placed(item);
    }
}
