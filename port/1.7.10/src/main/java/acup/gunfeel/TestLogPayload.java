package acup.gunfeel;

import java.nio.file.Path;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ChatComponentText;

/**
 * client -> server: /gunfeel testlog switched the player's test log; an op (or the single player world's owner) switches
 * the server's side with it (TestLog; 26.2: TestLogPayload)
 */
public record TestLogPayload(boolean on) {
    public static final Net.Kind<TestLogPayload> KIND = Net.toServer("test_log", (p, out) -> out.writeBoolean(p.on),
            in -> new TestLogPayload(in.readBoolean()), TestLogPayload::handle);

    private static void handle(EntityPlayerMP sp, TestLogPayload p) {
        MinecraftServer server = MinecraftServer.getServer();
        String name = sp.getGameProfile().getName();
        boolean owner = server.isSinglePlayer() && name.equalsIgnoreCase(server.getServerOwner());
        // an op, as the game's own commands ask it
        if (!owner && !sp.canCommandSenderUseCommand(2, "gunfeel")) {
            say(sp, "[testlog] Лог сервера включает только оп: пишется только лог клиента");
            return;
        }
        Path f = TestLog.set(false, p.on());
        if (p.on()) TestLog.s(-1, "start", "player", name);
        say(sp, p.on() ? "[testlog] Сервер пишет лог" + (server.isSinglePlayer() ? " в тот же файл" : ": " + (f == null ? "не открылся" : f.getFileName()))
                : "[testlog] Сервер больше не пишет");
    }

    private static void say(EntityPlayerMP sp, String text) {
        sp.addChatMessage(new ChatComponentText(text));
    }
}
