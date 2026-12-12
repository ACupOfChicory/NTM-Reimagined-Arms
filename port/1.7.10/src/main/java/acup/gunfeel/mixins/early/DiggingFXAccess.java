package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.block.Block;
import net.minecraft.client.particle.EntityDiggingFX;

/** The block a crumb is of (BulletFx.crumb). */
@Mixin(EntityDiggingFX.class)
public interface DiggingFXAccess {
    @Accessor("field_145784_a")
    Block gunfeel$block();
}
