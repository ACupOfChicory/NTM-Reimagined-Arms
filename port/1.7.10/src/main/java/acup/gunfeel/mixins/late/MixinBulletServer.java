package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import acup.gunfeel.BlockHit;
import acup.gunfeel.BlockStates;
import acup.gunfeel.BulletRules;
import acup.gunfeel.BulletServer;
import acup.gunfeel.BulletStopPayload;
import acup.gunfeel.ClientHits;
import acup.gunfeel.ClientHitsBase;
import acup.gunfeel.PierceSteps;
import acup.gunfeel.ReaimTimes;
import acup.gunfeel.Ricochet;
import acup.gunfeel.ShotPayload;
import acup.gunfeel.TestLog;
import acup.gunfeel.fire.StickyFuel;
import acup.gunfeel.gas.GasStir;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.WorldServer;

/**
 * Server (26.2: MixinBulletServer): explosive bullets shatter glass; bullets fly faster (bulletSpeed in
 * ntm-gunfeel-server.properties) and every new bullet is announced to the players around, who draw its tracer and hole
 * themselves; what a bullet does to the block or the creature it hits by the bullet rules.
 */
@Mixin(value = EntityBulletBaseMK4.class, remap = false)
public abstract class MixinBulletServer implements PierceSteps.Holder, ClientHits.Holder {
    @Unique private final ClientHitsBase.State gunfeel$hits = new ClientHitsBase.State();

    @Override
    public ClientHitsBase.State gunfeel$hits() {
        return gunfeel$hits;
    }

    @Override
    public double gunfeel$motionMult() {
        return motionMult();
    }

    @Unique private final PierceSteps gunfeel$steps = new PierceSteps();

    @Override
    public PierceSteps gunfeel$steps() {
        return gunfeel$steps;
    }

    @Shadow public BulletConfig config;

    @Shadow
    protected abstract double motionMult();

    @Unique private boolean gunfeel$announced;
    @Unique private Vec3 gunfeel$tickStart;

    // only real bullets (NTM's default 10 blocks a tick); slow projectiles such as grenades keep their speed
    @ModifyReturnValue(method = "motionMult", at = @At("RETURN"))
    private double gunfeel$speed(double mult) {
        return config != null && config.velocity >= 5F ? mult * ReaimTimes.number("bulletSpeed", 1.6F) : mult;
    }

    @Unique
    private EntityBulletBaseMK4 gunfeel$self() {
        return (EntityBulletBaseMK4) (Object) this;
    }

    // the stand: the block a player's bullet met
    @Inject(method = "onImpact", at = @At("HEAD"))
    private void gunfeel$standBlock(MovingObjectPosition mop, CallbackInfo ci) {
        BlockHit hit = ClientHitsBase.standLog ? BlockHit.of(mop) : null;
        if (hit != null && !hit.miss()) ClientHits.standBlock(gunfeel$self(), hit.pos.x(), hit.pos.y(), hit.pos.z());
    }

    // a bullet that blows up where it hits (explosive buckshot) breaks the glass it hits, as a plain bullet does (NTM
    // breaks blocks of the material glass), and blows up there. Not a flamethrower's stream: it lays its fire on the glass
    @Inject(method = "onImpact", at = @At("HEAD"))
    private void gunfeel$shatter(MovingObjectPosition mop, CallbackInfo ci) {
        EntityBulletBaseMK4 self = gunfeel$self();
        if (config == null || config.onImpact == null || self.worldObj.isRemote || StickyFuel.stream(config)) return;
        BlockHit hit = BlockHit.of(mop);
        if (hit == null) return;
        Block b = self.worldObj.getBlock(mop.blockX, mop.blockY, mop.blockZ);
        if (b.getMaterial() == Material.glass) self.worldObj.func_147480_a(mop.blockX, mop.blockY, mop.blockZ, false);
    }

