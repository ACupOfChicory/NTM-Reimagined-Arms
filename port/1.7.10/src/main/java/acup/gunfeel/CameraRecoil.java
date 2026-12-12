package acup.gunfeel;

import java.util.IdentityHashMap;
import java.util.Map;

import com.hbm.items.weapon.sedna.ItemGunBaseNT;

import acup.gunfeel.host.Hook;
import acup.gunfeel.host.HookPoint;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * Camera recoil per shot (core's CameraBurst; 26.2: CameraRecoil): here the player and the gun in hand are read, and
 * the view is turned.
 */
public final class CameraRecoil {
    /** each gun's last real kick (NTM's vertical, horizontal), for the editor's test shot */
    public static final Map<Item, float[]> LAST = new IdentityHashMap<>();

    private static final CameraBurst.View VIEW = new CameraBurst.View() {
        @Override
        public float xRot() {
            return Minecraft.getMinecraft().thePlayer.rotationPitch;
        }

        @Override
        public float yRot() {
            return Minecraft.getMinecraft().thePlayer.rotationYaw;
        }

        // as Entity.setAngles: the turn now and the one before it, so the change shows in this frame
        @Override
        public void turn(float applied, float left) {
            EntityClientPlayerMP player = Minecraft.getMinecraft().thePlayer;
            player.rotationPitch -= applied;
            player.prevRotationPitch -= applied;
            player.rotationYaw -= left;
            player.prevRotationYaw -= left;
        }
    };

    private CameraRecoil() {
    }

    /** vertical/horizontal: what NTM's recoil lambdas asked for since the last tick */
    @Hook(HookPoint.RECOIL_SHOT)
    public static void addImpulse(float vertical, float horizontal) {
        EntityClientPlayerMP player = Minecraft.getMinecraft().thePlayer;
        ItemStack held = player == null ? null : player.getHeldItem();
        if (held != null && !Wiring.checks().editorReplaying()) LAST.put(held.getItem(), new float[] {vertical, horizontal});
        CameraKick.makeRoom();
        float min = ReaimTimes.number("cameraScaleMin", 0F);
        CameraBurst.shot(vertical, horizontal, min, GunFeelClient.isGun(held) && ItemGunBaseNT.getIsAiming(held), KickShare.camera(player),
                player != null, player == null ? 0F : player.rotationPitch);
    }

    /** no kick playing (a trace scenario waits for it) */
    public static boolean idle() {
        return CameraBurst.idle();
    }

    public static void reset() {
        CameraBurst.reset();
    }

    @Hook(HookPoint.RECOIL_FRAME)
    public static void frame() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null) {
            reset();
            return;
        }
        if (mc.isGamePaused()) return;
        CameraBurst.frame(GunClock.nanos(), VIEW);
    }
}
