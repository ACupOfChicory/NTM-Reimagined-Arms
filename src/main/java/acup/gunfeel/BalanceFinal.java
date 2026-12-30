package acup.gunfeel;

import java.util.Map;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * The balance's final scheme (server setting balance.final; BalanceFinalRule): a bullet or a beam of a pair of the
 * scheme's table on a player, or on anyone wearing a piece of the table's sets, does {@code 20 / N} HP a click whose
 * projectiles all hit, N worked out from the pair's tier, the set's, the pair's raw DPS and role (the TTK ladder of
 * balance.final.ttk). NTM's damage, the set's threshold and resistance and the formula C are not in it. The part hit
 * (head ×1.75, limb ×0.5), the damage cap and the pools of DNS, FAU and euphemium come after, as before; the hit's
 * share by range (balance.final.range, BalanceRangeRule) by the pair's role and the shooter's distance, and by what is
 * left of the shot past the blocks, water and bodies on its way (BalanceFinalBase.left).
 *
 * <p>Blasts (balance.final.blast; Fable 12.3, BalanceBlastRule): a launcher's round's or an NTM hand grenade's blast on
 * the same targets takes the ladder's share of the health and pool, the GL-54's fragment grenades a burst's share; the
 * other blasts keep formula C (balanceBlast*). Out of it: an explosive bullet's blast on anyone but the creature it struck, and shots of no
 * pair of the table (NTM's mobs' shots of no gun, a turret's on a mob, other games' guns): NTM's numbers. NTM's turrets on
 * players have their own table (TurretRule). Off: everything as X908.
 */
public final class BalanceFinal extends BalanceFinalBase {
    private BalanceFinal() {
    }

    static volatile Map<Entity, Integer> standShots;

    public static float hitAs(Entity projectile, LivingEntity shooter, com.hbm.items.weapon.sedna.BulletConfig from, com.hbm.items.weapon.sedna.BulletConfig as,
            float share) {
        return BalanceFinalBase.hitAs(projectile, shooter == null ? null : EntityBody.of(shooter), from, as, share, ShotsPort.READS, BalanceFinalBase::marks);
    }

    public static float shareOf(Entity projectile, LivingEntity shooter, com.hbm.items.weapon.sedna.BulletConfig from,
            com.hbm.items.weapon.sedna.BulletConfig as, float share) {
        return BalanceFinalBase.shareOf(projectile, shooter == null ? null : EntityBody.of(shooter), from, as, share, ShotsPort.READS, BalanceFinalBase::marks);
    }

    static void fired(Entity projectile, LivingEntity shooter, net.minecraft.world.item.Item gunItem, com.hbm.items.weapon.sedna.BulletConfig ammo) {
        BalanceFinalBase.fired(projectile, shooter == null ? null : EntityBody.of(shooter), gunItem, ammo, ShotsPort.READS, BalanceFinalBase::marks);
    }

    public static void submunition(Entity projectile, LivingEntity thrower) {
        BalanceFinalBase.submunition(projectile, thrower == null ? null : EntityBody.of(thrower), ShotsPort.READS, BalanceFinalBase::marks);
    }

    public static void beamSub(Entity beam, LivingEntity thrower, com.hbm.items.weapon.sedna.BulletConfig config) {
        BalanceFinalBase.beamSub(beam, thrower == null ? null : EntityBody.of(thrower), config, ShotsPort.READS, BalanceFinalBase::marks);
    }

    static String pairOf(Entity projectile) {
        return BalanceFinalBase.pairOf(projectile);
    }

    static String gunName(net.minecraft.world.item.Item item) {
        return Reads.gunName0(item);
    }

    static String ammoName(com.hbm.items.weapon.sedna.BulletConfig ammo) {
        return Reads.ammoName0(ammo);
    }

    // ---------------------------------------------------------------- a hit

    /**
     * the scheme's view of a hit in words, for the stands: its pair, the set it takes on the target and the damage of
     * a click on the body ("stg77.r556_ap on hev, 1.18 a click"); null when the hit is not the scheme's
     */
    public static String describe(LivingEntity target, DamageSource source) {
        return describeOf(hit(target, source));
    }

