package acup.gunfeel.mixins.late;

import java.util.List;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.particle.ParticleSpentCasing;
import com.hbm.particle.SpentCasing;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.CasingBody;
import acup.gunfeel.render.RenderFrame1710;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.world.World;
import net.minecraftforge.client.model.IModelCustom;

// NTM's spent casings: the bodies the mod has taken this frame (CasingCull: drawn in one draw a part, or not to be
// seen) are not drawn again by NTM; their smoke is, as NTM draws it.
@Mixin(value = ParticleSpentCasing.class, remap = false)
public abstract class MixinCasingDraw extends EntityFX implements CasingBody {
    @Shadow
    @Final
    private List<?> smokeNodes;
    @Shadow
    @Final
    private SpentCasing config;
    @Shadow
    private boolean setupDeltas;
    @Shadow
    private double prevRenderX;
    @Shadow
    private double prevRenderY;
    @Shadow
    private double prevRenderZ;

    // the frame whose body is taken; frames count from 1
    @Unique
    private long gunfeel$taken;

    protected MixinCasingDraw(World world, double x, double y, double z) {
        super(world, x, y, z);
    }

    @Override
    public SpentCasing gunfeel$config() {
        return config;
    }

    @Override
    public void gunfeel$taken(long frame) {
        gunfeel$taken = frame;
    }

    @Unique
    private boolean gunfeel$isTaken() {
        return gunfeel$taken == RenderFrame1710.PORT.frameNumber();
    }

    // no body and no smoke: nothing of it but the place its smoke is measured from
    @Inject(method = "renderParticle", at = @At("HEAD"), cancellable = true, remap = true)
    private void gunfeel$nothing(Tessellator tessellator, float partial, float x, float y, float z, float tx, float tz, CallbackInfo ci) {
        if (!smokeNodes.isEmpty() || !gunfeel$isTaken()) return;
        prevRenderX = prevPosX + (posX - prevPosX) * partial;
        prevRenderY = prevPosY + (posY - prevPosY) * partial;
        prevRenderZ = prevPosZ + (posZ - prevPosZ) * partial;
        setupDeltas = true;
        ci.cancel();
    }

    @WrapOperation(method = "renderParticle", remap = true, at = @At(value = "INVOKE", remap = false,
            target = "Lnet/minecraftforge/client/model/IModelCustom;renderPart(Ljava/lang/String;)V"))
    private void gunfeel$body(IModelCustom model, String part, Operation<Void> draw) {
        if (!gunfeel$isTaken()) draw.call(model, part);
    }
}
