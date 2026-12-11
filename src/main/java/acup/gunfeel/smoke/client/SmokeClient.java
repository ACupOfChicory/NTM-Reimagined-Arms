package acup.gunfeel.smoke.client;

import java.util.List;

import acup.gunfeel.host.Hook;
import acup.gunfeel.host.HookPoint;
import acup.gunfeel.smoke.SmokeClouds;
import acup.gunfeel.smoke.SmokeKind;
import acup.gunfeel.smoke.SmokeNet;
import acup.gunfeel.smoke.SmokePayloads;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/**
 * Client: this game's copies of the clouds the server tells about. What is kept of them, the catch-up, the checks and
 * which are drawn are core's ({@link SmokeCopies}); here the level they are in, the server's packets and the game's
 * side: the chunks loaded and the ask for a grid.
 */
public final class SmokeClient {
    /** Steps all the clouds together may take in one tick while some catch up. */
    public static final int CATCH_UP = SmokeCopies.CATCH_UP;
    /** The copies' checks and the stands' counters (matched, apart, grids). */
    public static final SmokeCopies<SmokeClouds.Cloud> COPIES = new SmokeCopies<>();
    private static ClientLevel level;

    // the game's side of the copies: the level now (always set when they ask) and the ask for a grid
    private static final SmokeCopies.Game GAME = new SmokeCopies.Game() {
        @Override
        public boolean loaded(int x0, int z0, int x1, int z1) {
            return level.hasChunksAt(x0, z0, x1, z1);
        }

        @Override
        public void resync(int id) {
            ClientPacketDistributor.sendToServer(new SmokePayloads.Resync(id));
        }
    };

    private SmokeClient() {
    }

    private static SmokeClouds clouds() {
        ClientLevel now = Minecraft.getInstance().level;
        if (now != level) {
            if (level != null) SmokeClouds.forget(level);
            COPIES.clear();
            level = now;
        }
        return now == null ? null : SmokeClouds.of(now);
    }

    public static SmokeClouds current() {
        ClientLevel now = Minecraft.getInstance().level;
        return now == null || now != level ? null : SmokeClouds.get(now);
    }

    /**
     * A cloud to simulate. It comes when the server lets one out and again when this player starts to watch its chunk
     * ({@code ChunkWatchEvent.Sent}, after the chunk itself). The first one can come before the chunk is here: the
     * origin is then a closed cell, nothing comes out of it and the cloud ends at once; the second one, with the chunk
     * loaded, replaces it and is caught up from the cloud's birth. So a cloud born at the edge of the loaded area is
     * not lost, only late.
     */
    @Hook(HookPoint.SMOKE_PACKETS)
    public static void spawn(SmokePayloads.Spawn p) {
        SmokeClouds all = clouds();
        if (all == null) return;
        // a wind no server sends (not a number, a gale) is taken as none: the copy then goes apart and asks for the grid
        float wx = p.windX(), wz = p.windZ();
        if (!SmokeCopies.windSane(wx, wz)) wx = wz = 0F;
        // a cloud past the limit pushes the oldest out, as on the server
        all.add(p.id(), p.origin(), SmokeKind.byId(p.kind()), p.seed(), p.dirX(), p.dirZ(), p.scale(), wx, wz, p.born(), COPIES.gone());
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
        COPIES.checked(p.id(), c, p.age(), p.hash(), level.getGameTime(), GAME);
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
        COPIES.tick(all, level.getGameTime(), GAME);
    }

    @Hook(HookPoint.SMOKE_CLIENT_LEFT)
    public static void leave() {
        if (level != null) SmokeClouds.forget(level);
        level = null;
        COPIES.clear();
    }

    // ---- which clouds are drawn (the volume and the slices pick them the same way: SmokeCopies.nearest)

    /** How far a world point is from a cloud's occupied box (0 inside it). */
    public static double distance(SmokeClouds.Cloud c, Vec3 cam) {
        return SmokeCopies.distance(c, cam.x, cam.y, cam.z);
    }

    /**
     * The clouds to draw: some smoke in them, caught up, within {@code far} blocks of the camera, the {@code most}
     * nearest, nearest first.
     */
    public static List<SmokeClouds.Cloud> nearest(SmokeClouds all, Vec3 cam, long time, double far, int most) {
        return SmokeCopies.nearest(all, cam.x, cam.y, cam.z, time, far, most);
    }
}