    /**
     * the hit the scheme takes, or null when it is not the scheme's (blasts, pairs of no line or of the table, targets
     * that are not players and wear nothing of the table)
     */
    static Hit hit(LivingEntity target, DamageSource source) {
        return BalanceFinalBase.hit(target == null ? null : EntityBody.of(target), source, ShotsPort.READS, BalanceFinalBase::on, EuphImmunityBase.NowPort.NOW);
    }

    /** the stand: the damage of one projectile of pair {@code id} on {@code target}'s body (its health's scale), NaN when not the scheme's */
    static float clickOn(LivingEntity target, String id) {
        return clickOn(EntityBody.of(target), id, BalanceOn.ON);
    }

    /**
     * the set the scheme takes on {@code target}: a full set of one kind its own (with its pool), a mixed or incomplete
     * one by the slots' weights (no pool), nothing of the table: bare (players only); null when not the scheme's
     */
    static BalanceFinalRule.Armor armorOf(LivingEntity target, State s) {
        return armorOf(EntityBody.of(target), s, EuphImmunityBase.NowPort.NOW, BalanceOn.ON);
    }

    /**
     * what the scheme leaves of a hit on {@code target} (in place of NTM's threshold and resistance and formula C), or
     * NaN when the hit is not the scheme's
     */
    static float damage(LivingEntity target, DamageSource source) {
        return BalanceFinalBase.damage(target == null ? null : EntityBody.of(target), source, ShotsPort.READS, BalanceFinalBase::on, EuphImmunityBase.NowPort.NOW);
    }


    /** what a hit takes from a full set's pool (EuphImmunity), or NaN when it is not the scheme's */
    static float drain(LivingEntity target, DamageSource source) {
        return BalanceFinalBase.drain(target == null ? null : EntityBody.of(target), source, ShotsPort.READS, BalanceFinalBase::on, EuphImmunityBase.NowPort.NOW);
    }

    /**
     * a shot or a beam left to NTM's numbers (NTM's threshold and resistance, then vanilla's armour, no formula C): a
     * turret's on anything but a player, a mob's of no pair of the table; with the one door any on a mob
     */
    static boolean ntmShot(LivingEntity target, DamageSource source) {
        if (HurtDoorBase.on() && !(target instanceof net.minecraft.world.entity.player.Player)) return true;
        return turretOnMob(EntityBody.of(target), source) || BalanceFinalBase.ntmShot(null, source, ShotsPort.READS, BalanceFinalBase::on);
    }

    // ---------------------------------------------------------------- blasts (balance.final.blast; Fable 11.2, 12.3)

    public static void grenade(com.hbm.entity.grenade.GrenadeUniversalEntity grenade, Runnable explode) {
        BalanceFinalBase.grenade(grenade, explode, ShotsPort.READS, BalanceFinalBase::marks);
    }

    public static boolean blastAt(com.hbm.explosion.vanillant.ComposableExplosion explosion, ExplosiveDamage.Blast blast, LivingEntity target, boolean struck,
            boolean explosive, java.util.function.Supplier<Boolean> hurt) {
        return BalanceFinalBase.blastAt(explosion, blast, target == null ? null : EntityBody.of(target), struck, explosive, hurt,
                ShotsPort.READS, BalanceFinalBase::on, EuphImmunityBase.NowPort.NOW);
    }

    public static boolean blastNow(LivingEntity target) {
        return BalanceFinalBase.blastNow(target == null ? null : EntityBody.of(target), ShotsPort.READS);
    }

    static boolean takes(LivingEntity target, DamageSource source) {
        return BalanceFinalBase.takes(EntityBody.of(target), source, ShotsPort.READS, BalanceFinalBase::on, EuphImmunityBase.NowPort.NOW);
    }

