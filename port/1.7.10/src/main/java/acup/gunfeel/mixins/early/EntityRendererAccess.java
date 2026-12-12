package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.client.renderer.EntityRenderer;

/** The world's field of view (GunAtWall): degrees, with the setting or 70 without it. */
@Mixin(EntityRenderer.class)
public interface EntityRendererAccess {
    @Invoker("getFOVModifier")
    float gunfeel$fov(float partial, boolean setting);
}
