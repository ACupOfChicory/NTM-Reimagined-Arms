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
// changes). Not to the player whose own game is the server: it reads the same files (ServerSettingsClient).
public record ServerSettingsPayload(byte[] data) implements CustomPacketPayload {
    public static final Type<ServerSettingsPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("ntmgunfeel", "server_settings"));
    public static final StreamCodec<ByteBuf, ServerSettingsPayload> CODEC = ByteBufCodecs.byteArray(ServerSettings.MAX_BYTES + 4096)
            .map(ServerSettingsPayload::new, ServerSettingsPayload::data);

    private static int ticks;

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    // the player's own game is this server: single player, a LAN host
    private static boolean sameGame(MinecraftServer server, ServerPlayer player) {
        //? if >=26 {
        return server.isSingleplayerOwner(player.nameAndId());
        //?} else {
        /*return server.isSingleplayerOwner(player.getGameProfile());
        *///?}
    }

    public static void join(ServerPlayer player) {
        //? if >=26 {
        MinecraftServer server = player.level().getServer();
        //?} else {
        /*MinecraftServer server = player.server;
        *///?}
        byte[] now = ServerSettingsPack.FILES.join(sameGame(server, player));
        if (now != null) PacketDistributor.sendToPlayer(player, new ServerSettingsPayload(now));
    }

    /** looked at in the next tick, not in two seconds: a setting was changed in the game */
    public static void soon() {
        ticks = 40;
    }

    public static void tick(MinecraftServer server) {
        if (++ticks < 40) return;
        ticks = 0;
        var guests = server.getPlayerList().getPlayers().stream().filter(p -> !sameGame(server, p)).toList();
        byte[] news = ServerSettingsPack.FILES.news(!guests.isEmpty());
        if (news != null) for (ServerPlayer p : guests) PacketDistributor.sendToPlayer(p, new ServerSettingsPayload(news));
    }
}
