package acup.gunfeel.water;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.Net;
import acup.gunfeel.Vec3d;
import acup.gunfeel.host.Hook;
import acup.gunfeel.host.HookPoint;
import net.minecraft.client.Minecraft;
import net.minecraft.network.PacketBuffer;
import net.minecraft.world.World;

// The server to the players near: an NTM explosion at water (WaterBlast.announce), for WaterEvents.blast
public record WaterBlastPayload(Vec3d at, float size, boolean incendiary, boolean inWater, @Nullable Vec3d surface, LiquidEvents.Liquid liquid) {
    public static final Net.Kind<WaterBlastPayload> KIND = Net.toClient("water_blast", WaterBlastPayload::write, WaterBlastPayload::read,
            p -> Client.handle(p));

    private static void write(WaterBlastPayload p, PacketBuffer b) {
        b.writeDouble(p.at.x());
        b.writeDouble(p.at.y());
        b.writeDouble(p.at.z());
        b.writeFloat(p.size);
        b.writeBoolean(p.incendiary);
        b.writeBoolean(p.inWater);
        b.writeBoolean(p.surface != null);
        if (p.surface != null) b.writeDouble(p.surface.y());
        b.writeByte(p.liquid.ordinal());
    }

    private static WaterBlastPayload read(PacketBuffer b) {
        Vec3d at = new Vec3d(b.readDouble(), b.readDouble(), b.readDouble());
        float size = b.readFloat();
        boolean incendiary = b.readBoolean(), inWater = b.readBoolean();
        Vec3d surface = b.readBoolean() ? new Vec3d(at.x(), b.readDouble(), at.z()) : null;
        return new WaterBlastPayload(at, size, incendiary, inWater, surface, LiquidEvents.Liquid.values()[b.readUnsignedByte()]);
    }

    @Hook(HookPoint.WATER_PACKETS)
    public void handle(World level) {
        WaterEvents.blast(level, new WaterEvents.Blast(at, size, incendiary, inWater, surface, liquid));
    }

    // the client's classes, loaded with the first such packet
    private static final class Client {
        static void handle(WaterBlastPayload p) {
            World level = Minecraft.getMinecraft().theWorld;
            if (level != null) p.handle(level);
        }
    }
}
