package acup.gunfeel.smoke.client;

import java.util.List;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.host.Hook;
import acup.gunfeel.host.HookPoint;
import acup.gunfeel.host.WorldView;
import acup.gunfeel.host.Worlds;
import acup.gunfeel.smoke.SmokeClouds;
import acup.gunfeel.smoke.SmokeKind;
import acup.gunfeel.smoke.SmokeNet;
import acup.gunfeel.smoke.SmokePayloads;
import net.minecraft.client.Minecraft;
import net.minecraft.world.World;

/**
 * Client: this game's copies of the clouds the server tells about (26.2: SmokeClient). What is kept of them, the
 * catch-up, the checks and which are drawn are core's ({@link SmokeCopies}); here the level they are in, the server's
 * packets and the game's side: the chunks loaded and the ask for a grid.
 */
public final class SmokeClient {
    /** Steps all the clouds together may take in one tick while some catch up. */
    public static final int CATCH_UP = SmokeCopies.CATCH_UP;
    /** The copies' checks and the stands' counters (matched, apart, grids). */
    public static final SmokeCopies<SmokeClouds.Cloud> COPIES = new SmokeCopies<>();
    private static @Nullable World level;

    // the game's side of the copies: the level now (always set when they ask) and the ask for a grid
    private static final SmokeCopies.Game GAME = new SmokeCopies.Game() {
        @Override
        public boolean loaded(int x0, int z0, int x1, int z1) {
            WorldView world = Worlds.of(level);
            for (int cx = x0 >> 4; cx <= x1 >> 4; cx++)
                for (int cz = z0 >> 4; cz <= z1 >> 4; cz++) if (!world.hasChunk(cx, cz)) return false;
            return true;
        }

        @Override
        public void resync(int id) {
            SmokePayloads.Resync.KIND.toServer(new SmokePayloads.Resync(id));
        }
    };

    private SmokeClient() {
    }

    private static @Nullable SmokeClouds clouds() {
        World now = Minecraft.getMinecraft().theWorld;
        if (now != level) {
            if (level != null) SmokeClouds.forget(level);
            COPIES.clear();
            level = now;
        }
        return now == null ? null : SmokeClouds.of(now);
    }

    public static @Nullable SmokeClouds current() {
        World now = Minecraft.getMinecraft().theWorld;
        return now == null || now != level ? null : SmokeClouds.get(now);
    }

    /**
     * A cloud to simulate. It comes when the server lets one out and again when this player starts to watch its chunk,
     * after the chunk itself. The first one can come before the chunk is here: the origin is then a closed cell, nothing
     * comes out of it and the cloud ends at once; the second one, with the chunk loaded, replaces it and is caught up
     * from the cloud's birth. So a cloud born at the edge of the loaded area is not lost, only late.
     */
    @Hook(HookPoint.SMOKE_PACKETS)
    public static void spawn(SmokePayloads.Spawn p) {
        SmokeClouds all = clouds();
        if (all == null) return;
        // a wind no server sends (not a number, a gale) is taken as none: the copy then goes apart and asks for the grid
        float wx = p.windX(), wz = p.windZ();
        if (!SmokeCopies.windSane(wx, wz)) wx = wz = 0F;
        // a cloud past the limit pushes the oldest out, as on the server
        all.add(p.id(), p.x(), p.y(), p.z(), SmokeKind.byId(p.kind()), p.seed(), p.dirX(), p.dirZ(), p.scale(), wx, wz, p.born(), COPIES.gone());
        COPIES.spawned(p.id());
    }

    @Hook(HookPoint.SMOKE_PACKETS)
    public static void end(SmokePayloads.End p) {
        SmokeClouds all = clouds();
        if (all != null) all.remove(p.id());
        COPIES.ended(p.id());
    }

    @Hook(HookPoint.SMOKE_PACKETS)
    public static void check(SmokePayloads.Check p) {
        SmokeClouds all = current();
        SmokeClouds.Cloud c = all == null ? null : all.cloud(p.id());
        if (c == null) return;
        COPIES.checked(p.id(), c, p.age(), p.hash(), level.getTotalWorldTime(), GAME);
    }

    /** A bullet or a blast stirred a cloud: the copy takes it at the age the server did (a broken one is dropped). */
    @Hook(HookPoint.SMOKE_PACKETS)
    public static void stirred(SmokePayloads.Stirred p) {
        SmokeClouds all = clouds();
        SmokeClouds.Cloud c = all == null ? null : all.cloud(p.id());
        // one for an age far past what the cloud can live to is not the server's
        if (c == null || !SmokeClouds.sane(p.stir()) || p.stir().age() > c.grid.age() + 600) return;
        c.stir(p.stir());
    }

    /** A grenade of a cloud's kind burst in it: the copy takes it at the age the server did. */
    @Hook(HookPoint.SMOKE_PACKETS)
    public static void fed(SmokePayloads.Fed p) {
        SmokeClouds all = clouds();
        SmokeClouds.Cloud c = all == null ? null : all.cloud(p.id());
        if (c == null || !SmokeClouds.sane(p.feed()) || p.feed().age() > c.grid.age() + 600) return;
        c.stir(p.feed());
    }

    @Hook(HookPoint.SMOKE_PACKETS)
    public static void grid(SmokePayloads.Grid p) {
        SmokeClouds all = clouds();
        SmokeClouds.Cloud c = all == null ? null : all.cloud(p.id());
        if (c == null) return;
        try {
            SmokeNet.decode(c.grid, p.data());
            c.stepped();
            COPIES.gridTaken(p.id());
        } catch (java.io.IOException ex) {
            // a broken grid: SmokeGrid.read changed nothing, the copy stays as it was and the next check asks again
        }
    }

    /** Every client tick. */
    @Hook(HookPoint.SMOKE_CLIENT_TICK)
    public static void tick() {
        SmokeClouds all = clouds();
        if (all == null || all.isEmpty()) return;
        COPIES.tick(all, level.getTotalWorldTime(), GAME);
    }

    @Hook(HookPoint.SMOKE_CLIENT_LEFT)
    public static void leave() {
        if (level != null) SmokeClouds.forget(level);
        level = null;
        COPIES.clear();
    }

    /**
     * The clouds to draw (the volume and the slices pick them the same way): some smoke in them, caught up, within
     * {@code far} blocks of the camera, the {@code most} nearest, nearest first.
     */
    public static List<SmokeClouds.Cloud> nearest(SmokeClouds all, double x, double y, double z, long time, double far, int most) {
        return SmokeCopies.nearest(all, x, y, z, time, far, most);
    }
}
