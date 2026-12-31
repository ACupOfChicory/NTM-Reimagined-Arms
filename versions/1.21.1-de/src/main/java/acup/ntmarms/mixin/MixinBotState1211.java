package acup.ntmarms.mixin;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import com.hbm.backport.client.core.HumanoidRenderState;

import acup.ntmarms.ai.client.BotStateHolder;
import net.minecraft.world.entity.Mob;

// 1.21.1's only: a mob's render state for the hooks that pose a bot from it (BotStateHolder). Client only.
@Mixin(Mob.class)
public abstract class MixinBotState1211 implements BotStateHolder {
    @Unique
    private @Nullable HumanoidRenderState ntmarms$botState;

    @Override
    public @Nullable HumanoidRenderState ntmarms$botState() {
        return ntmarms$botState;
    }

    @Override
    public void ntmarms$setBotState(@Nullable HumanoidRenderState state) {
        ntmarms$botState = state;
    }
}
