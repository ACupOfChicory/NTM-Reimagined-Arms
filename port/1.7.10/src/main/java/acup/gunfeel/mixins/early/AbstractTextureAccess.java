package acup.gunfeel.mixins.early;

// A texture's GL number without one being made (TextureNames).

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.renderer.texture.AbstractTexture;

@Mixin(AbstractTexture.class)
public interface AbstractTextureAccess {
    @Accessor("glTextureId")
    int gunfeel$id();
}
