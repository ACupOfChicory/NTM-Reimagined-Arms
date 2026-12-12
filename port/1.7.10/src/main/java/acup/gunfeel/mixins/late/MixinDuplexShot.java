package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import com.hbm.items.weapon.sedna.factory.Lego;
import com.hbm.render.anim.AnimationEnums.GunAnimation;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.ammo.Duplex;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

// A duplex round's two bullets (Duplex): the first of a shot is held as the shot's front one, the
// second is set behind the first, off its heading by DuplexRule's angle, as it is added to the world (after every
// change made to it as it was made: an AI bot's lean, the click's aim)
@Mixin(value = Lego.class, remap = false)
public abstract class MixinDuplexShot {
    @Inject(method = "doStandardFire", at = @At("HEAD"), require = 1)
    private static void gunfeel$duplexStart(ItemStack stack, ItemGunBaseNT.LambdaContext ctx, GunAnimation anim, int receiver, boolean calcWear,
            CallbackInfo ci) {
        Duplex.shotStart();
    }

    // and none held after it (a bullet left unpaired is not kept)
    @Inject(method = "doStandardFire", at = @At("RETURN"), require = 1)
    private static void gunfeel$duplexEnd(ItemStack stack, ItemGunBaseNT.LambdaContext ctx, GunAnimation anim, int receiver, boolean calcWear,
            CallbackInfo ci) {
        Duplex.shotStart();
    }

    @WrapOperation(method = "doStandardFire", require = 3, at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/world/World;spawnEntityInWorld(Lnet/minecraft/entity/Entity;)Z"))
    private static boolean gunfeel$duplexRear(World level, Entity e, Operation<Boolean> op) {
        Duplex.place(e);
        return op.call(level, e);
    }
}
