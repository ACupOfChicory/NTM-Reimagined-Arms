package acup.gunfeel;

import org.jspecify.annotations.Nullable;

import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.render.anim.AnimationEnums.GunAnimation;
import com.hbm.render.anim.AnimationSequence;
import com.hbm.render.anim.BusAnimation;
//? if >=26 {
import com.hbm.client.HeldItemAnimations;
import com.hbm.client.weapon.GunClientState;
import com.hbm.render.anim.AnimationPlayback;

import net.minecraft.client.Minecraft;
//?} else {
/*import com.hbm.render.anim.HbmAnimations;
import com.hbm.render.item.weapon.sedna.WeaponItemRenderer;
*///?}

/**
 * What NTM's client knows of the gun in the hand, where NTM NEXT 1.0.5 and Decentralized Edition keep it differently
 * (NtmApi is the same for the code both sides run): how far it is aimed, the animation that plays, the last shot.
 */
public final class NtmClient {
    private NtmClient() {
    }

    // ---- aiming: 0 at the hip, 1 at the eye

    public static float aim() {
        //? if >=26 {
        return GunClientState.getAim();
        //?} else {
        /*return GunBaseNTItem.aimingProgress;
        *///?}
    }

    /** a tick ago */
    public static float previousAim() {
        //? if >=26 {
        return GunClientState.getPreviousAim();
        //?} else {
        /*return GunBaseNTItem.prevAimingProgress;
        *///?}
    }

    /** how a gun comes up to the eye, by how far NTM has it (1.21.1's ScopeCamera, for the guns with its scopes) */
    public interface Eased {
        float at(float raw);

        /** this gun is held elsewhere than NTM's place once aimed: {@code aimed}, that place in blocks, is changed to it */
        default boolean place(net.minecraft.world.item.ItemStack stack, org.joml.Vector3f aimed) {
            return false;
        }

        /** how much a scope is being looked through now, 0 to 1: the gun's kick is a push back alone then */
        default float looking() {
            return 0F;
        }

        /** the most a shot brings the scope looked through nearer to the eye, in blocks */
        default float push() {
            return 0F;
        }

        /** the gun is drawn {@code back} blocks nearer to the eye than it is held */
        default void pushed(float back) {
        }

        /** how many times nearer all is in the scope looked through */
        default float zoom() {
            return 1F;
        }
    }

    public static Eased eased = raw -> raw;

    public static float aim(float partial) {
        return eased.at(rawAim(partial));
    }

    /** as NTM has it: by the game's ticks */
    public static float rawAim(float partial) {
        float before = previousAim();
        return before + (aim() - before) * partial;
    }

    public static void setAim(float previous, float current) {
        //? if >=26 {
        GunClientState.setAim(previous, current);
        //?} else {
        /*GunBaseNTItem.prevAimingProgress = previous;
        GunBaseNTItem.aimingProgress = current;
        *///?}
    }

    /** The partial tick the hand is drawn at. NTM NEXT keeps its own to itself: the same is worked out as it does. */
    public static float partial() {
        //? if >=26 {
        Minecraft mc = Minecraft.getInstance();
        return mc.gameRenderer.mainCamera().getCameraEntityPartialTicks(mc.getDeltaTracker());
        //?} else {
        /*return WeaponItemRenderer.interp;
        *///?}
    }

    // ---- the animation of the held gun's first config

    public static boolean playing() {
        return playback() != null;
    }

    /** The animation that plays, to be told from another by identity only. */
    public static @Nullable Object playback() {
        //? if >=26 {
        return HeldItemAnimations.getActiveAnimation();
        //?} else {
        /*return HbmAnimations.getRelevantAnim(0);
        *///?}
    }

    public static @Nullable BusAnimation clip() {
        //? if >=26 {
        AnimationPlayback p = HeldItemAnimations.getActiveAnimation();
        return p == null ? null : p.clip();
        //?} else {
        /*HbmAnimations.Animation p = HbmAnimations.getRelevantAnim(0);
        return p == null ? null : p.animation;
        *///?}
    }

    public static long startMillis() {
        //? if >=26 {
        AnimationPlayback p = HeldItemAnimations.getActiveAnimation();
        return p == null ? 0L : p.start();
        //?} else {
        /*HbmAnimations.Animation p = HbmAnimations.getRelevantAnim(0);
        return p == null ? 0L : p.startMillis;
        *///?}
    }

