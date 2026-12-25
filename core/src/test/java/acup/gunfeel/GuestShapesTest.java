package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A server and its guest, each a game of its own (a loader of its own: the tables are statics), the guest going by what
 * the server sent: a bullet meets the same cells under every key of either. The machines of the jar's pack are not sent.
 */
class GuestShapesTest {
    private static final String DOOR = "hbm:door[facing=north,open=false]", OPENED = "hbm:door[facing=north,open=true]", LIFT = "hbm:lift[facing=north]";

    @TempDir
    Path host, guest;

    private static String line(String key, long[] cells) {
        return key.replace(":", "\\:").replace("=", "\\=") + " = " + ShapeCells.pack(cells) + "\n";
    }

    @Test
    void theGuestMeetsWhatTheServerDoes() throws Exception {
        // the pack: a door and a lift, each with a block nothing is drawn in; no opened door
        Map<String, long[]> machines = new TreeMap<>();
        machines.put(DOOR + "@0,0,0", ShapeTableTest.cells(1));
        machines.put(DOOR + "@1,0,0", ShapeTableTest.cells(2));
        machines.put(LIFT + "@0,0,0", ShapeTableTest.cells(3));
        byte[] pack = ShapePack.write(machines, "", ShapePack.XZ);
        // the server's file: the packed door as an older mod took it, a block of it the pack has not, the opened door, a beam
        Files.writeString(host.resolve(ShapeTable.FILE), line(DOOR + "@0,0,0", ShapeTableTest.cells(11)) + line(DOOR + "@5,0,0", ShapeTableTest.cells(12))
                + line(OPENED + "@0,0,0", ShapeTableTest.cells(13)) + line("mod:beam", ShapeTableTest.cells(14)));
        // the guest's own file counts for nothing there
        Files.writeString(guest.resolve(ShapeTable.FILE), line(DOOR + "@0,0,0", ShapeTableTest.cells(21)) + line(OPENED + "@0,0,0", ShapeTableTest.cells(22))
                + line("mod:mine", ShapeTableTest.cells(23)));
        Map<String, String> server = new TreeMap<>(), joined = new TreeMap<>();
        byte[] sent = run(host, pack, null, server);
        run(guest, pack, sent, joined);

        assertEquals(new TreeSet<>(List.of(OPENED + "@0,0,0", "mod:beam")), new TreeSet<>(ServerSettings.decode(sent).shapes().keySet()), "sent");
        assertEquals(ShapeCells.pack(ShapeTableTest.cells(1)), server.get(DOOR + "@0,0,0"), "the pack's, not the file's");
        assertEquals(ShapeCells.pack(ShapeTableTest.cells(13)), joined.get(OPENED + "@0,0,0"));
        assertFalse(joined.containsKey("mod:mine"));
        assertTrue(server.size() > 100, "the jar's too: " + server.size());
        assertEquals(server, joined);
    }

    // a pack made with another NTM is nobody's: its machines are sent like any other shape
    @Test
    void aPackOfAnotherNtmIsNotCountedOn() throws Exception {
        byte[] pack = ShapePack.write(Map.of(DOOR + "@0,0,0", ShapeTableTest.cells(1)), "0.9", ShapePack.XZ);
        Files.writeString(host.resolve(ShapeTable.FILE), line(DOOR + "@0,0,0", ShapeTableTest.cells(11)));
        Map<String, String> server = new TreeMap<>(), joined = new TreeMap<>();
        byte[] sent = run(host, pack, null, server);
        run(guest, pack, sent, joined);
        assertEquals(ShapeCells.pack(ShapeTableTest.cells(11)), joined.get(DOOR + "@0,0,0"));
        assertNotEquals(0, server.size());
        assertEquals(server, joined);
    }

    private static byte[] run(Path config, byte[] pack, byte[] received, Map<String, String> table) throws Exception {
        List<URL> path = new ArrayList<>();
        for (String p : System.getProperty("java.class.path").split(File.pathSeparator)) path.add(new File(p).toURI().toURL());
        try (var loader = new URLClassLoader(path.toArray(URL[]::new), ClassLoader.getPlatformClassLoader())) {
            var m = Class.forName(Game.class.getName(), true, loader).getDeclaredMethod("run", Path.class, byte[].class, byte[].class, Map.class);
            m.setAccessible(true);
            return (byte[]) m.invoke(null, config, pack, received, table);
        }
    }

    /** Runs in a loader of its own: a game with its own tables. */
    static final class Game {
        /** the table bullets go by in {@code table}, every key either side could ask; given back: what this game sends */
        static byte[] run(Path config, byte[] pack, byte[] received, Map<String, String> table) throws Exception {
            ShapePack.use(pack);
            ShapeTable.load0(config);
            byte[] sent = ServerSettings.encodeFitting(new ServerSettings.Snapshot("", Map.of(), ShapeTable.extra(), ""));
            if (received != null) ShapeTable.useRemote(ServerSettings.decode(received).shapes());
            var keys = new TreeSet<>(ShapeTable.all().keySet());
            keys.addAll(ShapeTable.shapes().keySet());
            keys.addAll(ShapePack.read(pack).keySet());
            for (String k : keys) {
                long[] cells = ShapeTable.byKey(k);
                for (long end = System.nanoTime() + 10_000_000_000L; ShapePack.pending(k) && System.nanoTime() < end; cells = ShapeTable.byKey(k)) Thread.sleep(1);
                if (cells == null) cells = ShapeTable.byKey(k);
                if (cells != null) table.put(k, ShapeCells.pack(cells));
            }
            return sent;
        }
    }
}
