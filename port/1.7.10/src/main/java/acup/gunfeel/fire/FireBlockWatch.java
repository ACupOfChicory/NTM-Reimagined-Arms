package acup.gunfeel.fire;

import java.util.Arrays;
import java.util.function.LongConsumer;

import acup.gunfeel.PosLong;
import net.minecraft.world.World;

/**
 * Every block of the client's level that changed (MixinFireBlockChange, around the chunk's own setting of it), for the
 * fire drawn on the ground and its lumps (VoxelFire). Only a change of the block's shape (none where there was one, one
 * where there was none, another): a furnace lit, fire or a plant where air was, change nothing on it or in it. Nothing
 * is done while no fire is drawn ({@link #client} 0). The server's fire on blocks is the server side's part.
 */
public final class FireBlockWatch {
    /** 1 while the client draws fire on blocks. */
    public static int client;
    static LongConsumer onClient;

    private FireBlockWatch() {
    }

    /** the block's collision boxes before it changes; null when nobody asks */
    public static double[] before(World level, int x, int y, int z) {
        return client == 0 || !level.isRemote ? null : FireWorld.of(level).collision(x, y, z);
    }

    /** it has changed: {@code was}, {@link #before}'s */
    public static void after(World level, int x, int y, int z, double[] was) {
        if (was == null || Arrays.equals(was, FireWorld.of(level).collision(x, y, z))) return;
        LongConsumer c = onClient;
        if (c != null) c.accept(PosLong.block(x, y, z));
    }
}
