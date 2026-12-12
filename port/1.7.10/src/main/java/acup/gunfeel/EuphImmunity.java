package acup.gunfeel;

import java.util.function.Predicate;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.host.ArmorSuits;
import acup.gunfeel.host.BodyControl;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.potion.Potion;
import net.minecraft.util.DamageSource;

/**
 * Euphemium's invulnerability with a pool, and DNS's and FAU's (server settings balance.immune.*): a hard kill, not an
 * impossible one. The rules, the numbers and the round (pool, window, recovery) are core's (EuphImmunityBase); here the
 * hits are taken off 1.7.10's game:
 *
 * <ul>
 * <li>Euphemium on a player: NTM calls off every attack on the full set (ModEventHandler.onEntityAttacked); that check
 * asks the pool (MixinEuphImmunity).
 * <li>DNS and FAU: Forge's LivingAttackEvent before NTM's listeners calls a bullet, beam or blast off while the pool
 * holds ({@link #early}). Beams and blasts of NTM's go on past a cancelled attack (allowSpecialCancel false), so its
 * LivingHurtEvent, before NTM's shield, answers the same hit the same way ({@link #accepted}).
 * <li>The window drops euphemium's Regeneration and Resistance 128 (MixinEuphEffects).
 * </ul>
 * The state is kept by the player's id for the server's run (a relog does not refill the pool). The AI's soldiers have
 * the pools too ({@link #soldiers}), other mobs not: NTM gives a mob in euphemium no invulnerability at all.
 */
public final class EuphImmunity extends EuphImmunityBase {
    private EuphImmunity() {
    }

    /** the AI's own soldiers (26.2: AiBots.get(e) != null); set by the AI's part, none until then */
    public static volatile Predicate<Entity> soldiers = e -> false;

    /** the suits worn (the armour's part) and the effects taken off (the AI's port) are known: without them NTM's numbers */
    private static final class Wired {
        static final boolean ALL = CoreServices.load(ArmorSuits.class, ArmorSuits.MISSING) != ArmorSuits.MISSING
                && CoreServices.load(BodyControl.class, BodyControl.MISSING) != BodyControl.MISSING;
    }

    private static boolean balance() {
        return Wired.ALL && DamageMode.balance();
    }

    public static boolean on() {
        return on(Kit.EUPHEMIUM);
    }

    public static boolean on(Kit kit) {
        return onOf(kit, EuphImmunity::balance);
    }

    /** NTM's own DNS checks (every hit but a blast called off, blasts down to 0.001) are off: modes formula and pool */
    public static boolean dnsFormula() {
        return dnsFormulaOf(DamageMode::balance);
    }

    /** the tomb's radon gas touched the entity this tick */
    public static void inRadon(Entity entity, long now) {
        inRadonOf(EntityBody.of(entity), now);
    }

    /** the wearers the pools are for: players and our AI's soldiers, not other mobs */
    public static boolean pooled(Entity e) {
        return e instanceof EntityPlayer || soldiers.test(e);
    }

    /**
     * The hit would hurt it at all. 26.2 asks its listeners after these checks, 1.7.10 before them: a creative player's
     * pool must not go down.
     */
    static boolean reaches(EntityLivingBase e, DamageSource source) {
        if (e.getHealth() <= 0F || e.isEntityInvulnerable()) return false;
        if (e instanceof EntityPlayer p && p.capabilities.disableDamage && !source.canHarmInCreative()) return false;
        return !(source.isFireDamage() && e.isPotionActive(Potion.fireResistance));
    }

    /**
     * The last answer: the game's own hurt of a player asks the attack event twice (EntityPlayer.attackEntityFrom, then
     * EntityLivingBase's), and one hit drains and is logged once. The server's thread only.
     */
    private record Asked(EntityLivingBase target, DamageSource source, long tick, boolean off) {}
    private static @Nullable Asked asked;

    private static @Nullable Asked again(EntityLivingBase target, DamageSource source) {
        Asked a = asked;
        return a != null && a.target() == target && a.source() == source && a.tick() == target.worldObj.getTotalWorldTime() ? a : null;
    }

    private static boolean answer(EntityLivingBase target, DamageSource source, boolean off) {
        asked = new Asked(target, source, target.worldObj.getTotalWorldTime(), off);
        return off;
    }

    /**
     * NTM's euphemium check found the full set on {@code player} for this hit: true calls it off (NTM's way), false
     * lets it through. NTM's guns first try a hit of 0: called off as before, no hit of the pool's.
     */
    public static boolean absorbs(EntityPlayer player, DamageSource source, float amount) {
        if (player.worldObj.isRemote || !(amount > 0F) || !on() || !reaches(player, source)) return true;
        Asked a = again(player, source);
        return a != null ? a.off() : answer(player, source, absorbsOf(Kit.EUPHEMIUM, EntityBody.of(player), source, amount, BalanceFinalOn.ON));
    }

    /**
     * the full set of DNS or FAU (charged, as NTM counts it) with its pool on, or null; an AI soldier's euphemium too (a
     * player's goes by NTM's own check)
     */
    public static @Nullable Kit kitOf(EntityLivingBase e) {
        return balance() ? kitOfWorn(EntityBody.of(e), EuphImmunity::balance) : null;
    }

    /** a hit on DNS or FAU before NTM sees it: true calls it off */
    public static boolean early(Kit kit, EntityLivingBase target, DamageSource source, float amount) {
        Asked a = again(target, source);
        return a != null ? a.off() : answer(target, source, earlyOf(kit, EntityBody.of(target), source, amount, BalanceFinalOn.ON));
    }

    /** the hit reaches the hurt itself: true takes it to nothing. The early decision on the same hit, or a new one. */
    public static boolean accepted(Kit kit, EntityLivingBase target, DamageSource source, float amount) {
        return acceptedOf(kit, EntityBody.of(target), source, amount, BalanceFinalOn.ON);
    }

    /** the set's Regeneration and Resistance must not be on the wearer now: the window, or the radon gas */
    public static boolean vulnerable(EntityPlayer player) {
        return on() && vulnerableOf(EntityBody.of(player));
    }

    /** the set's own effects (NTM: amplifier 127) */
    public static void dropEffects(EntityLivingBase player) {
        dropSetEffects(EntityBody.of(player));
    }

    /** the stand: the wearer's pool now and the phase */
    static String describe(Kit kit, EntityLivingBase e) {
        return describeOf(kit, EntityBody.of(e));
    }

    /** the stand: the pool now (NaN: no state, or not in the pool's phase) */
    static float poolOf(Kit kit, EntityLivingBase e) {
        return poolOf(kit, EntityBody.of(e));
    }

    public static void forget(EntityLivingBase e) {
        asked = null;
        forgetOf(EntityBody.of(e));
    }

    public static void clear() {
        asked = null;
        clearAll();
    }
}
