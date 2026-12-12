package acup.gunfeel;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;

/**
 * server -> client: the server's settings (ServerSettings), packed (26.2: ServerSettingsPayload). Sent when a player
 * joins and to everyone when the server's files or shapes change (checked every two seconds: a few file dates, nothing
 * read until one changes).
 */
public record ServerSettingsPayload(byte[] data) {
    public static final Net.Kind<ServerSettingsPayload> KIND = Net.toClient("server_settings", (p, out) -> out.writeBytes(p.data), in -> {
        byte[] data = new byte[in.readableBytes()];
        in.readBytes(data);
        return new ServerSettingsPayload(data);
    }, p -> ServerSettingsClient.receive(p));

    /** the bullet shapes this game has beyond the jar's, and a number that changes with them; the bullets' part sets them */
    public interface Shapes {
        Map<String, String> extra();

        long version();
    }

    static Shapes shapes = new Shapes() {
        @Override
        public Map<String, String> extra() {
            return Map.of();
        }

        @Override
        public long version() {
            return 0;
        }
    };

    private static String sentStamp = "";
    private static @Nullable ServerSettingsPayload sent;
    private static int ticks;

    static void join(EntityPlayerMP player) {
        ServerSettingsPayload p = current();
        if (p != null) KIND.to(player, p);
    }

    static void tick(MinecraftServer server) {
        if (++ticks < 40) return;
        ticks = 0;
        if (server.getCurrentPlayerCount() == 0 || stamp().equals(sentStamp)) return;
        ServerSettingsPayload p = current();
        if (p != null) KIND.toAll(p);
    }

    // the payload for the files as they are now, packed again only when one changed
    static synchronized @Nullable ServerSettingsPayload current() {
        String now = stamp();
        if (sent != null && now.equals(sentStamp)) return sent;
        try {
            Path rules = GameDirs.get().config().resolve(BulletRuleText.FILE);
            String bullets = Files.exists(rules) ? Files.readString(rules) : "";
            sent = new ServerSettingsPayload(ServerSettings.encodeFitting(
                    new ServerSettings.Snapshot(bullets, ReaimTimes.values(), shapes.extra(), BalanceGunsBase.text())));
            sentStamp = now;
        } catch (IOException | RuntimeException e) {
            GunFeel.LOGGER.warn("Could not pack the server settings for the players", e);
        }
        return sent;
    }

    private static String stamp() {
        Path dir = GameDirs.get().config();
        return modified(dir.resolve(BulletRuleText.FILE)) + "|" + modified(dir.resolve(ReaimTimes.FILE)) + "|"
                + modified(dir.resolve(BalanceGunsBase.FILE)) + "|" + shapes.version();
    }

    private static long modified(Path f) {
        try {
            return Files.exists(f) ? Files.getLastModifiedTime(f).toMillis() : 0L;
        } catch (IOException e) {
            return -1L;
        }
    }
}
