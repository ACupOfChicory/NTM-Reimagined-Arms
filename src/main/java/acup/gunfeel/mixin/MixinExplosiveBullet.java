package acup.gunfeel.mixin;

import com.hbm.entity.projectile.BulletBaseMK4Entity;
import acup.gunfeel.ExplosiveDamage;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value=BulletBaseMK4Entity.class,remap=false)
public abstract class MixinExplosiveBullet {
    @Unique private boolean gunfeel$impactSent;
    @Redirect(method="onImpact",at=@At(value="INVOKE",target="Ljava/util/function/BiConsumer;accept(Ljava/lang/Object;Ljava/lang/Object;)V",ordinal=0),require=1)
    private void gunfeel$impact(BiConsumer<Object,Object> callback,Object bullet,Object hit){
        // in water: b75_inc's small blast, nothing set alight (WaterImpact); not a heavy round's hole
        var water=acup.gunfeel.water.WaterImpact.lambda((BulletBaseMK4Entity)bullet,(HitResult)hit);
        if(water!=null){ExplosiveDamage.impact(water,(BulletBaseMK4Entity)bullet,(HitResult)hit,false);return;}
        gunfeel$impactSent |= ExplosiveDamage.impact(callback,(BulletBaseMK4Entity)bullet,(HitResult)hit,!gunfeel$impactSent);
    }
    @Redirect(method="tick",at=@At(value="INVOKE",target="Ljava/util/function/Consumer;accept(Ljava/lang/Object;)V"),require=1)
    private void gunfeel$update(Consumer<Object> callback,Object bullet){ExplosiveDamage.update(callback,(BulletBaseMK4Entity)bullet);}
}
