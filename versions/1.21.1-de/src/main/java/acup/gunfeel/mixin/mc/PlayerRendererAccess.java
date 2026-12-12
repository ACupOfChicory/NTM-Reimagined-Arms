package acup.gunfeel.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;

// 1.21.1 only (echo): the player renderer's own setting of its model's parts (the skin's layers shown, the pose of the
// arms by the held items), which 1.21.1 keeps private; ArmLayers runs it before the layers, as PlayerRenderer.render
@Mixin(PlayerRenderer.class)
public interface PlayerRendererAccess {
    @Invoker("setModelProperties")
    void gunfeel$setModelProperties(AbstractClientPlayer player);
}
