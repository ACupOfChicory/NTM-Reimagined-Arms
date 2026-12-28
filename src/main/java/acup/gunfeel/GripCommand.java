package acup.gunfeel;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

// /gunfeel hitvolume, botrungait, quality, clearholes (the player's settings), shapes (the block shapes for a server), armdebug, testlog, holedebug. The held
// gun's own settings (/gunfeel set|unset|settings) are the dev runs' only: GripSetCommand (src/dev)
public final class GripCommand {
    private GripCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("gunfeel")
                .then(Commands.literal("armdebug").executes(c -> {
                    Arms.debugArms = !Arms.debugArms;
                    boolean on = Arms.debugArms;
                    c.getSource().sendSuccess(() -> Component.literal(on ? "Отладка рук включена: каждый кадр пишется в лог ([armdebug])" : "Отладка рук выключена"), false);
                    return 1;
                }))
                .then(Commands.literal("hitvolume").executes(c -> {
                    c.getSource().sendSuccess(() -> Component.literal("Громкость попаданий: " + Config.hitVolume
                            + " (1 = как в правилах, 0 = тихо, до 4; у взрывных не больше 1). /gunfeel hitvolume <число>"), false);
                    return 1;
                }).then(Commands.argument("volume", FloatArgumentType.floatArg(0F, 4F)).executes(c -> {
                    float v = FloatArgumentType.getFloat(c, "volume");
                    Config.hitVolume = v;
                    try {
                        Config.setInFile("hitVolume", Float.toString(v));
                    } catch (java.io.IOException e) {
                        c.getSource().sendFailure(Component.literal("Не записалось в конфиг: " + e.getMessage()));
                        return 0;
                    }
                    c.getSource().sendSuccess(() -> Component.literal("Громкость попаданий: " + v + (v > 1F ? " (звук накладывается " + (int) Math.ceil(v - 1e-3F) + " раза)" : "")), false);
                    return 1;
                })))
                .then(Commands.literal("botrungait").executes(c -> {
                    c.getSource().sendSuccess(() -> Component.literal("Бег ботов: " + Config.botRunGait
                            + " (vanilla, tempo — реже шаг, stride — шире шаг; только ноги мода: вперёд бегут записи людей своим шагом). /gunfeel botrungait <режим>"), false);
                    return 1;
                }).then(Commands.argument("gait", StringArgumentType.word())
                        .suggests((c, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(Config.RUN_GAITS, b))
                        .executes(c -> {
                    String g = StringArgumentType.getString(c, "gait").toLowerCase(java.util.Locale.ROOT);
                    if (!Config.RUN_GAITS.contains(g)) {
                        c.getSource().sendFailure(Component.literal("Нет такого режима: " + g + " (vanilla, tempo, stride)"));
                        return 0;
                    }
                    Config.botRunGait = g;
                    try {
                        Config.setInFile("botRunGait", g);
                    } catch (java.io.IOException e) {
                        c.getSource().sendFailure(Component.literal("Не записалось в конфиг: " + e.getMessage()));
                        return 0;
                    }
                    c.getSource().sendSuccess(() -> Component.literal("Бег ботов: " + g), false);
                    return 1;
                })))
                .then(Commands.literal("botstrafe").executes(c -> {
                    c.getSource().sendSuccess(() -> Component.literal("Шаг ботов вбок и назад: " + Config.botStrafe
                            + " (old — как раньше, turned — ноги бегут по ходу, корпус докручен к цели, aside — шаг боком и спиной). /gunfeel botstrafe <режим>"), false);
                    return 1;
                }).then(Commands.argument("strafe", StringArgumentType.word())
                        .suggests((c, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(Config.STRAFES, b))
                        .executes(c -> {
                    String g = StringArgumentType.getString(c, "strafe").toLowerCase(java.util.Locale.ROOT);
                    if (!Config.STRAFES.contains(g)) {
                        c.getSource().sendFailure(Component.literal("Нет такого режима: " + g + " (old, turned, aside)"));
                        return 0;
                    }
                    Config.botStrafe = g;
                    try {
                        Config.setInFile("botStrafe", g);
                    } catch (java.io.IOException e) {
                        c.getSource().sendFailure(Component.literal("Не записалось в конфиг: " + e.getMessage()));
                        return 0;
                    }
                    c.getSource().sendSuccess(() -> Component.literal("Шаг ботов вбок и назад: " + g), false);
                    return 1;
                })))
                .then(Commands.literal("quality").executes(c -> {
                    c.getSource().sendSuccess(() -> Component.literal("Качество: " + Config.quality
                            + " (" + Quality.names() + "). /gunfeel quality <ступень>"), false);
                    return 1;
                }).then(Commands.argument("preset", StringArgumentType.word())
                        .suggests((c, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(java.util.Arrays.stream(Quality.values()).map(v -> v.id), b))
                        .executes(c -> {
                    String q = StringArgumentType.getString(c, "preset").toLowerCase(java.util.Locale.ROOT);
                    if (Quality.find(q) == null) {
                        c.getSource().sendFailure(Component.literal("Нет такой ступени: " + q + " (" + Quality.names() + ")"));
                        return 0;
                    }
                    try {
                        Quality.choose(Quality.of(q));
                    } catch (java.io.IOException e) {
                        c.getSource().sendFailure(Component.literal("Не записалось в конфиг: " + e.getMessage()));
                        return 0;
                    }
                    c.getSource().sendSuccess(() -> Component.literal("Качество: " + q), false);
                    return 1;
                })))
                .then(Commands.literal("shapes").executes(c -> {
                    var mc = net.minecraft.client.Minecraft.getInstance();
                    var to = c.getSource();
                    boolean started = ModelShapes.write((what, args) -> mc.execute(() -> to.sendSuccess(() -> Component.translatable("commands.ntmgunfeel.shapes." + what, args), false)));
                    to.sendSuccess(() -> Component.translatable("commands.ntmgunfeel.shapes." + (started ? "started" : "busy")), false);
                    return started ? 1 : 0;
                }))
                .then(Commands.literal("testlog").executes(c -> TestLogClient.toggle(c.getSource())))
                .then(Commands.literal("clearholes").executes(c -> {
                    int n = Tracers.clearHoles();
                    c.getSource().sendSuccess(() -> Component.literal("Дырки убраны: " + n), false);
                    return 1;
                }))
                .then(Commands.literal("holedebug").executes(c -> {
                    Tracers.debugHoles = !Tracers.debugHoles;
                    PassableClip.debug = Tracers.debugHoles;
                    boolean on = Tracers.debugHoles;
                    c.getSource().sendSuccess(() -> Component.literal(on ? "Отладка дырок включена: каждое попадание пишется в лог ([holedebug])" : "Отладка дырок выключена"), false);
                    return 1;
                })));
    }
}
