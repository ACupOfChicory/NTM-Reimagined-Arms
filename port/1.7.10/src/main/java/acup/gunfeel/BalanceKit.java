package acup.gunfeel;

import java.util.Iterator;
import java.util.Map;
import java.util.WeakHashMap;

import com.hbm.entity.mob.EntityFBI;

import acup.gunfeel.compat.Feature;
import acup.gunfeel.host.Body;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.DamageSource;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.WorldEvent;

/**
 * The balance's kit: what a player carries on top of the armour may make a fight about twice as long, not ten times.
 *
 * <ul>
 * <li>{@code balance.shield}: the player's shield. The shield mod (australium III) gives {@code balance.shield.mod} (10)
 * instead of NTM's 25, a shield flask {@code balance.shield.flask} (2) instead of 5, all of it at most
 * {@code balance.shield.cap} (16; NTM: 100 of flasks and the mod on top). It comes back {@code balance.shield.delay}
 * (100) ticks after the last hit, then {@code balance.shield.rate} (0.002)·t a tick, t the ticks since (NTM: 60 and
 * 0.005). NTM keeps its own count (5 a flask): with the key off its numbers come back.
 * <li>{@code balance.medx}: Med-X gives Resistance I for 60 s (NTM: III for 4 min).
 * <li>{@code balance.superStimpak}: the super stimpak heals its 25 HP over 12 s, not at once (the Slowness stays);
 * another one on the same player starts it again, the more of the two left, not on top (balance.healStack).
 * <li>{@code balance.inserts} ({@code balance.inserts.bullets} 0.9): an armour insert takes at most a tenth off a bullet.
 * <li>{@code balance.vanilla0}: the armour points of the combat sets of the balance's table (those with a rating) do not
 * come on top of formula C: a hit of the formula meets none of them, any other hit (the mob's claws, an arrow, fire) all
 * of them, as before the balance. The formula's hits meet {@code balance.fbiArmor} (10) points on NTM's FBI agent
 * instead of its vest's 20. 1.7.10's points are a final field of the piece, so they are left there and counted at the
 * hit ({@link #points}, {@link #skips}); 26.2 takes the attribute off and gives it back.
 * </ul>
 */
public final class BalanceKit extends BalanceKitBase {
    private BalanceKit() {
    }

    private static boolean on(String key) {
        return Feature.BALANCE.on() && ReaimTimes.flag(key, true);
    }

    public static boolean shieldOn() {
        return on("balance.shield");
    }

    // ---- medicine

    /** what Med-X puts on instead of NTM's Resistance: Resistance I for 60 s */
    public static PotionEffect medx(PotionEffect ntm) {
        return ntm.getPotionID() == Potion.resistance.id && on("balance.medx") ? new PotionEffect(Potion.resistance.id, 1200, 0) : ntm;
    }

    public static boolean superStimpakOn() {
        return on("balance.superStimpak");
    }

    /** what is left to heal of each, and the ticks left; the server's thread only */
    private static final Map<EntityLivingBase, float[]> HEALS = new WeakHashMap<>();

    /**
     * heal {@code amount} over {@code STIMPAK_TICKS}: balance.healStack off (the default), the more of it and what is
     * left of an earlier one; on, on top of it
     */
    public static void healOverTime(EntityLivingBase entity, float amount) {
        addHeal(HEALS.computeIfAbsent(entity, e -> new float[2]), amount, ReaimTimes.flag("balance.healStack", false));
    }

    /** One server tick of every heal. Not the creature's own tick: 1.7.10 gives a player one for each of its packets. */
    static void tickHeals() {
        if (HEALS.isEmpty()) return;
        for (Iterator<Map.Entry<EntityLivingBase, float[]>> i = HEALS.entrySet().iterator(); i.hasNext();) {
            Map.Entry<EntityLivingBase, float[]> h = i.next();
            EntityLivingBase entity = h.getKey();
            if (entity == null || !entity.isEntityAlive()) {
                i.remove();
                continue;
            }
            float now = healStep(h.getValue());
            if (now > 0F) entity.heal(now);
            if (!(h.getValue()[0] > 1e-4F) || !(h.getValue()[1] > 0F)) i.remove();
        }
    }

    static float healLeft(EntityLivingBase entity) {
        float[] h = HEALS.get(entity);
        return h == null ? 0F : h[0];
    }

    // ---- inserts

