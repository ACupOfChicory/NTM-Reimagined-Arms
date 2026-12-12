package acup.gunfeel;

import java.time.LocalDateTime;

import com.hbm.items.weapon.sedna.ItemGunBaseNT;

import acup.gunfeel.compat.Feature;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.HurtNow;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDeathEvent;

/**
 * The fight log (balance.final.log): a line for every kill of a player by a player in a file of its own
 * ({@code logs/ntmgunfeel-fights.log}, at most balance.final.log.size MB, then the old one kept as {@code .1}): the
 * killer's gun and ammo, both players' sets, the distance, the time from the first hit to the death, the shots, the hit
 * clicks and those on the head, the reloads in between. Off: no line, and no work in a shot or a hit. The count and the
 * line are BalanceLogBase's (core); here the game's and NTM's reads. The shots and hits come from the final scheme
 * (FinalShots): none are counted while its port is missing.
 */
public final class BalanceLog extends BalanceLogBase {
    private BalanceLog() {
    }

    public static boolean on() {
        return Feature.BALANCE.on() && ReaimTimes.flag("balance.final.log", true) && BalanceFinalBase.on() && BalanceGuns.scheme();
    }

    // ---------------------------------------------------------------- a shot

    /** a player's shot of the scheme (with the log on): its number on the projectile, a reload before it counted */
    static void shot(Entity projectile, EntityLivingBase shooter, Item gunItem) {
        BalanceLogBase.shot(projectile, shooter == null ? null : EntityBody.of(shooter), gunItem, Reads.READS);
    }

    /** The game's reads; the first magazine, with its original exception boundary. */
    static final class Reads implements BalanceLogBase.Reads {
        static final Reads READS = new Reads();

        @Override public int ammo(Body player, Object gun) { return ammo0((EntityPlayer) EntityBody.entity(player), (Item) gun); }
        @Override public Body cause(Object source) {
            Entity e = ((DamageSource) source).getEntity();
            return e == null ? null : EntityBody.of(e);
        }
        @Override public Object direct(Object source) { return ((DamageSource) source).getSourceOfDamage(); }
        @Override public Object bulletNow() { return BalanceFinalBase.ShotsPort.READS.bulletNow(); }
        @Override public Object raw(Body b) { return EntityBody.entity(b); }
        @Override public double distance(Body killer, Body victim) { return EntityBody.entity(killer).getDistanceToEntity(EntityBody.entity(victim)); }
        @Override public boolean on() { return BalanceLog.on(); }
        @Override public LocalDateTime time() { return LocalDateTime.now(); }
        @Override public void write(String line) { BalanceLogBase.write(line); }
        @Override public void failed(RuntimeException ex) { LOGGER.warn("The fight log: a kill not written", ex); }
        @Override public HurtNow hurt() { return EuphImmunityBase.NowPort.NOW; }
        @Override public java.util.function.BooleanSupplier balanceOn() { return BalanceOn.ON; }

        private static int ammo0(EntityPlayer player, Item gunItem) {
            ItemStack stack = player.getHeldItem();
            if (stack == null || stack.getItem() != gunItem || !(gunItem instanceof ItemGunBaseNT gun)) return -1;
            try {
                return gun.getConfig(stack, 0).getReceivers(stack)[0].getMagazine(stack).getAmount(stack, player.inventory);
            } catch (RuntimeException e) {
                return -1;
            }
        }
    }

    // ---------------------------------------------------------------- a hit

    /**
     * a hit of the scheme on {@code target} by {@code projectile} (or the source's direct entity) of the pair {@code id}
     * at {@code tier} (a blast's: the launcher's pair, "grenade.<filling>"): counted to the fight
     */
    static void hit(EntityLivingBase target, DamageSource source, Entity projectile, String id, double tier, boolean head) {
        BalanceLogBase.hit(target == null ? null : EntityBody.of(target), source, projectile, id, tier, head, Reads.READS);
    }

    // ---------------------------------------------------------------- a death

    static void register() {
        Events on = new Events();
        MinecraftForge.EVENT_BUS.register(on);
        FMLCommonHandler.instance().bus().register(on);
    }

    public static final class Events {
        // a player died: a player's kill of it written down, its fights forgotten (a death called off is not one)
        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void death(LivingDeathEvent e) {
            if (e.entityLiving instanceof EntityPlayer) BalanceLogBase.death(EntityBody.of(e.entityLiving), () -> e.source, Reads.READS);
        }

        // a player who leaves: the fights on them forgotten
        @SubscribeEvent
        public void logout(PlayerEvent.PlayerLoggedOutEvent e) {
            BalanceLogBase.logout(EntityBody.of(e.player));
        }
    }
}
