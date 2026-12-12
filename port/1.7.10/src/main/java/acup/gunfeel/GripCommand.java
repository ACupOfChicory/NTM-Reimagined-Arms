package acup.gunfeel;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;

import acup.gunfeel.compat.CompatClient;
import acup.gunfeel.compat.Feature;
import net.minecraft.client.Minecraft;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.network.play.client.C01PacketChatMessage;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;
import net.minecraftforge.client.ClientCommandHandler;

/**
 * Client: /gunfeel status (CompatClient), hitvolume, botrungait, quality, clearholes (the player's settings), armdebug,
 * testlog, holedebug. 1.7.10 has one command a name, and the client's hides the server's: what is not the client's goes
 * on to the server, as in 26.2.
 */
public final class GripCommand extends CommandBase {
    private static final String STATUS = "status";
    private static final List<String> OWN = List.of("armdebug", "hitvolume", "botrungait", "quality", "testlog", "clearholes", "holedebug");

    private GripCommand() {
    }

    public static void register() {
        ClientCommandHandler.instance.registerCommand(new GripCommand());
    }

    private static List<String> names() {
        List<String> all = new ArrayList<>();
        if (Feature.ARMS.on()) all.addAll(OWN);
        all.add(STATUS);
        return all;
    }

    @Override
    public String getCommandName() {
        return "gunfeel";
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "/gunfeel <" + String.join("|", names()) + ">";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 0;
    }

    @Override
    public boolean canCommandSenderUseCommand(ICommandSender sender) {
        return true;
    }

    @Override
    @SuppressWarnings("rawtypes")
    public List addTabCompletionOptions(ICommandSender sender, String[] args) {
        if (args.length == 1) return matching(args[0], names());
        if (args.length == 2 && args[0].equals("botrungait")) return matching(args[1], Config.RUN_GAITS);
        if (args.length == 2 && args[0].equals("quality")) return matching(args[1], new TreeSet<>(Config.PRESETS.keySet()));
        return null;
    }

    static List<String> matching(String start, Collection<String> of) {
        List<String> out = new ArrayList<>();
        for (String s : of) if (s.startsWith(start.toLowerCase(Locale.ROOT))) out.add(s);
        return out;
    }

    @Override
    public void processCommand(ICommandSender to, String[] args) {
        String name = args.length == 0 ? "" : args[0];
        if (args.length == 0) say(to, getCommandUsage(to));
        else if (!names().contains(name)) server(args);
        else if (name.equals(STATUS)) CompatClient.status(to);
        else run(to, name, args.length > 1 ? args[1] : null);
    }

    // not the client's
    private static void server(String[] args) {
        var player = Minecraft.getMinecraft().thePlayer;
        if (player != null) player.sendQueue.addToSendQueue(new C01PacketChatMessage("/gunfeel " + String.join(" ", args)));
    }

    private static void run(ICommandSender to, String name, String value) {
        switch (name) {
            case "armdebug" -> {
                Arms.debugArms = !Arms.debugArms;
                say(to, Arms.debugArms ? "Отладка рук включена: каждый кадр пишется в лог ([armdebug])" : "Отладка рук выключена");
            }
            case "hitvolume" -> hitVolume(to, value);
            case "botrungait" -> botRunGait(to, value);
            case "quality" -> quality(to, value);
            case "testlog" -> TestLogClient.toggle(to);
            case "clearholes" -> say(to, "Дырки убраны: " + Tracers.clearHoles());
            case "holedebug" -> {
                Tracers.debugHoles = !Tracers.debugHoles;
                PassableClip.debug = Tracers.debugHoles;
                say(to, Tracers.debugHoles ? "Отладка дырок включена: каждое попадание пишется в лог ([holedebug])" : "Отладка дырок выключена");
            }
            default -> throw new IllegalArgumentException(name);
        }
    }

    private static void hitVolume(ICommandSender to, String value) {
        if (value == null) {
            say(to, "Громкость попаданий: " + Config.hitVolume
                    + " (1 = как в правилах, 0 = тихо, до 4; у взрывных не больше 1). /gunfeel hitvolume <число>");
            return;
        }
        float v = (float) parseDoubleBounded(to, value, 0.0, 4.0);
        Config.hitVolume = v;
        if (save(to, "hitVolume", Float.toString(v)))
            say(to, "Громкость попаданий: " + v + (v > 1F ? " (звук накладывается " + (int) Math.ceil(v - 1e-3F) + " раза)" : ""));
    }

    private static void botRunGait(ICommandSender to, String value) {
        if (value == null) {
            say(to, "Бег ботов: " + Config.botRunGait
                    + " (vanilla, tempo — реже шаг, stride — шире шаг; только ноги мода: вперёд бегут записи людей своим шагом). /gunfeel botrungait <режим>");
            return;
        }
        String g = value.toLowerCase(Locale.ROOT);
        if (!Config.RUN_GAITS.contains(g)) {
            fail(to, "Нет такого режима: " + g + " (vanilla, tempo, stride)");
            return;
        }
        Config.botRunGait = g;
        if (save(to, "botRunGait", g)) say(to, "Бег ботов: " + g);
    }

    private static void quality(ICommandSender to, String value) {
        if (value == null) {
            say(to, "Качество: " + Config.quality + " (low, medium, high, realism). /gunfeel quality <пресет>");
            return;
        }
        String q = value.toLowerCase(Locale.ROOT);
        if (!Config.PRESETS.containsKey(q)) {
            fail(to, "Нет такого пресета: " + q + " (low, medium, high, realism)");
            return;
        }
        if (save(to, "quality", q))
            say(to, "Качество: " + q + " (дырки, их время и частицы; настройки, изменённые вручную, остаются)");
    }

    private static boolean save(ICommandSender to, String key, String value) {
        try {
            Config.setInFile(key, value);
            return true;
        } catch (IOException e) {
            fail(to, "Не записалось в конфиг: " + e.getMessage());
            return false;
        }
    }

    private static void say(ICommandSender to, String text) {
        to.addChatMessage(new ChatComponentText(text));
    }

    private static void fail(ICommandSender to, String text) {
        ChatComponentText t = new ChatComponentText(text);
        t.getChatStyle().setColor(EnumChatFormatting.RED);
        to.addChatMessage(t);
    }
}