    // bullet rules: a plain bullet breaks the block it hits when a "break" rule says so, then stops there or, with
    // "pass", flies on; an explosive bullet breaks it and still goes off as NTM has it
    @Inject(method = "onImpact", at = @At("HEAD"), cancellable = true)
    private void gunfeel$breakBlock(MovingObjectPosition mop, CallbackInfo ci) {
        EntityBulletBaseMK4 self = gunfeel$self();
        if (config == null || self.worldObj.isRemote || StickyFuel.stream(config)) return;
        BlockHit hit = BlockHit.of(mop);
        if (hit == null) return;
        int got = BulletServer.blockHit(self, hit);
        if (got == 0 || config.onImpact != null) return;
        self.setPosition(hit.hitVec.xCoord, hit.hitVec.yCoord, hit.hitVec.zCoord);
        if (got == 1) self.setDead();
        ci.cancel();
    }

    // bullet rules "ricochet <blocks> no" (soft ground): where NTM's standard ricochet would bounce the bullet off, it
    // stops in the block instead
    @Inject(method = "onImpact", at = @At("HEAD"), cancellable = true)
    private void gunfeel$noRicochet(MovingObjectPosition mop, CallbackInfo ci) {
        EntityBulletBaseMK4 self = gunfeel$self();
        if (config == null || config.onImpact != null || config.onRicochet != BulletConfig.LAMBDA_STANDARD_RICOCHET || self.worldObj.isRemote) return;
        BlockHit hit = BlockHit.of(mop);
        if (hit == null) return;
        Block b = self.worldObj.getBlock(mop.blockX, mop.blockY, mop.blockZ);
        if (b.getMaterial() == Material.air) return;
        int state = BlockStates.number(b, self.worldObj.getBlockMetadata(mop.blockX, mop.blockY, mop.blockZ));
        int side = mop.sideHit;
        // the decision is core's (Ricochet)
        if (!Ricochet.stopsInstead(BulletRules.ricochet(state), side == 4 ? -1 : side == 5 ? 1 : 0, side == 0 ? -1 : side == 1 ? 1 : 0,
                side == 2 ? -1 : side == 3 ? 1 : 0, self.motionX, self.motionY, self.motionZ, config.ricochetAngle)) return;
        if (TestLog.server) TestLog.s(self.getEntityId(), "ricochet", "block", BlockStates.state(state), "pos", hit.pos, "result", "stopped");
        self.setPosition(hit.hitVec.xCoord, hit.hitVec.yCoord, hit.hitVec.zCoord);
        self.setDead();
        ci.cancel();
    }

    @Unique private boolean gunfeel$targetAlive;
    // the test log: the bullet's damage and the creature's health as the hit begins
    @Unique private float gunfeel$damageBefore, gunfeel$healthBefore;

    @Inject(method = "onImpact", at = @At("HEAD"))
    private void gunfeel$entityBefore(MovingObjectPosition mop, CallbackInfo ci) {
        EntityBulletBaseMK4 self = gunfeel$self();
        if (mop == null || mop.entityHit == null || self.worldObj.isRemote) return;
        gunfeel$targetAlive = mop.entityHit.isEntityAlive();
        // the damage the bullet has where the creature is, not after the blocks behind it
        if (mop.hitVec != null) gunfeel$steps.enter(self, mop.hitVec);
        // the client's hit this is: its part (HeadDamage); the mob is hit once by this bullet
        ClientHits.impact(self, mop.entityHit);
        gunfeel$damageBefore = self.damage;
        gunfeel$healthBefore = mop.entityHit instanceof EntityLivingBase l ? l.getHealth() : Float.NaN;
    }

