package acup.gunfeel.mixin;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import com.hbm.entity.projectile.BulletBaseMK4Entity;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import acup.gunfeel.MeleeHits;
import net.minecraft.world.phys.HitResult;

// A bullet of a Ballistic Gauntlet strikes in the gauntlet's name (MixinMeleeGauntlet); any other knows no shell
@Mixin(value = BulletBaseMK4Entity.class, remap = false)
public abstract class MixinMeleePellet implements MeleeHits.Pellet {
    @Unique
    private @Nullable Object gunfeel$shell;

    @Override
    public void gunfeel$shell(Object shell) {
        gunfeel$shell = shell;
    }

    @WrapMethod(method = "onImpact")
    private void gunfeel$lands(HitResult hit, Operation<Void> impact) {
        if (gunfeel$shell == null) impact.call(hit);
        else MeleeHits.lands(gunfeel$shell, () -> impact.call(hit));
    }
}
