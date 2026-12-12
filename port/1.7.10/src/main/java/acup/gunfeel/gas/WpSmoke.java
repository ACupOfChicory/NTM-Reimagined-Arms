package acup.gunfeel.gas;

import java.lang.ref.WeakReference;

import acup.gunfeel.compat.Feature;
import acup.gunfeel.smoke.SmokeClouds;
import acup.gunfeel.smoke.SmokeKind;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.play.server.S2APacketParticles;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

/**
 * White phosphorus lets this mod's smoke out in place of NTM's particles (26.2: WpSmoke): the grenade's haze, a round's
 * burst and the shells' mushroom. With smoke off, or the spot shut in, NTM's own go as before.
 */
public final class WpSmoke {
    public static final float SCALE = 1F;
    public static final float G40 = 0.6F;
    public static final float ROCKET = 1F, ARTILLERY = 1F, HIMARS = 1F;
    // how far NTM sent its mushroom, blocks
    private static final double FLASH = 250;
    public static volatile Boolean forced;

    // the grenade the last haze was for and what came of it: its three hazes ask one after another (the server's thread)
    private static WeakReference<Entity> last = new WeakReference<>(null);
    private static boolean lastLet;

    private WpSmoke() {
    }

    private static Vec3 down() {
        return Vec3.createVectorHelper(0, -1, 0);
    }

    public static boolean haze(Entity grenade) {
        if (grenade == null) return false;
        if (last.get() == grenade) return lastLet;
        last = new WeakReference<>(grenade);
        lastLet = on() && grenade.worldObj instanceof WorldServer level
                && SmokeClouds.spawn(level, grenade.posX, grenade.posY + 0.25, grenade.posZ, 0, -1, 0, SmokeKind.WP, SCALE) >= 0;
        return lastLet;
    }

    public static void round(World level, MovingObjectPosition hit, float scale) {
        if (!on() || !(level instanceof WorldServer server) || hit == null || hit.hitVec == null) return;
        Vec3 at = hit.hitVec;
        // out of the face it hit, so a round in a wall lets its smoke out in front of it
        if (hit.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK) {
            net.minecraftforge.common.util.ForgeDirection f = net.minecraftforge.common.util.ForgeDirection.getOrientation(hit.sideHit);
            at = at.addVector(f.offsetX * 0.1, f.offsetY * 0.1, f.offsetZ * 0.1);
        }
        SmokeClouds.spawn(server, at, down(), SmokeKind.WP_SHELL, scale);
    }

    public static boolean mushroom(World level, double x, double y, double z, float scale) {
        if (!on() || !(level instanceof WorldServer server)) return false;
        if (SmokeClouds.spawn(server, x, y, z, 0, -1, 0, SmokeKind.WP_SHELL, scale) < 0) return false;
        // the flash to whom NTM sent its mushroom (within 250 blocks); a 1.7.10 client draws a particle only within 16
        // blocks of it, so farther off it is not seen
        S2APacketParticles flash = new S2APacketParticles("hugeexplosion", (float) x, (float) y, (float) z, 0F, 0F, 0F, 0F, 1);
        for (Object o : server.playerEntities)
            if (o instanceof EntityPlayerMP p && p.getDistanceSq(x, y, z) <= FLASH * FLASH) p.playerNetServerHandler.sendPacket(flash);
        return true;
    }

    private static boolean on() {
        Boolean f = forced;
        return (f == null || f) && Feature.NTM_WP.on();
    }
}
