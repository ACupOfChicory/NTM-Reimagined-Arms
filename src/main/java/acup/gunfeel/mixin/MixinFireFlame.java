package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm.client.particle.ParticleFlamethrower;

import acup.gunfeel.fire.VoxelFire;
import dev.engine_room.flywheel.api.visual.EffectVisual;
import dev.engine_room.flywheel.api.visualization.VisualizationContext;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
// 1.21.1: NTM's flame is DE's own SingleQuadParticle
//? if >=26 {
import net.minecraft.client.particle.SingleQuadParticle;
//?} else {
/*import com.hbm.backport.client.particle.SingleQuadParticle;
*///?}
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

// NTM's flame particle with NTM's fire as cubes (VoxelFire): one the server put into a burning living thing is not
// drawn (the thing burns with cubes) and goes at once, as one off a flamethrower's bullet (FireStream draws the stream).
// Not drawn: an empty Flywheel visual (it still owns its visual) and no vanilla quad when Flywheel is not there
@Mixin(value = ParticleFlamethrower.class, remap = false)
public abstract class MixinFireFlame extends SingleQuadParticle {
    @Shadow
    @Final
    public int type;

    @Unique
    private boolean gunfeel$hidden;

    protected MixinFireFlame(ClientLevel level, double x, double y, double z, TextureAtlasSprite sprite) {
        super(level, x, y, z, sprite);
    }

    @Inject(method = "<init>", at = @At("TAIL"))
    private void gunfeel$fireBorn(CallbackInfo ci) {
        if (!VoxelFire.replacing()) return;
        if (VoxelFire.hideAll() || VoxelFire.streaming > 0 && VoxelFire.drawingCubes()
                || VoxelFire.composing == 0 && VoxelFire.serverFlame(this.level, this.x, this.y, this.z, this.type)) {
            gunfeel$hidden = true;
            this.remove();
        } else if (acup.gunfeel.ParticleStandHooks.ON) VoxelFire.ntmFlameShown();
    }

    @Inject(method = "visualize", at = @At("HEAD"), cancellable = true)
    private void gunfeel$fireNoVisual(VisualizationContext context, float partialTick, CallbackInfoReturnable<EffectVisual<?>> cir) {
        if (gunfeel$hidden) cir.setReturnValue(new EffectVisual<ParticleFlamethrower>() {
            @Override
            public void update(float partial) {
            }

            @Override
            public void delete() {
            }
        });
    }

    @Inject(method = "extract", at = @At("HEAD"), cancellable = true)
    private void gunfeel$fireNoQuad(QuadParticleRenderState state, Camera camera, float partialTick, CallbackInfo ci) {
        if (gunfeel$hidden) ci.cancel();
    }
}
