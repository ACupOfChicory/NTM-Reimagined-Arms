package acup.gunfeel.shock;

import org.jspecify.annotations.Nullable;

import com.hbm.items.ItemEnums.EnumCasingType;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.factory.XFactory12ga;
import com.hbm.particle.SpentCasing;

import acup.gunfeel.GunFeel;
import acup.gunfeel.ammo.NewAmmo;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.Item;

/**
 * The 12 gauge electroshock shell (a Taser XREP of NTM's shotguns; 26.2: ShockAmmo): one round, little damage, and a hit
 * on someone shocks them (ShockServer); a hit on one shocked or immune already does most of a slug's damage instead. An
 * item of the mod's own; its NTM config is made once at the mod's init, on both sides in the same order, and goes into
 * every magazine that takes NTM's 12 gauge buckshot (the Maresleg and its kin, the SPAS-12, the Auto-Shotgun and the
 * Sexy one): not the Shredder's, whose rounds are beams.
 */
public final class ShockAmmo {
    private static @Nullable Item item;
    private static @Nullable BulletConfig config;
    // NTM's damage of a click times the ammo's: one pellet of buckshot (the table brings it to about 2)
    public static final float DAMAGE_MULT = 0.125F;

    private ShockAmmo() {
    }

    public static void register() {
        item = NewAmmo.item("ammo_g12_shock");
        FMLCommonHandler.instance().bus().register(new Events());
    }

    /** the shock's slowing, tick by tick as it wears off */
    public static final class Events {
        @SubscribeEvent
        public void tick(TickEvent.ServerTickEvent e) {
            if (e.phase == TickEvent.Phase.END) ShockServer.tick();
        }
    }

    public static @Nullable Item item() {
        return item;
    }

    /** the shell's config (null before the mod's init) */
    public static @Nullable BulletConfig config() {
        return config;
    }

    public static synchronized void setup() {
        if (config != null) return;
        config = new BulletConfig()
                .setItem(item)
                .setCasing(EnumCasingType.BUCKSHOT_ADVANCED, 6)
                .setDamage(DAMAGE_MULT)
                .setSpread(0.01F)
                .setRicochetAngle(5F)
                .setKnockback(0F)
                .setHeadshot(1F)
                .setCasing(new SpentCasing(SpentCasing.CasingType.SHOTGUN).setColor(0x2F6FD8, SpentCasing.COLOR_CASE_12GA).setScale(0.75F).register("12GA_SHOCK"));
        config.onEntityHit = (bullet, hit) -> {
            EntityLivingBase target = hit.entityHit instanceof EntityLivingBase l ? l : null;
            // what the target had before NTM's damage: a hit that did no harm (no PvP, a claim, invulnerable) does not shock
            float before = target == null ? Float.NaN : target.getHealth() + target.getAbsorptionAmount();
            // (26.2 with the balance: a hit on one shocked or immune already does most of a slug of the same gun, not the
            // light one: ShockServer.repeat, BalanceFinal.hitAs; not in the port yet)
            BulletConfig.LAMBDA_STANDARD_ENTITY_HIT.accept(bullet, hit);
            if (target != null) ShockServer.hit(target, before);
        };
        int mags = NewAmmo.addTo(config, g -> true, accepted -> accepted.contains(XFactory12ga.g12));
        GunFeel.LOGGER.info("The 12 gauge shock shell: config {}, in {} magazines", config.id, mags);
    }
}
