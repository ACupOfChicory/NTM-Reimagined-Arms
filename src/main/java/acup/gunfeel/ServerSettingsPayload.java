package acup.gunfeel;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

// server -> client: the server's settings (ServerSettings), packed (ServerSettingsPack). Sent when a player joins and to
// everyone when the server's files or shapes change (checked every two seconds: a few file dates, nothing read until one
// changes).
public record ServerSettingsPayload(byte[] data) implements CustomPacketPayload {
    public static final Type<ServerSettingsPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("ntmgunfeel", "server_settings"));
    public static final StreamCodec<ByteBuf, ServerSettingsPayload> CODEC = ByteBufCodecs.byteArray(ServerSettings.MAX_BYTES + 4096)
            .map(ServerSettingsPayload::new, ServerSettingsPayload::data);

    private static int ticks;

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void join(ServerPlayer player) {
        byte[] now = ServerSettingsPack.FILES.current();
        if (now != null) PacketDistributor.sendToPlayer(player, new ServerSettingsPayload(now));
    }

    public static void tick(MinecraftServer server) {
        if (++ticks < 40) return;
        ticks = 0;
        if (server.getPlayerList().getPlayerCount() == 0) return;
        byte[] news = ServerSettingsPack.FILES.news();
        if (news != null) PacketDistributor.sendToAllPlayers(new ServerSettingsPayload(news));
    }
}
