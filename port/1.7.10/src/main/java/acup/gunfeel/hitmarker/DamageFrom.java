package acup.gunfeel.hitmarker;

import acup.gunfeel.Net;
import acup.gunfeel.hitmarker.client.HitMarkerClient;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.DamageSource;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

/**
 * Server to client: the entity behind the damage a player just took, for the damage indicator (HitMarkerClient). 26.2's
 * game tells its client of every damage and its source; 1.7.10's only that the player was hurt.
 */
public record DamageFrom(int entity) {
    public static final Net.Kind<DamageFrom> KIND = Net.toClient("damage_from", (p, out) -> out.writeInt(p.entity),
            in -> new DamageFrom(in.readInt()), p -> HitMarkerClient.hurtBy(p));

    public static void register() {
        MinecraftForge.EVENT_BUS.register(new Events());
    }

    public static final class Events {
        // after every other mod has had its say in the damage
        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void hurt(LivingHurtEvent e) {
            if (!(e.entityLiving instanceof EntityPlayerMP player) || player.playerNetServerHandler == null || e.ammount <= 0F) return;
            Entity by = by(e.source, player);
            if (by != null) KIND.to(player, new DamageFrom(by.getEntityId()));
        }
    }

    // the one who caused it, else a living thing that dealt it itself. Not a bullet when its shooter is unknown: that is
    // where it hit
    static Entity by(DamageSource s, Entity player) {
        if (s.getEntity() != null && s.getEntity() != player) return s.getEntity();
        Entity direct = s.getSourceOfDamage();
        return direct instanceof EntityLivingBase && direct != player ? direct : null;
    }
}
