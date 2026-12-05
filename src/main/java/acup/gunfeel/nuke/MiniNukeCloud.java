package acup.gunfeel.nuke;

import com.hbm.entity.ModEntities;
import com.hbm.entity.effect.EntityNukeTorex;
import com.hbm.packet.toclient.MukePayload;
import com.hbm.handler.threading.TargetPoint;
import com.hbm.packet.PacketWire;

import acup.gunfeel.ReaimTimes;
import acup.gunfeel.compat.Feature;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

// NTM's small nuclear blasts (the Fat Mine, the Fat Man's shells, the artillery mini nuke, the nuclear creeper and the
// rest: every MukePayload NTM sends) drawn with the cloud of NTM's bombs (EntityNukeTorex) instead of the muke
// particles, sized to the blast the way NTM sizes a bomb's cloud to its yield (scale = radius / 100). The cloud is
// NTM's synced entity, so a client needs nothing new. Its palettes MINI and MINI_BALE colour it as NTM's bomb and
// balefire bomb do and mark it small for the client: no bomb sound, no screen flash, no shake, a shorter shock ring
// (MixinMiniNukeTorex). Server key miniNukeCloud (true); false or the mixin not applied: NTM's muke particles.
public final class MiniNukeCloud extends MiniNukeCloudBase {
    private MiniNukeCloud() {
    }

    // the stand's choice (MiniNukeStand: NTM's particles against the cloud), null: the server key
    public static volatile Boolean forced;

    public static boolean on() {
        Boolean f = forced;
        return Feature.MINI_NUKE_CLOUD.on() && (f != null ? f : ReaimTimes.flag("miniNukeCloud", true));
    }

    // only NTM's muke packet is taken over; every other packet goes out as NTM sends it
    public static boolean takes(Object payload) {
        return payload instanceof MukePayload;
    }

    // a blast's radius at a point, for the muke NTM may send there this tick (server thread only)
    public static void hint(Level level, double x, double y, double z, float size) {
        if (level instanceof ServerLevel server) mark(server, x, y, z, size, server.getGameTime());
    }

    // NTM's muke packet (MixinMiniNukeSend): the cloud instead, sized by the blast that sent it. False: the blast is
    // where the cloud would not be seen (cloudSeen), NTM's packet goes out as it is
    public static boolean fromMuke(ServerLevel level, double x, double y, double z, boolean tiny, boolean balefire) {
        if (!cloudSeen(level, x, z)) return false;
        long time = level.getGameTime();
        if (tiny) {
            if (!joinsVolley(level, x, y, z, time)) cloud(level, x, y, z, TINY_VOLLEY_SIZE, balefire);
        } else {
            cloud(level, x, y, z, sizeAt(level, x, y, z, time), balefire);
        }
        return true;
    }

    // the cloud of a small nuclear blast of radius size (the mod's own: the nuclear .50 calls this), or NTM's muke
    // particles where the cloud would not be seen
    public static void spawn(ServerLevel level, double x, double y, double z, float size, boolean balefire) {
        if (on() && cloudSeen(level, x, z)) {
            cloud(level, x, y, z, size, balefire);
            return;
        }
        passing.set(true);
        try {
            PacketWire.sendToAllAround(new MukePayload(x, y, z, false, balefire), new TargetPoint(level, x, y, z, 250));
        } finally {
            passing.set(false);
        }
    }

    // the mod's own muke (spawn's fallback): MixinMiniNukeSend lets it out
    public static boolean passing() {
        return passing.get();
    }

    private static final ThreadLocal<Boolean> passing = ThreadLocal.withInitial(() -> false);

    // NTM's cloud is an entity: past the players' simulation distance its chunk does not tick, the cloud is never sent
    // and nothing would be seen (NTM's bombs alike), where NTM's muke packet reaches 250 blocks. There the muke stays.
    static boolean cloudSeen(ServerLevel level, double x, double z) {
        return level.isPositionEntityTicking(BlockPos.containing(x, level.getMinY() + 1, z));
    }

    private static void cloud(ServerLevel level, double x, double y, double z, float size, boolean balefire) {
        EntityNukeTorex torex = new EntityNukeTorex(ModEntities.NUKE_TOREX.get(), level);
        torex.setScale(scale(size));
        torex.setTorexType(balefire ? MINI_BALE : MINI);
        torex.setPos(x, y, z);
        level.addFreshEntity(torex);
    }

    public static boolean mini(EntityNukeTorex torex) {
        byte type = torex.getTorexType();
        return type == MINI || type == MINI_BALE;
    }
    public static int wastePasses;

    // a blast of this radius's ground laid waste (MiniWasteMutator, one more pass of NTM's rays, no harm and no sound):
    // whole out to WASTE_WHOLE times it, dying away in patches to wasteRadius
    public static void lay(ServerLevel level, double x, double y, double z, float size) {
        // (the pass is an ExplosionVNT too: the blast's radius it would leave for the cloud's size kept as it was)
        Mark kept = hint();
        long start = System.nanoTime();
        try {
            var pass = MiniWasteMutator.apply(new com.hbm.explosion.vanillant.ExplosionVNT(level, x, y, z, wasteRadius(size)), size * WASTE_WHOLE, wasteRadius(size));
            // not a blast of its own: the hooks on a blast going off leave it out (WastePass)
            WastePass.run(pass, pass::explode);
        } finally {
            hint(kept);
        }
        wastePasses++;
        acup.gunfeel.DebugLog.LOGGER.debug("[nuke] waste pass, radius {}, in {} ms", wasteRadius(size), (System.nanoTime() - start) / 1_000_000);
    }

    // NTM's muke packet (MixinMiniNukeSend, before the blast or after it): the ground round the blast laid waste as a
    // nuke's is (MiniWasteMutator: grass, leaves and plants dead or gone, uranium ore to schrabidium; logs, planks,
    // doors and coal left), out to wasteRadius of the blast that sent it; a Tiny Tot volley once. One more pass of NTM's
    // rays, no harm and no sound. Server key miniNukeWaste (true)
    public static void waste(ServerLevel level, double x, double y, double z, boolean tiny) {
        if (!ReaimTimes.flag("miniNukeWaste", true)) return;
        long time = level.getGameTime();
        if (tiny && wasteJoins(level, x, y, z, time)) return;
        float size = tiny ? TINY_VOLLEY_SIZE : sizeAt(level, x, y, z, time);
        lay(level, x, y, z, size);
    }

    // a puff of the ring's (the stand): its short life
    public static boolean ringPuff(EntityNukeTorex.Cloudlet c) {
        return c.cloudletLife == SHOCK_LIFE;
    }

    // client: the colours of NTM's types 0 and 1 (EntityNukeTorex.Cloudlet.updateColor) under the mod's two types
    public static void registerPalettes() {
        try {
            EntityNukeTorex.registerPalette(MINI, (c, col) -> {
                c.colorR = red(false, col);
                c.colorG = green(false, col);
                c.colorB = blue(false, col);
            });
            EntityNukeTorex.registerPalette(MINI_BALE, (c, col) -> {
                c.colorR = red(true, col);
                c.colorG = green(true, col);
                c.colorB = blue(true, col);
            });
        } catch (IllegalStateException e) {
            acup.gunfeel.DebugLog.LOGGER.warn("Small nuclear clouds keep NTM's colours: torex type {} or {} is taken ({})", MINI,
                    MINI_BALE, e.getMessage());
        }
    }
}
