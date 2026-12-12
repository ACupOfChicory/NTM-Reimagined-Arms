package acup.gunfeel.mixin;

import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.items.weapon.sedna.factory.XFactoryFlamer;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import acup.gunfeel.fire.FlamerHits;

// a flamer pair's stream lets out NTM's lingering fire: the puddle is the pair's (its burning by the scheme)
@Mixin(value = XFactoryFlamer.class, remap = false)
public abstract class MixinFlamerPuddleSpawn {
    @WrapOperation(method = "spawnFire", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
    private static boolean gunfeel$puddle(Level level, Entity fire, Operation<Boolean> add, EntityBulletBaseMK4 bullet) {
        FlamerHits.puddle(fire, bullet);
        return add.call(level, fire);
    }
}
