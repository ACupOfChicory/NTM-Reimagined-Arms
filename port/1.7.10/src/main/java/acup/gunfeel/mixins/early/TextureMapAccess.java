package acup.gunfeel.mixins.early;

import java.util.Map;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;

/** The sprites on an atlas by name (BlockSprites). */
@Mixin(TextureMap.class)
public interface TextureMapAccess {
    @Accessor("mapUploadedSprites")
    Map<String, TextureAtlasSprite> gunfeel$sprites();
}
