package acup.gunfeel;

import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;

import net.minecraft.client.Minecraft;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

// /gunfeel set|unset <setting> [value]   per-gun override of any setting for the held gun; /gunfeel settings. In the
// dev runs only (src/dev); the release reads what it wrote (config/ntm-gunfeel-guns.properties, Grips)
public final class GripSetCommand {
    private GripSetCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("gunfeel")
                .then(Commands.literal("set").then(Commands.argument("key", StringArgumentType.word()).suggests(GripSetCommand::keys)
                        .executes(GripSetCommand::describe)
                        .then(Commands.argument("value", StringArgumentType.greedyString()).executes(c -> {
                            Identifier id = held(c);
                            String key = StringArgumentType.getString(c, "key");
                            if (id == null || !checkKey(c, key)) return 0;
                            Grips.put(id.toString(), key, StringArgumentType.getString(c, "value").trim());
                            return settings(c);
                        }))))
                .then(Commands.literal("unset").then(Commands.argument("key", StringArgumentType.word()).suggests(GripSetCommand::keys)
                        .executes(c -> {
                            Identifier id = held(c);
                            String key = StringArgumentType.getString(c, "key");
                            if (id == null || !checkKey(c, key)) return 0;
                            Grips.put(id.toString(), key, null);
                            return settings(c);
                        })))
                .then(Commands.literal("settings").executes(GripSetCommand::settings)));
    }

    // /gunfeel set <key> with no value: what the held gun uses now and the defaults under it
    private static int describe(CommandContext<CommandSourceStack> c) {
        Identifier id = held(c);
        String key = StringArgumentType.getString(c, "key");
        if (id == null || !checkKey(c, key)) return 0;
        String text = GripTexts.describe(id.toString(), key);
        c.getSource().sendSuccess(() -> Component.literal(text), false);
        return 1;
    }

    private static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> keys(
            CommandContext<CommandSourceStack> c, com.mojang.brigadier.suggestion.SuggestionsBuilder b) {
        return net.minecraft.commands.SharedSuggestionProvider.suggest(Config.keys().stream().filter(k -> !k.equals("enabled")), b);
    }

    private static boolean checkKey(CommandContext<CommandSourceStack> c, String key) {
        if (Config.isKey(key) && !key.equals("enabled")) return true;
        c.getSource().sendFailure(Component.literal("Нет такой настройки: " + key));
        return false;
    }

    private static int settings(CommandContext<CommandSourceStack> c) {
        Identifier id = held(c);
        if (id == null) return 0;
        var own = Grips.overrides(id.toString());
        c.getSource().sendSuccess(() -> Component.literal(GripTexts.settings(id.toString(), own)), false);
        return 1;
    }

    private static Identifier held(CommandContext<CommandSourceStack> c) {
        var player = Minecraft.getInstance().player;
        if (player == null || !(player.getMainHandItem().getItem() instanceof ItemGunBaseNT)) {
            c.getSource().sendFailure(Component.literal("Возьми пушку NTM в основную руку"));
            return null;
        }
        return BuiltInRegistries.ITEM.getKey(player.getMainHandItem().getItem());
    }
}
