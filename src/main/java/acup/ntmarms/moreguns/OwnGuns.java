package acup.ntmarms.moreguns;

import net.minecraft.world.entity.player.Player;
import acup.ntmarms.gas.GasServer;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BiConsumer;

import com.hbm.entity.projectile.BulletBaseMK4Entity;
import com.hbm.explosion.vanillant.ComposableExplosion;
import com.hbm.explosion.vanillant.standard.WeaponExplosionEntityProcessor;
import com.hbm.items.ModItems;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.Crosshair;
import com.hbm.items.weapon.sedna.GunConfig;
import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.items.weapon.sedna.GunBaseNTItem.GunState;
import com.hbm.items.weapon.sedna.GunBaseNTItem.LambdaContext;
import com.hbm.items.weapon.sedna.GunBaseNTItem.WeaponQuality;
import com.hbm.items.weapon.sedna.Receiver;
import com.hbm.items.weapon.sedna.factory.Lego;
import com.hbm.items.weapon.sedna.factory.XFactory44;
import com.hbm.items.weapon.sedna.mags.MagazineFullReload;
import com.hbm.items.weapon.sedna.mags.MagazineInfinite;
import com.hbm.registration.Registrar;
import com.hbm.registration.RegistryHandle;
import com.hbm.sound.ModSounds;
//? if >=26 {
import com.hbm.lib.ModDamageTypes;
//?} else {
/*import com.hbm.util.DamageClass;
*///?}

import acup.ntmarms.BalanceGunsBase;
import acup.ntmarms.ModRegistrar;
import acup.ntmarms.NtmBlast;
import acup.ntmarms.gl54.Gl54Anim;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
//? if <26
/*import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;*/
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;

/**
 * Three guns of the mod's own: the Mandrake (a drum of .44, wide of the mark till it is given a laser), the Self-Charger
 * (plasma that needs no round and wears the gun out) and the Nauseator (lumps of compressed biomass in an arc). The first two
 * strike with their second key (GunStrikes). What they do to anyone is the balance's (its names: GunMoves.NAMES).
 */
public final class OwnGuns {
    public static final Map<String, RegistryHandle<GunBaseNTItem>> GUNS = new LinkedHashMap<>();
    /** what is put on them, by the item's name */
    public static final Map<String, RegistryHandle<Item>> PARTS = new LinkedHashMap<>();

    private static final float REACH = OwnGunNumbers.LUMP_REACH;
    //? if >=26 {
    private static final net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> SICK = MobEffects.NAUSEA;
    //?} else {
    /*private static final net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> SICK = MobEffects.CONFUSION;
    *///?}

    /** the plasma: no item stands for it */
    public static final BulletConfig PLASMA = new BulletConfig().setVel(OwnGunNumbers.PLASMA_SPEED).setSpread(0F).setLife(OwnGunNumbers.PLASMA_LIFE).setWear(1F).setKnockback(0F)
            //? if >=26 {
            .setupDamageClass(ModDamageTypes.PLASMA)
            //?} else {
            /*.setupDamageClass(DamageClass.PLASMA)
            *///?}
            .setRicochetAngle(0F);
    /** the lump of biomass */
    public static final BulletConfig LUMP = new BulletConfig().setItem(() -> ModItems.BIOMASS_COMPRESSED.get()).setReloadCount(OwnGunNumbers.LUMP_LOADS).setVel(OwnGunNumbers.LUMP_SPEED).setGrav(OwnGunNumbers.LUMP_FALL)
            .setLife(OwnGunNumbers.LUMP_LIFE)
            .setSpread(0F).setKnockback(0F).setHeadshot(1F).setOnImpact(OwnGuns::splash);

    private OwnGuns() {
    }

    public static void register(IEventBus modBus) {
        ModRegistrar.subscribe(modBus);
        BalanceGunsBase.name(PLASMA, "selfcharge");
        gun(GunMoves.MANDRAKE, OwnGuns::mandrake);
        gun(GunMoves.SELF_CHARGER, OwnGuns::selfCharger);
        gun(GunMoves.NAUSEATOR, OwnGuns::nauseator);
        for (String part : OwnGunParts.NAMES) PARTS.put(part, Registrar.registerItem(ModRegistrar.NAMESPACE + ":" + part, props -> new GunParts.PartItem(part, props), () -> new Item.Properties().stacksTo(16)));
        ResourceKey<CreativeModeTab> weapons = ResourceKey.create(Registries.CREATIVE_MODE_TAB, Identifier.fromNamespaceAndPath("hbm", "weapons"));
        modBus.addListener(BuildCreativeModeTabContentsEvent.class, e -> {
            if (!e.getTabKey().equals(weapons) || !MoreGuns.on()) return;
            for (var g : GUNS.values()) e.accept(new ItemStack(g.get()));
            for (var p : PARTS.values()) e.accept(new ItemStack(p.get()));
        });
        //? if >=26 {
        GunParts.register();
        //?} else {
        /*modBus.addListener(FMLCommonSetupEvent.class, e -> e.enqueueWork(GunParts::register));
        *///?}
    }