    /** The share of its written time the clip plays in: NTM NEXT halves a reload in the full trench master's armour. */
    static float timeScale() {
        //? if >=26 {
        AnimationPlayback p = HeldItemAnimations.getActiveAnimation();
        return p == null || !(p.timeScale() > 0.0) ? 1F : (float) p.timeScale();
        //?} else {
        /*return 1F; // DE writes the shorter time into the clip's own keys
        *///?}
    }

    /** How long the clip has played, in its written time. */
    public static long writtenMillis() {
        return playing() ? Math.round((com.hbm.util.GameTime.now() - startMillis()) / (double) timeScale()) : 0L;
    }

    public static int clipMillis() {
        BusAnimation clip = clip();
        return clip == null ? 0 : clip.getDuration();
    }

    /** A bus of the animation that plays, now: NTM's 15 numbers (moved, turned, scaled, about, the axes' order). */
    public static double[] bus(String name) {
        //? if >=26 {
        return HeldItemAnimations.sampleChannels(name);
        //?} else {
        /*return HbmAnimations.getRelevantTransformation(name);
        *///?}
    }

    /** The bus at a time of the clip as written (NTM's own scale of it, timeScale, left out). */
    static double[] sample(AnimationSequence bus, int millis) {
        //? if >=26 {
        return bus.sample(millis, 1.0, new double[AnimationSequence.SIZE]);
        //?} else {
        /*return bus.getTransformation(millis);
        *///?}
    }

    static int millis(AnimationSequence bus) {
        //? if >=26 {
        return bus.getDuration();
        //?} else {
        /*return bus.getTotalTime();
        *///?}
    }

    /** The animation the server asked for last, which the gun may not have. */
    public static @Nullable GunAnimation lastAnimation(int config) {
        //? if >=26 {
        return GunClientState.getLastAnimation(config);
        //?} else {
        /*return HbmAnimations.getGunAnimation(config);
        *///?}
    }

    /** its age in ticks */
    public static int animationAge(int config) {
        //? if >=26 {
        return GunClientState.getAnimationAge(config);
        //?} else {
        /*return HbmAnimations.getGunAnimationTimer(config);
        *///?}
    }

    // ---- the last shot, in the level's game time (NTM keeps one for every stack of the gun)

    public static long lastShot(GunBaseNTItem gun, int config) {
        //? if >=26 {
        return GunClientState.getLastShotTime(gun, config);
        //?} else {
        /*return gun.lastShot == null ? 0L : gun.lastShot[config];
        *///?}
    }

    public static void setLastShot(GunBaseNTItem gun, int config, long millis) {
        //? if >=26 {
        GunClientState.onFired(gun, config, millis, GunClientState.getShotRandom(gun));
        //?} else {
        /*if (gun.lastShot != null) gun.lastShot[config] = millis;
        *///?}
    }

    /** the newest of the gun's configs */
    static long newestShot(GunBaseNTItem gun) {
        long newest = 0L;
        for (int i = 0, n = shots(gun); i < n; i++) newest = Math.max(newest, lastShot(gun, i));
        return newest;
    }

    /** how many configs of the gun have a last shot */
    public static int shots(GunBaseNTItem gun) {
        //? if >=26 {
        return gun.getConfigCount();
        //?} else {
        /*return gun.lastShot == null ? 0 : gun.lastShot.length;
        *///?}
    }

    // ---- a spent case thrown in this client's world

    /** At this place, going this way (blocks a tick), lying as the shooter looks, turning so many degrees a tick; smoking. */
    public static void casing(net.minecraft.world.phys.Vec3 at, net.minecraft.world.phys.Vec3 go, float yaw, float pitch, float turnPitch, float turnYaw,
            String kind, int smokeLife, double smokeLift, int nodeLife) {
        //? if >=26 {
        com.hbm.client.effect.DetailEffects.casing(at.x, at.y, at.z, go.x, go.y, go.z, yaw, pitch, turnPitch, turnYaw, kind, true, smokeLife, smokeLift, nodeLife);
        //?} else {
        /*com.hbm.packet.toclient.CasingEjectPayload.handleClient(new com.hbm.packet.toclient.CasingEjectPayload(at.x, at.y, at.z, go.x, go.y, go.z,
                yaw, pitch, turnPitch, turnYaw, kind, true, smokeLife, smokeLift, nodeLife), null);
        *///?}
    }
}
