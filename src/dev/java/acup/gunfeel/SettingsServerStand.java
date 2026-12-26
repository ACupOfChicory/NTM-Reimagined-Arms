package acup.gunfeel;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.TreeMap;

import com.hbm.entity.projectile.BulletBaseMK4Entity;
import com.hbm.items.weapon.sedna.factory.XFactory762mm;

import acup.gunfeel.gas.GasKind;
import acup.gunfeel.settings.GameSettings;
import acup.gunfeel.settings.Setting;
import acup.gunfeel.settings.SettingsTable;
import acup.gunfeel.smoke.SmokeClouds;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * runCheckSettingsServer -PsettingsJoin=[dir]: a dedicated server going by its settings' file alone, for the client of
 * SettingsJoinStand (a game of its own). The client asks through [dir]/ask, "[number] [word]"; the word is done here
 * and the server's own view goes to [dir]/answer: op, deop (the player), slip (a line that does not fit put into the
 * server's file), state, stop. What the settings do is tried, not only read: a bullet flown, a gas cloud let out.
 */
final class SettingsServerStand {
    private static final String DIR = System.getProperty("ntmgunfeel.settingsServer", "");

    private static String done = "";
    private static int ticks;
    private static BulletBaseMK4Entity bullet;
    private static double bulletFrom, step;
    private static int flown;

    private SettingsServerStand() {
    }

    static void registerIfAsked() {
        if (!DIR.isBlank()) NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> tick(e.getServer()));
    }

    private static void tick(MinecraftServer server) {
        try {
            if (bullet != null) {
                fly(server);
                return;
            }
            if (++ticks % 5 != 0) return;
            Path ask = Path.of(DIR, "ask");
            if (!Files.exists(ask)) return;
            String now = Files.readString(ask).trim();
            if (now.isEmpty() || now.equals(done)) return;
            done = now;
            String[] w = now.split(" ", 3);
            ServerPlayer player = server.getPlayerList().getPlayers().isEmpty() ? null : server.getPlayerList().getPlayers().getFirst();
            switch (w[1]) {
                case "op" -> server.getPlayerList().op(player.nameAndId());
                case "deop" -> server.getPlayerList().deop(player.nameAndId());
                case "slip" -> {
                    Path f = file();
                    Files.writeString(f, Files.readString(f) + w[2] + "\n");
                }
                case "stop" -> server.halt(false);
                default -> { }
            }
            if (player == null) {
                answer(server, null);
                return;
            }
            // its way along the loaded chunks, high above the ground
            ServerLevel level = (ServerLevel) player.level();
            bullet = new BulletBaseMK4Entity(level, player, XFactory762mm.r762_fmj, 1F, 0F, player.getX(), 200, player.getZ() - 60, 0, 0, 1);
            level.addFreshEntity(bullet);
            flown = 0;
        } catch (IOException | RuntimeException e) {
            DebugLog.LOGGER.error("[settings-server]", e);
        }
    }

    // its second whole tick: the first is a share of one (the rest of the shot's own tick)
    private static void fly(MinecraftServer server) throws IOException {
        if (++flown == 2) bulletFrom = bullet.getZ();
        if (flown < 3) return;
        step = bullet.getZ() - bulletFrom;
        bullet.discard();
        bullet = null;
        answer(server, server.getPlayerList().getPlayers().isEmpty() ? null : server.getPlayerList().getPlayers().getFirst());
    }

    private static Path file() {
        return GameSettings.config().resolve("ntmgunfeel/server.properties");
    }

    private static void answer(MinecraftServer server, ServerPlayer player) throws IOException {
        Map<String, String> out = new TreeMap<>();
        for (Setting s : SettingsTable.shown(SettingsTable.SERVER)) out.put(s.id, GameSettings.SERVER.get(s));
        out.put("does.bulletStep", Double.toString(step));
        out.put("does.prone", Boolean.toString(Prone.enabled()));
        out.put("does.players", Integer.toString(server.getPlayerList().getPlayerCount()));
        out.put("does.oldFiles", Boolean.toString(GameSettings.oldFiles()));
        if (player != null) {
            out.put("does.gasCloud", Boolean.toString(SmokeClouds.spawn((ServerLevel) player.level(), player.position().add(48, 12, 0), new Vec3(0, -1, 0), GasKind.PHOSGENE.smoke(), 1F) >= 0));
            out.put("does.op", Boolean.toString(server.getPlayerList().isOp(player.nameAndId())));
        }
        out.put("file", Integer.toHexString(Files.readString(file()).hashCode()));
        StringBuilder b = new StringBuilder(done.split(" ")[0]).append('\n');
        out.forEach((k, v) -> b.append(k).append('=').append(v).append('\n'));
        Path temp = Path.of(DIR, "answer.part");
        Files.write(temp, b.toString().getBytes(StandardCharsets.UTF_8));
        Files.move(temp, Path.of(DIR, "answer"), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        DebugLog.LOGGER.info("[settings-server] {} -> {}", done, out);
    }
}
