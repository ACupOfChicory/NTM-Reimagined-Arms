package acup.ntmarms.mixin;

import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.client.render.OtherHandCollector;
import com.hbm.items.weapon.sedna.GunBaseNTItem;
//? if >=26 {
import com.hbm.client.weapon.GunClientState.SmokeNode;
import com.hbm.render.item.weapon.sedna.GunRenderState;
//?} else {
/*import com.hbm.items.weapon.sedna.GunBaseNTItem.SmokeNode;
*///?}
import com.hbm.render.loader.HFRWavefrontObject;
import com.hbm.render.item.weapon.sedna.WeaponItemRenderer;
import com.mojang.blaze3d.vertex.PoseStack;

import acup.ntmarms.Arms;
import acup.ntmarms.Config;
import acup.ntmarms.NtmArms;
import acup.ntmarms.ModelRecoil;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.world.item.ItemStack;

@Mixin(value = WeaponItemRenderer.class, remap = false)
public abstract class MixinItemRenderWeaponBase {
    // 1.21.1: DE's collector is its own backport of 26.2's (the names in the descriptors are not renamed)
    //? if >=26 {
    private static final String RENDER = "Lcom/hbm/render/item/weapon/sedna/WeaponItemRenderer;renderFirstPerson"
            + "(Lcom/hbm/render/item/weapon/sedna/GunRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V";
    private static final String PART = "submitPart(Lnet/minecraft/client/renderer/SubmitNodeCollector;Lcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lnet/minecraft/client/renderer/rendertype/RenderType;Lcom/hbm/render/loader/HFRWavefrontObject;III)V";
    //?} else {
    /*private static final String RENDER = "Lcom/hbm/render/item/weapon/sedna/WeaponItemRenderer;renderFirstPerson"
            + "(Lnet/minecraft/world/item/ItemStack;Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/hbm/backport/client/core/SubmitNodeCollector;I)V";
    private static final String PART = "submitPart(Lcom/hbm/backport/client/core/SubmitNodeCollector;Lcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lnet/minecraft/client/renderer/RenderType;Lcom/hbm/render/loader/HFRWavefrontObject;III)V";
    *///?}

    @org.spongepowered.asm.mixin.Shadow
    //? if >=26 {
    protected abstract void setupTransformsAndSubmit(GunRenderState frame, LocalPlayer player, PoseStack pose, SubmitNodeCollector collector, int light);
    //?} else {
    /*protected abstract void setupTransformsAndSubmit(ItemStack frame, LocalPlayer player, PoseStack pose, SubmitNodeCollector collector, int light);
    *///?}

    // The gun model's FOV (NTM's Camera.calculateHudFov mixin) is worked out before the hand is drawn. A gun whose base
    // FOV follows the aiming (the STG-77: 70 down to 5 degrees as it is raised) takes the aiming's partial tick from
    // interp (NTM NEXT: GunClientState's), which submitFirstPerson sets only later in the frame: the last frame's. Across a tick that is a tick off
    // (up to 16 degrees), one frame ahead and the next behind: the model shook while raised to the eye, the more the
    // frame rate varied (a fight). This frame's, as submitFirstPerson will set it.
    @Inject(method = "adjustHudFov", at = @At("HEAD"))
    private static void ntmarms$hudFovPartial(float fov, org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Float> ci) {
        if (acup.ntmarms.ScopeStandHooks.oldHudFov) return;
        //? if >=26 {
        com.hbm.client.weapon.GunClientState.onHandRendered(acup.ntmarms.NtmClient.partial());
        //?} else {
        /*// 1.21.1: as DE's submitFirstPerson sets it
        var mc = net.minecraft.client.Minecraft.getInstance();
        var e = mc.gameRenderer.getMainCamera().getEntity();
        WeaponItemRenderer.interp = mc.level != null && e != null && mc.level.tickRateManager().isEntityFrozen(e) ? 1F
                : mc.getTimer().getGameTimeDeltaPartialTick(true);
        *///?}
    }

    // the stand (ScopeSmokeStand): the model's FOV as worked out last
    @Inject(method = "adjustHudFov", at = @At("RETURN"))
    private static void ntmarms$hudFovSeen(float fov, org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Float> ci) {
        if (acup.ntmarms.ScopeStandHooks.ON) acup.ntmarms.ScopeStandHooks.hudFov = ci.getReturnValueF();
    }

