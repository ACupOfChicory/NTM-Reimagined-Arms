package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.config.GunVisualConfig;
import com.hbm.items.weapon.sedna.GunBaseNTItem;

import acup.gunfeel.CameraRecoil;
import acup.gunfeel.Config;
import acup.gunfeel.NtmClient;

@Mixin(value = GunBaseNTItem.class, remap = false)
public abstract class MixinItemGunBaseNT {
    //? if >=26 {
    // Take over NTM's 20 Hz camera recoil: hand the new impulse to CameraRecoil, which applies it per frame.
    @Inject(method = "clientRecoilTick", at = @At("HEAD"), cancellable = true)
    private static void gunfeel$recoilTick(CallbackInfo ci) {
        // each player has a recoil of its own; NTM's tick is for the client's
        var player = net.minecraft.client.Minecraft.getInstance().player;
        if (player == null) return;
        GunRecoilAccess recoil = (GunRecoilAccess) (Object) ((com.hbm.interfaces.injected.GunWielder) player).hbm$gunRecoil();
        if (!gunfeel$take(recoil.gunfeel$vertical(), recoil.gunfeel$horizontal())) return;
        recoil.gunfeel$setVertical(0F);
        recoil.gunfeel$setHorizontal(0F);
        recoil.gunfeel$setOffsetVertical(0F);
        recoil.gunfeel$setOffsetHorizontal(0F);
        ci.cancel();
    }
    //?} else {
    /*@org.spongepowered.asm.mixin.Shadow
    private static float recoilVertical;
    @org.spongepowered.asm.mixin.Shadow
    private static float recoilHorizontal;
    @org.spongepowered.asm.mixin.Shadow
    private static float offsetVertical;
    @org.spongepowered.asm.mixin.Shadow
    private static float offsetHorizontal;

    // Take over NTM's 20 Hz camera recoil: hand the new impulse to CameraRecoil, which applies it per frame.
    @Inject(method = "clientRecoilTick", at = @At("HEAD"), cancellable = true)
    private static void gunfeel$recoilTick(CallbackInfo ci) {
        if (!gunfeel$take(recoilVertical, recoilHorizontal)) return;
        recoilVertical = 0F;
        recoilHorizontal = 0F;
        offsetVertical = 0F;
        offsetHorizontal = 0F;
        ci.cancel();
    }
    *///?}

    /** This tick's kick, taken from NTM; false: NTM plays it itself. */
    @Unique
    private static boolean gunfeel$take(float up, float side) {
        // the dynamic crosshair jumps out with the kick, NTM's camera recoil or the mod's alike
        if (Config.enabled) acup.gunfeel.crosshair.DynamicCrosshair.kick(up);
        if (!Config.enabled || !GunVisualConfig.visualRecoil) return false;
        if (up != 0F || side != 0F) CameraRecoil.addImpulse(up, side);
        return true;
    }

    // NTM keeps each gun's last shot on the item (one for every stack of it), in the level's game time. In a world
    // whose time is behind the last one's (a new world) that shot lies in the future: the smoke handler then smokes
    // without end and ever thicker (its alpha grows past 1), till the gun fires. A shot later than now is forgotten.
    @Inject(method = "clientHeldTick", at = @At("HEAD"))
    private static void gunfeel$staleShot(CallbackInfo ci) {
        if (!Config.enabled) return;
        var player = net.minecraft.client.Minecraft.getInstance().player;
        if (player == null || !(player.getMainHandItem().getItem() instanceof GunBaseNTItem gun)) return;
        long now = com.hbm.util.GameTime.millis(player.level());
        // a second's slack: the client's clock may run a little behind the shot's
        for (int i = 0, n = NtmClient.shots(gun); i < n; i++) {
            if (NtmClient.lastShot(gun, i) > now + 1000L) NtmClient.setLastShot(gun, i, 0L);
        }
    }
}
