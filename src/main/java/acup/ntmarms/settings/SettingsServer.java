package acup.ntmarms.settings;

import acup.ntmarms.ServerSettingsPayload;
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
    // what is wrong in the file, to the operators on the server
    private static final SettingsNews NEWS = new SettingsNews(GameSettings.SERVER);
    private static int ticks;

    private SettingsServer() {
    }

    /** -Dntmarms.playerSettings=true: a developer's game that goes by these files alone, as the players' do */
    public static void start(boolean dev, boolean client) {
        GameSettings.start(FMLPaths.CONFIGDIR.get(), dev && !Boolean.getBoolean("ntmarms.playerSettings"), client);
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
        // with nobody to tell yet, whoever joins is told it all
        for (SettingsProblem s : NEWS.next()) for (ServerPlayer p : server.getPlayerList().getPlayers()) if (mayChange(p)) p.sendSystemMessage(line(s));
    }

    /** a server's start: the first who joins is told by {@link #join}, not by the tick too */
    public static void started() {
        NEWS.heard();
    }

    static void change(ServerPlayer p, SettingChangePayload c) {
        if (!mayChange(p)) {
            p.sendSystemMessage(Component.translatable("ntmarms.settings.operators").withStyle(ChatFormatting.RED));
            return;
        }
        if (GameSettings.ask(p.getName().getString(), c.id(), c.value(), s -> p.sendSystemMessage(line(s)))) ServerSettingsPayload.soon();
    }
}
