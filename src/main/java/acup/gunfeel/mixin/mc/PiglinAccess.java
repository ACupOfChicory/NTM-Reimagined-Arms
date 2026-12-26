package acup.gunfeel.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.world.entity.monster.piglin.AbstractPiglin;

// whether a piglin turns into a zombie outside the Nether: one made an AI mob does not (AiRecruit)
@Mixin(AbstractPiglin.class)
public interface PiglinAccess {
    @Invoker("isImmuneToZombification")
    boolean gunfeel$immune();
}
