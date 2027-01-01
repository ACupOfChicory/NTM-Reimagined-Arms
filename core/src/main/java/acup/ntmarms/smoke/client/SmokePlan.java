package acup.ntmarms.smoke.client;

/**
 * Client: what the volume of smoke does in a frame, decided without the GPU; the version runs it with its own passes,
 * copies and targets (26.2: SmokeRender). The quality's numbers, whether the volume is marched at all (a pass that
 * failed rests it), and how glass and water in the frame are dealt with: the steps of the march and lay in their order
 * ({@link #lay}), each one the version's to do. One per client, the render thread's.
 */
public final class SmokePlan {
    // ---- the quality (Config.smokeQuality): 0 minimal, 1 low, 2 medium, 3 high and realism, 4 ultra (the stands');
    // "slices" counts as low. No step lets more light through a cloud than high (SmokeCoverTest), so none shows what
    // another hides: the steps differ in the picture's resolution and the length of a ray's step, never in the smoke

    /**
     * The developers' build: "off" draws no cloud (a stand's frame without smoke) and "ultra" marches the whole screen.
     * For a player the old "off" is minimal, as a cloud left out shows who is behind it, and the old "ultra" is realism.
     */
    public static boolean standLooks;

    public static int quality(String smokeQuality) {
        return switch (smokeQuality) {
            case "off", "minimal" -> 0;
            case "slices" -> 1;
            case "low" -> 1;
            case "medium" -> 2;
            case "ultra" -> standLooks ? 4 : 3;
            default -> 3;
        };
    }

    // a stand's frame without smoke
    private static boolean none(String smokeQuality) {
        return standLooks && "off".equals(smokeQuality);
    }

    /** the share of the screen's width and height the volume is drawn at */
    public static int divisor(int q) {
        return switch (q) {
            case 0 -> 5;
            case 1 -> 4;
            case 2 -> 3;
            case 4 -> 1;
            default -> 2;
        };
    }

    public static float stepLength(int q) {
        return switch (q) {
            case 0, 1 -> 0.6F;
            case 2 -> 0.45F;
            case 4 -> 0.22F;
            default -> 0.3F;
        };
    }

    public static int maxSteps(int q) {
        return switch (q) {
            // (no fewer for minimal: at 12 a ray in a hundred lets clearly more light through)
            case 0, 1 -> 16;
            case 2 -> 28;
            case 4 -> 72;
            default -> 48;
        };
    }

    /**
     * With the camera in a cloud's box the smoke fills the screen and is soft all over: marched a step coarser (high: at
     * a third of the screen, ultra: a half) and laid over the frame upscaled by depth
     */
    public static boolean lowInside(int divisor, boolean cameraInBox) {
        return divisor <= 2 && cameraInBox;
    }

    /**
     * Whether the smoke is laid over the frame upscaled by depth: marched coarser than half the screen, a texel of it is
     * wide enough to thin the smoke behind the edge of a near thing, or to bleed over it
     */
    public static boolean byDepth(int divisor, boolean lowInside) {
        return lowInside || divisor > 2;
    }

    // ---- the stands' old way (SmokeRender.standOld): the whole screen, the depth with glass copied, the front marched,
    // a ray to 1%

    public static final int OLD_RECT = 1, OLD_DEPTH = 2, OLD_FRONT = 4, OLD_THROUGH = 8, OLD = 15;
    /** not one of OLD's: the march reads the atlas at every step, the bricks all marked (2026-12-12) */
    public static final int NO_BRICKS = 16;
    /** A ray stops when this much light is let through (1% before 2026-11-18). */
    public static final float THROUGH_MIN = 0.03F;

    /** whether the frame's smoke is kept to a part of the screen (SmokeMarch.screenRect) */
    public static boolean rect(int standOld, boolean projView) {
        return !((standOld & OLD_RECT) != 0 || !projView);
    }

    /** SmokeInfo's numbers from the frame, as the version had them before core (SmokeMarchBitTest) */
    public static SmokeMarch.Frame frame(SmokeMarch.Frame f, org.joml.Matrix4fc view, double camX, double camY, double camZ, int depthW,
            int w, int depthH, int h, int q, boolean lowInside, float partial, float seconds, boolean zeroToOne, int standOld,
            org.joml.Matrix4f projView) {
        f.view = view;
        f.depthAcross = (float) depthW / w;
        f.depthUp = (float) depthH / h;
        f.partial = partial;
        f.seconds = seconds;
        f.zeroToOne = zeroToOne;
        f.maxSteps = maxSteps(q);
        f.stepLength = stepLength(q);
        f.lowInside = byDepth(divisor(q), lowInside);
        f.front = !((standOld & OLD_FRONT) != 0 || projView == null);
        f.through = (standOld & OLD_THROUGH) != 0 ? 0.01F : THROUGH_MIN;
        f.allBricks = (standOld & NO_BRICKS) != 0;
        f.camX = camX;
        f.camY = camY;
        f.camZ = camZ;
        f.projView = projView;
        return f;
    }

