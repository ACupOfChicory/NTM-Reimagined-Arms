package acup.ntmarms.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.GameRenderer;
//? if >=26 {
import org.spongepowered.asm.mixin.gen.Accessor;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.level.CameraRenderState;
//?}

// 1.21.1 (javap, NeoForge 21.1.249): bobView and bobHurt take the pose and the partial tick, not the camera's render
// state; there is no feature dispatcher (the GUI draws straight)
@Mixin(GameRenderer.class)
public interface GameRendererAccess {
    //? if >=26 {
    @Invoker("bobView")
    void ntmarms$bobView(CameraRenderState camera, PoseStack pose);

    @Invoker("bobHurt")
    void ntmarms$bobHurt(CameraRenderState camera, PoseStack pose);

    @Accessor("featureRenderDispatcher")
    FeatureRenderDispatcher ntmarms$features();
    //?} else {
    /*@Invoker("bobView")
    void ntmarms$bobView(PoseStack pose, float partialTick);

    @Invoker("bobHurt")
    void ntmarms$bobHurt(PoseStack pose, float partialTick);

    // the field of view: the world's with the setting, the hands' without (70 and the same modifiers)
    @Invoker("getFov")
    double ntmarms$fov(net.minecraft.client.Camera camera, float partialTick, boolean useFovSetting);
    *///?}
}
