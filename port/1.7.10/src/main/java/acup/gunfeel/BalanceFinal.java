package acup.gunfeel;

import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import com.hbm.entity.grenade.EntityGrenadeUniversal;
import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.explosion.vanillant.ExplosionVNT;
import com.hbm.handler.HazmatRegistry;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import com.hbm.items.weapon.sedna.Receiver;
import com.hbm.items.weapon.sedna.factory.XFactoryEnergy;
import com.hbm.potion.HbmPotion;

import acup.gunfeel.host.Body;
import acup.gunfeel.host.FinalShots;
import acup.gunfeel.host.HurtNow;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MovingObjectPosition;

/**
 * The balance's final scheme (server setting balance.final; BalanceFinalRule): a bullet or a beam of a pair of the
 * scheme's table on a player, or on anyone wearing a piece of the table's sets, does {@code 20 / N} HP a click whose
 * projectiles all hit, N worked out from the pair's tier, the set's, the pair's raw DPS and role. NTM's damage, the set's
 * threshold and resistance and the formula C are not in it. The part hit, the damage cap and the pools of DNS, FAU and
 * euphemium come after. The scheme is core's (BalanceFinalBase); here its typed calls and the game's reads.
 *
 * <p>Blasts (balance.final.blast): a launcher's round's or an NTM hand grenade's blast on the same targets takes the
 * ladder's share of the health and pool; the part that deals NTM's blasts wraps them in {@link #blastAt} and
 * {@link #grenade}. Shots of no pair of the table are NTM's numbers.
 */
public final class BalanceFinal extends BalanceFinalBase {
    private BalanceFinal() {
    }

    /** the stand: the scheme's shots by shooter, counted while it is set */
    static volatile @Nullable Map<Entity, Integer> standShots;

    private static @Nullable Body body(@Nullable Entity e) {
        return e == null ? null : EntityBody.of(e);
    }

    private static HurtNow now() {
        return EuphImmunityBase.NowPort.NOW;
    }

    // ---------------------------------------------------------------- a shot's pair

    public static float hitAs(Entity projectile, EntityLivingBase shooter, BulletConfig from, BulletConfig as, float share) {
        return hitAs(projectile, body(shooter), from, as, share, ShotsPort.READS, BalanceFinalOn.ON);
    }

    public static float shareOf(Entity projectile, EntityLivingBase shooter, BulletConfig from, BulletConfig as, float share) {
        return shareOf(projectile, body(shooter), from, as, share, ShotsPort.READS, BalanceFinalOn.ON);
    }

    static void fired(Entity projectile, EntityLivingBase shooter, Item gun, BulletConfig ammo) {
        fired(projectile, body(shooter), gun, ammo, ShotsPort.READS, BalanceFinalOn.ON);
    }

    public static void submunition(Entity projectile, EntityLivingBase thrower) {
        submunition(projectile, body(thrower), ShotsPort.READS, BalanceFinalOn.ON);
    }

    public static void beamSub(Entity beam, EntityLivingBase thrower, BulletConfig config) {
        beamSub(beam, body(thrower), config, ShotsPort.READS, BalanceFinalOn.ON);
    }

    static String pairOf(Entity projectile) {
        return BalanceFinalBase.pairOf(projectile);
    }

    // ---------------------------------------------------------------- a hit

    /** the scheme's view of a hit in words, for the stands; null when the hit is not the scheme's */
    public static String describe(EntityLivingBase target, DamageSource source) {
        return describeOf(hit(target, source));
    }

    /**
     * the hit the scheme takes, or null when it is not the scheme's (blasts, pairs of no line or of the table, targets
     * that are not players and wear nothing of the table)
     */
    static Hit hit(EntityLivingBase target, DamageSource source) {
        return hit(body(target), source, ShotsPort.READS, BalanceFinalOn.ON, now());
    }

    /** the stand: the damage of one projectile of pair {@code id} on {@code target}'s body (its health's scale), NaN when not the scheme's */
    static float clickOn(EntityLivingBase target, String id) {
        return clickOn(EntityBody.of(target), id, DamageMode::balance);
    }

    /**
     * what the scheme leaves of a hit on {@code target} (in place of NTM's threshold and resistance and formula C), or
     * NaN when the hit is not the scheme's
     */
    static float damage(EntityLivingBase target, DamageSource source) {
        return damage(body(target), source, ShotsPort.READS, BalanceFinalOn.ON, now());
    }

