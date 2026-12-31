package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.hbm.entity.effect.FireLingeringEntity;

import net.minecraft.network.syncher.EntityDataAccessor;

// NTM's lingering fire's square (its synched width and height): for VoxelFire to tick one whose own tick did not run, and for
// FireOver (the server's) to tell a shell's own size of fire
@Mixin(value = FireLingeringEntity.class, remap = false)
public interface FireLingerAccess {
    @Accessor("WIDTH")
    static EntityDataAccessor<Float> ntmarms$width() {
        throw new AssertionError();
    }

    @Accessor("HEIGHT")
    static EntityDataAccessor<Float> ntmarms$height() {
        throw new AssertionError();
    }
}
