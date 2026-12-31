package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.particle.CasingParticle;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.ntmarms.SleepingCasing;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

// NTM's spent casing lying still sleeps: NTM moves every casing every tick with a collision search, a lying one too,
// and it does not move. Lying still (on the ground SETTLE ticks running, moved and moving less than STILL a tick) on a
// block (under its box's bottom corners: one to four blocks, not all of them air; a casing on a fence or a wall, whose
// top is above its block, stays awake) its tick skips that move and does what the move does to a lying casing: on the
// ground, its fall bounced back, its pitch spin damped. It wakes, and moves as NTM's, when one of those blocks changes,
// and every CHECK ticks moves as NTM's to see it still lies. Its smoke and its spin go on as NTM's. Should NTM change,
// nothing here applies.
@Mixin(value = CasingParticle.class, remap = false)
public abstract class MixinCasingSleep extends Particle implements SleepingCasing {
    @Unique
    private static final int SETTLE = 4, CHECK = 20;
    @Unique
    private static final double STILL = 1.0E-4;

    //? if >=26 {
    @Shadow
    private float spinPitch;
    //?} else {
    /*@Shadow
    private float momentumPitch;
    *///?}

    // the blocks under its bottom corners as it fell asleep, ntmarms$under of them; 0 awake
    @Unique
    private final long[] ntmarms$at = new long[4];
    @Unique
    private final BlockState[] ntmarms$was = new BlockState[4];
    @Unique
    private final BlockPos.MutableBlockPos ntmarms$pos = new BlockPos.MutableBlockPos();
    @Unique
    private int ntmarms$under, ntmarms$lying, ntmarms$slept;

    protected MixinCasingSleep(ClientLevel level, double x, double y, double z) {
        super(level, x, y, z);
    }

    @Override
    public boolean ntmarms$asleep() {
        return ntmarms$under > 0;
    }

    // the blocks under it as they were
    @Unique
    private boolean ntmarms$same() {
        for (int i = 0; i < ntmarms$under; i++) if (ntmarms$state(ntmarms$at[i]) != ntmarms$was[i]) return false;
        return true;
    }

    // the blocks under its box's bottom corners taken; none if they are all air
    @Unique
    private void ntmarms$watch() {
        AABB box = getBoundingBox();
        int y = Mth.floor(box.minY - 0.01);
        boolean solid = false;
        ntmarms$under = 0;
        for (int c = 0; c < 4; c++) {
            long p = BlockPos.asLong(Mth.floor((c & 1) == 0 ? box.minX : box.maxX), y, Mth.floor((c & 2) == 0 ? box.minZ : box.maxZ));
            boolean seen = false;
            for (int i = 0; i < ntmarms$under; i++) seen |= ntmarms$at[i] == p;
            if (seen) continue;
            BlockState s = ntmarms$state(p);
            ntmarms$at[ntmarms$under] = p;
            ntmarms$was[ntmarms$under++] = s;
            solid |= !s.isAir();
        }
        if (!solid) ntmarms$under = 0;
    }

    @Unique
    private BlockState ntmarms$state(long p) {
        return level.getBlockState(ntmarms$pos.set(BlockPos.getX(p), BlockPos.getY(p), BlockPos.getZ(p)));
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lcom/hbm/particle/CasingParticle;move(DDD)V"))
    private void ntmarms$sleep(CasingParticle self, double dx, double dy, double dz, Operation<Void> move) {
        if (ntmarms$under > 0 && ++ntmarms$slept % CHECK != 0 && ntmarms$same()) {
            // NTM's move on a casing lying still: it hits the ground, its fall bounces back, its pitch spin damps
            onGround = true;
            yd *= -0.5;
            //? if >=26 {
            if (Math.abs(spinPitch) > 1.0E-7) spinPitch *= -0.75F;
            //?} else {
            /*if (Math.abs(momentumPitch) > 1.0E-7) momentumPitch *= -0.75F;
            *///?}
            return;
        }
        double x0 = x, y0 = y, z0 = z;
        move.call(self, dx, dy, dz);
        boolean still = onGround && Math.abs(x - x0) < STILL && Math.abs(y - y0) < STILL && Math.abs(z - z0) < STILL
                && Math.abs(xd) < STILL && Math.abs(zd) < STILL;
        if (!still) {
            ntmarms$under = 0;
            ntmarms$lying = 0;
        } else if (ntmarms$under > 0 || ++ntmarms$lying >= SETTLE) {
            ntmarms$watch();
            ntmarms$slept = 0;
        }
    }
}
