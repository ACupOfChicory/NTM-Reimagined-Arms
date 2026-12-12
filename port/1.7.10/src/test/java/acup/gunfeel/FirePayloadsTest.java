package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.lang.reflect.Field;
import java.util.Arrays;

import org.junit.jupiter.api.Test;

import acup.gunfeel.fire.FireLumpsPayload;
import acup.gunfeel.fire.StickyFuelPayload;
import io.netty.buffer.Unpooled;
import net.minecraft.network.PacketBuffer;

/** The fire's packets read as they were written (their writers alone: the kinds' places are NetTest's). */
class FirePayloadsTest {
    @SuppressWarnings("unchecked")
    private static <P> P through(Net.Kind<P> kind, P payload) throws Exception {
        Field writer = Net.Kind.class.getDeclaredField("writer");
        writer.setAccessible(true);
        PacketBuffer b = new PacketBuffer(Unpooled.buffer());
        ((Net.Writer<P>) writer.get(kind)).write(payload, b);
        return kind.read(b);
    }

    @Test
    void theLumpsOnABody() throws Exception {
        byte[] lumps = new byte[2 * StickyFuelPayload.BYTES];
        for (int i = 0; i < lumps.length; i++) lumps[i] = (byte) (i * 37 - 90);
        StickyFuelPayload got = through(StickyFuelPayload.KIND, new StickyFuelPayload(70000, lumps, Arrays.asList("head", "left_arm")));
        assertEquals(70000, got.entity());
        assertArrayEquals(lumps, got.lumps());
        assertEquals(Arrays.asList("head", "left_arm"), got.parts());
        StickyFuelPayload none = through(StickyFuelPayload.KIND, new StickyFuelPayload(3, new byte[0], Arrays.asList()));
        assertEquals(0, none.lumps().length);
        assertThrows(IllegalArgumentException.class, () -> through(StickyFuelPayload.KIND,
                new StickyFuelPayload(3, new byte[StickyFuelPayload.BYTES * StickyFuelPayload.MOST + 1], Arrays.asList())));
    }

    private static void same(FireLumpsPayload.Event a, FireLumpsPayload.Event b, boolean way) {
        assertEquals(a.type(), b.type());
        assertEquals(a.id(), b.id());
        assertEquals(a.kind(), b.kind());
        assertEquals(a.face(), b.face());
        assertArrayEquals(new double[] {a.x(), a.y(), a.z()}, new double[] {b.x(), b.y(), b.z()});
        assertArrayEquals(way ? new float[] {a.vx(), a.vy(), a.vz()} : new float[3], new float[] {b.vx(), b.vy(), b.vz()});
    }

    @Test
    void whatBecameOfTheLumps() throws Exception {
        FireLumpsPayload.Event born = new FireLumpsPayload.Event(FireLumpsPayload.BORN, 1, (byte) 1, 1.5, 64.25, -3, 0.1F, -0.2F, 0.3F, (byte) -1),
                landed = new FireLumpsPayload.Event(FireLumpsPayload.LANDED, 300, (byte) 0, 2, 63, -4, 9F, 9F, 9F, (byte) 1),
                gone = new FireLumpsPayload.Event(FireLumpsPayload.GONE, 1 << 20, (byte) 0, 0, 0, 0, 0F, 0F, 0F, (byte) -1),
                sliding = new FireLumpsPayload.Event(FireLumpsPayload.SLIDING, 2, (byte) 0, 5, 70, 5, 0F, -0.05F, 0F, (byte) 4);
        FireLumpsPayload got = through(FireLumpsPayload.KIND, new FireLumpsPayload(Arrays.asList(born, landed, gone, sliding)));
        assertEquals(4, got.events().size());
        same(born, got.events().get(0), true);
        // (lying: its way is not sent)
        same(landed, got.events().get(1), false);
        same(gone, got.events().get(2), true);
        same(sliding, got.events().get(3), true);
    }
}
