package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.entity.grenade.EntityGrenadeUniversal;
import com.hbm.items.weapon.grenade.ItemGrenadeFilling;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.gas.WpSmoke;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.IMessage;

// Server: NTM's white phosphorus hand grenade (its filling's explosion, the lambda of its sixth: the only one sending
// "haze") lets this mod's white smoke out in place of its hazes (the blast, the fire on the ground and the blocks set
// alight as they were). With smoke off, or the spot shut in, the hazes go.
@Mixin(value = ItemGrenadeFilling.class, remap = false)
public abstract class MixinWpGrenade {
    @WrapOperation(method = "lambda$static$6", at = @At(value = "INVOKE",
            target = "Lcom/hbm/handler/threading/PacketThreading;createAllAroundThreadedPacket(Lcpw/mods/fml/common/network/simpleimpl/IMessage;Lcpw/mods/fml/common/network/NetworkRegistry$TargetPoint;)V"))
    private static void gunfeel$smoke(IMessage haze, NetworkRegistry.TargetPoint around, Operation<Void> original, EntityGrenadeUniversal grenade) {
        if (!WpSmoke.haze(grenade)) original.call(haze, around);
    }
}
