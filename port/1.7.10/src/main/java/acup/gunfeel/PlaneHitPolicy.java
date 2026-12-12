package acup.gunfeel;

import java.util.List;

import net.minecraft.entity.EntityLivingBase;

/** A large mob's flat parts out of its hitbox (core's HitFilters); a player's kept. */
public final class PlaneHitPolicy {
    private PlaneHitPolicy() {}

    // 1.7.10 has no poses: the entity's own width and height (its age and scale), as 26.2's standing size
    public static List<ModelBox> filter(EntityLivingBase entity, List<ModelBox> boxes) {
        return AvatarHitPolicy.avatar(ModelHeadKeys.type(entity)) ? boxes : HitFilters.filter(entity.width, entity.height, boxes);
    }
}
