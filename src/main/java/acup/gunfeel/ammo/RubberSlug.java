package acup.gunfeel.ammo;

import com.hbm.particle.casing.CasingShape;
import com.hbm.entity.projectile.BulletBaseMK4Entity;
import com.hbm.items.variant.CasingType;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.factory.XFactory12ga;
import com.hbm.registration.RegistryHandle;

import acup.gunfeel.DebugLog;
import acup.gunfeel.NtmApi;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;

/**
 * The 12 gauge rubber slug: a less lethal round. A hit does RubberRule.OF_GUN of the gun's damage before armour (armour
 * takes its share as of any bullet: the balance's armour, NTM's on mobs), and never takes anyone below RubberRule.FLOOR
 * (RubberServer). It pushes the one hit back along the shot, slows and confuses a player or an AI bot, throws it down by
 * a leg and breaks off its aim and reload, frightens an undead off and dazes any other mob (RubberServer). Hardly goes through anything: little damage for the bullet rules' blocks, no piercing.
 * Goes where NTM's 12 gauge buckshot goes, as the shock shell.
 */
public final class RubberSlug {
    public static RegistryHandle<Item> ITEM;
    private static BulletConfig config;
    /** NTM's damage of the shot times this (the bullet rules' blocks see it; a hit's own is RubberRule.OF_GUN) */
    static final float DAMAGE_MULT = 0.2F;

    /** where the slug under way in the hit met its target (the server's thread), or null */
    private static Vec3 hitAt;

    private RubberSlug() {
    }

    static Vec3 hitAt() {
        return hitAt;
    }

    public static void register(IEventBus modBus) {
        ITEM = NewAmmo.item(modBus, "ammo_g12_rubber_slug");
        modBus.addListener(net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent.class, e -> e.enqueueWork(RubberSlug::setup));
        RubberServer.register();
    }

    /** the slug's config (null before the common setup) */
    public static BulletConfig config() {
        return config;
    }

    public static boolean is(BulletConfig c) {
        return c != null && c == config;
    }

    static synchronized void setup() {
        if (config != null) return;
        config = new BulletConfig()
                .setItem(() -> ITEM.get())
                .setCasing(CasingType.SHOTSHELL, 6)
                .setDamage(DAMAGE_MULT)
                .setSpread(0.0F)
                .setRicochetAngle(25F)
                .setKnockback(0F)
                .setHeadshot(1F)
                .setCasing(NtmApi.casing("12GA_RUBBER", CasingShape.SHOTGUN, 0.75F, 0xD9D6CF, NtmApi.CASE_12GA));
        config.onEntityHit = (bullet, hit) -> {
            LivingEntity target = hit instanceof EntityHitResult eh && eh.getEntity() instanceof LivingEntity l ? l : null;
            float before = target == null ? Float.NaN : target.getHealth() + target.getAbsorptionAmount();
            // its own share of the gun's damage: armour and the part hit after, as for any bullet
            float flying = bullet.damage;
            if (target != null) bullet.damage = flying * (RubberRule.OF_GUN / DAMAGE_MULT);
            try {
                BulletConfig.LAMBDA_STANDARD_ENTITY_HIT.accept(bullet, hit);
            } finally {
                bullet.damage = flying;
            }
            // the hit landed: it took health off, or found one at the floor already (it takes nothing there) not
            // behind a shield nor out of harm's way; a hit that did no harm (a shield, no PvP, a claim) does nothing more
            if (target == null) return;
            boolean landed = target.getHealth() + target.getAbsorptionAmount() < before
                    || (target.getHealth() <= RubberRule.FLOOR + 1e-3F && !target.isBlocking() && !target.isInvulnerable());
            if (!landed) return;
            hitAt = hit.getLocation();
            try {
                RubberServer.hit(bullet, target);
            } finally {
                hitAt = null;
            }
        };
        int mags = NewAmmo.addTo(config, g -> true, accepted -> accepted.contains(XFactory12ga.g12));
        DebugLog.LOGGER.info("The 12 gauge rubber slug: config {}, in {} magazines", config.id, mags);
    }
}