    /** a flamer pair's bullet hit {@code target}: what it leaves burning, {HP a tick, life ticks}, or null (FlamerScheme) */
    public static double[] flamerBurn(LivingEntity target, Entity bullet) {
        return BalanceFinalBase.flamerBurn(EntityBody.of(target), bullet, ShotsPort.READS, BalanceFinalBase::on, EuphImmunityBase.NowPort.NOW);
    }

    /** a fire of the pair {@code id} (a puddle, a lump) on {@code target}: HP a tick, 0 when it is not the scheme's */
    public static double flamerStanding(LivingEntity target, String id, int shooter) {
        return BalanceFinalBase.flamerStanding(EntityBody.of(target), id, shooter, ShotsPort.READS, BalanceFinalBase::on, EuphImmunityBase.NowPort.NOW);
    }

    /** the pair whose burning a flamer's bullet leaves on what it hits: a hand flamer's, the Fritz's */
    public static String flamerPairOf(Entity bullet) {
        return flamePairOf(bullet);
    }

    /** the pair a flamer's bullet's puddles and lumps are of: the Fritz's fuel burns as the hand flamer's does */
    public static String puddlePairOf(Entity bullet) {
        String pair = BalanceFinalBase.pairOf(bullet);
        return pair != null ? pair : turretPuddleOf(bullet);
    }

    // ---------------------------------------------------------------- the turrets (TurretRule)

    /** NTM's turret fired {@code bullet} */
    public static void turretFired(com.hbm.blockentity.turret.TurretBaseNTBlockEntity turret, Entity bullet) {
        if (!(bullet instanceof com.hbm.entity.projectile.BulletBaseMK4Entity b) || b.level().isClientSide()) return;
        turretFired(b, turretName(turret), ammoName(b.config), ShotsPort.READS);
    }

    /** NTM made {@code source} for a hit of {@code projectile} */
    public static void hitSource(Entity projectile, DamageSource source) {
        turretSource(projectile, source);
    }

    /** NTM made {@code to} of {@code from}: a turret's hit is known by its source, which the hurt no longer names */
    public static void sourceMade(DamageSource from, DamageSource to) {
        turretCarry(from, to);
    }

    /** an artillery turret's shell or rocket goes off, or the fire a turret lit burns, in {@code impact} */
    public static void shell(Runnable impact) {
        turretShell(impact);
    }

    /** NTM's hurt of {@code target} by {@code source}: a turret's shot is the scheme's on players alone */
    public static void hitOn(LivingEntity target, DamageSource source) {
        if (!(target instanceof Player)) turretNotPlayer(source);
    }

    /**
     * a turret with no projectile (Howard, Tauon, Maxwell) is to hurt {@code target}: NTM's hit, but on a player its beam
     * is the scheme's, each of its shots counted (NTM's cooldown after a hit would take a like one for a repeat: the shots of
     * the scheme are all alike)
     */
    public static void turretBeam(com.hbm.blockentity.turret.TurretBaseNTBlockEntity turret, Entity target, DamageSource source) {
        if (target.level().isClientSide()) return;
        if (!(target instanceof Player)) {
            turretBeamOnMob(source);
            return;
        }
        // its source names no place either: the view's tilt goes from the turret
        GunHit.shotFrom(turret.getBlockPos().getX() + 0.5, turret.getBlockPos().getZ() + 0.5, target, source);
        if (!BalanceFinalBase.marks()) return;
        String name = turretName(turret);
        turretBeam(turret instanceof acup.gunfeel.mixin.TurretMaxwellAccess maxwell ? TurretRule.maxwell(maxwell.gunfeel$red(), maxwell.gunfeel$black())
                : TurretRule.of(name, name.equals(TurretRule.TAUON) ? "tau_uranium" : name.equals(TurretRule.HOWARD) ? "dgk" : "none"), source);
        target.invulnerableTime = 0;
    }

    /** {@code share} of a turret's beam got to its target past the blocks and water on its way (BeamTurrets) */
    public static void turretBeamLeft(DamageSource source, float share) {
        beamLeft(source, share);
    }

