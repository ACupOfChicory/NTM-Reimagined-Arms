package acup.gunfeel;

import org.jspecify.annotations.Nullable;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.Vec3;
import net.minecraft.world.Explosion;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.ExplosionEvent;

/**
 * Server side of suppression (26.2: SuppressionServer): a blast (NTM's ExplosionVNT, MixinSuppressionBlast; the game's and
 * NTM's older ones, ExplosionEvent.Detonate) is told to the players near enough to feel it, not to the one who set it off
 * (their own shot or grenade). Bullets are not sent: each client sees them past and hitting by the tracers it flies.
 */
public final class SuppressionServer extends SuppressionSettings {
    private SuppressionServer() {
    }

    static void register() {
        MinecraftForge.EVENT_BUS.register(new SuppressionServer());
    }

    /** {@code size}: how far it hurts (NTM's ExplosionVNT size) */
    public static void blast(WorldServer level, Vec3 at, float size, @Nullable EntityLivingBase by) {
        // charlie: the AI mobs near feel it too, by their own setting (26.2: AiUnderFire.blast(level, at, size, by))
        if (!on() || blastShare() <= 0F) return;
        double reach = SuppressionScale.blastRange(size, blastRange());
        SuppressionBlastPayload packet = new SuppressionBlastPayload(at.xCoord, at.yCoord, at.zCoord, size);
        for (Object o : level.playerEntities) {
            if (!(o instanceof EntityPlayerMP p) || p == by) continue;
            if (BulletServer.eyes(p).squareDistanceTo(at) > reach * reach) continue;
            SuppressionBlastPayload.KIND.to(p, packet);
        }
    }

    @SubscribeEvent
    public void detonate(ExplosionEvent.Detonate e) {
        if (!(e.world instanceof WorldServer level)) return;
        Explosion x = e.explosion;
        // ExplosionVNT tells the event of a stand-in of its own (ExplosionVNT.compat): MixinSuppressionBlast has that blast
        if (x.getClass().getName().startsWith("com.hbm.explosion.vanillant.")) return;
        // the game doubles its size (its power) to how far it hurts before it asks the event
        if (x.explosionSize < 2F) return;
        blast(level, Vec3.createVectorHelper(x.explosionX, x.explosionY, x.explosionZ), x.explosionSize, x.getExplosivePlacedBy());
    }
}
