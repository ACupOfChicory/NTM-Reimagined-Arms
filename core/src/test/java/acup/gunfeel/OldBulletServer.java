package acup.gunfeel;

import static acup.gunfeel.BallisticsContract.*;
import acup.gunfeel.BallisticsContract.HeadDamage;

/** Head and wear bodies from git show ba5743f:src/main/java/acup/gunfeel/BulletServer.java; game types substituted. */
final class OldBulletServer {
    static boolean head(EntityBulletBaseMK4 bullet, Entity target, Vec3 at) {
        if (!(target instanceof LivingEntity living) || at == null || bullet.config == null || !(bullet.config.headshotMult > 1F)) return false;
        var precise=HeadDamage.last(bullet,target,at);
        if(precise.applied()) return precise.head();
        return HeadHeight.byHeight(at.y, living.getY(), living.getBbHeight(), living.getEyeHeight());
    }

    public static String wearText(Entity owner) {
        if (!(owner instanceof LivingEntity le) || !(le.getMainHandItem().getItem() instanceof ItemGunBaseNT gun)) return "-";
        ItemStack stack = le.getMainHandItem();
        float dura = gun.getConfig(stack, 0).getDurability(stack), worn = ItemGunBaseNT.getWear(stack, 0);
        return String.format(java.util.Locale.ROOT, "%.0f/%.0f x%.2f", worn, dura, AmmoStats.wear(worn, dura));
    }
}
