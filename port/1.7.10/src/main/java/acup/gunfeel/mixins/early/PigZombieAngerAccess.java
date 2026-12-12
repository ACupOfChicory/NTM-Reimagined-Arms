package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.entity.monster.EntityPigZombie;

/** A zombie pigman's anger, the ticks it looks for a player to hit (RubberServer: a frightened one has none). */
@Mixin(EntityPigZombie.class)
public interface PigZombieAngerAccess {
    @Accessor("angerLevel")
    void gunfeel$anger(int ticks);
}