    // ---- a pass that threw: for RETRY_NANOS the slices and the screen layer stand in, then the volume is tried again;
    // after the third failure it stays off until the next world

    public static final int RETRIES = 3;
    public static final long RETRY_NANOS = 10_000_000_000L, HEALED_NANOS = 60_000_000_000L;
    /** what a failure is logged as: the first (an error), one that turns it off for good (a warning), another (debug) */
    public static final int FIRST = 1, OFF = 2, AGAIN = 3;

    private int failures;
    private long failedAt;

    /** a pass threw at {@code now} (ns): how to log it */
    public int fail(long now) {
        failures++;
        failedAt = now;
        return failures == 1 ? FIRST : failures >= RETRIES ? OFF : AGAIN;
    }

    /** whether the volume rests after a failure at {@code now} */
    public boolean failedNow(long now) {
        return failures > 0 && (failures >= RETRIES || now - failedAt < RETRY_NANOS);
    }

    /** a frame marched and laid well at {@code now}: a pass that failed once and has drawn well for a minute is forgiven */
    public void drewWell(long now) {
        if (failures > 0 && failures < RETRIES && now - failedAt > HEALED_NANOS) failures = 0;
    }

    /** a new world: the failures forgotten */
    public void forget() {
        failures = 0;
    }

    /**
     * whether the volume is marched: the quality not slices, not resting after a failure, no shader pack ({@code
     * shaderPack} asked only when the rest let it, in this order)
     */
    public boolean wanted(String smokeQuality, java.util.function.BooleanSupplier shaderPack, long now) {
        return !none(smokeQuality) && !failedNow(now) && !shaderPack.getAsBoolean() && !"slices".equals(smokeQuality);
    }

    /** whether the clouds are drawn as slices instead: asked for, or the march cannot be used (resting, a shader pack) */
    public boolean slicesWanted(String smokeQuality, java.util.function.BooleanSupplier shaderPack, long now) {
        return !none(smokeQuality) && ("slices".equals(smokeQuality) || failedNow(now) || shaderPack.getAsBoolean());
    }

    /**
     * {@link #wanted} for a version that lays the volume over the shader pack's finished picture ({@link #layOverPack}):
     * a pack does not stop it. With one the "slices" are marched too: they would go through the pack's own shaders, and
     * some packs throw away what is pale (Photon: less than a tenth opaque), so a cloud would hide less than without one.
     */
    public boolean wantedOverPack(String smokeQuality, java.util.function.BooleanSupplier shaderPack, long now) {
        return !none(smokeQuality) && !failedNow(now) && (!"slices".equals(smokeQuality) || shaderPack.getAsBoolean());
    }

    /** {@link #slicesWanted} for such a version: asked for and no shader pack, or the march is resting */
    public boolean slicesWantedOverPack(String smokeQuality, java.util.function.BooleanSupplier shaderPack, long now) {
        return !none(smokeQuality) && (failedNow(now) || "slices".equals(smokeQuality) && !shaderPack.getAsBoolean());
    }

    // ---- glass and water in the frame

    /**
     * After the opaque world (AfterOpaqueFeatures): without the transparency chain's target the frame before glass and
     * water is copied and its alpha cleared, so that what they draw leaves their cover in it
     */
    public static boolean clearsAlpha(boolean chainTarget) {
        return !chainTarget;
    }

    /** How glass was told from the rest: nothing marched, the frame's alpha, the vanilla chain's layers laid first, the chain's target;
     * PACK: not at all, the smoke goes over a shader pack's finished picture. */
    public static final int NONE = 0, ALPHA = 1, FOLD = 2, CHAIN = 3, PACK = 4;
    public static final String[] MODES = {"none", "alpha", "fold", "chain", "pack"};

