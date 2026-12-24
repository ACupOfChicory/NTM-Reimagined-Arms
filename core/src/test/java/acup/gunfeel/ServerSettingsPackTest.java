package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.IOException;
import java.util.Map;

import org.junit.jupiter.api.Test;

// What the players are sent of the server's settings, and when: a part that does not read holds up none of the others.
class ServerSettingsPackTest {
    private static final class Files implements ServerSettingsPack.Source {
        int stamp = 1, shapesRead;
        String bullets = "break a instant", guns = "gun";
        Map<String, String> server = Map.of("bulletSpeed", "1.6");

        @Override
        public String stamp() {
            return Integer.toString(stamp);
        }

        @Override
        public String bullets() throws IOException {
            if (bullets == null) throw new IOException("locked");
            return bullets;
        }

        @Override
        public Map<String, String> server() {
            if (server == null) throw new IllegalStateException("broken");
            return server;
        }

        @Override
        public Map<String, String> shapes() {
            shapesRead++;
            return Map.of("block", "cells");
        }

        @Override
        public String guns() {
            return guns;
        }
    }

    private final Files files = new Files();
    private final ServerSettingsPack pack = new ServerSettingsPack(files);

    private static ServerSettings.Snapshot read(byte[] data) throws IOException {
        assertNotNull(data, "nothing is sent");
        return ServerSettings.decode(data);
    }

    @Test
    void aPartThatDoesNotReadLeavesTheOthersToGo() throws IOException {
        files.bullets = null;
        assertEquals(new ServerSettings.Snapshot("", files.server, Map.of("block", "cells"), "gun"), read(pack.current()));
        files.server = null;
        files.bullets = "break b instant";
        files.stamp++;
        // the part that broke is as it was last
        assertEquals(new ServerSettings.Snapshot("break b instant", Map.of("bulletSpeed", "1.6"), Map.of("block", "cells"), "gun"), read(pack.current()));
    }

    // an editor had the file open: it is tried again though its date stays, and everyone hears once it reads, not before
    @Test
    void aPartIsTriedAgainUntilItReads() throws IOException {
        files.bullets = null;
        assertNotNull(pack.news());
        for (int i = 0; i < 5; i++) assertNull(pack.news(), "the same settings again");
        assertEquals(1, files.shapesRead, "only what did not read is read again");
        files.bullets = "break a instant";
        assertEquals("break a instant", read(pack.news()).bullets());
        assertNull(pack.news());
    }

    @Test
    void everyoneHearsOfAChangeOnceThoughSomeoneJoinedMeanwhile() throws IOException {
        byte[] first = pack.news();
        assertSame(first, pack.current());
        assertNull(pack.news());
        files.guns = "other";
        files.stamp++;
        byte[] joined = pack.current();
        assertEquals("other", read(joined).guns());
        assertSame(joined, pack.news());
        assertNull(pack.news());
    }
}
