package acup.gunfeel.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import acup.gunfeel.ai.AiPose;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
//? if >=26 {
import net.minecraft.world.entity.monster.zombie.Drowned;
//?} else {
/*import net.minecraft.world.entity.monster.Drowned;
*///?}

// Any other mob in the crawling pose is seen lying (Entity.isVisuallySwimming asks for the pose); a drowned only while it
// swims, so one the AI lies down would stay on its feet.
@Mixin(Drowned.class)
public abstract class MixinBotDrownedLies {
    @ModifyReturnValue(method = "isVisuallySwimming", at = @At("RETURN"))
    private boolean gunfeel$lies(boolean swims) {
        LivingEntity self = (LivingEntity) (Object) this;
        return swims || self.hasPose(Pose.SWIMMING) && AiPose.bot(self);
    }
}
