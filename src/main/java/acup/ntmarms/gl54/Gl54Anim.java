package acup.ntmarms.gl54;

import java.util.List;
import java.util.Map;

import com.hbm.render.anim.AnimationEnums.GunAnimation;
import com.hbm.render.anim.AnimationLoader;
import com.hbm.render.anim.BusAnimation;
import com.hbm.render.anim.BusAnimationKeyframe;
import com.hbm.render.anim.BusAnimationKeyframe.IType;
import com.hbm.render.anim.AnimationSequence;
//? if <26 {
/*import com.hbm.render.anim.AnimationSequence.Dimension;
*///?}

import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

// What the GL-54 plays: the model's own Fire (models/weapons/animations/gl54.json, from the .blend) for a shot, and a
// TEMPORARY lift for drawing it (the model has none). Reloading is core's (Gl54Reload), a jam at the end of it goes as
// that end; the rest play nothing yet. Loaded when first asked on the client and again after every resource reload.
public final class Gl54Anim {
    public static final Identifier FILE = Identifier.fromNamespaceAndPath("ntmarms", "models/weapons/animations/gl54.json");
    public static final String FIRE = "Fire";
    // NTM's channels: moved along x, y, z, then turned about them
    private static final int Y = 1, Z = 2, TURN_X = 3, AXES = 6;
    private static volatile Map<String, BusAnimation> loaded;

    private Gl54Anim() {
    }

    public static void reset() {
        loaded = null;
    }

    private static Map<String, BusAnimation> animations() {
        Map<String, BusAnimation> a = loaded;
        if (a == null) {
            a = load();
            loaded = a;
        }
        return a;
    }

    private static Map<String, BusAnimation> load() {
        //? if >=26 {
        // NTM NEXT throws for a file that is missing or wrong (a resource pack's): the shot plays nothing then
        try {
            return AnimationLoader.load(FILE);
        } catch (RuntimeException e) {
            acup.ntmarms.NtmArms.LOGGER.warn("Could not read {}", FILE, e);
            return Map.of();
        }
        //?} else {
        /*Map<String, BusAnimation> read = AnimationLoader.load(FILE);
        return read == null ? Map.of() : read;
        *///?}
    }

    private static void key(AnimationSequence seq, int channel, BusAnimationKeyframe key) {
        //? if >=26 {
        seq.key(channel, key);
        //?} else {
        /*seq.addKeyframe(Dimension.values()[channel], key);
        *///?}
    }

    public static BusAnimation get(ItemStack stack, GunAnimation type) {
        BusAnimation clip = clip(stack, type);
        //? if >=26
        if (clip != null) ItemRenderGl54.know(clip);
        return clip;
    }

    private static BusAnimation clip(ItemStack stack, GunAnimation type) {
        switch (type) {
            case CYCLE:
                return animations().get(FIRE);
            case EQUIP:
                return equip();
            case RELOAD:
                return bus(Gl54Reload.begin());
            case RELOAD_END:
            case JAMMED:
                return bus(Gl54Reload.end(Gl54Gun.wasEmpty(stack)));
            case INSPECT:
                return bus(Gl54Inspect.tracks());
            default:
                return null;
        }
    }

    // core's keys on NTM's buses: a key's time there is from the key before
    public static BusAnimation bus(List<Gl54Reload.Track> tracks) {
        BusAnimation out = new BusAnimation();
        for (Gl54Reload.Track track : tracks) {
            AnimationSequence seq = new AnimationSequence();
            for (int i = 0; i < AXES; i++) {
                // the first axis always, so that a part held still keeps the animation's length
                if (i > 0 && !track.moves(i)) continue;
                int before = 0;
                for (Gl54Reload.Key k : track.keys()) {
                    key(seq, i, new BusAnimationKeyframe(k.axis(i), k.at() - before, IType.valueOf(k.ease().name())));
                    before = k.at();
                }
            }
            out.addBus(track.part(), seq);
        }
        return out;
    }

    // the gun comes up from below, muzzle first, in the 7 ticks of the draw
    static BusAnimation equip() {
        AnimationSequence seq = new AnimationSequence();
        key(seq, Y, new BusAnimationKeyframe(-2.92, 0, IType.LINEAR));
        key(seq, Y, new BusAnimationKeyframe(0, 350, IType.SIN_DOWN));
        key(seq, Z, new BusAnimationKeyframe(-1.5, 0, IType.LINEAR));
        key(seq, Z, new BusAnimationKeyframe(0, 350, IType.SIN_DOWN));
        key(seq, TURN_X, new BusAnimationKeyframe(45, 0, IType.LINEAR));
        key(seq, TURN_X, new BusAnimationKeyframe(0, 350, IType.SIN_DOWN));
        return new BusAnimation().addBus("Gun", seq);
    }
}
