package acup.ntmarms.ai.client;

import org.jspecify.annotations.Nullable;

import com.hbm.backport.client.core.HumanoidRenderState;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.Entity;

/**
 * 1.21.1's only: a model's setupAnim run for a bot. 26.2's model is given the state and poses itself from it
 * (MixinBotPose); 1.21.1's is given the mob, so the state is handed to it here for the time of the call
 * (MixinBotPosing1211), and the pose is put on again after what the mob's own model does past the biped's.
 */
public final class BotPosing {
    private BotPosing() {
    }

    /** on HumanoidModel: the state it is being posed from, and the swim amount set aside from it (BotAnimation.noSwim) */
    public interface Posed {
        void ntmarms$posing(@Nullable HumanoidRenderState state, float swim);
    }

    public static void setupAnim(EntityModel<?> model, Entity entity, float walkPos, float walkSpeed, float bob, float headYaw,
            float headPitch, Operation<Void> original) {
        HumanoidRenderState state = BotStateHolder.of(entity);
        if (state == null || !(model instanceof HumanoidModel<?> humanoid)) {
            original.call(model, entity, walkPos, walkSpeed, bob, headYaw, headPitch);
            return;
        }
        // 1.21.1's model keeps its own swim amount (prepareMobModel): it is set aside with the state's
        float swim = BotAnimation.noSwim(state);
        if (swim >= 0F) humanoid.swimAmount = 0F;
        Posed posed = (Posed) model;
        posed.ntmarms$posing(state, swim);
        try {
            original.call(model, entity, state.walkAnimationPos, state.walkAnimationSpeed, bob, state.yRot, headPitch);
        } finally {
            posed.ntmarms$posing(null, -1F);
            if (swim >= 0F) {
                state.swimAmount = swim;
                humanoid.swimAmount = swim;
            }
        }
        BotAnimation.again(humanoid, state);
        // 1.21.1's hat is a part of its own that setupAnim set to the head's pose (26.2's sits on the head): again,
        // to the head as posed; a player's model has its outer clothes so too
        humanoid.hat.copyFrom(humanoid.head);
        if (humanoid instanceof PlayerModel<?> player) {
            player.leftPants.copyFrom(player.leftLeg);
            player.rightPants.copyFrom(player.rightLeg);
            player.leftSleeve.copyFrom(player.leftArm);
            player.rightSleeve.copyFrom(player.rightArm);
            player.jacket.copyFrom(player.body);
        }
    }
}
