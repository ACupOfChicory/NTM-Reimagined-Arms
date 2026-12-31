package acup.ntmarms.mixin;

import com.hbm.explosion.vanillant.ComposableExplosion;
import com.hbm.explosion.vanillant.standard.WeaponExplosionEntityProcessor;
import com.hbm.lib.ModDamageTypes;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import acup.ntmarms.ExplosiveDamage;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.damagesource.DamageSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

// 1.21.1 has a mixin of its own (its processor hurts through EntityDamageUtil)
@Mixin(value=WeaponExplosionEntityProcessor.class,remap=false)
public abstract class MixinExplosiveProcessor implements ExplosiveDamage.Processor {
    @Shadow @Final private float damage;
    @Shadow private ResourceKey<DamageType> damageType;
    @Shadow private float pierceThreshold;
    @Shadow private float pierceResistance;
    @Override public boolean ntmarms$explosive(){return damageType==ModDamageTypes.EXPLOSIVE;}
    @Unique private ExplosiveDamage.Blast ntmarms$blast;
    @Unique private ComposableExplosion ntmarms$explosion;
    @Override public void ntmarms$bind(ComposableExplosion explosion){ntmarms$explosion=explosion;ntmarms$blast=ExplosiveDamage.bind(explosion,damage);}
    @Override public ExplosiveDamage.Blast ntmarms$blast(){return ntmarms$blast;}
    // the source NTM has made carries its piercing already: the processor's own numbers go on, or a shot's additions
    // would be on them twice (NtmHurt)
    @WrapOperation(method="attack",at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/LivingEntity;hurtServer(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;F)Z"),require=1)
    private boolean ntmarms$damage(LivingEntity target,ServerLevel level,DamageSource source,float amount,Operation<Boolean> original){
        boolean explosive=ntmarms$explosive();
        // a rocket's direct hit (before damage() pays its contact share): its power on tier 7 (balanceBlastPowerRocketHigh)
        boolean rocketDirect=ExplosiveDamage.rocketDirect(ntmarms$blast,target);
        // the scheme's ladder (BalanceFinal.blastAt): the round struck the target, known before damage() pays its contact
        boolean struck=ExplosiveDamage.struck(ntmarms$blast,target);
        // an explosive cartridge that struck something else: its whole blast
        boolean near=ExplosiveDamage.near(ntmarms$blast,target,struck,explosive);
        float total=near?amount:ExplosiveDamage.damage(ntmarms$blast,target,amount);
        // the blast's parts' multiplier (BlastParts, armed by the hurt around this call) on the blast's share alone, not
        // on an explosive bullet's hit on the target (ExplosiveDamage: its contact share); a turret's round's on a mob is whole
        float area=near || ntmarms$blast==null || ExplosiveDamage.ntms(ntmarms$blast,target)?total:ExplosiveDamage.area(amount),m=acup.ntmarms.BlastParts.multiplier(target);
        // a weapon's blast hits the combat sets stronger (BalanceArmor.blastPower): a launcher's round or a blast of
        // no bullet (hand grenades); not an explosive bullet's
        // (a blast with no bound bullet inside a bullet's impact is that bullet's: a launcher's round's or not)
        boolean weapon=explosive && (ntmarms$blast!=null ? ExplosiveDamage.launched(ntmarms$blast) : ExplosiveDamage.launchedNow());
        // an explosive bullet's blast (inside a bullet's impact, not a launcher's round), or a gun's blast of another
        // class (the Tesla Cannon's, electric): squeezed and capped at any raw damage
        boolean bullet=!explosive || ntmarms$blast!=null || ExplosiveDamage.current()!=null;
        // (the ladder's blast has no head nor limb: no parts' multiplier on it)
        return acup.ntmarms.GunHit.blast(()->acup.ntmarms.BalanceFinal.blastAt(ntmarms$explosion,ntmarms$blast,target,struck,explosive,()->
                acup.ntmarms.BalanceArmor.withBlastPower(weapon,rocketDirect,bullet,total,()->{
            if(m!=1F && total>area && total>0 && !acup.ntmarms.BalanceFinal.blastNow(target))
                return acup.ntmarms.HeadDamage.attack(target,total,(area*m+total-area)/total,
                        d->ExplosiveDamage.attack(target,source,d,true,false,0,pierceThreshold,pierceResistance));
            // on the body too: a shot's all the same (the hit marker, HitMarkers)
            return acup.ntmarms.HeadDamage.shot(target,()->ExplosiveDamage.attack(target,source,total,true,false,0,pierceThreshold,pierceResistance));
        })));
    }
}
