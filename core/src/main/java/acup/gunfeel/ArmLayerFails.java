package acup.gunfeel;

import java.util.Map;
import java.util.Set;

public final class ArmLayerFails {
    private ArmLayerFails() {}
    private static final Set<Class<?>> WARNED = new java.util.HashSet<>();
    // leave() runs on the network thread: it only asks, and the render thread lets the failures go (settle) before it
    // reads them again, so a count it was writing does not come back into the next world
    private static volatile boolean left;

    // in how many frames in a row a layer may throw with the same armour on before the arms leave it out (until the
    // player leaves the world): a failure in the first frames, before the player's data came, is tried again, and a frame
    // it draws in starts the count anew. A frame counts once, whether the layer threw on one arm or on both
    static final int TRIES = 3;

    // the frames of the gun in hand (newFrame); the render thread's alone, as FAILED and WARNED
    private static long frame;

    // a layer's failures by the armour worn: the frames in a row it threw in and the last of them; cleared when the
    // player leaves the world
    private static final Map<Failed, Fails> FAILED = new java.util.HashMap<>();

    record Fails(int frames, long last) {
    }

    // a layer and the armour worn when it threw (the items in the four armour slots): the same layer with other armour
    // on is tried anew
    record Failed(Class<?> layer, Object[] worn) {
        @Override
        public boolean equals(Object o) {
            return o instanceof Failed f && f.layer == layer && java.util.Arrays.equals(f.worn, worn);
        }

        @Override
        public int hashCode() {
            return System.identityHashCode(layer) * 31 + java.util.Arrays.hashCode(worn);
        }
    }

    static void settle() {
        if (!left) return;
        left = false;
        FAILED.clear();
        WARNED.clear();
    }

    public static void leave() { left = true; }
    public static void newFrame() { frame++; settle(); }
    static Fails get(Failed key) { return FAILED.get(key); }
    static boolean skipped(Fails fails) { return fails != null && fails.frames() >= TRIES; }
    static int failed(Failed key, Fails fails) {
        // this frame counted already (the other arm); the frame before it threw too; or anew
        int n = fails == null || fails.last() < frame - 1 ? 1 : fails.last() == frame ? fails.frames() : fails.frames() + 1;
        FAILED.put(key, new Fails(n, frame));
        return n;
    }
    static boolean warn(Class<?> type) { return WARNED.add(type); }
}
