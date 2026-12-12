package acup.gunfeel;

import java.nio.file.Path;

import acup.gunfeel.compat.Compat;
import acup.gunfeel.compat.CompatClient;
import acup.gunfeel.compat.HelloPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.command.ICommandSender;
import net.minecraft.util.ChatComponentText;

/** Client: /gunfeel testlog switches the test log (TestLog) on or off, here and, for an op, on the server too. */
public final class TestLogClient {
    private TestLogClient() {
    }

    public static void toggle(ICommandSender source) {
        boolean on = !TestLog.client;
        Path f = TestLog.set(true, on);
        Minecraft mc = Minecraft.getMinecraft();
        if (on) {
            var sp = mc.getIntegratedServer();
            HelloPayload hello = CompatClient.serverHello();
            TestLog.c(-1, "start", "player", mc.thePlayer == null ? "-" : mc.thePlayer.getCommandSenderName(),
                    "game", sp == null ? "server" : sp.getPublic() ? "lan_host" : "single", "remoteSettings", ServerSettings.remote() != null,
                    "mod", Compat.modVersion(), "ntm", Compat.hbmVersion(), "ntmTested", Compat.tested(), "inRange", Compat.inRange(),
                    "off", Compat.offList(), "serverMod", hello == null ? null : hello.mod(), "serverNtm", hello == null ? null : hello.hbm(),
                    "cameraScale", Config.cameraScale, "cameraScaleMin", ReaimTimes.number("cameraScaleMin", 0F),
                    "bulletSpeed", ReaimTimes.number("bulletSpeed", 1.6F), "bulletBreakConcrete", ReaimTimes.flag(BulletRuleText.CONCRETE_KEY, false),
                    "bulletPierceMachines", ReaimTimes.flag(Pierce.MACHINES_KEY, false), "bulletMachineGlass", MachineGlass.on());
            Config.logQuality();
        }
        // the server's side: it answers in the chat (TestLogPayload.handle)
        TestLogPayload.KIND.toServer(new TestLogPayload(on));
        source.addChatMessage(new ChatComponentText(on
                ? "[testlog] Лог проверки пишется: " + (f == null ? "файл не открылся, см. latest.log" : "logs/" + f.getFileName()) + ". Повтор команды выключает."
                : "[testlog] Лог проверки выключен"));
    }
}
