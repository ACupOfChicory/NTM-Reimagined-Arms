package acup.gunfeel;

import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.EntitySheep;

/** A sheep's wool: no hitbox once sheared. */
public final class ModelWool {
    private ModelWool() {}

    public static boolean visible(Entity entity, ModelBox box) {
        return !HitFilters.isWool(box) || !(entity instanceof EntitySheep sheep) || !sheep.getSheared();
    }
}
