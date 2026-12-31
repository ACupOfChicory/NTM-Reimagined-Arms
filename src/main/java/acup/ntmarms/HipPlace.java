package acup.ntmarms;

import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.world.item.ItemStack;

/** Where a gun is held at the hip, moved toward the centre of the screen; the aimed position is NTM's but for a pistol in aimHold. */
public final class HipPlace {
    private HipPlace() {
    }

    /** NTM is about to move the gun from its hip place (s) to its aimed one (a): true when it was moved here instead. */
    public static boolean placed(ItemStack stack, PoseStack pose, double sX, double sY, double sZ, double aX, double aY, double aZ) {
        boolean placing = PistolHold.placing();
        if (!Config.enabled || NtmArms.current == null || NtmArms.currentAkimbo) return false;
        float[] tilt = tilt();
        // pistolHold: a pistol's hip place and aiming curve by the measurements (PistolHold), hipX/Y/Z moving it from
        // there (a pistol not measured yet keeps the old hold until it is measured); only NTM's placing call in
        // setupFirstPerson, not a later one (the heavy revolver's kick in renderFirstPerson calls it again)
        Vector3f held = new Vector3f();
        boolean hold = placing && PistolHold.on();
        boolean pistol = hold && PistolHold.hip(pose, stack.getItem(), aX, aY, aZ, held);
        Arms.pistolHoldFrame(placing, pistol);
        // aimHold: a pistol's aimed place moved along the eye's line, by the measurements (PistolHold.aim); the same
        // placing call only, and not through a scope
        Vector3f deeper = new Vector3f();
        boolean aimHold = placing && PistolHold.aimOn() && !PistolHold.scoped(stack);
        if (aimHold && PistolHold.aim(pose, stack.getItem(), aX, aY, aZ, deeper)) {
            Vector3f a = PistolHold.blend(Config.aimHold, aX, aY, aZ, deeper);
            if (TestLog.frames()) TestLog.c(-1, "aimHold", "aim", a,
                    "ntmAim", new Vector3f((float) aX, (float) aY, (float) aZ));
            aX = a.x;
            aY = a.y;
            aZ = a.z;
        }
        Vector3f looked = new Vector3f((float) aX, (float) aY, (float) aZ);
        boolean scope = placing && NtmClient.eased.place(stack, looked);
        if (scope) {
            aX = looked.x;
            aY = looked.y;
            aZ = looked.z;
        }
        float[] hip = HipAnim.hip();
        float p = NtmClient.aim(NtmClient.partial());
        if (!scope && !hold && !aimHold && hip[0] == 1F && hip[1] == 1F && hip[2] == 1F && tilt == null && p == NtmClient.rawAim(NtmClient.partial())) return false;
        double hx = sX * hip[0], hy = sY * hip[1];
        double hz = sZ > 0 ? sZ * hip[2] : sZ;
        if (pistol) {
            float w = Math.min(1F, Config.pistolHold);
            hx = sX + (held.x - sX) * w;
            hy = sY + (held.y - sY) * w;
            hz = sZ + (held.z - sZ) * w;
            float raw = p;
            // through a scope the camera's own easing is in p (ScopeCamera): the view and the gun come up together
            if (!scope) p = raw + (PistolHold.curve(raw) - raw) * w;
            if (TestLog.frames()) TestLog.c(-1, "pistolHold", "aiming", raw, "curve", p, "hip", held,
                    "ntmHip", new Vector3f((float) sX, (float) sY, (float) sZ), "aim", new Vector3f((float) aX, (float) aY, (float) aZ));
        }
        double tx = hx + (aX - hx) * p, ty = hy + (aY - hy) * p, tz = hz + (aZ - hz) * p;
        pose.translate(tx, ty, tz);
        // modelTilt (per gun): turned around the hip-fire position, fading out as the gun is aimed
        if (tilt != null) {
            float w = 1F - p;
            pose.mulPose(Axis.YP.rotationDegrees(tilt[1] * w));
            pose.mulPose(Axis.XP.rotationDegrees(tilt[0] * w));
            pose.mulPose(Axis.ZP.rotationDegrees(tilt[2] * w));
        }
        // the gun's ends are measured in the frame NTM draws it in from here, past the hip shift and the tilt
        // with a scope on it the gun is held as without one: that one's measures count (PistolHold.asksBare)
        if (hold && !PistolHold.scoped(stack) || aimHold) PistolHold.framed(pose, stack.getItem());
        return true;
    }

    private static String tiltSource;
    private static float[] tiltValue;

    // modelTilt "pitch,yaw,roll" or null
    private static float[] tilt() {
        String src = Config.modelTilt;
        if (!src.equals(tiltSource)) {
            tiltSource = src;
            tiltValue = null;
            String[] t = src.split(",");
            if (t.length == 3) {
                try {
                    tiltValue = new float[] {Float.parseFloat(t[0].trim()), Float.parseFloat(t[1].trim()), Float.parseFloat(t[2].trim())};
                } catch (NumberFormatException e) {
                    // malformed: no tilt
                }
            }
        }
        return tiltValue;
    }
}
