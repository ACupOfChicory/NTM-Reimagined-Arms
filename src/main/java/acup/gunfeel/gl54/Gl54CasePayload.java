package acup.gunfeel.gl54;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

// server -> the players near: this shooter's GL-54 throws its spent case out now. The way it flies (blocks a tick), how it lies
// (the shooter's look) and how it turns (degrees a tick) are the server's, alike for all; the place is each client's own: where
// the gun is drawn there (Gl54CaseClient).
public record Gl54CasePayload(int shooter, Vec3 go, float yaw, float pitch, float turnPitch, float turnYaw, String casing) implements CustomPacketPayload {
    public static final Type<Gl54CasePayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("ntmgunfeel", "gl54_case"));
    public static final StreamCodec<ByteBuf, Gl54CasePayload> CODEC = StreamCodec.of((b, p) -> p.write(b), Gl54CasePayload::read);

    private void write(ByteBuf b) {
        ByteBufCodecs.VAR_INT.encode(b, shooter);
        b.writeFloat((float) go.x).writeFloat((float) go.y).writeFloat((float) go.z);
        b.writeFloat(yaw).writeFloat(pitch).writeFloat(turnPitch).writeFloat(turnYaw);
        ByteBufCodecs.STRING_UTF8.encode(b, casing);
    }

    private static Gl54CasePayload read(ByteBuf b) {
        return new Gl54CasePayload(ByteBufCodecs.VAR_INT.decode(b), new Vec3(b.readFloat(), b.readFloat(), b.readFloat()),
                b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), ByteBufCodecs.STRING_UTF8.decode(b));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
