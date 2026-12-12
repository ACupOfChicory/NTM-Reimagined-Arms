package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.entity.projectile.EntityArtilleryShell;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.gas.WpSmoke;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import net.minecraft.util.MovingObjectPosition;

// Server: NTM's white phosphorus artillery shell (ammo_arty_phosphorus, ItemAmmoArty's sixth) lets this mod's white
// smoke out in place of its mushroom (its second packet, "rbmkmush" within 250 blocks), the burst's flash (the first)
// kept; its blast, shrapnel, fire and phosphorus on the living as they were. With smoke off, or the spot shut in, the
// mushroom as before.
@Mixin(targets = "com.hbm.items.weapon.ItemAmmoArty$6", remap = false)
public abstract class MixinWpArtillery {
    @WrapOperation(method = "onImpact", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lcom/hbm/handler/threading/PacketThreading;createAllAroundThreadedPacket(Lcpw/mods/fml/common/network/simpleimpl/IMessage;Lcpw/mods/fml/common/network/NetworkRegistry$TargetPoint;)V"))
    private void gunfeel$smoke(IMessage mush, NetworkRegistry.TargetPoint around, Operation<Void> original, EntityArtilleryShell shell, MovingObjectPosition mop) {
        if (!WpSmoke.mushroom(shell.worldObj, around.x, around.y, around.z, WpSmoke.ARTILLERY)) original.call(mush, around);
    }
}
