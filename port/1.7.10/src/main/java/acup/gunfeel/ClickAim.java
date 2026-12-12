package acup.gunfeel;

import acup.gunfeel.compat.Feature;
import acup.gunfeel.mixins.early.PlayerSPAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.network.play.client.C03PacketPlayer;

/**
 * clickAim: NTM builds a bullet from the turn of the player the server has, and the server hears the turn only with the
 * move packet the client sends once a tick, while NTM sends a gun key at once. A turn and a click before the next tick
 * shot along the old turn. Now, just before NTM's key with a gun in hand, the client sends its tick's move packet early,
 * as vanilla's turn packet with the turn the player sees, and skips the packet of its next tick.
 *
 * <p>Not as 26.2, which sends the turn every frame of a burst: 1.7.10's server runs a tick of the player for every move
 * packet, so a packet more would be a tick more (a gun firing faster, hunger, potions). The early packet stands for the
 * tick's own, and a burst follows the turn of the last tick, as in NTM.
 */
public final class ClickAim {
    // the tick's move packet has gone early: vanilla's next one is skipped
    private static boolean early;

    private ClickAim() {
    }

    /** NTM is about to send one of its keys going down or up. */
    public static void gunKey() {
        if (!on()) return;
        EntityClientPlayerMP player = Minecraft.getMinecraft().thePlayer;
        // riding, vanilla sends the turn from onUpdate, not sendMotionUpdates: nothing to stand in for
        if (player != null && GunFeelClient.isGun(player.getHeldItem()) && player.ridingEntity == null && !early) send(player);
    }

    /** vanilla is about to send the tick's move packet: false when it went early */
    public static boolean sendMove() {
        if (!early) return true;
        early = false;
        return false;
    }

    static boolean on() {
        return Config.enabled && Config.clickAim && Feature.CLICK_AIM.on();
    }

    private static void send(EntityClientPlayerMP player) {
        if (player.sendQueue == null) return;
        PlayerSPAccess sent = (PlayerSPAccess) player;
        float yaw = player.rotationYaw, pitch = player.rotationPitch;
        // vanilla's own test of a turn to send
        if (yaw == sent.gunfeel$lastYaw() && pitch == sent.gunfeel$lastPitch()) return;
        // ground as the server last heard it: only the turn changes; the tick's movement goes with the next packet
        player.sendQueue.addToSendQueue(new C03PacketPlayer.C05PacketPlayerLook(yaw, pitch, sent.gunfeel$lastOnGround()));
        // vanilla's own record of what it sent, so its next tick does not send the same turn again
        sent.gunfeel$setLastYaw(yaw);
        sent.gunfeel$setLastPitch(pitch);
        early = true;
    }
}