    /** what a hit takes from a full set's pool (EuphImmunity), or NaN when it is not the scheme's */
    static float drain(EntityLivingBase target, DamageSource source) {
        return drain(body(target), source, ShotsPort.READS, BalanceFinalOn.ON, now());
    }

    // ---------------------------------------------------------------- blasts (balance.final.blast)

    public static void grenade(EntityGrenadeUniversal grenade, Runnable explode) {
        grenade(grenade, explode, ShotsPort.READS, BalanceFinalOn.ON);
    }

    public static boolean blastAt(ExplosionVNT explosion, ExplosiveDamageBase.Blast blast, EntityLivingBase target, boolean struck,
            boolean explosive, Supplier<Boolean> hurt) {
        return blastAt(explosion, blast, body(target), struck, explosive, hurt, ShotsPort.READS, BalanceFinalOn.ON, now());
    }

    public static boolean blastNow(EntityLivingBase target) {
        return blastNow(body(target), ShotsPort.READS);
    }

    // ---------------------------------------------------------------- flamers (FlamerScheme): what burns after the hit

    /** a flamer pair's bullet hit {@code target}: what it leaves burning, {HP a tick, life ticks}, or null */
    public static double @Nullable [] flamerBurn(EntityLivingBase target, Entity bullet) {
        return flamerBurn(body(target), bullet, ShotsPort.READS, BalanceFinalOn.ON, now());
    }

    /** the same for a puddle's or a lump's of the pair {@code id} */
    public static double @Nullable [] flamerBurnOf(EntityLivingBase target, String id) {
        return flamerBurnOf(body(target), id, ShotsPort.READS, BalanceFinalOn.ON, now());
    }

    public static @Nullable String flamerPairOf(Entity bullet) {
        return pairOf(bullet);
    }

    /** The version's live reads; the pair state is core's. */
    static final class Reads implements FinalShots {
        private static EntityLivingBase living(Body b) { return (EntityLivingBase) EntityBody.entity(b); }
        private static DamageSource source(Object s) { return (DamageSource) s; }

        @Override public Object raw(Body b) { return EntityBody.entity(b); }
        @Override public boolean client(Body b) { return living(b).worldObj.isRemote; }
        @Override public boolean gunsOn() { return BalanceGunsBase.on(); }
        @Override public Object gunOf(Body b) { return BalanceGunsBase.gunOf(living(b)); }

        @Override
        public String gunName(Object gun) {
            String g = BalanceGunsBase.gunName(gun);
            if (g != null) return g;
            String raw = Item.itemRegistry.getNameForObject(gun);
            return raw != null && raw.equals("ntmgunfeel:gun_gl54") ? "gl54" : null;
        }

        // the GL-54's grenades are configs of its own part: 26.2 reads their kind here, not the ammo item
        @Override public String ammoName(Object ammo) { return BalanceGunsBase.ammoName(ammo); }
        @Override public float as(Object gun, Object from, Object as) { return BalanceGunsBase.as(gun, from, as); }

        @Override
        public @Nullable String loadedAmmo(Body b, Object gunItem) {
            // 1.7.10 has no off hand
            ItemStack stack = living(b).getHeldItem();
            if (stack == null || !(stack.getItem() instanceof ItemGunBaseNT gun)) return null;
            try {
                for (int c = 0; c < gun.getConfigCount(); c++)
                    for (Receiver rec : gun.getConfig(stack, c).getReceivers(stack))
                        if (rec.getMagazine(stack).getType(stack, null) instanceof BulletConfig ammo) return BalanceGunsBase.ammoName(ammo);
            } catch (RuntimeException e) {
                return null;
            }
            return null;
        }

        @Override public long time(Object entity) { return ((Entity) entity).worldObj.getTotalWorldTime(); }
        @Override public boolean irConfig(Object config) { return config == XFactoryEnergy.energy_tesla_ir_sub; }
        @Override public Object direct(Object s) { return source(s).getSourceOfDamage(); }
        @Override public Object entity(Object s) { return source(s).getEntity(); }
        @Override public String category(Object s) { return BalanceArmorBase.categoryOf(s); }
        @Override public boolean vnt() { return BalanceArmorBase.vntBlastNow(); }
        @Override public boolean mobShooter(Object s) { return source(s).getEntity() instanceof EntityLivingBase by && !(by instanceof EntityPlayer); }

        @Override
        public double distance(Body b, Object s) {
            Body by = EntityBody.of(source(s).getEntity());
            double dx = by.x() - b.x(), dy = by.y() - b.y(), dz = by.z() - b.z();
            return Math.sqrt(dx * dx + dy * dy + dz * dz);
        }

