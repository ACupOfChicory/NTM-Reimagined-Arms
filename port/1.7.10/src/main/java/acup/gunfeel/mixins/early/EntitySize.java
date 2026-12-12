package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.entity.Entity;

// An entity's box set from outside it (Stances)
@Mixin(Entity.class)
public interface EntitySize {
    @Invoker("setSize")
    void gunfeel$setSize(float width, float height);
}
