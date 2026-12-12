package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.entity.EntityLivingBase;

// Client: the yaw the server sent last and the ticks left to turn to it (BotAnimator: the aim does not step)
@Mixin(EntityLivingBase.class)
public interface MixinBotYaw extends acup.gunfeel.ai.client.BotAnimator.Yaw {
    @Override
    @Accessor("newRotationYaw")
    double gunfeel$newYaw();

    @Override
    @Accessor("newPosRotationIncrements")
    int gunfeel$newSteps();
}
