package acup.ntmarms.mixins.late;

import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.render.item.weapon.sedna.ItemRenderWeaponBase;

import acup.ntmarms.Arms;
import acup.ntmarms.GunAtWall;
import acup.ntmarms.NtmArmsClient;
import acup.ntmarms.render.RenderFrame1710;
import acup.ntmarms.water.WaterFx;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Vec3;

/**
 * No muzzle flash under water: the shot makes a gas bubble there instead (WaterFx.fired). 1.7.10's flash is a static
 * method of the gun's renderer; its short form calls this one. The gap's and a laser's stay, as on 26.2.
 */
@Mixin(value = ItemRenderWeaponBase.class, remap = false)
public abstract class MixinMuzzleFlash {
    @Inject(method = "renderMuzzleFlash(JID)V", at = @At("HEAD"), cancellable = true)
    private static void ntmarms$underWater(long time, int duration, double length, CallbackInfo ci) {
        if (ntmarms$wet()) ci.cancel();
    }

    @Unique
    private static boolean ntmarms$wet() {
        if (!WaterFx.on()) return false;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld == null || Arms.measuring) return false;
        // the gun in this player's hands: where its muzzle is seen, as the tracer starts there; a gun in the world
        // (another player, third person): where the matrix puts the flash
        Vector3d p = NtmArmsClient.current != null ? GunAtWall.drawnMuzzleWorld() : RenderFrame1710.point();
        if (p == null || !WaterFx.wetAt(mc.theWorld, Vec3.createVectorHelper(p.x, p.y, p.z))) return false;
        WaterFx.flashHidden++;
        return true;
    }
}
