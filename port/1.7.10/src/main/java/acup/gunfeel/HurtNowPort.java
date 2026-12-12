package acup.gunfeel;

import org.jspecify.annotations.Nullable;

import com.hbm.util.DamageResistanceHandler;

import acup.gunfeel.gas.GasServer;
import acup.gunfeel.gas.GasServerBase;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.HurtNow;
import acup.gunfeel.host.NtmGuns;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.DamageSource;

/** The game's current hit for core; each system keeps its version reads. */
final class HurtNowPort implements HurtNow {
    private static final class Guns {
        static final NtmGuns GUNS = CoreServices.load(NtmGuns.class, NtmGuns.NONE);
    }

    @Override public boolean gas() { return GasServerBase.gasNow(); }

    @Override
    public int reach(Object hurt) {
        Entity by = ((DamageSource) hurt).getEntity();
        return by instanceof EntityLivingBase ? Guns.GUNS.reach(EntityBody.of(by), Body.MAIN_HAND) : 0;
    }

    @Override
    public float schemeDrain(Body b, Object hurt) {
        return BalanceFinal.drain((EntityLivingBase) EntityBody.entity(b), (DamageSource) hurt);
    }

    @Override public boolean onHead(Body b) { return HeadDamage.onHead((EntityLivingBase) EntityBody.entity(b)); }
    @Override public float corrosion(Body b) { return GasServer.corrosion((EntityLivingBase) EntityBody.entity(b)); }

    @Override
    public float @Nullable [] floorExtra(Object hurt, boolean blast) {
        return BalanceGunsBase.extra(BalanceArmorBase.floorShotOf(hurt, blast));
    }

    /** NTM 1.7.10 keeps one for the whole game while its hurt runs, not one a creature (MixinNestedPierce) */
    @Override
    public float ntmPierce(Body b, int which) {
        switch (which) {
            case PIERCE_DT: return DamageResistanceHandler.currentPDT;
            case PIERCE_DR: return DamageResistanceHandler.currentPDR;
            default: throw new IllegalArgumentException("no pierce " + which);
        }
    }

    @Override public float headMultiplier() { return ModelHeads.multiplier(true, false); }
    @Override public float floorOf(Object direct, int tier) { return BalanceGunsBase.floorOf(direct, tier); }
    @Override public float @Nullable [] underOf(Object direct, int tier) { return BalanceGunsBase.underOf(direct, tier); }
}
