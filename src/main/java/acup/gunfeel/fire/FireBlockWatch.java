package acup.gunfeel.fire;

import java.util.function.LongConsumer;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Every block of a loaded chunk about to change (MixinAiBlockChange, at its head: the block still the old one, the new
 * one known) or, by NTM's nukes, just changed (MixinCarvedBlock), for the fire on blocks: the server's lumps of thick fuel lying (FireLumps) and NTM's lingering fires
 * (FireSupport), the client's fire drawn on the ground and its lumps (VoxelFire). Only a change of the block's shape
 * (none where there was one, one where there was none, another): a furnace lit, fire or a plant where air was, change
 * nothing on it or in it. The mixin looks at {@link #server} and {@link #client} only (no NTM here: the mixin is the
 * game's): both 0 while no fire lies anywhere, and nothing else is done.
 */
public final class FireBlockWatch {
    /** Lumps lying and NTM's lingering fires on the server's levels. */
    public static int server;
    /** The client's: 1 while it draws fire on blocks. */
    public static int client;
    static Hook onServer, onFire;
    static LongConsumer onClient;

    /** A server level's block {@code was} is to be {@code now}, or is already (NTM's nukes): the level may hold either. */
    interface Hook {
        void changing(ServerLevel level, BlockPos pos, BlockState was, BlockState now);
    }

    private FireBlockWatch() {
    }

    /**
     * Whether a block's collision shape meets the box (the block at {@code at} taken as {@code as}, if given): what
     * holds a lingering fire up (FireSupport); the client's the same (VoxelFire), its drawing going when the server's
     * fire does.
     */
    static boolean touches(net.minecraft.world.level.BlockGetter level, AABB box, BlockPos at, BlockState as) {
        int x0 = (int) Math.floor(box.minX), y0 = (int) Math.floor(box.minY), z0 = (int) Math.floor(box.minZ);
        int x1 = (int) Math.floor(box.maxX), y1 = (int) Math.floor(box.maxY), z1 = (int) Math.floor(box.maxZ);
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) {
            m.set(x, y, z);
            BlockState s = at != null && at.getX() == x && at.getY() == y && at.getZ() == z ? as : level.getBlockState(m);
            if (s.isAir()) continue;
            VoxelShape shape = s.getCollisionShape(level, m);
            if (shape.isEmpty()) continue;
            for (AABB a : shape.toAabbs()) if (box.intersects(a.minX + x, a.minY + y, a.minZ + z, a.maxX + x, a.maxY + y, a.maxZ + z)) return true;
        }
        return false;
    }

    public static void changing(Level level, BlockPos pos, BlockState was, BlockState now) {
        if (was == now || (level.isClientSide() ? client == 0 : server == 0)) return;
        // (the shapes' own objects: the game keeps one for each shape a block has)
        if (was.getCollisionShape(level, pos) == now.getCollisionShape(level, pos)) return;
        if (level.isClientSide()) {
            LongConsumer c = onClient;
            if (c != null) c.accept(pos.asLong());
        } else if (level instanceof ServerLevel s) {
            Hook c = onServer, f = onFire;
            if (c != null) c.changing(s, pos, was, now);
            if (f != null) f.changing(s, pos, was, now);
        }
    }
}
