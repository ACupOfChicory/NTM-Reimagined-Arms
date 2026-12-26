package acup.gunfeel.settings;

import java.io.IOException;
import java.util.List;

import acup.gunfeel.ModLog;
import acup.gunfeel.ServerSettingsPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.loading.FMLPaths;
//? if >=26 {
import net.minecraft.server.permissions.Permissions;
//?} else {
//?}

/**
 * The settings (GameSettings) in the game: started with it, a slip in the server's file told to its operators in the
 * chat, a value changed by an operator's screen (SettingChangePayload).
 */
public final class SettingsServer {
    // what the operators on the server have been told of its file
    private static List<SettingsProblem> told = List.of();
    private static int ticks;

    private SettingsServer() {
    }

    /** -Dntmgunfeel.playerSettings=true: a developer's game that goes by these files alone, as the players' do */
    public static void start(boolean dev, boolean client) {
        GameSettings.start(FMLPaths.CONFIGDIR.get(), dev && !Boolean.getBoolean("ntmgunfeel.playerSettings"), client);
    }

    /** an operator, or the player whose own game this is */
    public static boolean mayChange(ServerPlayer p) {
        //? if >=26 {
        return p.level().getServer().isSingleplayerOwner(p.nameAndId()) || p.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
        //?} else {
        /*return p.server.isSingleplayerOwner(p.getGameProfile()) || p.hasPermissions(2);
        *///?}
    }

    public static Component line(SettingsProblem p) {
        return Component.translatable(p.langKey(), p.args()).withStyle(ChatFormatting.GOLD);
    }

    public static void join(ServerPlayer p) {
        if (!mayChange(p)) return;
        for (SettingsProblem s : GameSettings.SERVER.problems()) p.sendSystemMessage(line(s));
    }

    /** the file changed while the server runs: what is new wrong in it, to the operators there */
    public static void tick(MinecraftServer server) {
        if (++ticks < 40) return;
        ticks = 0;
        GameSettings.SERVER.poll();
        List<SettingsProblem> now = GameSettings.SERVER.problems();
        if (now.equals(told)) return;
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        // nobody to tell yet: whoever joins is told it all
        if (!players.isEmpty()) for (SettingsProblem s : now) {
            if (told.contains(s)) continue;
            for (ServerPlayer p : players) if (mayChange(p)) p.sendSystemMessage(line(s));
        }
        told = now;
    }

    /** a server's start: the first who joins is told by {@link #join}, not by the tick too */
    public static void started() {
        told = GameSettings.SERVER.problems();
    }

    static void change(ServerPlayer p, SettingChangePayload c) {
        if (!mayChange(p)) {
            p.sendSystemMessage(Component.translatable("ntmgunfeel.settings.operators").withStyle(ChatFormatting.RED));
            return;
        }
        Setting s = SettingsTable.find(SettingsTable.SERVER, c.id());
        String v = s == null || !s.screen ? null : s.parse(c.value());
        // the screen of the same build sends no other
        if (v == null) return;
        try {
            GameSettings.SERVER.set(s, v);
            ModLog.LOGGER.info("{} set {} = {}", p.getName().getString(), s.id, v);
        } catch (IOException | RuntimeException e) {
            ModLog.LOGGER.warn("Could not write {}", GameSettings.SERVER.name, e);
            p.sendSystemMessage(line(new SettingsProblem(SettingsProblem.Kind.FILE, GameSettings.SERVER.name, 0, s.id, String.valueOf(e), "", "")));
        }
        ServerSettingsPayload.soon();
    }
}
