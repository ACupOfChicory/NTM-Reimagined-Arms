package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.particle.casing.Casing;

import acup.ntmarms.CasingCull;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;

// NTM's spent casings: their bodies in the frame and near only, at most Config.casingMax (CasingCull), drawn by the
// GPU in one draw a part (CasingInstances); their smoke as NTM draws it. NTM keeps the frame's casings in arrays and
// draws all their bodies in one call: those it is not to draw are taken out of the arrays before it.
@Mixin(targets = "com.hbm.particle.CasingParticleGroup$Frame", remap = false)
public abstract class MixinCasingDraw {
    @Shadow
    @Final
    private RenderType meshType;
    @Shadow
    @Final
    private int[][] parts;
    @Shadow
    private Casing[] casings;
    @Shadow
    private float[] poses;
    @Shadow
    private int[] lights;
    @Shadow
    private int meshCount;

    @Inject(method = "submit", at = @At("HEAD"))
    private void ntmarms$bodies(SubmitNodeCollector collector, CameraRenderState camera, CallbackInfo ci) {
        meshCount = CasingCull.keep(casings, poses, lights, meshCount, parts, meshType, camera);
        acup.ntmarms.gl54.Gl54CaseModel.submit(collector);
    }
}
