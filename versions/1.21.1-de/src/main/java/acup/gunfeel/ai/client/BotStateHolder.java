package acup.gunfeel.ai.client;

import org.jspecify.annotations.Nullable;

import com.hbm.backport.client.core.HumanoidRenderState;

import net.minecraft.world.entity.Entity;

// 1.21.1's only: an AI mob's render state this frame, kept on the mob (MixinBotState1211). 1.21.1's model and layers are
// given the mob, not a state: the hooks that pose it (MixinBotRender1211) find the state DE filled for it here.
public interface BotStateHolder {
    @Nullable HumanoidRenderState gunfeel$botState();

    /** after its state is filled (MixinBotExtract): the state of a bot, null for any other mob */
    void gunfeel$setBotState(@Nullable HumanoidRenderState state);

    static @Nullable HumanoidRenderState of(Entity entity) {
        return entity instanceof BotStateHolder h ? h.gunfeel$botState() : null;
    }
}
