package acup.gunfeel.smoke;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

import acup.gunfeel.Net;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.ChunkWatchEvent;
import net.minecraftforge.event.world.WorldEvent;

/**
 * The server's side of the smoke's network (26.2: SmokeNet): a cloud's events go to the players watching the chunk it
 * was born in; a player who starts watching that chunk later (joined, came near, the chunk loaded) gets the cloud's
 * {@code Spawn} and catches the simulation up from its birth; every two seconds the cloud's hash goes out, and a client
 * whose copy differs asks for the grid. Here also the level's events the clouds run on (26.2: in GunFeelMod).
 */
public final class SmokeNet {
    /** Ticks between the hash checks of one cloud. */
    public static final int CHECK_EVERY = SmokeCloudSet.CHECK_EVERY;
    /** Ticks a player waits between two requests for a grid. */
    private static final int RESYNC_GAP = 20;
    // game time of each player's last request; dropped when the player leaves, so it never outgrows the players online
    private static final Map<UUID, Long> LAST_RESYNC = new HashMap<>();

    private SmokeNet() {
    }

    /** The level's ticks, a level gone, a chunk watched or not, a player gone: in preInit, on both sides. */
    public static void register() {
        SmokeNet on = new SmokeNet();
        MinecraftForge.EVENT_BUS.register(on);
        FMLCommonHandler.instance().bus().register(on);
    }

    @SubscribeEvent
    public void tick(TickEvent.WorldTickEvent e) {
        if (e.phase == TickEvent.Phase.END && e.side == Side.SERVER && e.world instanceof WorldServer level) SmokeClouds.serverTick(level);
    }

    @SubscribeEvent
    public void unload(WorldEvent.Unload e) {
        SmokeClouds.forget(e.world);
    }

    @SubscribeEvent
    public void left(PlayerEvent.PlayerLoggedOutEvent e) {
        forget(e.player.getUniqueID());
    }

    // the chunk's data went to the player (EntityPlayerMP.onUpdate, 26.2's ChunkWatchEvent.Sent)
    @SubscribeEvent
    public void watched(ChunkWatchEvent.Watch e) {
        SmokeClouds all = SmokeClouds.get(e.player.worldObj);
        if (all == null || all.isEmpty()) return;
        for (SmokeClouds.Cloud c : all.clouds()) {
            if (cx(c) != e.chunk.chunkXPos || cz(c) != e.chunk.chunkZPos) continue;
            SmokePayloads.Spawn.KIND.to(e.player, SmokePayloads.Spawn.of(c));
            // a fed cloud lives past its kind's age: a copy caught up from its birth without the feeds would end on the way
            // and never be checked again, so it gets the grid, feeds and all, at once
            if (c.grid.feeds() > 0) try {
                SmokePayloads.Grid.KIND.to(e.player, new SmokePayloads.Grid(c.id, encode(c.grid)));
            } catch (IOException ex) {
                // not sent: the copy catches up and the hash check asks for it while it lives
            }
        }
    }

    @SubscribeEvent
    public void unwatched(ChunkWatchEvent.UnWatch e) {
        SmokeClouds all = SmokeClouds.get(e.player.worldObj);
        if (all == null || all.isEmpty()) return;
        for (SmokeClouds.Cloud c : all.clouds())
            if (cx(c) == e.chunk.chunkXPos && cz(c) == e.chunk.chunkZPos) SmokePayloads.End.KIND.to(e.player, new SmokePayloads.End(c.id));
    }

    static int cx(SmokeClouds.Cloud c) {
        return c.originX >> 4;
    }

    static int cz(SmokeClouds.Cloud c) {
        return c.originZ >> 4;
    }

    /** Whether the player has the cloud's chunk (its data sent, not only asked for): 26.2's players tracking a chunk. */
    static boolean watches(EntityPlayerMP p, WorldServer level, SmokeClouds.Cloud c) {
        return p.worldObj == level && level.getPlayerManager().isPlayerWatchingChunk(p, cx(c), cz(c));
    }

    private static <P> void toWatching(WorldServer level, SmokeClouds.Cloud c, Net.Kind<P> kind, P payload) {
        for (Object o : level.playerEntities)
            if (o instanceof EntityPlayerMP p && watches(p, level, c)) kind.to(p, payload);
    }

    static void spawned(WorldServer level, SmokeClouds.Cloud c) {
        toWatching(level, c, SmokePayloads.Spawn.KIND, SmokePayloads.Spawn.of(c));
    }

    static void stirred(WorldServer level, SmokeClouds.Cloud c, SmokeClouds.Stir st) {
        toWatching(level, c, SmokePayloads.Stirred.KIND, new SmokePayloads.Stirred(c.id, st));
    }

    static void fed(WorldServer level, SmokeClouds.Cloud c, SmokeClouds.Feed f) {
        toWatching(level, c, SmokePayloads.Fed.KIND, new SmokePayloads.Fed(c.id, f));
    }

    public static void ended(WorldServer level, SmokeClouds.Cloud c) {
        toWatching(level, c, SmokePayloads.End.KIND, new SmokePayloads.End(c.id));
    }

    /**
     * Whether the server checks a cloud's hash at this age, the same on both sides: a client only needs its hash at those
     * ages, not after every step. Spread over the ticks by id, so the clouds do not all send at once.
     */
    public static boolean checkDue(int id, int age) {
        return SmokeCloudSet.checkDue(id, age);
    }

    // after the step: the hash of the clouds whose turn it is; once an age (a frozen tick would send it every tick)
    static void checks(WorldServer level, SmokeClouds all) {
        for (SmokeClouds.Cloud c : all.clouds()) {
            int age = c.grid.age();
            if (!checkDue(c.id, age) || c.checkedAge == age) continue;
            c.checkedAge = age;
            toWatching(level, c, SmokePayloads.Check.KIND, new SmokePayloads.Check(c.id, age, c.grid.hash()));
        }
    }

    /**
     * A client asked for a cloud's grid: at most once a second a player, whatever the id, and only for a cloud whose
     * chunk the player watches. A cloud the server no longer has is answered with {@code End}.
     */
    public static void resync(EntityPlayerMP player, SmokePayloads.Resync p) {
        World w = player.worldObj;
        if (!(w instanceof WorldServer level)) return;
        long now = level.getTotalWorldTime();
        Long last = LAST_RESYNC.get(player.getUniqueID());
        if (last != null && now - last < RESYNC_GAP && now >= last) return;
        LAST_RESYNC.put(player.getUniqueID(), now);
        SmokeClouds all = SmokeClouds.get(level);
        SmokeClouds.Cloud c = all == null ? null : all.cloud(p.id());
        if (c == null) {
            SmokePayloads.End.KIND.to(player, new SmokePayloads.End(p.id()));
            return;
        }
        if (!watches(player, level, c)) return;
        try {
            SmokePayloads.Grid.KIND.to(player, new SmokePayloads.Grid(c.id, encode(c.grid)));
        } catch (IOException ex) {
            // a grid that does not pack is not sent: the client keeps its copy
        }
    }

    /** A player left: forget when they last asked for a grid. */
    public static void forget(UUID player) {
        LAST_RESYNC.remove(player);
    }

    public static byte[] encode(SmokeGrid g) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(new DeflaterOutputStream(bytes))) {
            g.write(out);
        }
        return bytes.toByteArray();
    }

    public static void decode(SmokeGrid g, byte[] data) throws IOException {
        try (DataInputStream in = new DataInputStream(new InflaterInputStream(new ByteArrayInputStream(data)))) {
            g.read(in);
        }
    }
}
