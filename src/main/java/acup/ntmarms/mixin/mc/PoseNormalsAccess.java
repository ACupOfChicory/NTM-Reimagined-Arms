package acup.ntmarms.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.mojang.blaze3d.vertex.PoseStack;

/** Whether the game brings a normal back to length 1 after this pose turned it (false), or trusts it to have it. */
@Mixin(PoseStack.Pose.class)
public interface PoseNormalsAccess {
    @Accessor("trustedNormals")
    boolean ntmarms$trusted();
}
