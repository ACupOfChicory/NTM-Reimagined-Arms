package acup.gunfeel.ammo;

import org.jspecify.annotations.Nullable;

import com.hbm.items.ItemEnums.EnumCasingType;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.factory.XFactory12ga;
import com.hbm.particle.SpentCasing;

import acup.gunfeel.GunFeel;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.Item;

/**
 * The 12 gauge rubber slug (26.2: RubberSlug): a less lethal round. A hit does RubberRule.DAMAGE before armour whatever
 * the gun (armour takes its share as of any bullet), and never takes anyone below RubberRule.FLOOR (RubberServer). It
 * pushes the one hit back along the shot, slows and confuses a player or an AI bot and frightens an undead off
 * (RubberServer). Hardly goes through anything: little damage for the bullet rules' blocks, no piercing. Goes where
 * NTM's 12 gauge buckshot goes, as the shock shell.
 */
public final class RubberSlug {
    private static @Nullable Item item;
    private static @Nullable BulletConfig config;
    /** NTM's damage of the shot times this (the bullet rules' blocks see it; a hit's own is DAMAGE) */
    static final float DAMAGE_MULT = 0.2F;

    private RubberSlug() {
    }

    public static void register() {
        item = NewAmmo.item("ammo_g12_rubber_slug");
        RubberServer.register();
    }

    public static @Nullable Item item() {
        return item;
    }

    /** the slug's config (null before the mod's init) */
    public static @Nullable BulletConfig config() {
        return config;
    }

    public static boolean is(@Nullable BulletConfig c) {
        return c != null && c == config;
    }

    public static synchronized void setup() {
        if (config != null) return;
        config = new BulletConfig()
                .setItem(item)
                .setCasing(EnumCasingType.SHOTSHELL, 6)
                .setDamage(DAMAGE_MULT)
                .setSpread(0.0F)
                .setRicochetAngle(25F)
                .setKnockback(0F)
                .setHeadshot(1F)
                .setCasing(new SpentCasing(SpentCasing.CasingType.SHOTGUN).setColor(0xD9D6CF, SpentCasing.COLOR_CASE_12GA).setScale(0.75F)
                        .register("12GA_RUBBER"));
        config.onEntityHit = (bullet, hit) -> {
            EntityLivingBase target = hit.entityHit instanceof EntityLivingBase l ? l : null;
            float before = target == null ? Float.NaN : target.getHealth() + target.getAbsorptionAmount();
            double mx = target == null ? 0 : target.motionX, my = target == null ? 0 : target.motionY, mz = target == null ? 0 : target.motionZ;
            // its own damage whatever the gun and the table: armour and the part hit after, as for any bullet
            if (target != null) bullet.damage = RubberRule.DAMAGE;
            RubberServer.struck(target, () -> BulletConfig.LAMBDA_STANDARD_ENTITY_HIT.accept(bullet, hit));
            // the hit landed: it took health off, or found one at the floor already (it takes nothing there) not out of
            // harm's way; a hit that did no harm (no PvP, a claim) does nothing more
            if (target == null) return;
            boolean landed = target.getHealth() + target.getAbsorptionAmount() < before
                    || (target.getHealth() <= RubberRule.FLOOR + 1e-3F && !target.isEntityInvulnerable());
            if (!landed) return;
            // the slug's push is its own: not on top of the game's (1.7.10's NTM begins a hit with the game's own of 0
            // damage, which knocks back whatever the round's knockback)
            target.motionX = mx;
            target.motionY = my;
            target.motionZ = mz;
            RubberServer.hit(bullet, target);
        };
        int mags = NewAmmo.addTo(config, g -> true, accepted -> accepted.contains(XFactory12ga.g12));
        GunFeel.LOGGER.info("The 12 gauge rubber slug: config {}, in {} magazines", config.id, mags);
    }
}
