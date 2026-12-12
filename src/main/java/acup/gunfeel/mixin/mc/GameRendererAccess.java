package acup.gunfeel.mixin.mc;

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
    void gunfeel$bobView(CameraRenderState camera, PoseStack pose);

    @Invoker("bobHurt")
    void gunfeel$bobHurt(CameraRenderState camera, PoseStack pose);

    @Accessor("featureRenderDispatcher")
    FeatureRenderDispatcher gunfeel$features();
    //?} else {
    /*@Invoker("bobView")
    void gunfeel$bobView(PoseStack pose, float partialTick);

    @Invoker("bobHurt")
    void gunfeel$bobHurt(PoseStack pose, float partialTick);

    // the field of view: the world's with the setting, the hands' without (70 and the same modifiers)
    @Invoker("getFov")
    double gunfeel$fov(net.minecraft.client.Camera camera, float partialTick, boolean useFovSetting);
    *///?}
}
