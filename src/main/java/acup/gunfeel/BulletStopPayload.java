package acup.gunfeel;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/**
 * Подтверждённая сервером остановка в сущности; возраст в игровых тиках. С {@code on} это не остановка: пуля живёт после
 * блока, на котором её трассер кончился (сломала его и летит дальше), и трассер продолжается оттуда.
 */
public record BulletStopPayload(int shot, double age, Vec3 point, @Nullable On on) implements CustomPacketPayload {
    /** v: блоков за тик; through: место сломанного блока, null — пуля от него отскочила */
    public record On(Vec3 v, float damage, int ricochets, @Nullable BlockPos through) {
    }

    public static final Type<BulletStopPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("ntmgunfeel", "bullet_stop"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BulletStopPayload> CODEC = CustomPacketPayload.codec(BulletStopPayload::write, BulletStopPayload::read);

    public BulletStopPayload(int shot, double age, Vec3 point) {
        this(shot, age, point, null);
    }

    private void write(RegistryFriendlyByteBuf b) {
        b.writeVarInt(shot);
        b.writeDouble(age);
        vec(b, point);
        b.writeBoolean(on != null);
        if (on == null) return;
        vec(b, on.v);
        b.writeFloat(on.damage);
        b.writeVarInt(on.ricochets);
        b.writeBoolean(on.through != null);
        if (on.through != null) b.writeBlockPos(on.through);
    }

    private static BulletStopPayload read(RegistryFriendlyByteBuf b) {
        int shot = b.readVarInt();
        double age = b.readDouble();
        Vec3 point = vec(b);
        if (!b.readBoolean()) return new BulletStopPayload(shot, age, point);
        return new BulletStopPayload(shot, age, point, new On(vec(b), b.readFloat(), b.readVarInt(), b.readBoolean() ? b.readBlockPos() : null));
    }

    private static void vec(RegistryFriendlyByteBuf b, Vec3 v) {
        b.writeDouble(v.x);
        b.writeDouble(v.y);
        b.writeDouble(v.z);
    }

    private static Vec3 vec(RegistryFriendlyByteBuf b) {
        return new Vec3(b.readDouble(), b.readDouble(), b.readDouble());
    }

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
