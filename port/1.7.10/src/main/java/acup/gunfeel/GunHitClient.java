package acup.gunfeel;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;

/**
 * Client of GunHit: the hit the server says was a gun's is drawn without the view's tilt. 1.7.10 tells a client of a
 * hit by an entity status (2) and names no source; the server's packet comes right after it, so that hit is marked, and
 * while no other has come (MixinHurtStatus) the view does not tilt for it (MixinGunHitTilt). Any other hit after it
 * tilts as ever.
 */
public final class GunHitClient {
    private static boolean marked;

    private GunHitClient() {
    }

    static void receive() {
        EntityPlayer p = Minecraft.getMinecraft().thePlayer;
        // the game's own hurt was the packet before: the player hurt this tick or the one before
        if (p != null && p.maxHurtTime > 0 && p.hurtTime >= p.maxHurtTime - 1) marked = true;
    }

    /** the game told of a hit on this mob */
    public static void hurt(EntityLivingBase e) {
        if (e == Minecraft.getMinecraft().thePlayer) marked = false;
    }

    /** the last hit on the viewer was a gun's and does not tilt the view */
    public static boolean still(EntityLivingBase viewer) {
        return marked && viewer == Minecraft.getMinecraft().thePlayer && Config.enabled && !GunHit.tilt();
    }

    static void clear() {
        marked = false;
    }
}
