package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.entity.EntityLivingBase;

// The jump key as the entity has it this tick (LivingEntityCrawl, LocalPlayerCrawl); 26.2: mixin.mc.LivingEntityAccess
@Mixin(EntityLivingBase.class)
public interface LivingEntityAccess {
    @Accessor("isJumping")
    boolean gunfeel$jumping();
}
