package acup.gunfeel;

import java.util.Map;
import java.util.WeakHashMap;

import org.jspecify.annotations.Nullable;

import com.hbm.render.anim.AnimationEnums.GunAnimation;
import com.hbm.render.anim.HbmAnimations;
import com.hbm.util.Clock;

/**
 * Which of NTM's gun animations plays, and NTM's animation clock (26.2: HbmAnimations.getGunAnimation, GameTime.now).
 * NTM 1.7.10's animation keeps its key, start and buses but not its type: that comes from
 * HbmAnimationPacket.Handler.handleSedna, which starts every gun's animation (MixinHbmAnimationPacket).
 */
public final class NtmAnims {
    private static final Map<HbmAnimations.Animation, GunAnimation> TYPES = new WeakHashMap<>();

    private NtmAnims() {
    }

    /** handleSedna has run for this hotbar slot and gun of a pair: the animation it put there, if any, is of this type. */
    public static void started(int slot, int index, GunAnimation type) {
        if (slot < 0 || slot >= HbmAnimations.hotbar.length || index < 0 || index >= HbmAnimations.hotbar[slot].length) return;
        HbmAnimations.Animation a = HbmAnimations.hotbar[slot][index];
        if (a != null && type != null) TYPES.put(a, type);
    }

    /** The type of the animation the gun in hand plays; null: none, or one not started by handleSedna. */
    public static @Nullable GunAnimation type(int index) {
        HbmAnimations.Animation a = HbmAnimations.getRelevantAnim(index);
        return a == null ? null : TYPES.get(a);
    }

    public static long now() {
        return Clock.get_ms();
    }
}
