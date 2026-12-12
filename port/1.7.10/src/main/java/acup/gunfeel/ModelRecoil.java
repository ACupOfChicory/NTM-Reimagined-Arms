package acup.gunfeel;

import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

import com.hbm.items.weapon.sedna.ItemGunBaseNT;

import acup.gunfeel.host.Hook;
import acup.gunfeel.host.HookPoint;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

/**
 * Gun model kick per shot along the gun's recoil preset (26.2: ModelRecoil): the kicks and their sum are core's
 * (ModelKick); here the settings, the clock and the gun's pose in GL.
 */
public final class ModelRecoil {
    private static final float[] SUM = new float[5];

    private ModelRecoil() {
    }

    public static boolean idle() {
        return ModelKick.idle();
    }

    /** every kick played to its end by now, drawn or not */
    public static boolean over() {
        return ModelKick.over(GunClock.nanos());
    }

    /** how much of NTM's own recoil animation the gun drawn in hand keeps (MixinHbmAnimations) */
    public static float ntmShare() {
        if (!Config.enabled || GunFeelClient.current == null) return 1F;
        EntityPlayer player = Minecraft.getMinecraft().thePlayer;
        ItemStack held = player == null ? null : player.getHeldItem();
        boolean aiming = GunFeelClient.isGun(held) && ItemGunBaseNT.getIsAiming(held);
        return Config.ntmRecoilAnim * (aiming ? Config.adsRecoil : 1F) * KickShare.model(player);
    }

    @Hook(HookPoint.RECOIL_SHOT)
    public static void shot(boolean aiming) {
        float s = ModelKick.strength(Config.modelKick, Config.adsRecoil, aiming, KickShare.model(Minecraft.getMinecraft().thePlayer));
        if (s <= 0F) return;
        ModelKick.Shot n = ModelKick.add(GunClock.nanos(), s, Config.modelSpeed, ModelKick.loose(aiming), Rng.model(),
                RecoilPresets.channel("kickPitch"), RecoilPresets.channel("kickYaw"), RecoilPresets.channel("kickRoll"),
                RecoilPresets.channel("kickPosY"), RecoilPresets.channel("kickPosZ"));
        if (TestLog.frames()) TestLog.c(-1, "kick_shot", "strength", n.strength(), "speed", n.speed(), "pitch", n.pitch(), "yaw", n.yaw(), "roll", n.roll());
    }

    /** The modelview is in NTM's gun frame before the model scale: +Z forward, +Y up. size = gun length there. */
    @Hook(HookPoint.RECOIL_MODEL)
    public static void apply(float size, Vector3f pivot) {
        if (ModelKick.idle()) return;
        ModelKick.at(GunClock.nanos(), SUM);
        float pitch = SUM[0], yaw = SUM[1], roll = SUM[2], y = SUM[3], z = SUM[4];
        if (TestLog.frames()) TestLog.c(-1, "kick", "shots", ModelKick.shots(), "pitch", pitch, "yaw", yaw, "roll", roll, "y", y, "z", z, "size", size, "pivot", pivot);
        float px = size * 0.016F; // one kick unit (1/16 of the gun length scale) in this frame
        GL11.glTranslatef(0F, y * px, -z * px);
        GL11.glTranslatef(pivot.x, pivot.y, pivot.z);
        GL11.glRotatef(-pitch * Config.modelRotate, 1F, 0F, 0F);
        GL11.glRotatef(yaw * Config.modelRotate, 0F, 1F, 0F);
        GL11.glRotatef(roll * Config.modelRotate, 0F, 0F, 1F);
        GL11.glTranslatef(-pivot.x, -pivot.y, -pivot.z);
    }
}
