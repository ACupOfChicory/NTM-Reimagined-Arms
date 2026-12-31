package acup.ntmarms.gas.foodheal;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.food.FoodData;

/** Another mod's hunger (FoodHealReplacedTest), as AppleCore's on 1.7.10: a method of its own in place of the game's. */
@Mixin(FoodData.class)
public abstract class FoodReplaced {
    /**
     * @author the test
     * @reason a mod's own hunger
     */
    @Overwrite
    public void tick(ServerPlayer player) {
        player.heal(1F);
        if (player.isSpectator()) throw new IllegalStateException("the mod's");
    }
}
