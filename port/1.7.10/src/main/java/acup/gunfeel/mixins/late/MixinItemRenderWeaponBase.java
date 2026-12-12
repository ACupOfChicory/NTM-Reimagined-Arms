package acup.gunfeel.mixins.late;

import java.util.ConcurrentModificationException;
import java.util.List;

import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import com.hbm.render.item.weapon.sedna.ItemRenderWeaponBase;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import acup.gunfeel.Arms;
import acup.gunfeel.Config;
import acup.gunfeel.GunFeelClient;
import acup.gunfeel.HandPass;
import acup.gunfeel.HipPlace;
import acup.gunfeel.WalkSprint;
import acup.gunfeel.Wiring;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.IItemRenderer;

// The first-person gun: setPerspectiveAndRender -> setupTransformsAndRender -> renderItem -> setupFirstPerson,
// renderFirstPerson (26.2: all in setupTransformsAndSubmit). What is done at each step is HandPass.
@Mixin(value = ItemRenderWeaponBase.class, remap = false)
public abstract class MixinItemRenderWeaponBase {
    // Shader Fixer (NTM_GUN_FIX) takes NTM's own pass away: vanilla's ItemRenderer calls renderItem straight, and such a
    // call begins and ends the frame itself. One bit a call, innermost lowest: whether it began it.
    private static int directFrames;

    @Shadow
    protected abstract void setupTransformsAndRender(ItemStack stack);

    @Inject(method = "setupTransformsAndRender", at = @At("HEAD"))
    private void gunfeel$begin(ItemStack stack, CallbackInfo ci) {
        HandPass.begin((ItemRenderWeaponBase) (Object) this, stack, () -> setupTransformsAndRender(stack));
    }

    @Inject(method = "setupTransformsAndRender", at = @At("RETURN"))
    private void gunfeel$end(ItemStack stack, CallbackInfo ci) {
        HandPass.end(stack, true);
    }

    @Inject(method = "renderItem", at = @At("HEAD"))
    private void gunfeel$directBegin(IItemRenderer.ItemRenderType type, ItemStack stack, Object[] data, CallbackInfo ci) {
        if (type != IItemRenderer.ItemRenderType.EQUIPPED_FIRST_PERSON) return;
        boolean direct = GunFeelClient.current == null;
        if (direct && !Arms.measuring) directFrames = 0; // the outermost call: nothing left from a frame that threw
        directFrames = directFrames << 1 | (direct ? 1 : 0);
        if (direct) HandPass.begin((ItemRenderWeaponBase) (Object) this, stack, () -> ((ItemRenderWeaponBase) (Object) this).renderItem(type, stack, data));
    }

    @Inject(method = "renderItem", at = @At("RETURN"))
    private void gunfeel$directEnd(IItemRenderer.ItemRenderType type, ItemStack stack, Object[] data, CallbackInfo ci) {
        if (type != IItemRenderer.ItemRenderType.EQUIPPED_FIRST_PERSON) return;
        boolean direct = (directFrames & 1) != 0;
        directFrames >>>= 1;
        if (direct) HandPass.end(stack, false);
    }

    // the sway where NTM's lag turns were: after the lighting set-up (its own push/pop), before the lag turns
    @Inject(method = "setupTransformsAndRender", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/entity/EntityPlayerSP;prevRenderArmPitch:F", opcode = Opcodes.GETFIELD, ordinal = 0, remap = true))
    private void gunfeel$sway(ItemStack stack, CallbackInfo ci) {
        HandPass.sway(stack);
    }

    // NTM's two lag turns are replaced by WeaponSway as a whole, not added to it: with the magnitude 0 they turn by nothing
    @ModifyExpressionValue(method = "setupTransformsAndRender", at = @At(value = "INVOKE",
            target = "Lcom/hbm/render/item/weapon/sedna/ItemRenderWeaponBase;getTurnMagnitude(Lnet/minecraft/item/ItemStack;)F"))
    private float gunfeel$noLag(float original) {
        if (!Config.enabled) return original;
        Wiring.checks().weaponLag(0F);
        return 0F;
    }

    // NTM's own walking bob is left out for a gun with walkSway on (1.7.10's turn by the fall speed, cameraPitch, stays)
    @ModifyExpressionValue(method = "setupTransformsAndRender", at = {
            @At(value = "FIELD", target = "Lnet/minecraft/entity/player/EntityPlayer;cameraYaw:F", opcode = Opcodes.GETFIELD, remap = true),
            @At(value = "FIELD", target = "Lnet/minecraft/entity/player/EntityPlayer;prevCameraYaw:F", opcode = Opcodes.GETFIELD, remap = true)})
    private float gunfeel$bob(float original) {
        return WalkSprint.bobOff() ? 0F : original;
    }

    @Inject(method = "renderItem", at = @At(value = "INVOKE",
            target = "Lcom/hbm/render/item/weapon/sedna/ItemRenderWeaponBase;setupFirstPerson(Lnet/minecraft/item/ItemStack;)V"))
    private void gunfeel$camera(IItemRenderer.ItemRenderType type, ItemStack stack, Object[] data, CallbackInfo ci) {
        if (GunFeelClient.current == (Object) this) HandPass.place();
    }

    @Inject(method = "renderItem", at = @At(value = "INVOKE",
            target = "Lcom/hbm/render/item/weapon/sedna/ItemRenderWeaponBase;renderFirstPerson(Lnet/minecraft/item/ItemStack;)V"))
    private void gunfeel$kick(IItemRenderer.ItemRenderType type, ItemStack stack, Object[] data, CallbackInfo ci) {
        if (GunFeelClient.current == (Object) this) HandPass.kick(stack);
    }

    @Inject(method = "renderItem", at = @At(value = "INVOKE",
            target = "Lcom/hbm/render/item/weapon/sedna/ItemRenderWeaponBase;renderFirstPerson(Lnet/minecraft/item/ItemStack;)V",
            shift = At.Shift.AFTER))
    private void gunfeel$arms(IItemRenderer.ItemRenderType type, ItemStack stack, Object[] data, CallbackInfo ci) {
        if (GunFeelClient.current == (Object) this) HandPass.drawn(stack);
    }

    @Inject(method = "standardAimingTransform", at = @At("HEAD"), cancellable = true)
    private static void gunfeel$hip(ItemStack stack, double sX, double sY, double sZ, double aX, double aY, double aZ, CallbackInfo ci) {
        if (HipPlace.place(stack, sX, sY, sZ, aX, aY, aZ)) ci.cancel();
    }

    // NTM fades each smoke node until it is no longer above zero, so the alpha ends slightly negative, and a negative
    // alpha turns into a nearly opaque colour (the oldest smoke at the top flashes white): clamped at zero
    @Inject(method = "renderSmokeNodes", at = @At("HEAD"))
    private static void gunfeel$smoke(List<ItemGunBaseNT.SmokeNode> nodes, double scale, CallbackInfo ci) {
        if (!Config.enabled) return;
        try {
            for (ItemGunBaseNT.SmokeNode node : nodes) if (node.alpha < 0.0) node.alpha = 0.0;
        } catch (ConcurrentModificationException e) {
            // the list changed under us (game tick); next frame clamps the rest
        }
    }

    // smokeWidth: the scale argument is the smoke's width
    @ModifyVariable(method = "renderSmokeNodes", at = @At("HEAD"), argsOnly = true)
    private static double gunfeel$smokeWidth(double scale) {
        return Config.enabled && GunFeelClient.current != null ? scale * Config.smokeWidth : scale;
    }
}
