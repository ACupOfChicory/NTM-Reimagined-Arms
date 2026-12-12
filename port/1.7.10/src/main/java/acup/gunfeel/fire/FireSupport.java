package acup.gunfeel.fire;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Map;

import com.hbm.entity.effect.EntityFireLingering;

import acup.gunfeel.compat.Feature;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.event.world.WorldEvent;

/**
 * NTM's lingering fires held up (the server's; 26.2's FireSupport): a fire lies on what is under or beside its square
 * (within {@link #TOUCH}); when a block changes so that nothing holds it up any longer (it held it up before), the fire
 * goes out. A fire that never touched anything (on water, in the air) stays as NTM has it. The fires are known by the
 * chunks their squares are over; 1.7.10 tells of none leaving its level, so the gone are dropped as they are met and
 * every second.
 */
public final class FireSupport {
    static final double TOUCH = 0.05;
    private static final int PRUNE = 20;
    // each level's fires by the chunks their squares (and TOUCH) are over (they do not move)
    private static final Map<WorldServer, Long2ObjectOpenHashMap<ArrayList<EntityFireLingering>>> BY_CHUNK = new IdentityHashMap<>();
    // the fires known, each once
    private static final Map<EntityFireLingering, WorldServer> KNOWN = new IdentityHashMap<>();
    private static int ticks;
    /** The checks: fires put out, where the last was. */
    public static int out;

    private FireSupport() {
    }

    public static void register() {
        FireBlockWatch.onFire = FireSupport::changed;
        Events e = new Events();
        MinecraftForge.EVENT_BUS.register(e);
        FMLCommonHandler.instance().bus().register(e);
    }

    public static final class Events {
        @SubscribeEvent
        public void joined(EntityJoinWorldEvent e) {
            if (e.entity instanceof EntityFireLingering f && e.world instanceof WorldServer level) add(level, f);
        }

        @SubscribeEvent
        public void unload(WorldEvent.Unload e) {
            if (!(e.world instanceof WorldServer level)) return;
            BY_CHUNK.remove(level);
            KNOWN.values().removeIf(l -> {
                if (l != level) return false;
                FireBlockWatch.server--;
                return true;
            });
        }

        @SubscribeEvent
        public void tick(TickEvent.ServerTickEvent e) {
            if (e.phase == TickEvent.Phase.END && ++ticks % PRUNE == 0 && !KNOWN.isEmpty()) prune();
        }
    }

    static AxisAlignedBB square(EntityFireLingering f) {
        double w = FireOver.width(f) / 2.0 + TOUCH, h = FireOver.height(f);
        return AxisAlignedBB.getBoundingBox(f.posX - w, f.posY - TOUCH, f.posZ - w, f.posX + w, f.posY + h + TOUCH, f.posZ + w);
    }

    private static void add(WorldServer level, EntityFireLingering f) {
        if (KNOWN.containsKey(f)) return;
        AxisAlignedBB b = square(f);
        Long2ObjectOpenHashMap<ArrayList<EntityFireLingering>> map = BY_CHUNK.computeIfAbsent(level, k -> new Long2ObjectOpenHashMap<>());
        for (int cx = MathHelper.floor_double(b.minX) >> 4; cx <= MathHelper.floor_double(b.maxX) >> 4; cx++)
            for (int cz = MathHelper.floor_double(b.minZ) >> 4; cz <= MathHelper.floor_double(b.maxZ) >> 4; cz++) {
                ArrayList<EntityFireLingering> l = map.computeIfAbsent(ChunkCoordIntPair.chunkXZ2Int(cx, cz), k -> new ArrayList<>(2));
                if (!l.contains(f)) l.add(f);
            }
        KNOWN.put(f, level);
        FireBlockWatch.server++;
    }

    private static void remove(EntityFireLingering f) {
        WorldServer level = KNOWN.remove(f);
        if (level == null) return;
        FireBlockWatch.server--;
        Long2ObjectOpenHashMap<ArrayList<EntityFireLingering>> map = BY_CHUNK.get(level);
        if (map == null) return;
        for (var it = map.long2ObjectEntrySet().fastIterator(); it.hasNext();) {
            ArrayList<EntityFireLingering> l = it.next().getValue();
            l.remove(f);
            if (l.isEmpty()) it.remove();
        }
        if (map.isEmpty()) BY_CHUNK.remove(level);
    }

    // the gone ones dropped
    static void prune() {
        for (EntityFireLingering f : new ArrayList<>(KNOWN.keySet())) if (f.isDead) remove(f);
    }

    // a block of the level changed its shape (was: its boxes before): the fires it held up, if nothing else does now
    private static void changed(WorldServer level, int x, int y, int z, double[] was) {
        Long2ObjectOpenHashMap<ArrayList<EntityFireLingering>> map = BY_CHUNK.get(level);
        if (map == null || !Feature.NTM_FIRE.on()) return;
        ArrayList<EntityFireLingering> l = map.get(ChunkCoordIntPair.chunkXZ2Int(x >> 4, z >> 4));
        if (l == null) return;
        ArrayList<EntityFireLingering> gone = null, put = null;
        for (EntityFireLingering f : l) {
            if (f.isDead) {
                if (gone == null) gone = new ArrayList<>(2);
                gone.add(f);
                continue;
            }
            AxisAlignedBB b = square(f);
            if (!b.intersectsWith(AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 1, z + 1))) continue;
            if (FireBlockWatch.touches(level, b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ, -1, -1, -1, null)) continue;
            if (!FireBlockWatch.touches(level, b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ, x, y, z, was)) continue;
            if (put == null) put = new ArrayList<>(2);
            put.add(f);
        }
        // (put out after the looking: their going takes them out of the lists)
        if (gone != null) for (EntityFireLingering f : gone) remove(f);
        if (put != null) for (EntityFireLingering f : put) {
            f.setDead();
            remove(f);
            out++;
        }
    }

    /** The checks: the fires known on a level. */
    public static int known(WorldServer level) {
        int n = 0;
        for (WorldServer l : KNOWN.values()) if (l == level) n++;
        return n;
    }
}
