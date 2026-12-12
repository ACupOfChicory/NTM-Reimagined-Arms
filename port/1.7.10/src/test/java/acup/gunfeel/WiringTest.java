package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import acup.gunfeel.host.Ports;
import acup.gunfeel.host.PortsContract;

/**
 * The port's root against core ({@link PortsContract}): each port core asks for is either given by {@link Wiring} or
 * named in the pending-ports-*.txt of the part that owes it, never both. A port not yet given runs on core's fallback.
 */
class WiringTest extends PortsContract {
    @Override
    protected Ports ports() {
        return new Wiring(false);
    }

    /** The ports of the pending lists, a full class name a line (# comments). */
    private static List<String> pending() throws IOException {
        List<String> out = new ArrayList<>();
        for (String part : MixinLists.PARTS) {
            for (String line : Files.readAllLines(Path.of("port/1.7.10/pending-ports-" + part + ".txt"))) {
                String name = line.replaceFirst("#.*", "").trim();
                if (!name.isEmpty()) out.add(name);
            }
        }
        return out;
    }

    @Test
    @Override
    protected void everyPortCoreAsksForIsGiven() throws IOException, ClassNotFoundException {
        Ports root = ports();
        TreeSet<String> missing = new TreeSet<>();
        for (Class<?> type : portsCoreAsksFor()) if (!type.isInstance(root.port(type))) missing.add(type.getName());
        List<String> listed = pending();
        assertEquals(listed.size(), new TreeSet<>(listed).size(), "a port is in two pending lists");
        assertEquals(String.join("\n", missing), String.join("\n", new TreeSet<>(listed)),
                "ports without an implementation (left) against pending-ports-*.txt (right)");
    }
}