    //? if >=26 {
    private static void gun(String name, java.util.function.Supplier<GunConfig.Builder> config) {
    //?} else {
    /*private static void gun(String name, java.util.function.Supplier<GunConfig> config) {
    *///?}
        GUNS.put(name, Registrar.registerItem(ModRegistrar.NAMESPACE + ":" + name, props -> new GunBaseNTItem(WeaponQuality.A_SIDE, props, config.get()), Item.Properties::new));
    }

    /** the gun's name if it is one of these, else null */
    public static String name(ItemStack stack) {
        for (var g : GUNS.entrySet()) if (stack.is(g.getValue().get())) return g.getKey();
        return null;
    }

    //? if >=26 {
    private static Receiver.Builder receiver() {
        return Receiver.builder();
    }

    private static GunConfig.Builder base(String gun, float lasts, Receiver.Builder receiver) {
        var config = GunConfig.builder()
    //?} else {
    /*private static Receiver receiver() {
        return new Receiver(0);
    }

    private static GunConfig base(String gun, float lasts, Receiver receiver) {
        var config = new GunConfig()
    *///?}
                .dura(lasts).draw(GunMoves.DRAW).inspect(GunMoves.INSPECT).crosshair(Crosshair.CIRCLE).smoke(Lego.LAMBDA_STANDARD_SMOKE).rec(receiver)
                .setupStandardConfiguration()
                .anim((stack, type) -> {
                    var clip = GunMoves.clip(gun, type.name());
                    return clip == null ? null : Gl54Anim.bus(clip);
                });
        return config.orchestra((stack, ctx) -> GunStrikes.orchestra(gun, stack, ctx));
    }

    //? if >=26 {
    private static GunConfig.Builder mandrake() {
    //?} else {
    /*private static GunConfig mandrake() {
    *///?}
        return base(GunMoves.MANDRAKE, OwnGunNumbers.MANDRAKE_LASTS, receiver().dmg(OwnGunNumbers.MANDRAKE_DAMAGE).delay(GunMoves.MANDRAKE_DELAY).auto(true).dryfireAfterAuto(true)
                .spread(OwnGunNumbers.MANDRAKE_SPREAD).spreadHipfire(OwnGunNumbers.MANDRAKE_HIP).reload(GunMoves.MANDRAKE_RELOAD).jam(GunMoves.MANDRAKE_JAM)
                .sound(() -> (SoundEvent) ModSounds.GUN_GREASEGUN_FIRE.get(), 1F, 0.85F)
                .mag(new MagazineFullReload(0, OwnGunNumbers.MANDRAKE_HOLDS).addConfigs(XFactory44.m44_bp, XFactory44.m44_sp, XFactory44.m44_fmj, XFactory44.m44_jhp, XFactory44.m44_ap, XFactory44.m44_express))
                .offset(1.0, -0.0625 * 2.5, -0.25D).setupStandardFire().recoil(recoil(1.4F, 0.9F)))
                .ps(GunStrikes::strike);
    }

    //? if >=26 {
    private static GunConfig.Builder selfCharger() {
    //?} else {
    /*private static GunConfig selfCharger() {
    *///?}
        return base(GunMoves.SELF_CHARGER, OwnGunNumbers.SELF_CHARGER_LASTS, receiver().dmg(OwnGunNumbers.SELF_CHARGER_DAMAGE).delay(GunMoves.SELF_CHARGER_DELAY).auto(true)
                .spread(OwnGunNumbers.SELF_CHARGER_SPREAD).spreadHipfire(OwnGunNumbers.SELF_CHARGER_HIP).jam(GunMoves.SELF_CHARGER_JAM)
                .sound(() -> (SoundEvent) ModSounds.GUN_LASER_GATLING_FIRE.get(), 1F, 0.8F)
                .mag(new MagazineInfinite(PLASMA))
                .offset(1.0, -0.0625 * 2, -0.25D).setupStandardFire()
                .fire((stack, ctx) -> {
                    Lego.LAMBDA_STANDARD_FIRE.accept(stack, ctx);
                    if (GunParts.on(stack, OwnGunParts.COMPRESSOR)) GunBaseNTItem.setWear(stack, ctx.configIndex(),
                            OwnGunNumbers.pressedWear(GunBaseNTItem.getWear(stack, ctx.configIndex()), PLASMA.wear, ctx.config().getDurability(stack)));
                })
                .recoil((stack, ctx) -> {
                    // plasma: nothing pushes back
                }))
                .ps(GunStrikes::strike);
    }

