package acup.gunfeel;

import org.jspecify.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

// 1.21.1 only (delta's part, step D4): 26.2's GunHitClient sets the camera's preventFlinch at
// Camera.extractRenderState; 1.21.1 has no render state, and GameRenderer.bobHurt tilts the view itself, skipping a
// hurt whose last damage source is NeoForge's NO_FLINCH. MixinGunHitTilt asks here at bobHurt's head (camera), gives it
// the clock's hurt time and direction (time, dir) and, with gunHitTilt = false, has a marked gun hit count as NO_FLINCH
// (still); the death's roll, before that check, stays.
// Client of GunHit: the hit the server says was a gun's tilts the view no more often than the game's own hurts would
// (HurtTiltClock), or not at all. The packet comes after the game's own damage event and marks the player's last damage
// source; while it is still the last one the tilt is the clock's, and any other hit after it (a fist, an arrow, a fall)
// is a new source and tilts as always.
public final class GunHitClient {
    private GunHitClient() {
    }

    private static @Nullable DamageSource marked;
    private static boolean markedBurn, still, clocked;
    private static int left;
    static final HurtTiltClock CLOCK = new HurtTiltClock();
    // the stand: hits marked, the tilt of the view's last frame (degrees, as GameRenderer.bobHurt turns it) and its way
    static int marks;
    static float lastTilt, lastDir;

    public static void receive(boolean burn) {
        LocalPlayer p = Minecraft.getInstance().player;
        // the game's own damage event was the packet before: the player hurt this tick
        if (p == null || p.hurtTime < p.hurtDuration - 1) return;
        marked = p.getLastDamageSource();
        markedBurn = burn;
        // a hit that shows no tilt is none for the next one's
        if (burn || GunHit.tilt()) CLOCK.hit(p.tickCount, p.getHurtDir(), burn);
        marks++;
    }

    // GameRenderer.bobHurt's head (MixinGunHitTilt): the camera's entity this frame
    public static void camera(@Nullable Entity entity, float partial) {
        still = false;
        clocked = false;
        if (entity instanceof LocalPlayer e) {
            if (marked == null || e.getLastDamageSource() != marked) {
                marked = null;
                if (e.hurtTime > 0) CLOCK.other(e.tickCount, e.hurtTime, e.getHurtDir());
            } else if (Config.enabled) {
                if (!markedBurn && !GunHit.tilt()) still = true;
                else {
                    clocked = true;
                    left = CLOCK.left(e.tickCount);
                }
            }
        }
        if (Wiring.checks().gunHitStand()) {
            lastTilt = tilt(entity, partial);
            lastDir = entity instanceof LivingEntity e ? dir(e.getHurtDir()) : 0F;
        }
    }

    // bobHurt's NO_FLINCH check: true, a marked gun hit, no tilt
    public static boolean still() {
        return still;
    }

    // bobHurt's hurt time and direction: the clock's for a marked gun hit
    public static int time(int hurtTime) {
        return clocked ? left : hurtTime;
    }

    public static float dir(float hurtDir) {
        return clocked ? CLOCK.dir() : hurtDir;
    }

    private static float tilt(@Nullable Entity entity, float partial) {
        if (!(entity instanceof LivingEntity e) || still || e.hurtDuration <= 0) return 0F;
        float time = time(e.hurtTime) - partial;
        if (time < 0F) return 0F;
        var source = e.getLastDamageSource();
        if (source != null && source.is(net.neoforged.neoforge.common.Tags.DamageTypes.NO_FLINCH)) return 0F;
        return HurtTilt.tilt(time / e.hurtDuration, Minecraft.getInstance().options.damageTiltStrength().get());
    }

    public static void clear() {
        marked = null;
        still = false;
        clocked = false;
        CLOCK.clear();
    }
}
