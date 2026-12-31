package acup.ntmarms;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.client.model.EntityModel;
import net.minecraft.resources.Identifier;

public interface ModelHitState {
    LivingEntity ntmarms$target();
    void ntmarms$target(LivingEntity entity);
    EntityModel<?> ntmarms$primary();
    Identifier ntmarms$texture();
    void ntmarms$primary(EntityModel<?> model, Identifier texture);
}
