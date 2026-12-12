package acup.gunfeel;

import java.lang.ref.WeakReference;

import org.jspecify.annotations.Nullable;

import com.hbm.entity.projectile.EntityBulletBaseMK4;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;

/**
 * The head and limb multiplier of a shot (ModelHeads.multiplier) and the decision behind it, kept for the log even
 * after a killing hit.
 *
 * <p>It stands in place of NTM's own headshot multiplier, not on top of it: NTM 1.7.10 multiplies a bullet's damage by
 * the round's headshotMult (1.25 by default) before the armour when it hits above its line; here the hit starts from
 * the bullet's own damage ({@link #base}) and the part hit counts after the armour, NTM's threshold and resistance and
 * the points ({@link #afterArmor}): a bullet goes through the armour, then hurts the body. NTM's beams have no headshot.
 * The multiplier is armed for the one hurt the bullet's NTM call makes ({@link #attack}).
 *
 * <p>Which part is hit is the model hitboxes' (ModelHits; a player's bullet: what its client saw, ClientHits). With them
 * off, or with NTM's compatibility mode on (DamageMode), nothing is ours and NTM's multiplier stays.
 */
public final class HeadDamage {
    /** not ours: NTM's number */
    private static final ModelHeads.Hit NTMS = new ModelHeads.Hit(false, false, "disabled", "NTM's compatibility mode", 0F);

    private record Last(WeakReference<EntityBulletBaseMK4> bullet, WeakReference<Entity> target, ModelHeads.Hit hit) {}
    private static final ThreadLocal<Last> LAST = new ThreadLocal<>();

    private record Pending(EntityLivingBase target, float multiplier) {}
    private static final ThreadLocal<Pending> PENDING = new ThreadLocal<>();
    /** the target of the hurt under way when the hit is on its head (DamageCap: the head's cap) */
    private static final ThreadLocal<EntityLivingBase> HEAD = new ThreadLocal<>();
    // the target of the attack under way, whatever its part
    private static final ThreadLocal<EntityLivingBase> ATTACK = new ThreadLocal<>();

    private HeadDamage() {
    }

    /** the armed multiplier taken by the hurt of its target (FinalDamage.of) */
    static float afterArmor(EntityLivingBase target, float damage) {
        Pending p = PENDING.get();
        if (p == null || p.target() != target) return damage;
        PENDING.remove();
        // a blast on the final scheme's ladder has no head nor limb (BalanceFinal.blastAt)
        return BalanceFinal.blastNow(target) ? damage : damage * p.multiplier();
    }

    /** the NTM call that hurts the target with this damage */
    @FunctionalInterface
    public interface Hurt {
        boolean hurt(float damage);
    }

    /** the bullet's hit on {@code target}: {@code hurt} with {@code damage}, its part's multiplier taken after the armour */
    public static boolean attack(EntityLivingBase target, float damage, float multiplier, Hurt hurt) {
        EntityLivingBase head = HEAD.get(), attacked = ATTACK.get();
        Pending previous = PENDING.get();
        put(HEAD, multiplier >= ModelHeads.multiplier(true, false) - 1e-3F ? target : null);
        put(ATTACK, target);
        put(PENDING, multiplier == 1F ? null : new Pending(target, multiplier));
        try {
            return hurt.hurt(damage);
        } finally {
            put(PENDING, previous);
            put(HEAD, head);
            put(ATTACK, attacked);
        }
    }

    private static <T> void put(ThreadLocal<T> in, @Nullable T value) {
        if (value == null) in.remove();
        else in.set(value);
    }

    /** {@code hurt} of a gun's on {@code target} with no part's multiplier (a blast on the body): a shot's all the same */
    public static boolean shot(EntityLivingBase target, java.util.function.BooleanSupplier hurt) {
        EntityLivingBase attacked = ATTACK.get();
        ATTACK.set(target);
        try {
            return hurt.getAsBoolean();
        } finally {
            put(ATTACK, attacked);
        }
    }

    /** the hurt under way on {@code target} is a shot's, through {@link #attack} or {@link #shot} (the hit marker) */
    public static boolean inAttack(EntityLivingBase target) {
        return ATTACK.get() == target;
    }

    /** the hurt under way on {@code target} is a hit on its head (through {@link #attack}) */
    public static boolean onHead(EntityLivingBase target) {
        return HEAD.get() == target;
    }

    /**
     * an MK4 bullet's damage on {@code target} before the armour; its part's multiplier: {@link #multiplier}.
     * {@code original}: NTM's, its own headshot multiplier in it
     */
    public static float base(EntityBulletBaseMK4 bullet, EntityLivingBase target, MovingObjectPosition impact, float original) {
        // a player's bullet: the part its client saw it hit
        ModelHeads.Hit hit = DamageMode.ours() ? ClientHits.part(bullet, target) : null;
        if (hit == null) hit = hit(target, impact);
        LAST.set(new Last(new WeakReference<>(bullet), new WeakReference<>(target), hit));
        return hit.applied() ? bullet.damage : original;
    }

    /** the multiplier of the part the last {@link #base} found */
    public static float multiplier(EntityBulletBaseMK4 bullet, EntityLivingBase target) {
        Last last = last(bullet, target);
        return last == null ? 1F : multiplier(last.hit());
    }

    public static float beamMultiplier(EntityLivingBase target, MovingObjectPosition impact) {
        return multiplier(hit(target, impact));
    }

    private static float multiplier(ModelHeads.Hit hit) {
        return hit.applied() ? ModelHeads.multiplier(hit.head(), hit.source().equals("limbs")) : 1F;
    }

    private static @Nullable Last last(EntityBulletBaseMK4 bullet, Entity target) {
        Last last = LAST.get();
        return last != null && last.bullet().get() == bullet && last.target().get() == target ? last : null;
    }

    private static ModelHeads.Hit hit(EntityLivingBase target, MovingObjectPosition impact) {
        if (!DamageMode.ours()) return NTMS;
        ModelHeads.Hit hit = ModelHits.head(target, impact.hitVec);
        if (hit.applied() && (!hit.head() || hit.source().equals("height")) && ModelHits.limb(target, impact.hitVec))
            return new ModelHeads.Hit(true, false, "limbs", "a known limb over the guess by height", 1F);
        return hit;
    }

    public static ModelHeads.Hit last(EntityBulletBaseMK4 bullet, Entity target, Vec3 point) {
        Last last = last(bullet, target);
        return last != null ? last.hit() : ModelHits.head(target, point);
    }
}
