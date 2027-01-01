package acup.ntmarms.mixin.mc;

import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;

// a layer of the terrain, drawn by the game or by Sodium, which puts its own in place of this method (GlassAhead)
@Mixin(LevelRenderer.class)
public interface LevelRendererAccess {
    @Invoker("renderSectionLayer")
    void ntmarms$renderSectionLayer(RenderType layer, double x, double y, double z, Matrix4f view, Matrix4f projection);
}
