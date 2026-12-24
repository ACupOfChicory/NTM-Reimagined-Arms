package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;

import com.hbm.entity.mob.EntityCreeperNuclear;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import acup.gunfeel.nuke.MiniNukeCloud;

import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.event.EventHooks;

// Server: a nuclear creeper's blast. A charged one sends its muke before its MK5 blast (radius 50) starts: the radius
// given first, for MiniNukeCloud to size the cloud by. With the mob griefing off NTM's blast changes no block, and its
// ground is not laid waste either. Not applied: a charged one's cloud takes the Fat Mine's size, and a creeper lays the
// ground waste whatever the griefing is.
@Mixin(value = EntityCreeperNuclear.class, remap = false)
public abstract class MixinMiniNukeCreeper {
    @WrapMethod(method = "detonate(Lnet/minecraft/server/level/ServerLevel;)V")
    private void gunfeel$blast(ServerLevel level, Operation<Void> original) {
        EntityCreeperNuclear self = (EntityCreeperNuclear) (Object) this;
        if (self.isPowered()) MiniNukeCloud.hint(level, self.getX(), self.getY() + 0.5, self.getZ(), 50F);
        MiniNukeCloud.mobBlast(EventHooks.canEntityGrief(level, self), () -> original.call(level));
    }
}
