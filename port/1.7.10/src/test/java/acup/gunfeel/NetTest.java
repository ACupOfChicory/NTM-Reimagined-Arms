package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.util.Map;

import org.junit.jupiter.api.Test;

import acup.gunfeel.compat.HelloPayload;
import io.netty.buffer.Unpooled;
import net.minecraft.network.PacketBuffer;

/** The packets read as they were written, each under a place of its own. */
class NetTest {
    static {
        Net.register(TestLogPayload.KIND, ServerSettingsPayload.KIND, HelloPayload.KIND);
    }

    private static <P> P through(Net.Kind<P> kind, int place, P payload) throws IOException {
        PacketBuffer in = new PacketBuffer(Unpooled.wrappedBuffer(kind.bytes(payload)));
        assertEquals(place, in.readUnsignedByte());
        return kind.read(in);
    }

    @Test
    void thePlacesAreTheSortedNames() throws IOException {
        HelloPayload hello = new HelloPayload("2950+mc1.7.10-forge", "1.0.27 X5894 Ж");
        assertEquals(hello, through(HelloPayload.KIND, 0, hello));
        assertEquals(new TestLogPayload(true), through(TestLogPayload.KIND, 2, new TestLogPayload(true)));
    }

    @Test
    void theSettingsComeWhole() throws IOException {
        var s = new ServerSettings.Snapshot("break glass", Map.of("bulletSpeed", "1.6"), Map.of("hbm:crate", "0 0 0 1 1 1"), "gun\tm2");
        byte[] data = ServerSettings.encodeFitting(s);
        byte[] got = through(ServerSettingsPayload.KIND, 1, new ServerSettingsPayload(data)).data();
        assertArrayEquals(data, got);
        assertEquals(s, ServerSettings.decode(got));
    }

    @Test
    void whatIsLeftOverIsAnError() {
        PacketBuffer in = new PacketBuffer(Unpooled.wrappedBuffer(new byte[] {1, 2}));
        assertThrows(IOException.class, () -> TestLogPayload.KIND.read(in));
    }

    @Test
    void noKindAfterTheFirstPacket() {
        HelloPayload.KIND.bytes(new HelloPayload("", ""));
        assertThrows(IllegalStateException.class, () -> Net.register(HelloPayload.KIND));
    }
}