        @Override public boolean logOn() { return BalanceLog.on(); }
        @Override public void logShot(Object projectile, Body shooter, Object gun) { BalanceLog.shot((Entity) projectile, living(shooter), (Item) gun); }
        @Override public void logHit(Body b, Object s, String id, double tier, boolean head) { BalanceLog.hit(living(b), source(s), null, id, tier, head); }
        @Override public void logBlastHit(Body b, Object s, Object projectile, String id, double tier, boolean head) {
            BalanceLog.hit(living(b), source(s), (Entity) projectile, id, tier, head);
        }

        @Override
        public void countShot(Body shooter) {
            Map<Entity, Integer> count = standShots;
            if (count != null) count.merge(living(shooter), 1, Integer::sum);
        }

        @Override public float headCap() { return DamageCap.limits().head(); }
        @Override public boolean balanceOn() { return DamageMode.balance(); }
        @Override public String worn(Body b, int slot) { return BalanceArmorBase.setOfWorn(b, slot); }
        @Override public boolean bulletBlast() { return BalanceArmorBase.bulletBlastNow(); }
        @Override public Object struckNow() { return ExplosiveDamageBase.struckNow(); }
        @Override public Object bulletNow() { return ExplosiveDamageBase.bulletNow(); }
        @Override public boolean explosion(Object s) { return source(s).isExplosion(); }
        @Override public int entityId(Object entity) { return ((Entity) entity).getEntityId(); }
        @Override public boolean rawClient(Object entity) { return ((Entity) entity).worldObj.isRemote; }
        @Override public String grenadeFilling(Object grenade) { return ((EntityGrenadeUniversal) grenade).getFilling().name().toLowerCase(Locale.ROOT); }
        @Override public Object boundBullet(Object blast) { return ExplosiveDamageBase.bulletOf((ExplosiveDamageBase.Blast) blast); }
        @Override public Object projectileOwner(Object bullet) { return ((EntityBulletBaseMK4) bullet).getThrower(); }
        @Override public Object currentImpact() { return ExplosiveDamageBase.current(); }
        @Override public Object exploder(Object explosion) { return ((ExplosionVNT) explosion).exploder; }
        @Override public boolean playerEntity(Object entity) { return entity instanceof EntityPlayer; }

        @Override
        public double boxDistance(Body target, Object value) {
            ExplosionVNT at = (ExplosionVNT) value;
            AxisAlignedBB box = living(target).boundingBox;
            double dx = Math.max(Math.max(box.minX - at.posX, 0), at.posX - box.maxX);
            double dy = Math.max(Math.max(box.minY - at.posY, 0), at.posY - box.maxY);
            double dz = Math.max(Math.max(box.minZ - at.posZ, 0), at.posZ - box.maxZ);
            return Math.sqrt(dx * dx + dy * dy + dz * dz);
        }

        @Override public double blastSize(Object explosion) { return ((ExplosionVNT) explosion).size; }

        // 1.7.10 has no armour attribute: a mob's own points on a hit of the scheme (core's mobOwnArmor) are left out
        // where the points are summed, by the armour's part
        @Override public @Nullable Object ownAttribute(Body target, int which) { return null; }
        @Override public @Nullable Object ownModifier(Object attribute) { return null; }
        @Override public double attributeBase(Object attribute) { return 0; }
        @Override public double modifierAmount(Object modifier) { return 0; }

        // NTM 1.7.10 sums a player's only (HazmatRegistry.getResistance); 26.2's sums anyone's, the same pieces and Rad-X
        @Override
        public double radResistance(Body b) {
            EntityLivingBase e = living(b);
            if (e instanceof EntityPlayer p) return HazmatRegistry.getResistance(p);
            double sum = 0;
            for (int slot = 1; slot <= 4; slot++) {
                ItemStack piece = e.getEquipmentInSlot(slot);
                if (piece != null) sum += HazmatRegistry.getResistance(piece);
            }
            return e.isPotionActive(HbmPotion.radx) ? sum + 0.2 : sum;
        }

        @Override
        public boolean struckHead(Body b) {
            if (!(ExplosiveDamageBase.impactNow() instanceof MovingObjectPosition hit) || hit.hitVec == null
                    || !(ExplosiveDamageBase.bulletNow() instanceof EntityBulletBaseMK4 bullet)) return false;
            ModelHeads.Hit h = HeadDamage.last(bullet, living(b), hit.hitVec);
            return h.applied() && h.head();
        }
    }
}
