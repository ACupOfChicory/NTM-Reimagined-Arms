package acup.ntmarms.mixins.early;

// The size of a texture drawn into by code (RenderedMesh).

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.renderer.texture.DynamicTexture;

@Mixin(DynamicTexture.class)
public interface DynamicTextureAccess {
    @Accessor("width")
    int ntmarms$width();

    @Accessor("height")
    int ntmarms$height();
}
