package acup.gunfeel.gas;

import acup.gunfeel.compat.Feature;
import acup.gunfeel.smoke.SmokeHole;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.init.Items;
import net.minecraft.world.WorldServer;
import net.minecraft.world.Explosion;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.event.entity.living.LivingHealEvent;
import net.minecraftforge.event.entity.player.PlayerUseItemEvent;
import net.minecraftforge.event.world.ExplosionEvent;
import net.minecraftforge.event.world.WorldEvent;

/** The gases' wiring: the state's holder, the server tick, the listeners (26.2: GasSetup); the packets in GunFeelMod. */
public final class GasSetup {
    private GasSetup() {
    }

    /** In preInit, on both sides. */
    public static void register() {
        GasSetup on = new GasSetup();
        MinecraftForge.EVENT_BUS.register(on);
        MinecraftForge.EVENT_BUS.register(new GasAttach.Constructing());
        FMLCommonHandler.instance().bus().register(on);
    }

    @SubscribeEvent
    public void tick(TickEvent.WorldTickEvent e) {
        if (e.phase != TickEvent.Phase.END || e.side != Side.SERVER || !(e.world instanceof WorldServer level)) return;
        GasServer.tick(level);
        GasPoison.tick(level);
        if (Feature.NTM_GAS.on()) ChemClouds.tick(level);
    }

    @SubscribeEvent
    public void unload(WorldEvent.Unload e) {
        GasServer.forget(e.world);
        // the server's thread only: the sums are the server's
        if (e.world instanceof WorldServer server) {
            GasPoison.forget(server);
            if (Feature.NTM_GAS.on()) ChemClouds.forget(server);
        }
    }

    @SubscribeEvent
    public void joined(EntityJoinWorldEvent e) {
        if (!e.world.isRemote && e.entity instanceof EntityLivingBase living) GasServer.joined(living);
    }

    @SubscribeEvent
    public void left(PlayerEvent.PlayerLoggedOutEvent e) {
        GasServer.forget(e.player.getUniqueID());
    }

    // no healing while the mustard's dose is at its first level
    @SubscribeEvent
    public void heal(LivingHealEvent e) {
        if (!e.entityLiving.worldObj.isRemote && GasServer.noRegen(e.entityLiving)) e.setCanceled(true);
    }

    // vanilla milk halves the phosgene dose
    @SubscribeEvent
    public void drank(PlayerUseItemEvent.Finish e) {
        if (e.item != null && e.item.getItem() == Items.milk_bucket && !e.entityPlayer.worldObj.isRemote) GasServer.milk(e.entityPlayer);
    }

    // a vanilla blast (TNT, a creeper, a bed) blows the gas away and holes the smoke too; NTM's own go through
    // MixinExplosionContext
    @SubscribeEvent
    public void blast(ExplosionEvent.Detonate e) {
        if (!(e.world instanceof WorldServer level)) return;
        Explosion x = e.explosion;
        float reach = x.explosionSize * 2F;
        GasStir.blast(level, x.explosionX, x.explosionY, x.explosionZ, reach);
        SmokeHole.blast(level, x.explosionX, x.explosionY, x.explosionZ, reach);
    }
}
