package acup.gunfeel.fire;

import java.util.Arrays;
import java.util.function.LongConsumer;

import acup.gunfeel.PosLong;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

/**
 * Every block of a loaded chunk that changed (MixinFireBlockChange, around the chunk's own setting of it), for the fire
 * on blocks: the server's lumps of thick fuel lying (FireLumps) and NTM's lingering fires held up (FireSupport), the
 * client's fire drawn on the ground and its lumps (VoxelFire). Only a change of the block's shape (none where there was
 * one, one where there was none, another): a furnace lit, fire or a plant where air was, change nothing on it or in it.
 * Nothing is done while no fire lies on that side ({@link #server}, {@link #client} 0).
 *
 * <p>26.2 tells of a block about to change, with what it will be; here the chunk has set it already, and the hooks are
 * given its collision boxes from before ({@code was}) to tell what it was.
 */
public final class FireBlockWatch {
    /** Lumps lying and NTM's lingering fires on the server's levels. */
    public static int server;
    /** 1 while the client draws fire on blocks. */
    public static int client;
    static Hook onServer, onFire;
    static LongConsumer onClient;

    /** A server level's block that changed its shape: {@code was} its collision boxes before (corner 0). */
    interface Hook {
        void changed(WorldServer level, int x, int y, int z, double[] was);
    }

    private FireBlockWatch() {
    }

    /** the block's collision boxes before it changes; null when nobody asks */
    public static double[] before(World level, int x, int y, int z) {
        return (level.isRemote ? client : server) == 0 ? null : FireWorld.of(level).collision(x, y, z);
    }

    /** it has changed: {@code was}, {@link #before}'s */
    public static void after(World level, int x, int y, int z, double[] was) {
        if (was == null || Arrays.equals(was, FireWorld.of(level).collision(x, y, z))) return;
        if (level.isRemote) {
            LongConsumer c = onClient;
            if (c != null) c.accept(PosLong.block(x, y, z));
        } else if (level instanceof WorldServer s) {
            Hook c = onServer, f = onFire;
            if (c != null) c.changed(s, x, y, z, was);
            if (f != null) f.changed(s, x, y, z, was);
        }
    }

    /**
     * Whether a block's collision shape meets the box (the block at {@code ax, ay, az} taken as {@code as}, its boxes, if
     * given): what holds a lingering fire up (FireSupport).
     */
    static boolean touches(World level, double x0, double y0, double z0, double x1, double y1, double z1, int ax, int ay, int az, double[] as) {
        FireWorld w = FireWorld.of(level);
        if (as == null) return w.touches(x0, y0, z0, x1, y1, z1);
        for (int x = FireWorld.floor(x0); x <= FireWorld.floor(x1); x++) for (int y = FireWorld.floor(y0); y <= FireWorld.floor(y1); y++)
            for (int z = FireWorld.floor(z0); z <= FireWorld.floor(z1); z++) {
                double[] b = x == ax && y == ay && z == az ? as : w.collision(x, y, z);
                for (int i = 0; i + 5 < b.length; i += 6)
                    if (x0 < b[i + 3] + x && x1 > b[i] + x && y0 < b[i + 4] + y && y1 > b[i + 1] + y && z0 < b[i + 5] + z && z1 > b[i + 2] + z) return true;
            }
        return false;
    }
}
