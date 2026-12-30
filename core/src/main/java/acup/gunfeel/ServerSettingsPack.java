package acup.gunfeel;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.settings.GameSettings;

/**
 * The server's settings (ServerSettings) as its players get them, packed: for the one who joins, and for everyone when a
 * file or a shape changes. Packed again only then. Each part is read by itself: one that does not read stays as it was
 * last (at first empty, by which the client goes by the mod's own, as the server then does) and holds up none of the
 * others; it is read again at every look until it does. Sending is the version's.
 */
public final class ServerSettingsPack {
    /** Where the parts come from: the game's files (FILES), a test's own. */
    interface Source {
        /** changes when a part does; cheap: a few file dates */
        String stamp();

        String bullets() throws IOException;

        Map<String, String> server() throws IOException;

        Map<String, String> shapes() throws IOException;

        String guns() throws IOException;

        /** the lines of the one balance the server's packs change (HurtNumbers.tuned) */
        default String balance() {
            return "";
        }
    }

    /** This game's: the config folder's files, and the shapes it knows beyond the jar's. */
    public static final ServerSettingsPack FILES = new ServerSettingsPack(new Source() {
        @Override
        public String stamp() {
            Path dir = GameDirs.get().config();
            return modified(dir.resolve(BulletRuleText.FILE)) + "|" + modified(dir.resolve(ReaimTimes.FILE)) + "|" + settings() + "|" + modified(dir.resolve(BalanceGunsBase.FILE)) + "|"
                    + ShapeTable.localVersion() + "|" + ShapeTable.models() + "|" + ShapeTable.clad() + "|" + ShapePack.ready() + "|" + HurtNumbers.tuned().hashCode();
        }

        @Override
        public String bullets() throws IOException {
            return BulletRuleText.text(GameDirs.get().config().resolve(BulletRuleText.FILE));
        }

        @Override
        public Map<String, String> server() {
            Map<String, String> values = ReaimTimes.values();
            if (ShapeTable.models()) values.put(ShapeTable.MODELS_KEY, "true");
            if (ShapeTable.clad()) values.put(ShapeTable.CLAD_KEY, "true");
            return values;
        }

        @Override
        public Map<String, String> shapes() {
            return ShapeTable.extra();
        }

        @Override
        public String guns() throws IOException {
            return BalanceGunsBase.text();
        }

        @Override
        public String balance() {
            return HurtNumbers.tuned();
        }
    });

    private final Source source;
    private ServerSettings.Snapshot last = new ServerSettings.Snapshot("", Map.of(), Map.of(), "");
    // as last packed, and as last given out for everyone: a join packs them too, for the one who joins only
    private byte @Nullable [] packed, told;
    private String packedStamp = "", toldStamp = "";
    // the parts that did not read the last time, and with what: said once
    private final Map<String, String> failures = new HashMap<>();

    ServerSettingsPack(Source source) {
        this.source = source;
    }

    /**
     * What a player who joins is sent, or null. {@code sameGame}: the player's own game is the server (single player, a
     * LAN host) and has read the same files, so nothing is made ready for them.
     */
    public byte @Nullable [] join(boolean sameGame) {
        return sameGame ? null : current();
    }

    /** what the players of other games ({@code guests}: there are any) are to be sent now, or null when they have it all */
    public byte @Nullable [] news(boolean guests) {
        return guests ? news() : null;
    }

    /** the settings as they are now, for a player who joins; null when nothing could ever be packed */
    public synchronized byte @Nullable [] current() {
        String now = source.stamp();
        boolean same = packed != null && now.equals(packedStamp);
        if (same && failures.isEmpty()) return packed;
        ServerSettings.Snapshot next = new ServerSettings.Snapshot(part(BulletRuleText.FILE, source::bullets, last.bullets(), same),
                part(ReaimTimes.FILE, source::server, last.server(), same), part("the bullet shapes", source::shapes, last.shapes(), same),
                part("the balance's gun table", source::guns, last.guns(), same), part("the balance's changed lines", source::balance, last.balance(), same));
        packedStamp = now;
        // the same settings are the same packet: a part tried again and still not read is no news
        if (packed != null && next.equals(last)) return packed;
        try {
            packed = ServerSettings.encodeFitting(next);
            last = next;
        } catch (IOException e) {
            ModLog.LOGGER.warn("Could not pack the server settings for the players", e);
        }
        return packed;
    }

    /** what everyone is to be sent now, or null when they have it all */
    public synchronized byte @Nullable [] news() {
        String now = source.stamp();
        if (failures.isEmpty() && now.equals(toldStamp)) return null;
        byte[] p = current();
        // changed again meanwhile: the next look
        if (p == null || !now.equals(packedStamp)) return null;
        toldStamp = now;
        if (p == told) return null;
        told = p;
        return p;
    }

    private interface Part<T> {
        T read() throws IOException;
    }

    // same: nothing changed since the last time, only what did not read then is read
    private <T> T part(String name, Part<T> from, T was, boolean same) {
        if (same && !failures.containsKey(name)) return was;
        try {
            T now = from.read();
            failures.remove(name);
            return now;
        } catch (IOException | RuntimeException e) {
            if (!e.toString().equals(failures.put(name, e.toString())))
                ModLog.LOGGER.warn("Could not read {} for the players: they get the server's other settings, and this as it was last", name, e);
            return was;
        }
    }

    // changes with the settings' file (config/ntmgunfeel/server.properties)
    private static int settings() {
        GameSettings.SERVER.poll();
        return GameSettings.SERVER.version();
    }

    private static long modified(Path f) {
        try {
            return Files.exists(f) ? Files.getLastModifiedTime(f).toMillis() : 0L;
        } catch (IOException | RuntimeException e) {
            return -1L;
        }
    }
}
