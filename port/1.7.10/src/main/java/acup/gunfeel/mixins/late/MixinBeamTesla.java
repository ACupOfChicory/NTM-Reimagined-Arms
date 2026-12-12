package acup.gunfeel.mixins.late;

import java.util.List;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.tileentity.machine.TileEntityTesla;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

import acup.gunfeel.BeamServer;
import acup.gunfeel.BeamTurrets;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.DamageSource;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

/**
 * A Tesla arc (the coil, the Tesla and taint crabs, the Tesla armour: TileEntityTesla.zap) reaches a creature where it
 * gets through the blocks by the bullet rules with its damage, and hurts it with what is left (BeamTurrets).
 */
@Mixin(value = TileEntityTesla.class, remap = false)
public abstract class MixinBeamTesla {
    @WrapOperation(method = "zap", at = @At(value = "INVOKE", target = "Lcom/hbm/lib/Library;isObstructed(Lnet/minecraft/world/World;DDDDDD)Z"))
    private static boolean gunfeel$sight(World level, double x, double y, double z, double ex, double ey, double ez, Operation<Boolean> original,
            @Local EntityLivingBase e, @Local(ordinal = 1) List<?> found) {
        if (level.isRemote || !BeamServer.on()) return original.call(level, x, y, z, ex, ey, ez);
        return BeamTurrets.arcBlocked(level, Vec3.createVectorHelper(x, y, z), Vec3.createVectorHelper(ex, ey, ez), BeamTurrets.arc(e, found.size()));
    }

    @WrapOperation(method = "zap", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/entity/EntityLivingBase;attackEntityFrom(Lnet/minecraft/util/DamageSource;F)Z"))
    private static boolean gunfeel$arc(EntityLivingBase e, DamageSource source, float damage, Operation<Boolean> original,
            @Local(argsOnly = true) World level, @Local(argsOnly = true, ordinal = 0) double x, @Local(argsOnly = true, ordinal = 1) double y,
            @Local(argsOnly = true, ordinal = 2) double z, @Local(argsOnly = true) @Nullable Entity from) {
        if (level.isRemote || !BeamServer.on()) return original.call(e, source, damage);
        float left = BeamTurrets.arcHit(level, from, Vec3.createVectorHelper(x, y, z), e, damage);
        return left > 0F && original.call(e, source, left);
    }
}
