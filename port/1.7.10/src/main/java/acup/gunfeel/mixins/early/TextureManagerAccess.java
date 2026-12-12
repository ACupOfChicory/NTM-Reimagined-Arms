package acup.gunfeel.mixins.early;

// The textures the game has loaded, by name (TextureNames).

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.util.ResourceLocation;

@Mixin(TextureManager.class)
public interface TextureManagerAccess {
    @Accessor("mapTextureObjects")
    Map<ResourceLocation, Object> gunfeel$textures();
}
