package acup.ntmarms;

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

    @Test
    void theBalancesChangedLinesGoToo() throws IOException {
        ServerSettings.Snapshot s = new ServerSettings.Snapshot("", Map.of(), Map.of(), "", "shot\tg3\n");
        assertEquals(s, read(ServerSettings.encode(s)));
        try {
            ServerSettings.useRemote(new ServerSettings.Snapshot("", Map.of(), Map.of(), "", "rule\tCAP\t20\n"));
            assertEquals(20, HurtNumbers.get().cap().from());
        } finally {
            ServerSettings.useRemote(null);
        }
        assertEquals(17, HurtNumbers.get().cap().from());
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

    // single player and a LAN host with no guests: the files are not even read
    @Test
    void nothingIsMadeReadyForTheGameThatIsTheServer() throws IOException {
        for (int i = 0; i < 3; i++) {
            assertNull(pack.join(true));
            assertNull(pack.news(false));
            files.stamp++;
        }
        assertEquals(0, files.shapesRead);
        // a guest comes: all of it, as it is now
        assertEquals(Map.of("block", "cells"), read(pack.join(false)).shapes());
        assertEquals("gun", read(pack.news(true)).guns());
        assertEquals(1, files.shapesRead);
    }

    @Test
    void theOwnerIsToldWhatDiffersAndWhatToDo() {
        var blocks = ServerSettings.blocks(java.util.Set.of("hbm:cargo_door[facing=north,open=true,skin=0]@1,0,0", "hbm:cargo_door[facing=north,open=true,skin=0]@2,0,0",
                "hbm:lift@0,0,0", "hbm:steel_beam"));
        assertEquals(java.util.Set.of("hbm:cargo_door", "hbm:lift", "hbm:steel_beam"), blocks);
        String other = ServerSettings.tooMany(blocks, 2_000_000, "1.0.3", "1.1.0");
        for (String part : new String[] {"hbm:cargo_door, hbm:lift, hbm:steel_beam.", "2000000", "the machines of NTM 1.0.3", "made for NTM 1.1.0"})
            org.junit.jupiter.api.Assertions.assertTrue(other.contains(part), part + " in: " + other);
        String same = ServerSettings.tooMany(blocks, 2_000_000, "1.1.0", "1.1.0");
        org.junit.jupiter.api.Assertions.assertTrue(same.contains("delete config/" + ShapeTable.FILE), same);
    }
}
