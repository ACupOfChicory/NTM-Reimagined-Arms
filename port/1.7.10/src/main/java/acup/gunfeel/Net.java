package acup.gunfeel;

import java.io.IOException;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.network.FMLNetworkEvent;
import cpw.mods.fml.common.network.NetworkRegistry;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.client.C17PacketCustomPayload;
import net.minecraft.network.play.server.S3FPacketCustomPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

/**
 * The mod's packets on 1.7.10 (26.2: GunFeelMod's PayloadRegistrar and PacketDistributor): one Forge channel, a
 * {@link Kind} for each payload. A kind goes by its name in the code and by its place among the sorted names on the wire
 * (a byte); both sides have the same build (GunFeelMod.remote), so the same places. Every kind is therefore registered on
 * both sides, whatever features are on.
 *
 * <p>Handlers run on the game's thread: 1.7.10 takes such packets from its queue on its tick, there is no enqueueWork
 * to ask for. A handler that throws is logged and the game goes on; bytes that cannot be read end the connection, both
 * as on 26.2.
 */
public final class Net {
    private static final String CHANNEL = GunFeelMod.MODID;

    private static final Map<String, Kind<?>> KINDS = new TreeMap<>();
    /** KINDS in their order, once the first packet goes or comes: no kind is registered after that */
    private static volatile Kind<?>[] places;

    private Net() {
    }

    @FunctionalInterface
    public interface Writer<P> {
        void write(P payload, PacketBuffer out) throws IOException;
    }

    @FunctionalInterface
    public interface Reader<P> {
        P read(PacketBuffer in) throws IOException;
    }

    /** a payload the server sends; {@code client} handles it there and is the only place to name a client class */
    public static <P> Kind<P> toClient(String name, Writer<P> writer, Reader<P> reader, Consumer<P> client) {
        return new Kind<>(name, writer, reader, client, null);
    }

    /** a payload a player's client sends (32 KB at most) */
    public static <P> Kind<P> toServer(String name, Writer<P> writer, Reader<P> reader, BiConsumer<EntityPlayerMP, P> server) {
        return new Kind<>(name, writer, reader, null, server);
    }

    /** in preInit, on both sides */
    static synchronized void register(Kind<?>... kinds) {
        for (Kind<?> k : kinds) {
            if (places != null) throw new IllegalStateException("packets already go: " + k.name + " is too late");
            if (KINDS.put(k.name, k) != null) throw new IllegalStateException("two payloads called " + k.name);
        }
    }

    static void init() {
        NetworkRegistry.INSTANCE.newEventDrivenChannel(CHANNEL).register(new Net.Incoming());
    }

    private static Kind<?>[] places() {
        Kind<?>[] p = places;
        return p != null ? p : place();
    }

    private static synchronized Kind<?>[] place() {
        if (places != null) return places;
        Kind<?>[] p = KINDS.values().toArray(new Kind<?>[0]);
        if (p.length > 256) throw new IllegalStateException(p.length + " payloads, a byte holds 256");
        for (int i = 0; i < p.length; i++) p[i].place = i;
        return places = p;
    }

    public static final class Kind<P> {
        private final String name;
        private final Writer<P> writer;
        private final Reader<P> reader;
        private final Consumer<P> client;
        private final BiConsumer<EntityPlayerMP, P> server;
        private int place = -1;

        private Kind(String name, Writer<P> writer, Reader<P> reader, Consumer<P> client, BiConsumer<EntityPlayerMP, P> server) {
            this.name = name;
            this.writer = writer;
            this.reader = reader;
            this.client = client;
            this.server = server;
        }

        /** the payload as it goes on the wire */
        byte[] bytes(P payload) {
            places();
            if (place < 0) throw new IllegalStateException(name + " is not registered");
            PacketBuffer out = new PacketBuffer(Unpooled.buffer());
            out.writeByte(place);
            try {
                writer.write(payload, out);
            } catch (IOException e) {
                throw new IllegalStateException("could not write " + name, e);
            }
            byte[] b = new byte[out.readableBytes()];
            out.readBytes(b);
            return b;
        }

        private S3FPacketCustomPayload packet(P payload) {
            if (client == null) throw new IllegalStateException(name + " goes to the server");
            return new S3FPacketCustomPayload(CHANNEL, bytes(payload));
        }

        public void to(EntityPlayerMP player, P payload) {
            // a machine's fake player has no connection
            if (player.playerNetServerHandler != null) player.playerNetServerHandler.sendPacket(packet(payload));
        }

        public void toAll(P payload) {
            MinecraftServer.getServer().getConfigurationManager().sendPacketToAllPlayers(packet(payload));
        }

        public void toLevel(World level, P payload) {
            MinecraftServer.getServer().getConfigurationManager().sendPacketToAllPlayersInDimension(packet(payload), level.provider.dimensionId);
        }

        /** players within {@code radius} of the point */
        public void near(World level, double x, double y, double z, double radius, P payload) {
            MinecraftServer.getServer().getConfigurationManager().sendToAllNear(x, y, z, radius, level.provider.dimensionId, packet(payload));
        }

        /** players who see the entity; a player it is of is not one of them */
        public void tracking(Entity of, P payload) {
            if (of.worldObj instanceof WorldServer w) w.getEntityTracker().func_151247_a(of, packet(payload));
        }

        public void trackingAndSelf(Entity of, P payload) {
            if (of.worldObj instanceof WorldServer w) w.getEntityTracker().func_151248_b(of, packet(payload));
        }

        /** on the client; before it has joined a world nothing goes */
        public void toServer(P payload) {
            if (server == null) throw new IllegalStateException(name + " goes to the client");
            Client.send(bytes(payload));
        }

        /** what {@link #bytes} wrote, past the place */
        P read(PacketBuffer in) throws IOException {
            P payload = reader.read(in);
            if (in.isReadable()) throw new IOException(in.readableBytes() + " bytes left after " + name);
            return payload;
        }

        private void handle(PacketBuffer in, EntityPlayerMP from) throws IOException {
            P payload = read(in);
            try {
                if (from != null) server.accept(from, payload);
                else client.accept(payload);
            } catch (RuntimeException | LinkageError e) {
                GunFeel.LOGGER.error("The packet {} was not handled", name, e);
            }
        }
    }

    // the client's classes, loaded with its first packet to the server
    private static final class Client {
        static void send(byte[] bytes) {
            var net = Minecraft.getMinecraft().getNetHandler();
            if (net != null) net.addToSendQueue(new C17PacketCustomPayload(CHANNEL, bytes));
        }
    }

    /** {@code from}: the player it came from; null on the client */
    private static void receive(ByteBuf payload, EntityPlayerMP from) {
        PacketBuffer in = new PacketBuffer(payload);
        Kind<?>[] all = places();
        int place = in.readUnsignedByte();
        Kind<?> kind = place < all.length ? all[place] : null;
        if (kind == null || (from != null ? kind.server == null : kind.client == null))
            throw new IllegalArgumentException("no such packet here: " + place);
        try {
            kind.handle(in, from);
        } catch (IOException e) {
            throw new IllegalArgumentException("a bad packet " + kind.name, e);
        }
    }

    public static final class Incoming {
        @SubscribeEvent
        public void client(FMLNetworkEvent.ClientCustomPacketEvent e) {
            receive(e.packet.payload(), null);
        }

        @SubscribeEvent
        public void server(FMLNetworkEvent.ServerCustomPacketEvent e) {
            receive(e.packet.payload(), ((NetHandlerPlayServer) e.handler).playerEntity);
        }
    }
}
