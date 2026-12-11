package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.phys.Vec3;

/** HitReportPayload on core's HitReport writes the very bytes it wrote on its own Vec3 records (fd26003), and reads them back */
class HitReportPayloadBytesTest {
    record OldClaim(int entity, float age, Vec3 point, byte zone) {
    }

    record OldEntry(int bullet, float tested, List<OldClaim> claims) {
    }

    /** HitReportPayload.write as it was */
    static void oldWrite(List<OldEntry> entries, RegistryFriendlyByteBuf b) {
        int n = Math.min(entries.size(), 64);
        b.writeVarInt(n);
        for (int i = 0; i < n; i++) {
            OldEntry e = entries.get(i);
            b.writeVarInt(e.bullet());
            b.writeFloat(e.tested());
            int c = Math.min(e.claims().size(), 16);
            b.writeVarInt(c);
            for (int j = 0; j < c; j++) {
                OldClaim h = e.claims().get(j);
                b.writeVarInt(h.entity());
                b.writeFloat(h.age());
                b.writeDouble(h.point().x);
                b.writeDouble(h.point().y);
                b.writeDouble(h.point().z);
                b.writeByte(h.zone());
            }
        }
    }

    @Test
    void theSameBytes() {
        Random r = new Random(7);
        for (int round = 0; round < 200; round++) {
            List<OldEntry> old = new ArrayList<>();
            List<HitReport.Entry> now = new ArrayList<>();
            int n = round % 50 == 0 ? 70 : r.nextInt(5);
            for (int i = 0; i < n; i++) {
                int bullet = r.nextInt(round % 3 == 0 ? 1 << 30 : 300);
                float tested = switch (r.nextInt(5)) {
                    case 0 -> Float.NaN;
                    case 1 -> Float.POSITIVE_INFINITY;
                    default -> r.nextFloat() * 100;
                };
                List<OldClaim> oc = new ArrayList<>();
                List<HitReport.Claim> nc = new ArrayList<>();
                int m = round % 40 == 1 ? 20 : r.nextInt(4);
                for (int j = 0; j < m; j++) {
                    int entity = r.nextInt(1 << 20);
                    float age = r.nextFloat() * 60;
                    double x = r.nextGaussian() * 3e4, y = r.nextInt(9) == 0 ? -0.0 : r.nextGaussian() * 100, z = r.nextInt(9) == 0 ? Double.NaN : r.nextGaussian() * 3e4;
                    byte zone = (byte) r.nextInt(3);
                    oc.add(new OldClaim(entity, age, new Vec3(x, y, z), zone));
                    nc.add(new HitReport.Claim(entity, age, new Vec3d(x, y, z), zone));
                }
                old.add(new OldEntry(bullet, tested, oc));
                now.add(new HitReport.Entry(bullet, tested, nc));
            }
            var a = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
            var b = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
            try {
                oldWrite(old, a);
                HitReportPayload.CODEC.encode(b, new HitReportPayload(now));
                byte[] ab = ByteBufUtil.getBytes(a), bb = ByteBufUtil.getBytes(b);
                assertArrayEquals(ab, bb, "round " + round);
                var back = HitReportPayload.CODEC.decode(b);
                assertEquals(0, b.readableBytes());
                assertEquals(Math.min(n, 64), back.entries().size());
                for (int i = 0; i < back.entries().size(); i++) {
                    var e = back.entries().get(i);
                    var o = old.get(i);
                    assertEquals(o.bullet(), e.bullet());
                    assertEquals(Float.floatToRawIntBits(o.tested()), Float.floatToRawIntBits(e.tested()));
                    assertEquals(Math.min(o.claims().size(), 16), e.claims().size());
                    for (int j = 0; j < e.claims().size(); j++) {
                        var oc = o.claims().get(j);
                        var c = e.claims().get(j);
                        assertEquals(oc.entity(), c.entity());
                        assertEquals(Float.floatToRawIntBits(oc.age()), Float.floatToRawIntBits(c.age()));
                        assertEquals(Double.doubleToRawLongBits(oc.point().x), Double.doubleToRawLongBits(c.point().x()));
                        assertEquals(Double.doubleToRawLongBits(oc.point().y), Double.doubleToRawLongBits(c.point().y()));
                        assertEquals(Double.doubleToRawLongBits(oc.point().z), Double.doubleToRawLongBits(c.point().z()));
                        assertEquals(oc.zone(), c.zone());
                    }
                }
            } finally {
                a.release();
                b.release();
            }
        }
    }
}
