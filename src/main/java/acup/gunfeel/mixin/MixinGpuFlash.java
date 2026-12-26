package acup.gunfeel.mixin;

import java.util.ArrayList;
import java.util.List;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.client.render.GunItemRenderer;
import com.hbm.client.render.flywheel.GunItemVisual;
import com.hbm.render.item.weapon.sedna.MuzzleFlash;
import com.hbm.render.loader.UnitQuad;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mojang.blaze3d.vertex.PoseStack;

import acup.gunfeel.smoke.client.GpuFlashes;

// The muzzle flash of a gun Flywheel draws: none under water, as in MixinMuzzleFlash, and the quads NTM places, for the
// smoke behind them (GpuFlashes).
@Mixin(targets = "com.hbm.client.render.flywheel.GunItemVisual$Flash", remap = false)
public abstract class MixinGpuFlash {
    @Shadow
    @Final
    private GunItemRenderer.BakedMuzzle muzzle;
    @Shadow
    @Final
    private PoseStack.Pose muzzlePose;
    @Shadow
    private int argb;
    @Unique
    private GunItemVisual gunfeel$visual;
    @Unique
    private List<GpuFlashes.Quad> gunfeel$quads;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void gunfeel$of(GunItemVisual visual, GunItemRenderer.BakedMuzzle muzzle, CallbackInfo ci) {
        gunfeel$visual = visual;
        gunfeel$quads = new ArrayList<>();
    }

    @Inject(method = "write", at = @At("HEAD"))
    private void gunfeel$start(Matrix4fc pose, GunItemRenderer.Shot shot, CallbackInfo ci) {
        gunfeel$quads.clear();
    }

    // placed no quads, NTM hides the ones it has
    @WrapWithCondition(method = "write", at = @At(value = "INVOKE",
            target = "Lcom/hbm/render/item/weapon/sedna/MuzzleFlash;quads(DDLorg/joml/Matrix4f;Lcom/hbm/render/loader/UnitQuad$Visitor;)V"))
    private boolean gunfeel$dry(MuzzleFlash kind, double fire, double length, Matrix4f scratch, UnitQuad.Visitor to) {
        return !GpuFlashes.underWater(gunfeel$visual, muzzlePose);
    }

    @Inject(method = "accept", at = @At("HEAD"))
    private void gunfeel$quad(UnitQuad quad, Matrix4fc matrix, CallbackInfo ci) {
        // NTM's matrix is one for all its quads
        if (GpuFlashes.wanted(muzzle.kind())) gunfeel$quads.add(new GpuFlashes.Quad(quad, new Matrix4f(matrix)));
    }

    @Inject(method = "write", at = @At("RETURN"))
    private void gunfeel$placed(Matrix4fc pose, GunItemRenderer.Shot shot, CallbackInfo ci) {
        GpuFlashes.placed(this, gunfeel$visual, muzzle.kind(), muzzlePose, argb, gunfeel$quads);
    }
}
