package acup.gunfeel;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;

import acup.gunfeel.compat.CompatClient;
import acup.gunfeel.compat.Feature;
import net.minecraft.client.Minecraft;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.network.play.client.C01PacketChatMessage;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;
import net.minecraftforge.client.ClientCommandHandler;

/**
 * /gunfeel: the player's own settings, in this game's config file. A client's command, as on 26.2
 * (RegisterClientCommandsEvent): a server's would change the server's copy of them. Named only past a client check.
 * 1.7.10 has one command a name, and the client's hides the server's: a subcommand that is not here goes on to the
 * server, as in 26.2.
 */
public final class GripCommand extends CommandBase {
    /** a subcommand: what it does with the words after its name, and the words it offers */
    private interface Sub {
        void run(ICommandSender to, String[] args);

        default Iterable<String> offers() {
            return new ArrayList<>();
        }
    }

    private final Map<String, Sub> subs = new LinkedHashMap<>();

    public GripCommand() {
        subs.put("status", (to, args) -> CompatClient.status(to));
        if (!Feature.ARMS.on()) return;
        subs.put("hitvolume", GripCommand::hitVolume);
        subs.put("botrungait", new Sub() {
            @Override public void run(ICommandSender to, String[] args) { runGait(to, args); }
            @Override public Iterable<String> offers() { return Config.RUN_GAITS; }
        });
        subs.put("botstrafe", new Sub() {
            @Override public void run(ICommandSender to, String[] args) { strafe(to, args); }
            @Override public Iterable<String> offers() { return Config.STRAFES; }
        });
        subs.put("quality", new Sub() {
            @Override public void run(ICommandSender to, String[] args) { quality(to, args); }
            @Override public Iterable<String> offers() { return new TreeSet<>(Config.PRESETS.keySet()); }
        });
        subs.put("armdebug", (to, args) -> {
            Arms.debugArms = !Arms.debugArms;
            say(to, Arms.debugArms ? "Отладка рук включена: каждый кадр пишется в лог ([armdebug])" : "Отладка рук выключена");
        });
        subs.put("testlog", (to, args) -> TestLogClient.toggle(to));
        subs.put("clearholes", (to, args) -> say(to, "Дырки убраны: " + Tracers.clearHoles()));
        subs.put("holedebug", (to, args) -> {
            Tracers.debugHoles = !Tracers.debugHoles;
            PassableClip.debug = Tracers.debugHoles;
            say(to, Tracers.debugHoles ? "Отладка дырок включена: каждое попадание пишется в лог ([holedebug])" : "Отладка дырок выключена");
        });
    }

    static void register() {
        ClientCommandHandler.instance.registerCommand(new GripCommand());
    }

    @Override
    public String getCommandName() {
        return "gunfeel";
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "/gunfeel " + String.join("|", subs.keySet());
    }

    /** the player's own settings: no operator's rights asked */
    @Override
    public boolean canCommandSenderUseCommand(ICommandSender sender) {
        return true;
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        Sub sub = args.length == 0 ? null : subs.get(args[0]);
        if (sub == null && args.length > 0) {
            toServer(args);
            return;
        }
        if (sub == null || args.length > 2) throw new WrongUsageException(getCommandUsage(sender));
        sub.run(sender, java.util.Arrays.copyOfRange(args, 1, args.length));
    }

    // apart: the command's check runs it on a dedicated server too, which has no Minecraft
    private static void toServer(String[] args) {
        var player = Minecraft.getMinecraft().thePlayer;
        if (player != null) player.sendQueue.addToSendQueue(new C01PacketChatMessage("/gunfeel " + String.join(" ", args)));
    }

    @Override
    public List<String> addTabCompletionOptions(ICommandSender sender, String[] args) {
        if (args.length == 1) return getListOfStringsFromIterableMatchingLastWord(args, subs.keySet());
        Sub sub = args.length == 2 ? subs.get(args[0]) : null;
        return sub == null ? null : getListOfStringsFromIterableMatchingLastWord(args, sub.offers());
    }

    private static void hitVolume(ICommandSender to, String[] args) {
        if (args.length == 0) {
            say(to, "Громкость попаданий: " + Config.hitVolume
                    + " (1 = как в правилах, 0 = тихо, до 4; у взрывных не больше 1). /gunfeel hitvolume <число>");
            return;
        }
        float v = (float) parseDoubleBounded(to, args[0], 0.0, 4.0);
        Config.hitVolume = v;
        if (written(to, "hitVolume", Float.toString(v)))
            say(to, "Громкость попаданий: " + v + (v > 1F ? " (звук накладывается " + (int) Math.ceil(v - 1e-3F) + " раза)" : ""));
    }

    private static void runGait(ICommandSender to, String[] args) {
        if (args.length == 0) {
            say(to, "Бег ботов: " + Config.botRunGait
                    + " (vanilla, tempo — реже шаг, stride — шире шаг; только ноги мода: вперёд бегут записи людей своим шагом). /gunfeel botrungait <режим>");
            return;
        }
        String g = args[0].toLowerCase(Locale.ROOT);
        if (!Config.RUN_GAITS.contains(g)) {
            fail(to, "Нет такого режима: " + g + " (vanilla, tempo, stride)");
            return;
        }
        Config.botRunGait = g;
        if (written(to, "botRunGait", g)) say(to, "Бег ботов: " + g);
    }

    private static void strafe(ICommandSender to, String[] args) {
        if (args.length == 0) {
            say(to, "Шаг ботов вбок и назад: " + Config.botStrafe
                    + " (old — как раньше, turned — ноги бегут по ходу, корпус докручен к цели, aside — шаг боком и спиной). /gunfeel botstrafe <режим>");
            return;
        }
        String g = args[0].toLowerCase(Locale.ROOT);
        if (!Config.STRAFES.contains(g)) {
            fail(to, "Нет такого режима: " + g + " (old, turned, aside)");
            return;
        }
        Config.botStrafe = g;
        if (written(to, "botStrafe", g)) say(to, "Шаг ботов вбок и назад: " + g);
    }

    private static void quality(ICommandSender to, String[] args) {
        if (args.length == 0) {
            say(to, "Качество: " + Config.quality + " (low, medium, high, realism). /gunfeel quality <пресет>");
            return;
        }
        String q = args[0].toLowerCase(Locale.ROOT);
        if (!Config.PRESETS.containsKey(q)) {
            fail(to, "Нет такого пресета: " + q + " (low, medium, high, realism)");
            return;
        }
        if (written(to, "quality", q)) say(to, "Качество: " + q + " (дырки, их время и частицы; настройки, изменённые вручную, остаются)");
    }

    private static boolean written(ICommandSender to, String key, String value) {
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
