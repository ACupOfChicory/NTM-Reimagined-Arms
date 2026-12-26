package acup.gunfeel.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import acup.gunfeel.ai.client.BotFlywheel;
import net.minecraft.world.entity.Entity;

// A mob the AI drives gets no visual of Flywheel's (CrankShaft's Vanillate draws vanilla's mobs by code of its own): its
// renderer draws it, in the bots' pose (BotFlywheel). Every question Flywheel asks about a mob goes through this one.
@Pseudo
@Mixin(targets = "dev.engine_room.flywheel.lib.visualization.VisualizationHelper", remap = false)
public abstract class MixinBotVisualizer {
    @Inject(method = "getVisualizer(Lnet/minecraft/world/entity/Entity;)Ldev/engine_room/flywheel/api/visualization/EntityVisualizer;",
            at = @At("HEAD"), cancellable = true)
    private static void gunfeel$bot(Entity entity, CallbackInfoReturnable<Object> ci) {
        if (BotFlywheel.drawnByRenderer(entity)) ci.setReturnValue(null);
    }
}