    // TurretRule's name of a turret (the damaged ones first: they are the whole ones' subclasses), "" for another
    private static String turretName(com.hbm.blockentity.turret.TurretBaseNTBlockEntity t) {
        if (t instanceof com.hbm.blockentity.turret.TurretSentryDamagedBlockEntity) return TurretRule.SENTRY_DAMAGED;
        if (t instanceof com.hbm.blockentity.turret.TurretSentryBlockEntity) return TurretRule.SENTRY;
        if (t instanceof com.hbm.blockentity.turret.TurretFriendlyBlockEntity) return TurretRule.FRIENDLY;
        if (t instanceof com.hbm.blockentity.turret.TurretChekhovBlockEntity) return TurretRule.CHEKHOV;
        if (t instanceof com.hbm.blockentity.turret.TurretJeremyBlockEntity) return TurretRule.JEREMY;
        if (t instanceof com.hbm.blockentity.turret.TurretHowardDamagedBlockEntity) return TurretRule.HOWARD_DAMAGED;
        if (t instanceof com.hbm.blockentity.turret.TurretHowardBlockEntity) return TurretRule.HOWARD;
        if (t instanceof com.hbm.blockentity.turret.TurretRichardBlockEntity) return TurretRule.RICHARD;
        if (t instanceof com.hbm.blockentity.turret.TurretFritzBlockEntity) return TurretRule.FRITZ;
        if (t instanceof com.hbm.blockentity.turret.TurretTauonBlockEntity) return TurretRule.TAUON;
        if (t instanceof com.hbm.blockentity.turret.TurretMaxwellBlockEntity) return TurretRule.MAXWELL;
        return "";
    }

    public static float[] mobOwnArmor(LivingEntity target, DamageSource source) {
        return BalanceFinalBase.mobOwnArmor(EntityBody.of(target), source, ShotsPort.READS, BalanceFinalBase::on, EuphImmunityBase.NowPort.NOW);
    }

