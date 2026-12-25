package acup.gunfeel.fire;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Map;

import com.hbm.entity.effect.FireLingeringEntity;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

/**
 * NTM's lingering fires (FireLingeringEntity) go out when what they burn on is gone (the owner 11-20: a fire whose wall
 * or floor was broken burnt on in the air). A block changing where one is (FireBlockWatch, at the change's head: the
 * new state known, the old still in the level) that leaves nothing solid touching its square (NTM's own: x and z
 * width/2 round it, y to y + height; a twentieth of a block round that) puts it out then and there, before it burns
 * anyone again. A part of it still on something keeps it whole, as NTM made it. One that touched nothing before the
 * change (made in the air by something else) is left as it is. The client's drawing of it goes the same way at once
 * (VoxelFire.changed: the same test).
 */
public final class FireSupport {
    /** How far round its square a block still holds a fire up. */
    static final double TOUCH = 0.05;
    // each level's fires by the chunks their squares (and TOUCH) are over (they do not move)
    private static final Map<ServerLevel, Long2ObjectOpenHashMap<ArrayList<FireLingeringEntity>>> BY_CHUNK = new IdentityHashMap<>();
    /** The stand's: fires put out so far, where the last was. */
    public static int standOut;
    public static net.minecraft.world.phys.Vec3 standLastOut;

    private FireSupport() {
    }

    public static void register() {
        FireBlockWatch.onFire = FireSupport::changing;
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(EntityJoinLevelEvent.class, e -> {
            if (e.getEntity() instanceof FireLingeringEntity f && e.getLevel() instanceof ServerLevel level) add(level, f);
        });
        bus.addListener(EntityLeaveLevelEvent.class, e -> {
            if (e.getEntity() instanceof FireLingeringEntity f && e.getLevel() instanceof ServerLevel level) remove(level, f);
        });
        bus.addListener(LevelEvent.Unload.class, e -> {
            if (!(e.getLevel() instanceof ServerLevel level)) return;
            var map = BY_CHUNK.remove(level);
            if (map == null) return;
            java.util.Set<FireLingeringEntity> all = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
            for (var l : map.values()) all.addAll(l);
            FireBlockWatch.server -= all.size();
        });
    }

    /** Its square (NTM's: x, z width/2 round it, y to y + height), TOUCH round. */
    static AABB square(FireLingeringEntity f) {
        double w = f.getEntityData().get(acup.gunfeel.mixin.FireLingerAccess.gunfeel$width()) / 2.0 + TOUCH,
                h = f.getEntityData().get(acup.gunfeel.mixin.FireLingerAccess.gunfeel$height());
        return new AABB(f.getX() - w, f.getY() - TOUCH, f.getZ() - w, f.getX() + w, f.getY() + h + TOUCH, f.getZ() + w);
    }

    private static void add(ServerLevel level, FireLingeringEntity f) {
        AABB b = square(f);
        var map = BY_CHUNK.computeIfAbsent(level, k -> new Long2ObjectOpenHashMap<>());
        for (int cx = (int) Math.floor(b.minX) >> 4; cx <= (int) Math.floor(b.maxX) >> 4; cx++)
            for (int cz = (int) Math.floor(b.minZ) >> 4; cz <= (int) Math.floor(b.maxZ) >> 4; cz++) {
                //? if >=26 {
                var l = map.computeIfAbsent(ChunkPos.pack(cx, cz), k -> new ArrayList<>(2));
                //?} else {
                /*var l = map.computeIfAbsent(ChunkPos.asLong(cx, cz), k -> new ArrayList<>(2));
                *///?}
                if (!l.contains(f)) l.add(f);
            }
        FireBlockWatch.server++;
    }

    private static void remove(ServerLevel level, FireLingeringEntity f) {
        var map = BY_CHUNK.get(level);
        if (map == null) return;
        boolean was = false;
        for (var it = map.long2ObjectEntrySet().fastIterator(); it.hasNext();) {
            var l = it.next().getValue();
            if (l.remove(f)) was = true;
            if (l.isEmpty()) it.remove();
        }
        if (was) FireBlockWatch.server--;
        if (map.isEmpty()) BY_CHUNK.remove(level);
    }

    /** Whether the change takes the box's last support away; the level may hold the old block or the new one there. */
    static boolean drops(net.minecraft.world.level.BlockGetter level, AABB box, BlockPos pos, BlockState was, BlockState now) {
        return FireBlockWatch.touches(level, box, pos, was) && !FireBlockWatch.touches(level, box, pos, now);
    }

    // a block of the level changes to {@code now} (its shape another): the fires it held up, if nothing else does
    private static void changing(ServerLevel level, BlockPos pos, BlockState was, BlockState now) {
        var map = BY_CHUNK.get(level);
        if (map == null) return;
        //? if >=26 {
        var l = map.get(ChunkPos.pack(pos.getX() >> 4, pos.getZ() >> 4));
        //?} else {
        /*var l = map.get(ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4));
        *///?}
        if (l == null) return;
        ArrayList<FireLingeringEntity> out = null;
        for (int i = 0; i < l.size(); i++) {
            FireLingeringEntity f = l.get(i);
            if (f.isRemoved()) continue;
            AABB b = square(f);
            if (!b.intersects(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 1, pos.getY() + 1, pos.getZ() + 1)) continue;
            if (!drops(level, b, pos, was, now)) continue;
            if (out == null) out = new ArrayList<>(2);
            out.add(f);
        }
        // (put out after the looking: their leaving takes them out of the lists)
        if (out != null) for (FireLingeringEntity f : out) {
            f.discard();
            standOut++;
            standLastOut = f.position();
        }
    }

    /** The stand's: the fires whose squares meet the box. */
    public static int standFires(ServerLevel level, AABB box) {
        int n = 0;
        for (FireLingeringEntity f : level.getEntitiesOfClass(FireLingeringEntity.class, box.inflate(2), f -> !f.isRemoved())) if (square(f).intersects(box)) n++;
        return n;
    }
}
