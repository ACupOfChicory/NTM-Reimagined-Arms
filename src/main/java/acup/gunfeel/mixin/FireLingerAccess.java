package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.hbm.entity.effect.EntityFireLingering;

import net.minecraft.network.syncher.EntityDataAccessor;

// NTM's lingering fire's square (its synched width and height): for VoxelFire to tick one whose own tick did not run, and for
// FireOver (the server's) to tell a shell's own size of fire
@Mixin(value = EntityFireLingering.class, remap = false)
public interface FireLingerAccess {
    @Accessor("WIDTH")
    static EntityDataAccessor<Float> gunfeel$width() {
        throw new AssertionError();
    }

    @Accessor("HEIGHT")
    static EntityDataAccessor<Float> gunfeel$height() {
        throw new AssertionError();
    }
}