    /**
     * The steps of the march and lay, the version's to do in this order. Before the parameters are written:
     * FOLD lays the vanilla chain's layers over the main target and clears them, then the target with glass is the main one;
     * DEPTH_NEAR, DEPTH_COPY, DEPTH_TARGET: the depth with glass is the fold's nearest layer, a copy of the target's (the
     * stands' old way), the target's own; COPY_POST: the target with glass as it is now; COPY_OPAQUE: the main target (the
     * world without glass, the chain's target has the glass); FRONT_TARGET: a target for the smoke in front.
     * After them: MARCH_FRONT (to the nearest translucent surface), MARCH (to the world), and the lay: COMPOSITE (the smoke
     * over the frame), COMPOSITE_GLASS (into a frame with glass), COMPOSITE_CHAIN_MAIN and COMPOSITE_CHAIN_GLASS (behind the
     * glass into the main target, in front of it into the chain's), COMPOSITE_PACK (over the shader pack's finished picture,
     * the hand and the gun left out of it); DEPTH_FIRE and COMPOSITE_PACK_FIRE: the same with NTM's fire in the picture, by
     * the depth the fire's cubes were drawn by.
     */
    public static final int FOLD_LAYERS = 1, DEPTH_NEAR = 2, DEPTH_COPY = 3, DEPTH_TARGET = 4, COPY_POST = 5, COPY_OPAQUE = 6,
            FRONT_TARGET = 7, MARCH_FRONT = 8, MARCH = 9, COMPOSITE = 10, COMPOSITE_GLASS = 11, COMPOSITE_CHAIN_MAIN = 12,
            COMPOSITE_CHAIN_GLASS = 13, COMPOSITE_PACK = 14, DEPTH_FIRE = 15, COMPOSITE_PACK_FIRE = 16;

    /** this frame's steps before the parameters, and their count; the steps after them, and their count */
    public final int[] before = new int[4], after = new int[4];
    public int befores, afters;
    private int mode = NONE;

    /**
     * The frame's way with glass and its steps (before, after). {@code alphaCleared}: the frame's alpha was cleared after the
     * opaque world (clearsAlpha); {@code chain}: the transparency chain's target is there (only asked without the alpha
     * cleared); {@code layers}: the chain is the game's own and its layers are as the main target (only asked with the
     * chain). Returns the mode.
     */
    public int lay(boolean alphaCleared, boolean chain, boolean layers, int standOld) {
        boolean glass = alphaCleared || chain;
        mode = layers ? FOLD : chain ? CHAIN : glass ? ALPHA : NONE;
        befores = afters = 0;
        if (mode == FOLD) before[befores++] = FOLD_LAYERS;
        if (glass) {
            before[befores++] = mode == FOLD ? DEPTH_NEAR : (standOld & OLD_DEPTH) != 0 ? DEPTH_COPY : DEPTH_TARGET;
            before[befores++] = COPY_POST;
            if (mode == CHAIN) before[befores++] = COPY_OPAQUE;
            before[befores++] = FRONT_TARGET;
            after[afters++] = MARCH_FRONT;
        }
        after[afters++] = MARCH;
        if (mode == CHAIN) {
            after[afters++] = COMPOSITE_CHAIN_MAIN;
            after[afters++] = COMPOSITE_CHAIN_GLASS;
        } else after[afters++] = glass ? COMPOSITE_GLASS : COMPOSITE;
        return mode;
    }

    /**
     * The frame's steps with a shader pack, after the pack has made its picture. What is seen through glass cannot be told
     * from the glass in it, so all the smoke up to the opaque world goes over both: a pane between must not make a cloud
     * thinner. The depth with everything in it tells the hand, which the pack has drawn by then. {@code fire}: NTM's fire was
     * laid over the picture before the smoke: it is what glass is without a pack, the smoke behind it goes under it.
     */
    public int layOverPack(boolean fire) {
        mode = PACK;
        befores = afters = 0;
        before[befores++] = DEPTH_TARGET;
        if (fire) {
            before[befores++] = DEPTH_FIRE;
            before[befores++] = COPY_POST;
            before[befores++] = FRONT_TARGET;
            after[afters++] = MARCH_FRONT;
        }
        after[afters++] = MARCH;
        after[afters++] = fire ? COMPOSITE_PACK_FIRE : COMPOSITE_PACK;
        return mode;
    }

    /** the last frame's mode as the stands read it: "none", "alpha", "fold", "chain" or "pack" */
    public String modeName() {
        return MODES[mode];
    }

    /** the last frame's mode (NONE to PACK) */
    public int mode() {
        return mode;
    }

    /** nothing marched this frame */
    public void none() {
        mode = NONE;
    }
}
