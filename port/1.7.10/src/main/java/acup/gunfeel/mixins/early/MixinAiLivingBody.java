package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import acup.gunfeel.BodyOwner;
import acup.gunfeel.ai.AiMob;
import acup.gunfeel.ai.AiMoveControl;
import acup.gunfeel.ai.Stance;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.MathHelper;

// An AI mob's body where 1.7.10 has no 26.2 rule for it (1.7.10-ai-body.md, section 2): the eyes of its stance, and an open
// hatch over a ladder climbed as the ladder. Each living thing asks both every tick: the bot's flag first.
@Mixin(EntityLivingBase.class)
public abstract class MixinAiLivingBody {
    // 26.2's eyes follow the pose; 1.7.10's are height x 0.85 (lying 0.51, not 0.4). For the game's own readers (the look
    // helper, NTM's shots): EntityBody's eyes answer the stances themselves and ask this only standing
    @ModifyReturnValue(method = "getEyeHeight", at = @At("RETURN"))
    private float gunfeel$eyes(float eye) {
        if (!(this instanceof AiMob m) || !m.gunfeel$ai()) return eye;
        byte s = ((BodyOwner) this).gunfeel$body().stance();
        return s == Stance.PRONE ? Stance.PRONE_EYE : s == Stance.CROUCH ? Stance.CROUCH_EYE : eye;
    }

    // 26.2 climbs an open trapdoor over a ladder of its side as the ladder; 1.7.10's ends at the top rung, about 0.15 up,
    // and the way out (PathSearch.hatchUp) needs a whole block
    @ModifyReturnValue(method = "isOnLadder", at = @At("RETURN"))
    private boolean gunfeel$hatch(boolean on) {
        if (on || !(this instanceof AiMob m) || !m.gunfeel$ai()) return on;
        EntityLivingBase self = (EntityLivingBase) (Object) this;
        return AiMoveControl.hatch(self.worldObj, MathHelper.floor_double(self.posX), MathHelper.floor_double(self.boundingBox.minY),
                MathHelper.floor_double(self.posZ));
    }
}