    /** what an insert leaves of a bullet: NTM's {@code ntm}, not under the balance's */
    public static float insertBulletsNow(float ntm) {
        return on("balance.inserts") ? insertBullets(ntm, number("balance.inserts.bullets", 0.9F, 0F, 1F)) : ntm;
    }

    // ---- the armour's points

    public static boolean vanilla0On() {
        return on("balance.vanilla0") && BalanceArmor.on();
    }

    /** the FBI agent's own points for a hit of the formula (0: none) */
    public static float fbiArmor() {
        return vanilla0On() ? number("balance.fbiArmor", 10F, 0F, 30F) : 0F;
    }

    /** the piece worn in slot {@code i} (0 head .. 3 feet) is of a combat set of the balance's table (one with a rating) */
    private static boolean combatPiece(ItemStack stack, int i) {
        String set = stack == null ? null : BalanceArmor.setOf(stack, i);
        return set != null && BalanceArmor.rating(set) > 0F;
    }

    /** the formula's hit (or the scheme's), not one it leaves to NTM's numbers */
    private static boolean formulas(EntityLivingBase target, DamageSource source) {
        return BalanceArmor.category(source) != null
                && !BalanceFinalBase.turretOnMob(EntityBody.of(target), source)
                && !BalanceFinalBase.ntmShot(null, source, BalanceFinalBase.ShotsPort.READS, BalanceFinalBase::on);
    }

    /**
     * The armour points {@code target} meets this hit with, of the {@code all} it has (mobs, and NTM's own hurt of
     * anyone): a hit of the formula meets none of the combat sets'.
     */
    public static int points(EntityLivingBase target, DamageSource source, int all) {
        if (all <= 0 || target.worldObj.isRemote || !vanilla0On() || !formulas(target, source)) return all;
        int combat = 0, worn = 0;
        for (int i = 0; i < 4; i++) {
            ItemStack stack = target.getEquipmentInSlot(4 - i);
            if (stack == null || !(stack.getItem() instanceof ItemArmor armor)) continue;
            worn += armor.damageReduceAmount;
            if (combatPiece(stack, i)) combat += armor.damageReduceAmount;
        }
        if (target instanceof EntityPlayer) return Math.max(0, all - combat);
        float own;
        // a hit of the final scheme: only what the mob wears, as a player in it
        if (wornAlone(target, source)) own = 0F;
        // NTM counts its vest as a whole diamond set, whatever it wears: the balance's points instead
        else if (target instanceof EntityFBI) own = fbiArmor();
        // the game stops a zombie's sum at 20, so its own two do not show over a full set
        else if (target instanceof EntityZombie) own = 2F;
        else own = Math.max(0, all - worn);
        return Math.round(Math.min(25F, worn - combat + own));
    }

    /** core's BalanceFinalBase.mobOwnArmor: there it takes 26.2's armour attribute, which 1.7.10 has not */
    private static boolean wornAlone(EntityLivingBase target, DamageSource source) {
        if (target instanceof EntityPlayer || !BalanceFinalBase.on()
                || !ReaimTimes.text("balance.final.mobArmor", "player").trim().equalsIgnoreCase("player")) return false;
        Body b = EntityBody.of(target);
        return BalanceFinalBase.takes(b, source, BalanceFinalBase.ShotsPort.READS, BalanceFinalBase::on, EuphImmunityBase.NowPort.NOW);
    }

    /**
     * Forge's armour of a player ({@code ArmorProperties.ApplyArmor}, every hurt but NTM's own): the piece in
     * {@code slot} (0 feet .. 3 head) takes nothing off this hit. It is worn down by it all the same, as on 26.2.
     */
    public static boolean skips(EntityLivingBase target, DamageSource source, ItemStack piece, int slot) {
        return !target.worldObj.isRemote && combatPiece(piece, 3 - slot) && vanilla0On() && formulas(target, source);
    }

    // ---- events

    static void register() {
        Events on = new Events();
        FMLCommonHandler.instance().bus().register(on);
        MinecraftForge.EVENT_BUS.register(on);
    }

    public static final class Events {
        @SubscribeEvent
        public void tick(TickEvent.ServerTickEvent e) {
            if (e.phase == TickEvent.Phase.END) tickHeals();
        }

        // a heal does not go over into the next game: the overworld goes with the server
        @SubscribeEvent
        public void unload(WorldEvent.Unload e) {
            if (!e.world.isRemote && e.world.provider.dimensionId == 0) HEALS.clear();
        }
    }
}
