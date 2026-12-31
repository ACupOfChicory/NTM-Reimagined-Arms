package acup.ntmarms.mixin;

import com.hbm.entity.projectile.BulletBaseMK4Entity;
import com.hbm.items.weapon.sedna.BulletConfig;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value=BulletConfig.class,remap=false)
public abstract class MixinHeadDamage {
    //? if >=26 {
    // the living target's hurt; the same lambda's other hurt is an entity's that is not alive
    @Redirect(method={"lambda$static$2","lambda$static$3"},at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/LivingEntity;hurtServer(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;F)Z"),require=2)
    private static boolean ntmarms$beamZones(LivingEntity target,net.minecraft.server.level.ServerLevel level,DamageSource source,float damage,
            com.hbm.entity.projectile.BulletBeamBaseEntity bullet,HitResult impact) {
        float multiplier=acup.ntmarms.HeadDamage.beamMultiplier(target,impact);
        return acup.ntmarms.HeadDamage.attack(target,damage,multiplier,d->target.hurtServer(level,source,d));
    }
    @Redirect(method="lambda$static$1",at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/LivingEntity;hurtServer(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;F)Z"),require=1)
    private static boolean ntmarms$head(LivingEntity target,net.minecraft.server.level.ServerLevel level,DamageSource source,float damage,
            BulletBaseMK4Entity bullet,HitResult impact) {
        float base=acup.ntmarms.HeadDamage.base(bullet,target,impact,damage);
        return acup.ntmarms.HeadDamage.attack(target,base,acup.ntmarms.HeadDamage.multiplier(bullet,target),d->target.hurtServer(level,source,d));
    }
    //?} else {
    /*@Redirect(method={"lambda$static$2","lambda$static$3"},at=@At(value="INVOKE",target="Lcom/hbm/util/EntityDamageUtil;attackEntityFromNT(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/damagesource/DamageSource;FZZDFF)Z"),require=2)
    private static boolean ntmarms$beamZones(LivingEntity target,DamageSource source,float damage,boolean first,boolean second,double knockback,float threshold,float piercing,
            com.hbm.entity.projectile.BulletBeamBaseEntity bullet,HitResult impact) {
        float multiplier=acup.ntmarms.HeadDamage.beamMultiplier(target,impact);
        return acup.ntmarms.HeadDamage.attack(target,damage,multiplier,
                d->com.hbm.util.EntityDamageUtil.attackEntityFromNT(target,source,d,first,second,knockback,threshold,piercing));
    }
    @Redirect(method="lambda$static$1",at=@At(value="INVOKE",target="Lcom/hbm/util/EntityDamageUtil;attackEntityFromNT(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/damagesource/DamageSource;FZZDFF)Z"),require=1)
    private static boolean ntmarms$head(LivingEntity target,DamageSource source,float damage,boolean first,boolean second,double knockback,float threshold,float piercing,
            BulletBaseMK4Entity bullet,HitResult impact) {
        float base=acup.ntmarms.HeadDamage.base(bullet,target,impact,damage);
        return acup.ntmarms.HeadDamage.attack(target,base,acup.ntmarms.HeadDamage.multiplier(bullet,target),
                d->com.hbm.util.EntityDamageUtil.attackEntityFromNT(target,source,d,first,second,knockback,threshold,piercing));
    }
    *///?}
}
