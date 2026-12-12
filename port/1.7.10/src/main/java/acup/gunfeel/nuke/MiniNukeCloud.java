package acup.gunfeel.nuke;

import com.hbm.entity.effect.EntityNukeTorex;
import com.hbm.explosion.vanillant.ExplosionVNT;
import com.hbm.handler.threading.PacketThreading;
import com.hbm.packet.toclient.AuxParticlePacketNT;

import acup.gunfeel.GunFeel;
import acup.gunfeel.ReaimTimes;
import acup.gunfeel.compat.Feature;
import cpw.mods.fml.common.network.NetworkRegistry.TargetPoint;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

/**
 * NTM's small nuclear blasts drawn with the cloud of NTM's bombs (EntityNukeTorex) instead of the muke particles (26.2:
 * MiniNukeCloud), sized to the blast the way NTM sizes a bomb's cloud to its yield (scale = radius / 100). The cloud is
 * NTM's synced entity. The torex types MINI and MINI_BALE mark it small for the client, which colours it as NTM's bomb
 * and balefire bomb: no bomb sound, no screen flash, no shake, a shorter shock ring (MixinMiniNukeTorex). Server key
 * miniNukeCloud (true); false or the mixin not applied: NTM's muke particles.
 */
// so far the mod's own blasts (the nuclear .50); NTM's mini nukes' packet is still NTM's
public final class MiniNukeCloud extends MiniNukeCloudBase {
    /** the data watcher's place of NTM's torex type (EntityNukeTorex.setType) */
    private static final int TYPE = 11;
    /** how far NTM's muke packet goes */
    private static final int SEEN = 250;

    private MiniNukeCloud() {
    }

    public static boolean on() {
        return Feature.MINI_NUKE_CLOUD.on() && ReaimTimes.flag("miniNukeCloud", true);
    }

    /**
     * the cloud of a small nuclear blast of radius {@code size} (the mod's own: the nuclear .50 calls this), or NTM's
     * muke particles where the cloud would not be seen
     */
    public static void spawn(World level, double x, double y, double z, float size, boolean balefire) {
        if (level.isRemote) return;
        if (on() && cloudSeen(level, x, z)) {
            cloud(level, x, y, z, size, balefire);
            return;
        }
        NBTTagCompound data = new NBTTagCompound();
        data.setString("type", "muke");
        if (balefire) data.setBoolean("balefire", true);
        PacketThreading.createAllAroundThreadedPacket(new AuxParticlePacketNT(data, x, y, z),
                new TargetPoint(level.provider.dimensionId, x, y, z, SEEN));
    }

    // NTM's cloud is an entity: the game ticks one only with the chunks 32 blocks round it loaded, and a cloud that is
    // not ticked never goes away. There the muke stays
    static boolean cloudSeen(World level, double x, double z) {
        int bx = MathHelper.floor_double(x), bz = MathHelper.floor_double(z);
        return level.checkChunksExist(bx - 32, 0, bz - 32, bx + 32, 0, bz + 32);
    }

    private static void cloud(World level, double x, double y, double z, float size, boolean balefire) {
        EntityNukeTorex torex = new EntityNukeTorex(level).setScale(scale(size)).setType(balefire ? MINI_BALE : MINI);
        torex.setPosition(x, y, z);
        level.spawnEntityInWorld(torex);
    }

    public static boolean mini(EntityNukeTorex torex) {
        int type = type(torex);
        return type == MINI || type == MINI_BALE;
    }

    /** the balefire's colours */
    public static boolean bale(EntityNukeTorex torex) {
        return type(torex) == MINI_BALE;
    }

    private static int type(EntityNukeTorex torex) {
        return torex.getDataWatcher().getWatchableObjectInt(TYPE);
    }

    /**
     * a blast of this radius's ground laid waste (MiniWasteMutator, one more pass of NTM's rays, no harm and no sound):
     * whole out to WASTE_WHOLE times it, dying away in patches to wasteRadius
     */
    public static void lay(World level, double x, double y, double z, float size) {
        long start = System.nanoTime();
        ExplosionVNT pass = MiniWasteMutator.apply(new ExplosionVNT(level, x, y, z, wasteRadius(size)), size * WASTE_WHOLE, wasteRadius(size));
        // not a blast of its own: the hooks on a blast going off leave it out (WastePass)
        WastePass.run(pass, pass::explode);
        GunFeel.LOGGER.debug("[nuke] waste pass, radius {}, in {} ms", wasteRadius(size), (System.nanoTime() - start) / 1_000_000);
    }
}
