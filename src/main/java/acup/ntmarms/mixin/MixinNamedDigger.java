package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;

import com.hbm.entity.mob.glyphid.GlyphidDiggerEntity;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import acup.ntmarms.HurtDoor;
import net.minecraft.world.entity.LivingEntity;

// Server: the stones a Digger throws have no owner; they are the Digger's (HurtDoor, MixinNamedRubble)
@Mixin(value = GlyphidDiggerEntity.class, remap = false)
public abstract class MixinNamedDigger {
    @WrapMethod(method = "groundSlam", require = 1)
    private void ntmarms$named(Operation<Void> original) {
        HurtDoor.ofMob((LivingEntity) (Object) this, original::call);
    }
}
