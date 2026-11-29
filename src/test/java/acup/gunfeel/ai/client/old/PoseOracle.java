package acup.gunfeel.ai.client.old;

import java.lang.reflect.Field;
import java.util.IdentityHashMap;
import java.util.Map;

import net.minecraft.client.model.geom.ModelPart;

/** Package access to the unchanged poser and cache, without changing either reference source. */
public final class PoseOracle {
    private final BotPoser.Parts parts;
    private final BotPoser.Carry carry = new BotPoser.Carry();
    private final BotPoseCache.Model model;
    private BotPoseCache cache;

    public PoseOracle(ModelPart[] p) {
        parts = new BotPoser.Parts(p[0], p[1], p[2], p[3], p[4], p[5], p[6], p[7], p[8], p[9]);
        model = BotPoseCache.Model.of(parts);
    }

    public void apply(BotAnimator.Frame f, float swim, float walk, float pos, boolean withCarry) {
        BotPoser.apply(parts, f, swim, walk, pos, withCarry ? carry : null);
    }

    public boolean pose(BotAnimator.Frame f, float swim, float walk, float pos, boolean empty) {
        BotPoseCache before = empty ? null : cache;
        cache = BotPoseCache.pose(before, model, f, swim, walk, pos);
        return cache == before;
    }

    public void cacheFrom(PoseOracle other) {
        cache = other.cache;
    }

    public boolean same(float[] values) {
        return BotPoseCache.same(parts, values);
    }

    public void write(float[] values) {
        BotPoseCache.write(parts, values);
    }

    public float[] signature() {
        return model.signature();
    }

    public float[] values() {
        return BotPoseCache.read(parts);
    }

    public float[] carry(boolean cached) {
        BotPoser.Carry c = cached ? cache.carry() : carry;
        if (c == null) return null;
        float[] a = new float[18];
        c.fromLeft.get(a);
        a[16] = c.w;
        a[17] = c.k;
        return a;
    }

    public static float[] neutral(BotAnimator.Frame f) {
        return f.feet() == null ? null : f.feet().neutral;
    }

    public static float[] shortOf(BotAnimator.Frame f) {
        return f.feet() == null ? null : f.feet().shortOf;
    }

    public static void crouchBack(boolean value) {
        BotPoser.crouchBack = value;
    }

    public static void switches(boolean on, boolean verify, boolean reset) {
        BotPoseCache.on = on;
        BotPoseCache.verify = verify;
        if (reset) {
            BotPoseCache.COPIES.set(0);
            BotPoseCache.WORKED.set(0);
            BotPoseCache.DIFFER.set(0);
        }
    }

    public static long[] counts() {
        return new long[] { BotPoseCache.COPIES.get(), BotPoseCache.WORKED.get(), BotPoseCache.DIFFER.get() };
    }

    private static BotAnimator.Act act(acup.gunfeel.ai.client.BotAnimatorBase.Act a) {
        return a == null ? null : new BotAnimator.Act(a.kind(), a.u(), a.w(), a.t());
    }

    private static final Map<acup.gunfeel.ai.client.BotClip, BotClip> CLIPS = new IdentityHashMap<>();

    private static Object field(Object value, String name) throws ReflectiveOperationException {
        Field f = value.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(value);
    }

    @SuppressWarnings("unchecked")
    private static BotClip clip(acup.gunfeel.ai.client.BotClip c) throws ReflectiveOperationException {
        BotClip out = CLIPS.get(c);
        if (out != null) return out;
        out = new BotClip((float) field(c, "length"), BotClip.Mode.valueOf(field(c, "mode").toString()));
        for (String channel : new String[] { "rotation", "position" }) {
            Map<String, ?> tracks = (Map<String, ?>) field(c, channel);
            Map<String, BotClip.Track> to = channel.equals("rotation") ? out.rotation : out.position;
            for (var entry : tracks.entrySet()) {
                Object track = entry.getValue();
                to.put(entry.getKey(), new BotClip.Track(((float[]) field(track, "times")).clone(),
                        ((float[]) field(track, "values")).clone()));
            }
        }
        CLIPS.put(c, out);
        return out;
    }

    /** A frame made by a test, with separate feet and clips of the reference's own types. */
    public static BotAnimator.Frame frame(acup.gunfeel.ai.client.BotAnimatorBase.Frame f) throws ReflectiveOperationException {
        BotAnimator.Act[] fading = new BotAnimator.Act[f.fading().length];
        for (int i = 0; i < fading.length; i++) fading[i] = act(f.fading()[i]);
        BotAnimator.Hit[] hits = new BotAnimator.Hit[f.hits().length];
        for (int i = 0; i < hits.length; i++) {
            var h = f.hits()[i];
            hits[i] = new BotAnimator.Hit(h.clip(), h.sec(), h.w());
        }
        BotAnimator.Moving[] moves = new BotAnimator.Moving[f.moves().length];
        for (int i = 0; i < moves.length; i++) {
            var m = f.moves()[i];
            moves[i] = new BotAnimator.Moving(clip(m.clip()), m.t(), m.w(), m.drop(), m.twist(), m.low());
        }
        BotAnimator.Feet feet = null;
        if (f.feet() != null) {
            feet = new BotAnimator.Feet();
            feet.w = (float) field(f.feet(), "w");
            System.arraycopy(field(f.feet(), "at"), 0, feet.at, 0, feet.at.length);
            System.arraycopy(field(f.feet(), "neutral"), 0, feet.neutral, 0, feet.neutral.length);
            System.arraycopy(field(f.feet(), "shortOf"), 0, feet.shortOf, 0, feet.shortOf.length);
        }
        return new BotAnimator.Frame(f.crouch(), f.lean(), f.arms().clone(), act(f.act()), fading, hits, f.idleSec(),
                f.entity(), f.speed(), f.heading(), f.deathSec(), f.walk(), f.walkPos(), f.alert(), f.air(), f.dashed(),
                f.bodyYaw(), f.headYaw(), feet, f.gait(), f.kick() == null ? null : f.kick().clone(), moves);
    }
}
