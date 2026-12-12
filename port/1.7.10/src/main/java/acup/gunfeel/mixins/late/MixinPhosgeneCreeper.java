package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.hbm.entity.mob.EntityCreeperPhosgene;

import acup.gunfeel.gas.ChemClouds;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

// Server: the phosgene creeper's blast lets this mod's phosgene cloud out in place of NTM's mist of it (the blast itself
// as it was). With smoke off, or the spot shut in, the mist goes as before. 1.7.10's explode is func_146077_cc.
@Mixin(value = EntityCreeperPhosgene.class, remap = false)
public abstract class MixinPhosgeneCreeper {
    @Redirect(method = "func_146077_cc", remap = true,
            at = @At(value = "INVOKE", remap = true, target = "Lnet/minecraft/world/World;spawnEntityInWorld(Lnet/minecraft/entity/Entity;)Z"))
    private boolean gunfeel$cloud(World level, Entity mist) {
        if (level instanceof WorldServer server && ChemClouds.creeper(server, mist.posX, mist.posY, mist.posZ)) return true;
        return level.spawnEntityInWorld(mist);
    }
}
