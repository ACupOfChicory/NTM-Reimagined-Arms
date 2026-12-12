package acup.gunfeel.smoke;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import acup.gunfeel.Net;
import acup.gunfeel.gas.GasPayloads;
import acup.gunfeel.gas.GasState;
import io.netty.buffer.Unpooled;
import net.minecraft.network.PacketBuffer;

/** The smoke's and the gases' packets read as they were written, and a grid that comes over whole. */
class SmokePayloadsTest {
    // the kind's own writer and reader: without a place, which the registration of every part gives (NetTest)
    @SuppressWarnings("unchecked")
    private static <P> P through(Net.Kind<P> kind, P payload) throws Exception {
        PacketBuffer b = new PacketBuffer(Unpooled.buffer());
        var writer = Net.Kind.class.getDeclaredField("writer");
        var reader = Net.Kind.class.getDeclaredField("reader");
        writer.setAccessible(true);
        reader.setAccessible(true);
        ((Net.Writer<P>) writer.get(kind)).write(payload, b);
        P got = ((Net.Reader<P>) reader.get(kind)).read(b);
        assertFalse(b.isReadable());
        return got;
    }

    @Test
    void theEventsComeWhole() throws Exception {
        var spawn = new SmokePayloads.Spawn(7, -30_000_000, 255, 29_999_999, SmokeKind.byId(1).id(), -5L, 0.6F, -0.8F, 1.5F, 0.01F, -0.02F, 1L << 40);
        var s = through(SmokePayloads.Spawn.KIND, spawn);
        assertArrayEquals(new long[] {spawn.id(), spawn.x(), spawn.y(), spawn.z(), spawn.kind(), spawn.seed(), spawn.born()},
                new long[] {s.id(), s.x(), s.y(), s.z(), s.kind(), s.seed(), s.born()});
        assertArrayEquals(new float[] {spawn.dirX(), spawn.dirZ(), spawn.scale(), spawn.windX(), spawn.windZ()},
                new float[] {s.dirX(), s.dirZ(), s.scale(), s.windX(), s.windZ()});
        assertEquals(300, through(SmokePayloads.End.KIND, new SmokePayloads.End(300)).id());
        assertEquals(-9L, through(SmokePayloads.Check.KIND, new SmokePayloads.Check(1, 40, -9L)).hash());
        assertEquals(12, through(SmokePayloads.Resync.KIND, new SmokePayloads.Resync(12)).id());
        var stir = through(SmokePayloads.Stirred.KIND, new SmokePayloads.Stirred(3, new SmokeClouds.Stir(9, true, 1, 2, 3, 4, 5, 6, 0.5F, 1F)));
        assertTrue(stir.stir().blast());
        assertEquals(9, stir.stir().age());
        assertArrayEquals(new double[] {1, 2, 3, 4, 5, 6, 0.5, 1}, new double[] {stir.stir().x0(), stir.stir().y0(), stir.stir().z0(), stir.stir().x1(),
                stir.stir().y1(), stir.stir().z1(), stir.stir().a(), stir.stir().b()});
        var feed = through(SmokePayloads.Fed.KIND, new SmokePayloads.Fed(3, new SmokeClouds.Feed(90, -1, 64, 2, 1F, 0F, 0.5F))).feed();
        assertArrayEquals(new double[] {90, -1, 64, 2, 1, 0, 0.5}, new double[] {feed.age(), feed.x(), feed.y(), feed.z(), feed.dirX(), feed.dirZ(),
                feed.scale()});
    }

    @Test
    void aGridComesWhole() throws Exception {
        SmokeGrid g = new SmokeGrid(SmokeKind.byId(0), 42L, 1F, 0F, 1F, 0F, 0F);
        g.scan((x, y, z) -> y < SmokeGrid.OY);
        g.place();
        for (int i = 0; i < 40; i++) g.step();
        byte[] data = through(SmokePayloads.Grid.KIND, new SmokePayloads.Grid(5, SmokeNet.encode(g))).data();
        assertTrue(data.length < SmokePayloads.Grid.MAX);
        SmokeGrid copy = new SmokeGrid(SmokeKind.byId(0), 42L, 1F, 0F, 1F, 0F, 0F);
        SmokeNet.decode(copy, data);
        assertEquals(g.age(), copy.age());
        assertEquals(g.hash(), copy.hash());
    }

    @Test
    void aGridLongerThanItsPacketIsAnError() {
        PacketBuffer b = new PacketBuffer(Unpooled.buffer());
        b.writeVarIntToBuffer(1);
        b.writeVarIntToBuffer(SmokePayloads.Grid.MAX);
        assertThrows(IOException.class, () -> {
            var reader = Net.Kind.class.getDeclaredField("reader");
            reader.setAccessible(true);
            ((Net.Reader<?>) reader.get(SmokePayloads.Grid.KIND)).read(b);
        });
    }

    @Test
    void theGasesComeWhole() throws Exception {
        float[] dose = new float[GasState.N];
        for (int i = 0; i < dose.length; i++) dose[i] = i + 0.25F;
        var s = through(GasPayloads.State.KIND, new GasPayloads.State(dose, 0.4F, true));
        assertArrayEquals(dose, s.dose());
        assertEquals(0.4F, s.k());
        assertTrue(s.noSprint());
        var c = through(GasPayloads.Cough.KIND, new GasPayloads.Cough(25, true));
        assertEquals(25, c.ticks());
        assertTrue(c.blockAim());
    }
}
