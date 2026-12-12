package acup.gunfeel;

import org.jspecify.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

// 1.21.1 only (delta's part, step D4): 26.2's GunHitClient sets the camera's preventFlinch at
// Camera.extractRenderState; 1.21.1 has no render state, and GameRenderer.bobHurt tilts the view itself, skipping a
// hurt whose last damage source is NeoForge's NO_FLINCH. MixinGunHitTilt asks here at bobHurt's head (camera) and has
// a marked gun hit count as NO_FLINCH (still); the death's roll, before that check, stays.
// Client of GunHit: the hit the server says was a gun's is drawn without the tilt. The packet comes after the game's
// own damage event and marks the player's last damage source; while it is still the last one the camera takes the
// game's own no-flinch way, and any other hit after it (a fist, an arrow, a fall) is a new source and tilts as always.
public final class GunHitClient {
    private GunHitClient() {
    }

    private static @Nullable DamageSource marked;
    private static boolean still;
    // the stand: hits marked, the tilt of the view's last frame (degrees, as GameRenderer.bobHurt turns it)
    static int marks;
    static float lastTilt;

    public static void receive() {
        LocalPlayer p = Minecraft.getInstance().player;
        // the game's own damage event was the packet before: the player hurt this tick
        if (p == null || p.hurtTime < p.hurtDuration - 1) return;
        marked = p.getLastDamageSource();
        marks++;
    }

    // GameRenderer.bobHurt's head (MixinGunHitTilt): the camera's entity this frame
    public static void camera(@Nullable Entity entity, float partial) {
        still = false;
        if (marked != null && entity instanceof LivingEntity e) {
            if (e.getLastDamageSource() != marked) marked = null;
            else if (Config.enabled && !GunHit.tilt()) still = true;
        }
        if (Wiring.checks().gunHitStand()) lastTilt = tilt(entity, partial);
    }

    // bobHurt's NO_FLINCH check: true, a marked gun hit, no tilt
    public static boolean still() {
        return still;
    }

    private static float tilt(@Nullable Entity entity, float partial) {
        if (!(entity instanceof LivingEntity e) || still || e.hurtDuration <= 0) return 0F;
        float time = e.hurtTime - partial;
        if (time < 0F) return 0F;
        var source = e.getLastDamageSource();
        if (source != null && source.is(net.neoforged.neoforge.common.Tags.DamageTypes.NO_FLINCH)) return 0F;
        return HurtTilt.tilt(time / e.hurtDuration, Minecraft.getInstance().options.damageTiltStrength().get());
    }

    public static void clear() {
        marked = null;
        still = false;
    }
}
