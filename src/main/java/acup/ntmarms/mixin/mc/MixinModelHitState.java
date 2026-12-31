package acup.ntmarms.mixin.mc;

import acup.ntmarms.ModelHitState;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(EntityRenderState.class)
public abstract class MixinModelHitState implements ModelHitState {
    @Unique private LivingEntity ntmarms$target;
    @Unique private EntityModel<?> ntmarms$primary;
    @Unique private Identifier ntmarms$texture;
    public LivingEntity ntmarms$target() { return ntmarms$target; }
    public void ntmarms$target(LivingEntity entity) { ntmarms$target = entity; ntmarms$primary = null; ntmarms$texture = null; }
    public EntityModel<?> ntmarms$primary() { return ntmarms$primary; }
    public Identifier ntmarms$texture() { return ntmarms$texture; }
    public void ntmarms$primary(EntityModel<?> model, Identifier texture) { ntmarms$primary = model; ntmarms$texture = texture; }
}
