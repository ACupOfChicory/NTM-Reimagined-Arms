package acup.gunfeel.mixins.early;

import java.util.Random;

import net.minecraft.entity.Entity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** An entity's own random (26.2: Entity.getRandom). */
@Mixin(Entity.class)
public interface EntityRandomAccess {
    @Accessor("rand")
    Random gunfeel$rand();
}
