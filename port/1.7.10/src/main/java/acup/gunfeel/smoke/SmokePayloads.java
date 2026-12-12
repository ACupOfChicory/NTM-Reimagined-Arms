package acup.gunfeel.smoke;

import java.io.IOException;

import acup.gunfeel.Net;
import acup.gunfeel.smoke.client.SmokeClient;

/**
 * The smoke's packets (26.2: SmokePayloads). The server sends events, not grids: a client runs the same simulation from
 * them. A grid goes over only when a client's copy went apart from the server's ({@link Check} did not match, the
 * client asked with {@link Resync}).
 */
public final class SmokePayloads {
    private SmokePayloads() {
    }

    /** all of them, for {@code GunFeelMod.payloads}: each on both sides */
    public static Net.Kind<?>[] kinds() {
        return new Net.Kind<?>[] {Spawn.KIND, End.KIND, Check.KIND, Stirred.KIND, Fed.KIND, Resync.KIND, Grid.KIND};
    }

    /**
     * A cloud was let out (or is there when a player starts to watch its chunk): everything its simulation needs, the
     * block it burst in and the wind of its life included (blocks a tick).
     */
    public record Spawn(int id, int x, int y, int z, int kind, long seed, float dirX, float dirZ, float scale, float windX, float windZ, long born) {
        public static final Net.Kind<Spawn> KIND = Net.toClient("smoke_spawn", (p, b) -> {
            b.writeVarIntToBuffer(p.id);
            b.writeInt(p.x);
            b.writeInt(p.y);
            b.writeInt(p.z);
            b.writeVarIntToBuffer(p.kind);
            b.writeLong(p.seed);
            b.writeFloat(p.dirX);
            b.writeFloat(p.dirZ);
            b.writeFloat(p.scale);
            b.writeFloat(p.windX);
            b.writeFloat(p.windZ);
            b.writeLong(p.born);
        }, b -> new Spawn(b.readVarIntFromBuffer(), b.readInt(), b.readInt(), b.readInt(), b.readVarIntFromBuffer(), b.readLong(), b.readFloat(),
                b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readLong()), p -> SmokeClient.spawn(p));

        public static Spawn of(SmokeClouds.Cloud c) {
            return new Spawn(c.id, c.originX, c.originY, c.originZ, c.kind().id(), c.grid.seed(), c.dirX, c.dirZ, c.scale, c.windX, c.windZ, c.born);
        }
    }

    /** The cloud is gone on the server, or the player stopped watching its chunk. */
    public record End(int id) {
        public static final Net.Kind<End> KIND = Net.toClient("smoke_end", (p, b) -> b.writeVarIntToBuffer(p.id), b -> new End(b.readVarIntFromBuffer()),
                p -> SmokeClient.end(p));
    }

    /** The server's {@link SmokeGrid#hash()} of a cloud at an age, every two seconds. */
    public record Check(int id, int age, long hash) {
        public static final Net.Kind<Check> KIND = Net.toClient("smoke_check", (p, b) -> {
            b.writeVarIntToBuffer(p.id);
            b.writeVarIntToBuffer(p.age);
            b.writeLong(p.hash);
        }, b -> new Check(b.readVarIntFromBuffer(), b.readVarIntFromBuffer(), b.readLong()), p -> SmokeClient.check(p));
    }

    /** A bullet went through a cloud or a blast went off by it ({@link SmokeClouds.Stir}): the client's copy takes it at that age. */
    public record Stirred(int id, SmokeClouds.Stir stir) {
        public static final Net.Kind<Stirred> KIND = Net.toClient("smoke_stir", (p, b) -> {
            SmokeClouds.Stir s = p.stir;
            b.writeVarIntToBuffer(p.id);
            b.writeVarIntToBuffer(s.age());
            b.writeBoolean(s.blast());
            b.writeDouble(s.x0());
            b.writeDouble(s.y0());
            b.writeDouble(s.z0());
            b.writeDouble(s.x1());
            b.writeDouble(s.y1());
            b.writeDouble(s.z1());
            b.writeFloat(s.a());
            b.writeFloat(s.b());
        }, b -> new Stirred(b.readVarIntFromBuffer(), new SmokeClouds.Stir(b.readVarIntFromBuffer(), b.readBoolean(), b.readDouble(), b.readDouble(),
                b.readDouble(), b.readDouble(), b.readDouble(), b.readDouble(), b.readFloat(), b.readFloat())), p -> SmokeClient.stirred(p));
    }

    /** A grenade of a cloud's kind burst in it ({@link SmokeClouds.Feed}): the client's copy takes it at that age. */
    public record Fed(int id, SmokeClouds.Feed feed) {
        public static final Net.Kind<Fed> KIND = Net.toClient("smoke_feed", (p, b) -> {
            SmokeClouds.Feed f = p.feed;
            b.writeVarIntToBuffer(p.id);
            b.writeVarIntToBuffer(f.age());
            b.writeInt(f.x());
            b.writeInt(f.y());
            b.writeInt(f.z());
            b.writeFloat(f.dirX());
            b.writeFloat(f.dirZ());
            b.writeFloat(f.scale());
        }, b -> new Fed(b.readVarIntFromBuffer(), new SmokeClouds.Feed(b.readVarIntFromBuffer(), b.readInt(), b.readInt(), b.readInt(), b.readFloat(),
                b.readFloat(), b.readFloat())), p -> SmokeClient.fed(p));
    }

    /** A client asks for a cloud's whole grid: its copy went apart. */
    public record Resync(int id) {
        public static final Net.Kind<Resync> KIND = Net.toServer("smoke_resync", (p, b) -> b.writeVarIntToBuffer(p.id),
                b -> new Resync(b.readVarIntFromBuffer()), SmokeNet::resync);
    }

    /** A cloud's whole grid ({@link SmokeGrid#write}, deflated), the answer to {@link Resync}. */
    public record Grid(int id, byte[] data) {
        public static final int MAX = 1 << 18;
        public static final Net.Kind<Grid> KIND = Net.toClient("smoke_grid", (p, b) -> {
            b.writeVarIntToBuffer(p.id);
            b.writeVarIntToBuffer(p.data.length);
            b.writeBytes(p.data);
        }, b -> {
            int id = b.readVarIntFromBuffer(), n = b.readVarIntFromBuffer();
            if (n < 0 || n > MAX || n > b.readableBytes()) throw new IOException("a smoke grid of " + n + " bytes");
            byte[] data = new byte[n];
            b.readBytes(data);
            return new Grid(id, data);
        }, p -> SmokeClient.grid(p));
    }
}