    @Inject(method = "setupTransformsAndSubmit", at = @At("HEAD"))
    //? if >=26 {
    private void ntmarms$begin(GunRenderState frame, LocalPlayer player, PoseStack pose, SubmitNodeCollector collector, int light, CallbackInfo ci) {
        ItemStack stack = frame.getItemStack();
    //?} else {
    /*private void ntmarms$begin(ItemStack stack, LocalPlayer player, PoseStack pose, SubmitNodeCollector collector, int light, CallbackInfo ci) {
    *///?}
        WeaponItemRenderer self = (WeaponItemRenderer) (Object) this;
        // the gun drawn may not be the one in hand (switching slots: the old one is lowered, the new one raised):
        // its own settings, not the defaults
        acup.ntmarms.Config.select(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        // first time in hand, during its draw animation: read its rest pose first (Arms.measuring)
        if (!Arms.aside() && Config.enabled && !(collector instanceof OtherHandCollector) && !self.isAkimbo(player)) {
            // a pistol with a scope on is held as it is without one
            if (acup.ntmarms.PistolHold.asksBare(stack)) ntmarms$measure(new ItemStack(stack.getItem()), player, pose, light);
            if (acup.ntmarms.NtmClient.playing() && (Config.arms && Arms.needsMeasure(stack.getItem())
                    || acup.ntmarms.PistolHold.asksRest(stack))) ntmarms$measure(stack, player, pose, light);
        }
        //? if >=26 {
        if (!Arms.aside() && Config.enabled && Config.arms && !(collector instanceof OtherHandCollector) && !self.isAkimbo(player)
                && Arms.asksStart(stack.getItem())) {
            PoseStack copy = new PoseStack();
            copy.last().set(pose.last());
            try {
                Arms.start(() -> setupTransformsAndSubmit(frame, player, copy, Arms.NOWHERE, light));
            } catch (RuntimeException e) {
                NtmArms.LOGGER.warn("Could not read where the animation of {} begins", stack.getItem(), e);
            }
        }
        //?}
        NtmArms.current = self;
        NtmArms.currentAkimbo = self.isAkimbo(player);
        if (Config.enabled && !Arms.aside()) NtmArms.checkShot(stack);
        Arms.begin(stack);
        acup.ntmarms.ShellsInHand.begin(stack);
        // the pose before our sway, WalkSprint and NTM's bob: PistolHold places the gun from the hip before them
        // (WalkSprint.moved, taken at setupFirstPerson)
        if (Config.enabled && !Arms.aside()) acup.ntmarms.WalkSprint.base(pose);
        if(Config.enabled && !Arms.aside()) acup.ntmarms.WeaponSway.apply(pose,player,collector instanceof OtherHandCollector);
        if (Config.enabled && !Arms.aside() && !NtmArms.currentAkimbo && !(collector instanceof OtherHandCollector))
            acup.ntmarms.WalkSprint.apply(pose, player, stack);
    }

    @org.spongepowered.asm.mixin.Unique
    private void ntmarms$measure(ItemStack stack, LocalPlayer player, PoseStack pose, int light) {
        PoseStack copy = new PoseStack();
        //? if >=26 {
        copy.last().set(pose.last());
        //?} else {
        /*copy.last().pose().set(pose.last().pose());
        copy.last().normal().set(pose.last().normal());
        *///?}
        Arms.measuring = true;
        try {
            // NTM NEXT's frame asks for the animation at every bus, so the same one gives the gun at rest (measuring)
            //? if >=26 {
            setupTransformsAndSubmit(GunRenderState.extractLocalState(stack, player, acup.ntmarms.NtmClient.partial()), player, copy, Arms.NOWHERE, light);
            //?} else {
            /*setupTransformsAndSubmit(stack, player, copy, Arms.NOWHERE, light);
            *///?}
        } catch (Throwable t) {
            NtmArms.LOGGER.warn("Could not read the rest pose of {}", stack.getItem(), t);
        } finally {
            Arms.measuring = false;
        }
    }

    // NTM's own walking bob (a sway by the vanilla bob) is left out for a gun with walkSway on: WalkSprint does it.
    //? if >=26 {
    @org.spongepowered.asm.mixin.injection.Redirect(method = "setupTransformsAndSubmit", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/entity/ClientAvatarState;getInterpolatedBob(F)F"))
    private float ntmarms$bob(net.minecraft.client.entity.ClientAvatarState state, float partial) {
        if (acup.ntmarms.WalkSprint.bobOff()) return 0F;
        return state.getInterpolatedBob(partial);
    }
    //?} else {
    /*// 1.21.1: DE lerps the player's oBob and bob itself, the third Mth.lerp there (after xBob's and yBob's)
    @org.spongepowered.asm.mixin.injection.Redirect(method = "setupTransformsAndSubmit", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/Mth;lerp(FFF)F", ordinal = 2))
    private float ntmarms$bob(float partial, float from, float to) {
        if (acup.ntmarms.WalkSprint.bobOff()) return 0F;
        return net.minecraft.util.Mth.lerp(partial, from, to);
    }
    *///?}

    // Два штатных поворота отставания NTM заменены целиком, а не сложены с новым движением.
    @org.spongepowered.asm.mixin.injection.ModifyArg(method = "setupTransformsAndSubmit", at = @At(value = "INVOKE",
            target = "Lcom/mojang/math/Axis;rotationDegrees(F)Lorg/joml/Quaternionf;", ordinal = 0), index = 0)
    private float ntmarms$replacePitchLag(float original) {
        if(Config.enabled)acup.ntmarms.Wiring.checks().weaponLag(0);
        return Config.enabled ? 0F : original;
    }

    @org.spongepowered.asm.mixin.injection.ModifyArg(method = "setupTransformsAndSubmit", at = @At(value = "INVOKE",
            target = "Lcom/mojang/math/Axis;rotationDegrees(F)Lorg/joml/Quaternionf;", ordinal = 1), index = 0)
    private float ntmarms$replaceYawLag(float original) {
        if(Config.enabled)acup.ntmarms.Wiring.checks().weaponLag(0);
        return Config.enabled ? 0F : original;
    }

    //? if >=26 {
    private static final String SETUP = "Lcom/hbm/render/item/weapon/sedna/WeaponItemRenderer;setupFirstPerson"
            + "(Lcom/hbm/render/item/weapon/sedna/GunRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;)V";
    //?} else {
    /*private static final String SETUP = "Lcom/hbm/render/item/weapon/sedna/WeaponItemRenderer;setupFirstPerson"
            + "(Lnet/minecraft/world/item/ItemStack;Lcom/mojang/blaze3d/vertex/PoseStack;)V";
    *///?}

    @Inject(method = "setupTransformsAndSubmit", at = @At(value = "INVOKE", target = SETUP))
    //? if >=26 {
    private void ntmarms$camera(GunRenderState frame, LocalPlayer player, PoseStack pose, SubmitNodeCollector collector, int light, CallbackInfo ci) {
    //?} else {
    /*private void ntmarms$camera(ItemStack stack, LocalPlayer player, PoseStack pose, SubmitNodeCollector collector, int light, CallbackInfo ci) {
    *///?}
        Arms.cameraFrame(pose);
        acup.ntmarms.WalkSprint.setup(pose);
        acup.ntmarms.PistolHold.setup();
    }

    @Inject(method = "setupTransformsAndSubmit", at = @At(value = "INVOKE", target = RENDER, shift = At.Shift.AFTER))
    //? if >=26 {
    private void ntmarms$arms(GunRenderState frame, LocalPlayer player, PoseStack pose, SubmitNodeCollector collector, int light, CallbackInfo ci) {
        ItemStack stack = frame.getItemStack();
    //?} else {
    /*private void ntmarms$arms(ItemStack stack, LocalPlayer player, PoseStack pose, SubmitNodeCollector collector, int light, CallbackInfo ci) {
    *///?}
        Arms.end(stack, collector, light, Config.enabled && !Arms.aside() && !NtmArms.currentAkimbo && !(collector instanceof OtherHandCollector));
    }

    @Inject(method = PART, at = @At("HEAD"))
    private static void ntmarms$part(SubmitNodeCollector collector, PoseStack pose, RenderType type, HFRWavefrontObject model, int part, int light, int color, CallbackInfo ci) {
        if (NtmArms.current == null) return;
        acup.ntmarms.ShellsInHand.bring(pose, model, part);
        Arms.part(pose, model, part);
        acup.ntmarms.ShellsInHand.part(collector, pose, type, model, part, light, color);
    }

    // Spring kick in the gun's frame, after NTM placed the gun and before it draws the model.
    @Inject(method = "setupTransformsAndSubmit", at = @At(value = "INVOKE", target = RENDER))
    //? if >=26 {
    private void ntmarms$kick(GunRenderState frame, LocalPlayer player, PoseStack pose, SubmitNodeCollector collector, int light, CallbackInfo ci) {
        ItemStack stack = frame.getItemStack();
    //?} else {
    /*private void ntmarms$kick(ItemStack stack, LocalPlayer player, PoseStack pose, SubmitNodeCollector collector, int light, CallbackInfo ci) {
    *///?}
        Arms.aimFrame(pose);
        if (Config.enabled && !Arms.aside()) {
            Vector3f pivot = new Vector3f();
            float size = Arms.kickFrame(stack.getItem(), pivot);
            if (size > 0F) ModelRecoil.apply(pose, size, pivot);
        }
        Arms.gunFrame(pose);
    }

    // Muzzle smoke: NTM fades each smoke node by a fixed step until it is no longer above zero, so the alpha ends
    // slightly negative, and a negative alpha turns into a nearly opaque colour (the widest, oldest smoke at the top
    // flashes white, spreading downward). Clamp it at zero.
    @Inject(method = "renderSmokeNodes", at = @At("HEAD"))
    private static void ntmarms$smoke(SubmitNodeCollector collector, PoseStack pose, java.util.List<SmokeNode> nodes, double scale, int light, CallbackInfo ci) {
        // the muzzle of the gun in the player's hands: the player's own tracers start there
        if (NtmArms.current != null && !Arms.aside()) acup.ntmarms.Tracers.muzzle(pose);
        if (!Config.enabled) return;
        try {
            for (SmokeNode node : nodes) if (node.alpha < 0.0) node.alpha = 0.0;
        } catch (java.util.ConcurrentModificationException e) {
            // the list changed under us (game tick); next frame clamps the rest
        }
    }

    // Muzzle smoke width (smokeWidth): the scale argument is the smoke's width.
    @org.spongepowered.asm.mixin.injection.ModifyVariable(method = "renderSmokeNodes", at = @At("HEAD"), argsOnly = true)
    private static double ntmarms$smokeWidth(double scale) {
        return Config.enabled && NtmArms.current != null ? scale * Config.smokeWidth : scale;
    }

    @Inject(method = "setupTransformsAndSubmit", at = @At("RETURN"))
    //? if >=26 {
    private void ntmarms$end(GunRenderState frame, LocalPlayer player, PoseStack pose, SubmitNodeCollector collector, int light, CallbackInfo ci) {
        ItemStack stack = frame.getItemStack();
    //?} else {
    /*private void ntmarms$end(ItemStack stack, LocalPlayer player, PoseStack pose, SubmitNodeCollector collector, int light, CallbackInfo ci) {
    *///?}
        NtmArms.current = null;
        if (Arms.measuring) {
            // a pistol drawn for the first time has its hip place from the draw's first frame, not from the first after it
            acup.ntmarms.PistolHold.placed(stack.getItem());
            return;
        }
        if (Arms.starting) return;
        acup.ntmarms.WalkSprint.gunPlaced(stack.getItem());
        acup.ntmarms.PistolHold.placed(stack.getItem());
        var held = player.getMainHandItem().getItem();
        Config.select(held instanceof GunBaseNTItem ? net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(held).toString() : null);
    }

    // Hip-fire position (HipPlace). NTM NEXT places its guns by a step of their description: MixinGunAim, MixinGunAimBy.
    //? if <26 {
    /*@Inject(method = "standardAimingTransform", at = @At("HEAD"), cancellable = true)
    private static void ntmarms$hip(ItemStack stack, PoseStack pose, double sX, double sY, double sZ, double aX, double aY, double aZ, CallbackInfo ci) {
        if (acup.ntmarms.HipPlace.placed(stack, pose, sX, sY, sZ, aX, aY, aZ)) ci.cancel();
    }
    *///?}
}
