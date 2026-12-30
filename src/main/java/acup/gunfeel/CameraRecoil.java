package acup.gunfeel;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

import acup.gunfeel.host.Hook;
import acup.gunfeel.host.HookPoint;

// Camera recoil per shot (core's CameraBurst: the burst, its climb and drift, what of it the view took): here the
// player, the gun in hand, the power armour and lying down are read, and the view is turned.
public final class CameraRecoil {
    // each gun's last real kick (NTM's vertical, horizontal), for the editor's test shot
    public static final java.util.Map<net.minecraft.world.item.Item, float[]> LAST = new java.util.IdentityHashMap<>();
    // the player's view, as the frame turns it
    private static final CameraBurst.View VIEW = new CameraBurst.View() {
        @Override
        public float xRot() {
            return Minecraft.getInstance().player.getXRot();
        }

        @Override
        public float yRot() {
            return Minecraft.getInstance().player.getYRot();
        }

        // Like Entity.turn: move both current and previous rotation so the change shows in this frame
        @Override
        public void turn(float applied, float left) {
            LocalPlayer player = Minecraft.getInstance().player;
            player.setXRot(player.getXRot() - applied);
            player.xRotO -= applied;
            player.setYRot(player.getYRot() - left);
            player.yRotO -= left;
        }
    };

    private CameraRecoil() {
    }

    // vertical/horizontal: what NTM's recoil lambdas asked for since the last tick
    @Hook(HookPoint.RECOIL_SHOT)
    public static void addImpulse(float vertical, float horizontal) {
        LocalPlayer holder = Minecraft.getInstance().player;
        if (holder != null && !Wiring.checks().editorReplaying()) LAST.put(holder.getMainHandItem().getItem(), new float[] {vertical, horizontal});
        CameraKick.makeRoom();
        float min = ReaimTimes.number("cameraScaleMin", 0F);
        boolean aiming = holder != null && com.hbm.items.weapon.sedna.GunBaseNTItem.getIsAiming(holder.getMainHandItem());
        float armor = Prone.cameraRecoil(holder);
        if (TestLog.client && armor != 1F) TestLog.c(-1, "power_armor", "camera", armor, "model", Prone.recoil(holder), "armor", PowerArmor.recoil(holder), "lying", Prone.lying(holder));
        float zoom = aiming ? NtmClient.eased.zoom() : 1F;
        if (zoom > 1F) {
            // the whole kick as TaCZ has it in a scope, and NTM's random part of it no wider on the screen than without one
            float less = (float) Math.min(Math.sqrt(zoom), 1.5);
            armor /= less;
            vertical *= less / zoom;
            horizontal *= less / zoom;
        }
        LocalPlayer pl = Minecraft.getInstance().player;
        CameraBurst.shot(vertical, horizontal, min, aiming, armor, pl != null, pl == null ? 0F : pl.getXRot());
    }

    // no kick playing (a trace scenario waits for it)
    public static boolean idle() {
        return CameraBurst.idle();
    }

    public static void reset() {
        CameraBurst.reset();
    }

    @Hook(HookPoint.RECOIL_FRAME)
    public static void frame() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) {
            reset();
            return;
        }
        if (mc.isPaused()) return;
        CameraBurst.frame(GunClock.nanos(), VIEW);
    }
}