    // bullet rules: "entity" and "kill" effects of the creature the bullet hit
    @Inject(method = "onImpact", at = @At("RETURN"))
    private void gunfeel$entityAfter(MovingObjectPosition mop, CallbackInfo ci) {
        EntityBulletBaseMK4 self = gunfeel$self();
        if (mop == null || mop.entityHit == null || self.worldObj.isRemote) return;
        Vec3 at = mop.hitVec;
        if (self.isDead && at != null && config != null && config.velocity >= 5F) {
            Vec3 start = gunfeel$tickStart;
            double flown = Math.sqrt(self.motionX * self.motionX + self.motionY * self.motionY + self.motionZ * self.motionZ) * motionMult();
            double fraction = start == null ? 1 : Math.min(1, at.distanceTo(start) / Math.max(1e-9, flown));
            BulletStopPayload.KIND.near(self.worldObj, self.posX, self.posY, self.posZ, 256,
                    new BulletStopPayload(self.getEntityId(), Math.max(0, self.ticksInAir - 1) + fraction, at.xCoord, at.yCoord, at.zCoord));
        }
        BulletServer.entityHit(self, mop.entityHit, at, gunfeel$targetAlive, gunfeel$damageBefore, gunfeel$healthBefore);
        ClientHits.impactEnd(self);
    }

    // the blocks still owed after the creatures this tick were hit (PierceSteps)
    @Inject(method = "onUpdate", at = @At("RETURN"), remap = true)
    private void gunfeel$pierceOwed(CallbackInfo ci) {
        EntityBulletBaseMK4 self = gunfeel$self();
        if (!self.worldObj.isRemote) gunfeel$steps.finish(self);
        ClientHits.tickEnd(self);
        // the path it flew this tick stirs the gas it went through
        if (self.worldObj instanceof WorldServer server && gunfeel$tickStart != null)
            GasStir.bullet(server, gunfeel$tickStart, Vec3.createVectorHelper(self.posX, self.posY, self.posZ));
    }

    // a player's bullet near mobs waits where it is for its client's report (ClientHits)
    @Inject(method = "onUpdate", at = @At("HEAD"), cancellable = true, remap = true)
    private void gunfeel$announceOrWait(CallbackInfo ci) {
        EntityBulletBaseMK4 self = gunfeel$self();
        gunfeel$announce(self);
        if (!self.worldObj.isRemote && ClientHits.hold(self)) {
            self.ticksExisted--;
            ci.cancel();
        }
    }

    @Unique
    private void gunfeel$announce(EntityBulletBaseMK4 self) {
        if (!(self.worldObj instanceof WorldServer server)) return;
        gunfeel$tickStart = Vec3.createVectorHelper(self.posX, self.posY, self.posZ);
        // the test log's lines during this bullet's tick (its hits, breaking, ricochets) are this bullet's
        if (TestLog.server) TestLog.shot(self.getEntityId());
        if (gunfeel$announced) return;
        gunfeel$announced = true;
        if (config == null) config = self.getBulletConfig();
        // only fast bullets get the client's tracer; slow projectiles (grenades, Shredder's plasma drops) stay NTM's
        if (config == null || config.velocity < 5F) return;
        double mult = motionMult();
        Vec3 v = Vec3.createVectorHelper(self.motionX * mult, self.motionY * mult, self.motionZ * mult);
        EntityLivingBase thrower = self.getThrower();
        int owner = thrower == null ? -1 : ((Entity) thrower).getEntityId();
        // the start of the path the server tests on the first tick (MixinThrowableHit): the thrower's eyes when near
        Vec3 eye = thrower == null ? null : BulletServer.eyes(thrower);
        if (eye != null && eye.squareDistanceTo(gunfeel$tickStart) >= 9.0) eye = null;
        ShotPayload.KIND.near(server, self.posX, self.posY, self.posZ, 256, new ShotPayload(config.id, owner, self.posX, self.posY, self.posZ,
                (float) v.xCoord, (float) v.yCoord, (float) v.zCoord, (float) (config.gravity * mult), config.expires, self.damage,
                eye == null ? Double.NaN : eye.xCoord, eye == null ? Double.NaN : eye.yCoord, eye == null ? Double.NaN : eye.zCoord, self.getEntityId()));
        ClientHits.announced(self);
        if (TestLog.server) TestLog.s(self.getEntityId(), "fire", "ammo", config.id, "owner", owner, "gun", BulletServer.gunName(thrower),
                "at", gunfeel$tickStart, "v", v, "damage", self.damage, "speedMult", ReaimTimes.number("bulletSpeed", 1.6F),
                "wear", BulletServer.wearText(thrower));
    }
}
