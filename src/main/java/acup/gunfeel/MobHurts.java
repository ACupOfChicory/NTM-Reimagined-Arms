package acup.gunfeel;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * A mob hurt under the one balance (MobHurtRule), there while the door (HurtDoor) is open. The damage as it comes is taken
 * in LivingIncomingDamageEvent, last, with what the owner's set adds; its least share is seen to in LivingDamageEvent.Pre
 * after NTM's and the game's armour, before the part's multiplier (HeadDamage): a head's hit has it multiplied too.
 */
public final class MobHurts {
    private MobHurts() {
    }

    // the damage as it came, of the hurts under way that have a least share; the container is compared by identity
    private static final Map<DamageContainer, Float> CAME = Collections.synchronizedMap(new WeakHashMap<>());
    private static final HurtDoorReads READS = new HurtDoorReads();

    static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, LivingIncomingDamageEvent.class, MobHurts::incoming);
        NeoForge.EVENT_BUS.addListener(LivingDamageEvent.Pre.class, MobHurts::damage);
        MobHealth.register();
    }

    private static boolean ours(LivingEntity target) {
        return !(target instanceof Player) && !target.level().isClientSide() && HurtDoorBase.on();
    }

    static String type(LivingEntity mob) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).getPath();
    }

    /** NTM must not refuse the hurt for a threshold or a resistance that would leave nothing: a share of it gets through */
    public static boolean floored(LivingEntity target, DamageSource source) {
        if (!ours(target)) return false;
        var clues = new HurtDoor.Source(source, 0F);
        return MobHurtRule.floored(type(target), HurtWhat.of(clues, HurtDoorBase.strikeNow()), Boolean.TRUE.equals(clues.byPlayer()));
    }

    private static void incoming(LivingIncomingDamageEvent e) {
        LivingEntity target = e.getEntity();
        if (!(e.getAmount() > 0F) || !ours(target)) return;
        var clues = new HurtDoor.Source(e.getSource(), e.getAmount());
        HurtWhat what = HurtWhat.of(clues, HurtDoorBase.strikeNow());
        var owner = READS.owner(e.getSource());
        if (owner != null) {
            double times = MobHurtRule.boost(HurtNumbers.get(), what, READS.worn(owner), READS.shocked(owner));
            if (times != 1) e.setAmount((float) (e.getAmount() * times));
        }
        if (MobHurtRule.floored(type(target), what, owner != null)) CAME.put(e.getContainer(), e.getAmount());
    }

    private static void damage(LivingDamageEvent.Pre e) {
        Float came = CAME.isEmpty() ? null : CAME.remove(e.getContainer());
        if (came == null) return;
        DamageContainer hurt = e.getContainer();
        // of a hurt within the half second of the one before it only what is above that one counts, NTM's as well
        float fresh = came - hurt.getBlockedDamage() - hurt.getReduction(DamageContainer.Reduction.INVULNERABILITY);
        if (!(fresh > 0F)) return;
        float left = (float) HurtRule.mob(HurtNumbers.get(), fresh, e.getNewDamage());
        if (left > e.getNewDamage()) e.setNewDamage(left);
    }

    // ---------------------------------------------------------------- the RAD Beast

    /** a RAD Beast's pulse is the balance's, and not NTM's bare numbers */
    public static boolean pulses() {
        return HurtDoorBase.on();
    }

    /** the share of {@code beast}'s pulse that reaches {@code target}: walls stop two thirds of it */
    public static double reach(LivingEntity beast, LivingEntity target) {
        return target == null || beast.hasLineOfSight(target) ? 1 : MobHurtRule.WALL;
    }

    /** {@code hurt} is a RAD Beast's blow: its source is NTM's radiation, which names nobody and goes past the door */
    public static void pulse(Runnable hurt) {
        HurtDoorBase.during(new HurtDoorBase.Strike(HurtWhat.mob("entity_radiation_blaze"), true), hurt);
    }

    /** the most radiation a pulse of {@code share} leaves where the beast is */
    public static double mostRad(double share) {
        return MobHurtRule.MOST_RAD * share;
    }
}
