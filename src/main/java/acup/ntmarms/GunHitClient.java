package acup.ntmarms;

import org.jspecify.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;

// Client of GunHit: the hit the server says was a gun's tilts the view no more often than the game's own hurts would
// (HurtTiltClock), or not at all with gunHitTilt = false. The game keeps the last hit's damage source on the player
// (handleDamageEvent); the server's packet comes right after it, so that very source is marked, and while it is still
// the last one the camera takes the clock's tilt, or the game's own preventFlinch (MixinGunHitTilt). Any other hit after
// it (a fist, an arrow, a fall) is a new source and tilts as ever.
public final class GunHitClient {
    private GunHitClient() {
    }

    private static @Nullable DamageSource marked;
    private static boolean markedBurn;
    static final HurtTiltClock CLOCK = new HurtTiltClock();
    // the stand: hits marked, the tilt of the view's last frame (degrees, as GameRenderer.bobHurt turns it) and its way
    static int marks;
    static float lastTilt, lastDir;

    public static void receive(boolean burn) {
        LocalPlayer p = Minecraft.getInstance().player;
        // the game's own damage event was the packet before: the player hurt this tick or the one before
        if (p == null || p.hurtTime < p.hurtDuration - 1) return;
        marked = p.getLastDamageSource();
        markedBurn = burn;
        // a hit that shows no tilt is none for the next one's
        if (burn || GunHit.tilt()) CLOCK.hit(p.tickCount, p.getHurtDir(), burn);
        marks++;
    }

    // Camera.extractRenderState (MixinGunHitTilt)
    public static void camera(@Nullable Entity entity, CameraRenderState state) {
        var s = state.entityRenderState;
        if (entity instanceof LocalPlayer e && s.isLiving) {
            if (marked == null || e.getLastDamageSource() != marked) {
                marked = null;
                if (e.hurtTime > 0) CLOCK.other(e.tickCount, e.hurtTime, e.getHurtDir());
            } else if (Config.enabled) {
                if (!markedBurn && !GunHit.tilt()) s.preventFlinch = true;
                else {
                    // the state has the hurt time less the frame's part of a tick
                    s.hurtTime += CLOCK.left(e.tickCount) - e.hurtTime;
                    s.hurtDir = CLOCK.dir();
                }
            }
        }
        if (Wiring.checks().gunHitStand()) {
            lastTilt = tilt(s);
            lastDir = s.hurtDir;
        }
    }

    private static float tilt(net.minecraft.client.renderer.state.level.CameraEntityRenderState s) {
        if (!s.isLiving || s.hurtTime < 0F || s.preventFlinch || s.hurtDuration <= 0) return 0F;
        float h = s.hurtTime / s.hurtDuration;
        return HurtTilt.tilt(h, Minecraft.getInstance().options.damageTiltStrength().get());
    }

    public static void clear() {
        marked = null;
        CLOCK.clear();
    }
}
