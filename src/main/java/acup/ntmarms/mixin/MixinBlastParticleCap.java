package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import com.hbm.client.effect.DetailEffects;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;

import acup.ntmarms.BlastParticles;

// NTM's standard blast effect on the client: its loop puffing and smoking at every block of the blast goes through at
// most BlastParticles.MAX of them. NTM reads the blocks straight from the packet's memory, eight bytes each: the loop is
// made shorter and each of its steps reads the block BlastParticles gives it.
@Mixin(value = DetailEffects.class, remap = false)
public abstract class MixinBlastParticleCap {
    @ModifyVariable(method = "explosionStandard", at = @At("HEAD"), argsOnly = true)
    private static int ntmarms$steps(int blocks, @Share("blocks") LocalIntRef all) {
        all.set(blocks);
        return Math.min(blocks, BlastParticles.MAX);
    }

    @ModifyArg(method = "explosionStandard", index = 1,
            at = @At(value = "INVOKE", target = "Ljdk/internal/misc/Unsafe;getLong(Ljava/lang/Object;J)J"))
    private static long ntmarms$block(long address, @Local(argsOnly = true) long first, @Share("blocks") LocalIntRef all) {
        return first + ((long) BlastParticles.taken((int) (address - first >> 3), all.get()) << 3);
    }
}
