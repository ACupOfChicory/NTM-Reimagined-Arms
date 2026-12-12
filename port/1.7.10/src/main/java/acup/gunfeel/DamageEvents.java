package acup.gunfeel;

import acup.gunfeel.EuphImmunityBase.Kit;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.world.WorldEvent;

/**
 * The game's events the pools (EuphImmunity) and the damage cap (DamageCap) go by. NTM's listeners are all at the normal
 * priority, so ours stand before them: a hit a pool calls off must reach neither NTM's checks nor its shield, and the
 * cap reads the shield before NTM takes from it.
 */
public final class DamageEvents {
    private DamageEvents() {
    }

    static void register() {
        DamageEvents on = new DamageEvents();
        MinecraftForge.EVENT_BUS.register(on);
        FMLCommonHandler.instance().bus().register(on);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public void attacked(LivingAttackEvent e) {
        EntityLivingBase target = e.entityLiving;
        // NTM's guns try a hit of 0 first
        if (target.worldObj.isRemote || !(e.ammount > 0F) || !EuphImmunity.pooled(target)) return;
        Kit kit = EuphImmunity.kitOf(target);
        if (kit != null && EuphImmunity.reaches(target, e.source) && EuphImmunity.early(kit, target, e.source, e.ammount)) e.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void hurt(LivingHurtEvent e) {
        EntityLivingBase target = e.entityLiving;
        if (target.worldObj.isRemote || !(e.ammount > 0F)) return;
        if (EuphImmunity.pooled(target)) {
            Kit kit = EuphImmunity.kitOf(target);
            if (kit != null && EuphImmunity.accepted(kit, target, e.source, e.ammount)) {
                e.setCanceled(true);
                return;
            }
        }
        if (DamageMode.ours()) DamageCapBase.incomingOf(EntityBody.of(target));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void joined(EntityJoinWorldEvent e) {
        if (!e.world.isRemote && !(e.entity instanceof EntityLivingBase) && DamageMode.ours()) DamageCapBase.joinedOf(e.world, e.entity);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        MinecraftServer server = MinecraftServer.getServer();
        if (!DamageCapBase.sweepTickOf(server.getTickCounter())) return;
        // also says in the log that NTM's compatibility mode is on, whoever hurts whom
        if (DamageMode.ours()) DamageCapBase.sweepOf(server.worldServerForDimension(0).getTotalWorldTime());
    }

    // another world in the same game starts its ticks anew: the overworld goes with the server
    @SubscribeEvent
    public void unload(WorldEvent.Unload e) {
        if (e.world.isRemote || e.world.provider.dimensionId != 0) return;
        DamageCap.forget();
        EuphImmunity.clear();
    }
}
