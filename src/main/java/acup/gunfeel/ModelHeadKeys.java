package acup.gunfeel;

final class ModelHeadKeys {
    private ModelHeadKeys() {}
    static String key(net.minecraft.world.entity.Entity entity) {
        return net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString()
                +(entity instanceof net.minecraft.world.entity.LivingEntity living && living.isBaby()?"#baby":"");
    }
}
