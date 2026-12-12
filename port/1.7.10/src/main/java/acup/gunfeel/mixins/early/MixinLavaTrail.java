package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.gas.client.WpSparks;
import net.minecraft.client.particle.EntityLavaFX;
import net.minecraft.world.World;

// The burning phosphorus' sparks (WpSparks) let out no smoke as they fly: vanilla's lava spark, made while WpSparks
// makes one, is marked a spark, and its tick's smoke is not let out. Lava's own sparks and any other mod's keep their
// smoke. Should the tick change (another mod's), nothing here applies and the sparks smoke as lava's.
@Mixin(EntityLavaFX.class)
public abstract class MixinLavaTrail {
    @Unique
    private final boolean gunfeel$spark = WpSparks.making();

    @WrapOperation(method = "onUpdate", require = 0,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;spawnParticle(Ljava/lang/String;DDDDDD)V"))
    private void gunfeel$trail(World world, String smoke, double x, double y, double z, double vx, double vy, double vz, Operation<Void> add) {
        if (!gunfeel$spark) add.call(world, smoke, x, y, z, vx, vy, vz);
    }
}
