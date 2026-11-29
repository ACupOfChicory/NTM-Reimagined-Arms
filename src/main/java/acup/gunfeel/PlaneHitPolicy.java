package acup.gunfeel;

import java.util.List;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;

// HitFilters' rule over the game's mob
public final class PlaneHitPolicy {
    private PlaneHitPolicy() {}
    public static final float LARGE_SIZE=HitFilters.LARGE_SIZE;
    public static boolean flat(ModelBox box) { return HitFilters.flat(box); }
    public static List<ModelBox> filter(LivingEntity entity,List<ModelBox> boxes) {
        var size=entity.getDimensions(Pose.STANDING);
        return filter(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()),size.width(),size.height(),boxes);
    }
    static List<ModelBox> filter(net.minecraft.resources.Identifier type,float width,float height,List<ModelBox> boxes) {
        return AvatarHitPolicy.avatar(type)?boxes:filter(width,height,boxes);
    }
    static List<ModelBox> filter(float width,float height,List<ModelBox> boxes) { return HitFilters.filter(width,height,boxes); }
}
