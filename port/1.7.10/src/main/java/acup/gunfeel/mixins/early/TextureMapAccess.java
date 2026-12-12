package acup.gunfeel.mixins.early;

// The sprites on an atlas, by name (RenderedMesh, BlockModels).

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;

@Mixin(TextureMap.class)
public interface TextureMapAccess {
    @Accessor("mapUploadedSprites")
    Map<String, TextureAtlasSprite> gunfeel$sprites();
}
