package acup.gunfeel.fire;

import java.util.function.BiConsumer;
import java.util.function.LongConsumer;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

/**
 * Every block of a loaded chunk about to change (MixinAiBlockChange, at its head: the block still the old one), for the
 * fire on blocks: the server's lumps of thick fuel lying (FireLumps), the client's fire drawn on the ground and its lumps
 * (VoxelFire). The mixin looks at {@link #server} and {@link #client} only (no NTM here: the mixin is the game's): both
 * 0 while no fire lies anywhere, and nothing else is done.
 */
public final class FireBlockWatch {
    /** Lumps lying on the server's levels. */
    public static int server;
    /** The client's: 1 while it draws fire on blocks. */
    public static int client;
    static BiConsumer<ServerLevel, BlockPos> onServer;
    static LongConsumer onClient;

    private FireBlockWatch() {
    }

    public static void changing(Level level, BlockPos pos) {
        if (level.isClientSide()) {
            LongConsumer c = onClient;
            if (client != 0 && c != null) c.accept(pos.asLong());
        } else if (server != 0 && level instanceof ServerLevel s) {
            BiConsumer<ServerLevel, BlockPos> c = onServer;
            if (c != null) c.accept(s, pos);
        }
    }
}