    //? if >=26 {
    private static GunConfig.Builder nauseator() {
    //?} else {
    /*private static GunConfig nauseator() {
    *///?}
        return base(GunMoves.NAUSEATOR, OwnGunNumbers.NAUSEATOR_LASTS, receiver().dmg(OwnGunNumbers.NAUSEATOR_DAMAGE).delay(GunMoves.NAUSEATOR_DELAY).auto(true)
                .spreadHipfire(0F).reload(GunMoves.NAUSEATOR_RELOAD).jam(GunMoves.NAUSEATOR_JAM)
                .sound(() -> (SoundEvent) ModSounds.GUN_CONGO_FIRE.get(), 1F, 0.65F)
                .mag(new MagazineFullReload(0, OwnGunNumbers.NAUSEATOR_HOLDS).addConfigs(LUMP))
                .offset(1.0, -0.0625 * 2, -0.25D).setupStandardFire().recoil(recoil(2.5F, 0.6F)))
                .hideCrosshair(false);
    }

    // the camera's kick: less of it with the gravity unit
    private static BiConsumer<ItemStack, LambdaContext> recoil(float up, float side) {
        return (stack, ctx) -> {
            boolean gravity = GunParts.on(stack, OwnGunParts.GRAVITY);
            GunBaseNTItem.setupRecoil(OwnGunNumbers.kick(up, gravity), OwnGunNumbers.kick(side, gravity) * (float) ctx.getPlayer().getRandom().nextGaussian());
        };
    }

    // the lump bursts: a blow to all near, that breaks no block, sickness, and acid on the armour of all it can reach
    private static void splash(BulletBaseMK4Entity bullet, HitResult hit) {
        if (!(bullet.level() instanceof ServerLevel level)) return;
        if (hit instanceof net.minecraft.world.phys.EntityHitResult e && OwnGunNumbers.leaves(e.getEntity() == bullet.getThrower(), bullet.tickCount)) return;
        Vec3 at = hit.getLocation();
        ComposableExplosion burst = new ComposableExplosion(level, at.x, at.y, at.z, REACH, bullet.getThrower());
        var blow = new WeaponExplosionEntityProcessor(OwnGunNumbers.LUMP_EDGE, bullet.damage);
        //? if >=26 {
        blow.piercing(bullet.config.armorThresholdNegation, bullet.config.armorPiercingPercent).knockback(OwnGunNumbers.LUMP_PUSH);
        //?} else {
        /*blow.setupPiercing(bullet.config.armorThresholdNegation, bullet.config.armorPiercingPercent).setKnockback(OwnGunNumbers.LUMP_PUSH);
        *///?}
        NtmBlast.hurt(burst, blow);
        burst.explode();
        for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(REACH), e -> e.isAlive() && !e.isSpectator()
                && e.getBoundingBox().distanceToSqr(at) <= REACH * REACH)) {
            near.addEffect(new MobEffectInstance(SICK, OwnGunNumbers.SICK_TICKS), bullet.getThrower());
            boolean spared = near instanceof Player p && (p.getAbilities().invulnerable || bullet.getThrower() instanceof Player by && by != p && !p.canHarmPlayer(by));
            // after the blow: a lump does not make its own stronger; from a little before the wall it has struck
            if (!spared && seen(at.subtract(bullet.getDeltaMovement().normalize().scale(0.1)), near) > 0F) GasServer.lump(near);
        }
        //? if >=26 {
        var crumbs = new ItemParticleOption(ParticleTypes.ITEM, ModItems.BIOMASS_COMPRESSED.get());
        //?} else {
        /*var crumbs = new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(ModItems.BIOMASS_COMPRESSED.get()));
        *///?}
        level.sendParticles(crumbs, at.x, at.y, at.z, 40, 0.4, 0.4, 0.4, 0.18);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.SLIME_BLOCK_BREAK, SoundSource.PLAYERS, 2F, 0.6F + level.getRandom().nextFloat() * 0.2F);
        bullet.discard();
    }

    private static float seen(Vec3 from, net.minecraft.world.entity.Entity by) {
        //? if >=26 {
        return net.minecraft.world.level.ServerExplosion.getSeenPercent(from, by);
        //?} else {
        /*return net.minecraft.world.level.Explosion.getSeenPercent(from, by);
        *///?}
    }
}
