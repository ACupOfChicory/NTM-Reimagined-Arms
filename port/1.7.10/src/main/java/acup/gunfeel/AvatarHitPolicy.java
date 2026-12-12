package acup.gunfeel;

import java.util.List;

import net.minecraft.entity.EntityLivingBase;

/** A player's boxes as they are (26.2's AvatarHitPolicy; 1.7.10 has no mannequin). */
public final class AvatarHitPolicy {
    private AvatarHitPolicy() {}

    static boolean avatar(String type) {
        int colon = type.indexOf(':');
        return HitFilters.avatar(type.substring(0, colon), type.substring(colon + 1));
    }

    public static List<ModelBox> filter(EntityLivingBase entity, List<ModelBox> boxes) {
        return boxes;
    }
}
