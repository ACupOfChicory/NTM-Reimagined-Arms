package acup.ntmarms.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.particle.ParticleSpentCasing;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.ntmarms.GameMath;
import acup.ntmarms.SleepingCasing;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.world.World;

// NTM's spent casing lying still sleeps: NTM moves every casing every tick with a collision search, a lying one too,
// and it does not move. Lying still (on the ground SETTLE ticks running, moved and moving less than STILL a tick) on a
// block (under its box's bottom corners: one to four blocks, not all of them air; a casing on a fence or a wall, whose
// top is above its block, stays awake) its tick skips that move and does what the move does to a lying casing: on the
// ground, its fall bounced back, its pitch spin damped. It wakes, and moves as NTM's, when one of those blocks changes,
// and every CHECK ticks moves as NTM's to see it still lies. Its smoke and its spin go on as NTM's. Should NTM change,
// nothing here applies.
@Mixin(value = ParticleSpentCasing.class, remap = false)
public abstract class MixinCasingSleep extends EntityFX implements SleepingCasing {
    @Unique
    private static final int SETTLE = 4, CHECK = 20;
    @Unique
    private static final double STILL = 1.0E-4;

    @Shadow
    private float momentumPitch;

    // the blocks under its bottom corners as it fell asleep, ntmarms$under of them; 0 awake
    @Unique
    private final int[] ntmarms$x = new int[4], ntmarms$z = new int[4], ntmarms$meta = new int[4];
    @Unique
    private final Block[] ntmarms$was = new Block[4];
    @Unique
    private int ntmarms$y, ntmarms$under, ntmarms$lying, ntmarms$slept;

    protected MixinCasingSleep(World world, double x, double y, double z) {
        super(world, x, y, z);
    }

    @Override
    public boolean ntmarms$asleep() {
        return ntmarms$under > 0;
    }

    // the blocks under it as they were
    @Unique
    private boolean ntmarms$same() {
        for (int i = 0; i < ntmarms$under; i++)
            if (worldObj.getBlock(ntmarms$x[i], ntmarms$y, ntmarms$z[i]) != ntmarms$was[i]
                    || worldObj.getBlockMetadata(ntmarms$x[i], ntmarms$y, ntmarms$z[i]) != ntmarms$meta[i]) return false;
        return true;
    }

    // the blocks under its box's bottom corners taken; none if they are all air
    @Unique
    private void ntmarms$watch() {
        ntmarms$y = GameMath.floor(boundingBox.minY - 0.01);
        boolean solid = false;
        int n = 0;
        for (int c = 0; c < 4; c++) {
            int x = GameMath.floor((c & 1) == 0 ? boundingBox.minX : boundingBox.maxX);
            int z = GameMath.floor((c & 2) == 0 ? boundingBox.minZ : boundingBox.maxZ);
            boolean seen = false;
            for (int i = 0; i < n; i++) seen |= ntmarms$x[i] == x && ntmarms$z[i] == z;
            if (seen) continue;
            Block b = worldObj.getBlock(x, ntmarms$y, z);
            ntmarms$x[n] = x;
            ntmarms$z[n] = z;
            ntmarms$was[n] = b;
            ntmarms$meta[n++] = worldObj.getBlockMetadata(x, ntmarms$y, z);
            solid |= b.getMaterial() != Material.air;
        }
        ntmarms$under = solid ? n : 0;
    }

    @WrapOperation(method = "onUpdate", remap = true,
            at = @At(value = "INVOKE", target = "Lcom/hbm/particle/ParticleSpentCasing;moveEntity(DDD)V"))
    private void ntmarms$sleep(ParticleSpentCasing self, double dx, double dy, double dz, Operation<Void> move) {
        if (ntmarms$under > 0 && ++ntmarms$slept % CHECK != 0 && ntmarms$same()) {
            // NTM's move on a casing lying still: it hits the ground, its fall bounces back, its pitch spin damps
            onGround = true;
            motionY *= -0.5;
            if (Math.abs(momentumPitch) > 1.0E-7) momentumPitch *= -0.75F;
            return;
        }
        double x0 = posX, y0 = posY, z0 = posZ;
        move.call(self, dx, dy, dz);
        boolean still = onGround && Math.abs(posX - x0) < STILL && Math.abs(posY - y0) < STILL && Math.abs(posZ - z0) < STILL
                && Math.abs(motionX) < STILL && Math.abs(motionZ) < STILL;
        if (!still) {
            ntmarms$under = 0;
            ntmarms$lying = 0;
        } else if (ntmarms$under > 0 || ++ntmarms$lying >= SETTLE) {
            ntmarms$watch();
            ntmarms$slept = 0;
        }
    }
}
