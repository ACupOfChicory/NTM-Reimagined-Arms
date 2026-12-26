package acup.gunfeel.settings;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

// client -> server: an operator's screen changed one of the server's settings. The server asks again who it is and
// whether the value is one of the setting's (SettingsServer.change)
public record SettingChangePayload(String id, String value) implements CustomPacketPayload {
    public static final Type<SettingChangePayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("ntmgunfeel", "setting"));
    public static final StreamCodec<ByteBuf, SettingChangePayload> CODEC = StreamCodec.composite(ByteBufCodecs.stringUtf8(64), SettingChangePayload::id,
            ByteBufCodecs.stringUtf8(64), SettingChangePayload::value, SettingChangePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ServerPlayer p, SettingChangePayload c) {
        SettingsServer.change(p, c);
    }
}
