package acup.gunfeel;

import org.jspecify.annotations.Nullable;

import com.hbm.extprop.HbmPlayerProps;

import acup.gunfeel.host.Body;
import acup.gunfeel.host.CapNow;
import acup.gunfeel.host.NtmBullets;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.DamageSource;

/**
 * The damage cap (server settings damageCap*): a shooter's click takes at most a share of a player's max health, and
 * any 14 ticks at most another (DamageCapRule).
 *
 * <p>The shooter is the living entity behind the damage: NTM's bullets, beams and grenades carry it as the source's
 * entity ({@code BulletConfig.getDamage}: the projectile deals it, the shooter is behind it); NTM's blasts name the
 * shooter alone (a blast with no projectile is a click of its tick). Damage with no projectile between the shooter and
 * the target and no blast (melee) and damage with no shooter (fire, falling, radiation, gas) is not capped, nor are
 * nuclear blasts and digamma, nor an NTM blast of more raw damage than balanceExplRawLimit (a mine, C4, TNT), nor any
 * NTM blast with damageCapBlasts off.
 *
 * <p>The click is the game tick the projectile came into the world: NTM fires all the rounds of one click in one call,
 * so pellets that land in different ticks still add up as one click.
 *
 * <p>Applied last (FinalDamage): after NTM's armour (threshold and resistance), the points, the potions and the part
 * multiplier (HeadDamage), before absorption takes its share. NTM's shield took its share earlier (LivingHurtEvent); it
 * is read before the hurt and after, counted with the rest, and what it took over the cap is given back. Each shooter
 * has their own cap on each target. The events are DamageEvents's.
 */
public final class DamageCap extends DamageCapBase {
    private DamageCap() {
    }

    /** NTM's bullets are known (NtmBullets, the ballistics' port): without them no shooter is found and nothing capped */
    private static final class Wired {
        static final boolean BULLETS = CoreServices.load(NtmBullets.class, NtmBullets.MISSING) != NtmBullets.MISSING;
    }

    static boolean ready() {
        return Wired.BULLETS && DamageMode.ours();
    }

    static DamageCapRule.Limits limits() {
        return limitsOf();
    }

    /** not capped: no shooter's gun behind it (nuclear, digamma, fire, falling, radiation) */
    static boolean exempt(DamageSource source) {
        return exemptOf(source);
    }

    // ---------------------------------------------------------------- the hurt

    /** what the cap leaves of {@code damage} on the target; {@code raw}: the hurt as it came in */
    static float damage(EntityLivingBase target, DamageSource source, float raw, float damage) {
        return take(target, source, raw, damage, removeBeforeOf(target));
    }

    /** the hurt ended with nothing left for {@link #damage}: the shield's share alone is counted (a player's, with the cap on) */
    static void nothingLeft(EntityLivingBase target, DamageSource source, float raw) {
        Before shield = removeBeforeOf(target);
        if (shield != null) take(target, source, raw, 0F, shield);
    }

    private static float take(EntityLivingBase target, DamageSource source, float raw, float damage, @Nullable Before shield) {
        if (!ready()) return damage;
        Applied hit = damageOf(EntityBody.of(target), target.worldObj, shield, new Hit(source, raw, damage), HitReads.INSTANCE);
        if (hit == null) return damage;
        finishOf(hit);
        return Math.min(hit.result().damage(), damage);
    }

    private record Hit(DamageSource source, float raw, float damage) {}

    private enum HitReads implements DamageEvent<Hit> {
        INSTANCE;

        @Override public Object source(Hit h) { return h.source(); }
        @Override public float original(Hit h) { return h.raw(); }
        @Override public Applied apply(Hit h, Body target, Body shooter, Before before, long now, Shot shot, boolean head) {
            return applyOf(target, shooter, before, now, shot.tick(), head, shot.sniper(), h.damage());
        }
    }

    /** The cap's live reads for core. */
    static final class Reads implements CapNow {
        private static EntityPlayer player(Body b) {
            return (EntityPlayer) EntityBody.entity(b);
        }

        @Override public Object entity(Body target) { return EntityBody.entity(target); }
        @Override public boolean client(Body target) { return EntityBody.entity(target).worldObj.isRemote; }
        @Override public long time(Body target) { return EntityBody.entity(target).worldObj.getTotalWorldTime(); }
        @Override public float shield(Body target) { return HbmPlayerProps.getData(player(target)).shield; }

        @Override
        public <T> T withShield(Body target, ShieldUse<T> use) {
            HbmPlayerProps props = HbmPlayerProps.getData(player(target));
            ShieldBack<T> back = use.take(props, props.shield);
            if (back.give()) props.shield += back.amount();
            return back.value();
        }

        @Override public float takeAmount(Body target, float fallback) { return BalanceArmorBase.takeAmount(EntityBody.entity(target), fallback); }
        @Override public boolean schemeHit(Body target, Object hurt) {
            return BalanceFinal.hit((EntityLivingBase) EntityBody.entity(target), (DamageSource) hurt) != null;
        }
    }

    /** the stand: what was taken off {@code target} forgotten (its ledgers, by every shooter) */
    static void forget(Entity target) {
        forgetOf(EntityBody.of(target));
    }

    static void forget() {
        forgetOf();
    }
}
