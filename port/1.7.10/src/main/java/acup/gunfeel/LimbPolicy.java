package acup.gunfeel;

import net.minecraft.entity.EntityLivingBase;

/** Which mobs have limb zones: core's HitFilters by the adult's size. */
final class LimbPolicy {
    private LimbPolicy() {}

    // 1.7.10 has no type dimensions: a child of an ageable mob or a zombie is half the adult's size
    // (EntityAgeable.setScaleForAge, EntityZombie.setChildSize), so the adult's is twice the child's
    static boolean eligible(EntityLivingBase entity) {
        float scale = entity.isChild() ? 2F : 1F;
        return HitFilters.limbs(entity.width * scale, entity.height * scale);
    }
}