    /** The version's live reads; the pair state is core's. */
    static final class Reads implements acup.gunfeel.host.FinalShots {
        static float headMultiplier() { return ModelHeads.multiplier(true, false); }
        private static LivingEntity living(acup.gunfeel.host.Body b) { return (LivingEntity) EntityBody.entity(b); }
        @Override public Object raw(acup.gunfeel.host.Body b) { return EntityBody.entity(b); }
        @Override public boolean client(acup.gunfeel.host.Body b) { return living(b).level().isClientSide(); }
        @Override public boolean gunsOn() { return BalanceGunsBase.pairsKept(); }
        @Override public Object gunOf(acup.gunfeel.host.Body b) { return BalanceGuns.gunOf(living(b)); }
        @Override public String gunName(Object gun) { return gunName0((net.minecraft.world.item.Item) gun); }
        @Override public String gunName(acup.gunfeel.host.Body b, Object gun) { return StackRows.name(living(b), (net.minecraft.world.item.Item) gun, gunName(gun)); }
        @Override public String ammoName(Object ammo) { return ammoName0((com.hbm.items.weapon.sedna.BulletConfig) ammo); }
        @Override public float as(Object gun, Object from, Object as) { return BalanceGuns.as((net.minecraft.world.item.Item) gun, (com.hbm.items.weapon.sedna.BulletConfig) from, (com.hbm.items.weapon.sedna.BulletConfig) as); }
        @Override public String loadedAmmo(acup.gunfeel.host.Body b, Object gun) { return loadedAmmo0(living(b), (net.minecraft.world.item.Item) gun); }
        @Override public long time(Object entity) { return ((Entity) entity).level().getGameTime(); }
        @Override public boolean irConfig(Object config) { return config == com.hbm.items.weapon.sedna.factory.XFactoryEnergy.energy_tesla_ir_sub; }
        @Override public Object direct(Object source) { return ((DamageSource) source).getDirectEntity(); }
        @Override public Object entity(Object source) { return ((DamageSource) source).getEntity(); }
        @Override public String category(Object source) { return BalanceArmor.category((DamageSource) source); }
        @Override public boolean vnt() { return BalanceArmor.vntBlastNow(); }
        @Override public boolean mobShooter(Object source) { return ((DamageSource) source).getEntity() instanceof LivingEntity shooter && !(shooter instanceof Player); }
        @Override public double distance(acup.gunfeel.host.Body b, Object source) { return ((DamageSource) source).getEntity().position().distanceTo(living(b).position()); }
        @Override public boolean logOn() { return BalanceLog.on(); }
        @Override public void logShot(Object projectile, acup.gunfeel.host.Body shooter, Object gun) { BalanceLog.shot((Entity) projectile, living(shooter), (net.minecraft.world.item.Item) gun); }
        @Override public void logHit(acup.gunfeel.host.Body b, Object source, String id, double tier, boolean head) { BalanceLog.hit(living(b), (DamageSource) source, null, id, tier, head); }
        @Override public void countShot(acup.gunfeel.host.Body shooter) {
            var count = standShots;
            if (count != null) count.merge(living(shooter), 1, Integer::sum);
        }
        @Override public float headCap() { return DamageCap.limits().head(); }
        @Override public boolean balanceOn() { return BalanceOn.ON.getAsBoolean(); }
        @Override public String worn(acup.gunfeel.host.Body b, int slot) { return BalanceArmorBase.setOfWorn(b, slot); }
        @Override public boolean bulletBlast() { return BalanceArmor.bulletBlastNow(); }
        @Override public Object struckNow() { return ExplosiveDamage.struckNow(); }
        @Override public Object bulletNow() { return ExplosiveDamage.bulletNow(); }
        @Override public boolean explosion(Object source) { return ((DamageSource) source).is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION); }
        @Override public int entityId(Object entity) { return ((Entity) entity).getId(); }
        @Override public boolean rawClient(Object entity) { return ((Entity) entity).level().isClientSide(); }
        @Override public String grenadeFilling(Object grenade) { return NtmApi.filling((com.hbm.entity.grenade.GrenadeUniversalEntity) grenade); }
        @Override public Object boundBullet(Object blast) { return ExplosiveDamage.bulletOf((ExplosiveDamage.Blast) blast); }
        @Override public Object projectileOwner(Object bullet) { return ((com.hbm.entity.projectile.BulletBaseMK4Entity) bullet).getOwner(); }
        @Override public Object currentImpact() { return ExplosiveDamage.current(); }
        @Override public Object exploder(Object explosion) { return NtmBlast.source((com.hbm.explosion.vanillant.ComposableExplosion) explosion); }
        @Override public boolean playerEntity(Object entity) { return entity instanceof Player; }
        @Override public double boxDistance(acup.gunfeel.host.Body target, Object value) {
            var center = NtmBlast.at((com.hbm.explosion.vanillant.ComposableExplosion) value);
            var box = living(target).getBoundingBox();
            double dx = Math.max(Math.max(box.minX - center.x, 0), center.x - box.maxX);
            double dy = Math.max(Math.max(box.minY - center.y, 0), center.y - box.maxY);
            double dz = Math.max(Math.max(box.minZ - center.z, 0), center.z - box.maxZ);
            return Math.sqrt(dx * dx + dy * dy + dz * dz);
        }
        @Override public double blastSize(Object explosion) { return NtmBlast.size((com.hbm.explosion.vanillant.ComposableExplosion) explosion); }
        @Override public Object ownAttribute(acup.gunfeel.host.Body target, int which) { return living(target).getAttribute(which == 0 ? net.minecraft.world.entity.ai.attributes.Attributes.ARMOR : net.minecraft.world.entity.ai.attributes.Attributes.ARMOR_TOUGHNESS); }
        @Override public Object ownModifier(Object attribute) { return ((net.minecraft.world.entity.ai.attributes.AttributeInstance) attribute).getModifier(BalanceKit.FBI_ARMOR); }
        @Override public double attributeBase(Object attribute) { return ((net.minecraft.world.entity.ai.attributes.AttributeInstance) attribute).getBaseValue(); }
        @Override public double modifierAmount(Object modifier) { return ((net.minecraft.world.entity.ai.attributes.AttributeModifier) modifier).amount(); }
        @Override public void logBlastHit(acup.gunfeel.host.Body b, Object source, Object projectile, String id, double tier, boolean head) { BalanceLog.hit(living(b), (DamageSource) source, (Entity) projectile, id, tier, head); }
        @Override public float shotDamage(Object projectile) {
            return projectile instanceof com.hbm.entity.projectile.BulletBaseMK4Entity b ? b.damage
                    : projectile instanceof com.hbm.entity.projectile.BulletBeamBaseEntity b ? b.damage : Float.NaN;
        }
        @Override public double radResistance(acup.gunfeel.host.Body b) { return com.hbm.handler.HazmatRegistry.getResistance(living(b)); }
        @Override public boolean struckHead(acup.gunfeel.host.Body b) {
            if (!(ExplosiveDamageBase.impactNow() instanceof net.minecraft.world.phys.HitResult hit) || !(ExplosiveDamageBase.bulletNow() instanceof com.hbm.entity.projectile.BulletBaseMK4Entity bullet)) return false;
            var h = HeadDamage.last(bullet, living(b), hit.getLocation());
            return h != null && h.applied() && h.head();
        }
    static String gunName0(net.minecraft.world.item.Item item) {
        String g = BalanceGuns.gunName(item);
        if (g != null) return g;
        var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item);
        if (id == null || !id.getNamespace().equals(ModRegistrar.NAMESPACE)) return null;
        return id.getPath().equals("gun_gl54") ? "gl54" : acup.gunfeel.moreguns.GunMoves.NAMES.get(id.getPath());
    }
    static String ammoName0(com.hbm.items.weapon.sedna.BulletConfig ammo) {
        if (ammo instanceof acup.gunfeel.gl54.GrenadeType g) {
            var k = g.grenade();
            return k != null ? k.key : g.kind;
        }
        // the Tau Cannon's charged shot is made of the same uranium: the door asks the table for a line of its own
        if (HurtDoorBase.on() && HurtDoorBase.isCharged(ammo)) return CHARGED;
        // no item is its ammo: by its number in NTM's list it would have another name in each version of NTM
        if (HurtDoorBase.on() && ammo != null && ammo == com.hbm.items.weapon.sedna.factory.XFactoryAccelerator.ni4ni_arc) return "ni4ni_arc";
        return BalanceGuns.ammoName(ammo);
    }
    private static String loadedAmmo0(LivingEntity shooter, net.minecraft.world.item.Item gunItem) {
        var stack = shooter.getMainHandItem().getItem() == gunItem ? shooter.getMainHandItem() : shooter.getOffhandItem();
        if (!(stack.getItem() instanceof com.hbm.items.weapon.sedna.GunBaseNTItem gun)) return null;
        try {
            for (int c = 0; c < gun.getConfigCount(); c++)
                for (var rec : NtmApi.receivers(gun.getConfig(stack, c), stack)) {
                    if (rec.getMagazine(stack) == null) continue;
                    // a belt asked without an inventory says the first round it takes, whatever it has just fed
                    if (HurtDoorBase.on() && rec.getMagazine(stack) instanceof com.hbm.items.weapon.sedna.mags.MagazineBelt belt) {
                        var fed = com.hbm.items.weapon.sedna.BulletConfig.configs.get(com.hbm.items.weapon.sedna.mags.MagazineBelt.getMagType(stack));
                        if (belt.acceptedBullets.contains(fed)) return BalanceGuns.ammoName(fed);
                    }
                    if (rec.getMagazine(stack).getType(stack, null) instanceof com.hbm.items.weapon.sedna.BulletConfig b) return BalanceGuns.ammoName(b);
                }
        } catch (RuntimeException e) {
            return null;
        }
        return null;
    }
    }
}
