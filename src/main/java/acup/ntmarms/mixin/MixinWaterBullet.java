package acup.ntmarms.mixin;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;

import com.hbm.entity.projectile.BulletBaseMK4Entity;

import acup.ntmarms.water.WaterBullet;
import acup.ntmarms.water.WaterClass;
import acup.ntmarms.water.WaterClasses;
import acup.ntmarms.water.WaterPath;

// Both sides: what an NTM bullet keeps of water between ticks (WaterBullet). Its speed is NTM's × f (BulletWay), so the
// server, the client's bullet and the tracer move it alike; the path in water is worked out in MixinThrowableHit
// (WaterTick).
@Mixin(value = BulletBaseMK4Entity.class, remap = false)
public abstract class MixinWaterBullet implements WaterBullet, acup.ntmarms.water.WaterImpact.Hits {
    @org.spongepowered.asm.mixin.Shadow protected abstract void onImpact(net.minecraft.world.phys.HitResult mop);

    @Override public void ntmarms$impact(net.minecraft.world.phys.HitResult hit) { onImpact(hit); }

    @Unique private double ntmarms$f = 1.0;
    @Unique private int ntmarms$skips;
    @Unique private boolean ntmarms$stopped;
    @Unique private acup.ntmarms.water.LiquidPath.@Nullable Result ntmarms$tick;
    @Unique private @Nullable WaterClass ntmarms$class;
    @Unique private WaterClass.@Nullable Expansion ntmarms$expansion;
    @Unique private double ntmarms$opened;
    @Unique private boolean ntmarms$met;
    @Unique private long ntmarms$shot;
    @Unique private net.minecraft.world.phys.@Nullable Vec3 ntmarms$goneAt;
    @Unique private net.minecraft.world.phys.@Nullable Vec3 ntmarms$sunkHeading;

    // every constructor of NTM's comes through this one; a gun makes all pellets of a shot in one loop
    @Inject(method = "<init>(Lnet/minecraft/world/entity/EntityType;Lnet/minecraft/world/level/Level;)V", at = @At("TAIL"))
    private void ntmarms$born(net.minecraft.world.entity.EntityType<?> type, net.minecraft.world.level.Level level,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        ntmarms$shot = level.getGameTime();
    }

    // modified, not set: a cancelling inject would end the method before the others (bulletSpeed, MixinBulletServer),
    // and this one is applied after it, so it multiplies the fast bullets' speed too
    //? if >=26 {
    @com.llamalad7.mixinextras.injector.ModifyReturnValue(method = "flightSpeed", at = @At("RETURN"))
    //?} else {
    /*@com.llamalad7.mixinextras.injector.ModifyReturnValue(method = "motionMult", at = @At("RETURN"))
    *///?}
    private double ntmarms$waterSpeed(double mult) {
        // a stopped explosive sinking: its motion is its path a tick (WaterTick.sink)
        if (ntmarms$stopped) return 1.0;
        return ntmarms$f < 1.0 ? mult * ntmarms$f : mult;
    }

    @Override public double ntmarms$waterF() { return ntmarms$f; }
    @Override public void ntmarms$waterF(double f) {
        if (f != ntmarms$f) acup.ntmarms.BulletWay.change((BulletBaseMK4Entity) (Object) this, () -> ntmarms$f = f);
    }
    @Override public int ntmarms$waterSkips() { return ntmarms$skips; }
    @Override public void ntmarms$waterSkips(int skips) { ntmarms$skips = skips; }
    @Override public boolean ntmarms$waterStopped() { return ntmarms$stopped; }
    @Override public void ntmarms$waterStopped(boolean stopped) {
        if (stopped != ntmarms$stopped) acup.ntmarms.BulletWay.change((BulletBaseMK4Entity) (Object) this, () -> ntmarms$stopped = stopped);
    }
    @Override public acup.ntmarms.water.LiquidPath.@Nullable Result ntmarms$waterTick() { return ntmarms$tick; }
    @Override public void ntmarms$waterTick(acup.ntmarms.water.LiquidPath.@Nullable Result tick) { ntmarms$tick = tick; }
    @Override public double ntmarms$waterOpened() { return ntmarms$opened; }
    @Override public void ntmarms$waterOpened(double opened) { ntmarms$opened = opened; }
    @Override public boolean ntmarms$waterMet() { return ntmarms$met; }
    @Override public void ntmarms$waterMet(boolean met) { ntmarms$met = met; }
    @Override public long ntmarms$shot() { return ntmarms$shot; }
    @Override public void ntmarms$shot(long shot) { ntmarms$shot = shot; }
    @Override public net.minecraft.world.phys.@Nullable Vec3 ntmarms$goneAt() { return ntmarms$goneAt; }
    @Override public void ntmarms$goneAt(net.minecraft.world.phys.@Nullable Vec3 at) { ntmarms$goneAt = at; }
    @Override public net.minecraft.world.phys.@Nullable Vec3 ntmarms$sunkHeading() { return ntmarms$sunkHeading; }
    @Override public void ntmarms$sunkHeading(net.minecraft.world.phys.@Nullable Vec3 heading) { ntmarms$sunkHeading = heading; }

    @Override
    public WaterClass.@Nullable Expansion ntmarms$waterExpansion() {
        ntmarms$waterClass();
        return ntmarms$expansion;
    }

    @Override
    public WaterClass ntmarms$waterClass() {
        if (ntmarms$class != null) return ntmarms$class;
        var config = ((BulletBaseMK4Entity) (Object) this).config;
        // NTM sets the config on the first tick
        if (config == null) return WaterClass.PISTOL;
        ntmarms$expansion = WaterClasses.expansion(config);
        return ntmarms$class = WaterClasses.of(config);
    }
}
