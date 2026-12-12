package acup.gunfeel;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLivingBase;

/** An entity's type as 26.2 names it (EntityTypeNames) and its key in the head and limb sets ("#baby" for a child). */
final class ModelHeadKeys {
    private ModelHeadKeys() {}

    static String type(Entity entity) {
        return EntityTypeNames.name(entity.getClass(), EntityList.classToStringMapping.get(entity.getClass()));
    }

    static String key(Entity entity) {
        return type(entity) + (entity instanceof EntityLivingBase living && living.isChild() ? "#baby" : "");
    }
}
