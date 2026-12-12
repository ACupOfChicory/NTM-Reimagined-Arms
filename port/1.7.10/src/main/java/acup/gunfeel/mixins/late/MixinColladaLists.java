package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.animloader.ColladaLoader;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;

import acup.gunfeel.DrawCapture;
import net.minecraft.client.renderer.Tessellator;

// NTM's animated model keeps its triangles in display lists alone: those of each list kept beside it as it is made
@Mixin(value = ColladaLoader.class, remap = false)
public abstract class MixinColladaLists {
    @WrapOperation(method = "parseGeometry", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL11;glNewList(II)V"))
    private static void gunfeel$list(int list, int mode, Operation<Void> begin, @Share("list") LocalIntRef kept) {
        kept.set(list);
        begin.call(list, mode);
    }

    @WrapOperation(method = "parseGeometry", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/Tessellator;draw()I", remap = true))
    private static int gunfeel$vertices(Tessellator tessellator, Operation<Integer> draw, @Share("list") LocalIntRef kept) {
        DrawCapture.keep(kept.get(), tessellator);
        return draw.call(tessellator);
    }
}
