package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.client.render.flywheel.HbmItemVisual;

import acup.ntmarms.smoke.client.GpuFlashes;
import dev.engine_room.flywheel.api.visualization.VisualEmbedding;
import dev.engine_room.flywheel.api.visualization.VisualizationContext;
import net.minecraft.core.Vec3i;

// An item Flywheel draws: where its poses are counted from, and when it is no more seen (GpuFlashes).
@Mixin(value = HbmItemVisual.class, remap = false)
public abstract class MixinItemVisualFlash implements GpuFlashes.Placed {
    @Unique
    private Vec3i ntmarms$origin;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void ntmarms$from(VisualizationContext ctx, CallbackInfo ci) {
        ntmarms$origin = ctx instanceof VisualEmbedding ? null : ctx.renderOrigin();
    }

    @Override
    public Vec3i ntmarms$origin() {
        return ntmarms$origin;
    }

    @Inject(method = {"hide", "delete"}, at = @At("HEAD"))
    private void ntmarms$gone(CallbackInfo ci) {
        GpuFlashes.gone(this);
    }
}
