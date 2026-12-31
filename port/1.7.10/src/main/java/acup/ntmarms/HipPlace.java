package acup.ntmarms;

import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.GL11;

import com.hbm.render.item.weapon.sedna.ItemRenderWeaponBase;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * Where NTM's standardAimingTransform puts the gun (26.2: MixinItemRenderWeaponBase.ntmarms$hip): the hip-fire position
 * moved toward the centre of the screen, a pistol held and aimed by the measurements (PistolHold), the model's tilt.
 */
public final class HipPlace {
    private static @Nullable String tiltSource;
    private static float @Nullable [] tiltValue;

    private HipPlace() {
    }

    /** NTM's transform from the hip (s) to the aimed place (a); false: NTM's own goes on. */
    public static boolean place(ItemStack stack, double sX, double sY, double sZ, double aX, double aY, double aZ) {
        // asked first in any case: only NTM's placing call in setupFirstPerson is the first one, not a later call (the
        // heavy revolver's kick in renderFirstPerson)
        boolean placing = PistolHold.placing();
        if (!Config.enabled || NtmArmsClient.current == null || NtmArmsClient.currentAkimbo || stack == null) return false;
        Item item = stack.getItem();
        float[] tilt = tilt();
        boolean free = placing && !PistolHold.scoped(stack);
        // a pistol not measured yet keeps the old hold until it is measured
        Vector3f held = new Vector3f();
        boolean hold = free && PistolHold.on();
        boolean pistol = hold && PistolHold.hip(item, aX, aY, aZ, held);
        Arms.pistolHoldFrame(placing, pistol);
        Vector3f deeper = new Vector3f();
        boolean aimHold = free && PistolHold.aimOn();
        if (aimHold && PistolHold.aim(item, aX, aY, aZ, deeper)) {
            Vector3f a = PistolHold.blend(Config.aimHold, aX, aY, aZ, deeper);
            if (TestLog.frames()) TestLog.c(-1, "aimHold", "aim", a, "ntmAim", new Vector3f((float) aX, (float) aY, (float) aZ));
            aX = a.x;
            aY = a.y;
            aZ = a.z;
        }
        float[] hip = HipAnim.hip();
        if (!hold && !aimHold && hip[0] == 1F && hip[1] == 1F && hip[2] == 1F && tilt == null) return false;
        float p = NtmArmsClient.aiming(ItemRenderWeaponBase.interp);
        double hx = sX * hip[0], hy = sY * hip[1], hz = sZ > 0 ? sZ * hip[2] : sZ;
        if (pistol) {
            float w = Math.min(1F, Config.pistolHold);
            hx = sX + (held.x - sX) * w;
            hy = sY + (held.y - sY) * w;
            hz = sZ + (held.z - sZ) * w;
            float raw = p;
            p = raw + (PistolHold.curve(raw) - raw) * w;
            if (TestLog.frames()) TestLog.c(-1, "pistolHold", "aiming", raw, "curve", p, "hip", held,
                    "ntmHip", new Vector3f((float) sX, (float) sY, (float) sZ), "aim", new Vector3f((float) aX, (float) aY, (float) aZ));
        }
        GL11.glTranslatef((float) (hx + (aX - hx) * p), (float) (hy + (aY - hy) * p), (float) (hz + (aZ - hz) * p));
        // modelTilt (per gun): turned around the hip-fire position, fading out as the gun is aimed
        if (tilt != null) {
            float w = 1F - p;
            GL11.glRotatef(tilt[1] * w, 0F, 1F, 0F);
            GL11.glRotatef(tilt[0] * w, 1F, 0F, 0F);
            GL11.glRotatef(tilt[2] * w, 0F, 0F, 1F);
        }
        // the gun's ends are measured in the frame NTM draws it in from here, past the hip shift and the tilt
        if (hold || aimHold) PistolHold.framed(item);
        return true;
    }

    // modelTilt "pitch,yaw,roll" or null
    private static float @Nullable [] tilt() {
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
