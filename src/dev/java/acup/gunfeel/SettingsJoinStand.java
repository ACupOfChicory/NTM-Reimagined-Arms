package acup.gunfeel;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

import acup.gunfeel.settings.GameSettings;
import acup.gunfeel.settings.Setting;
import acup.gunfeel.settings.SettingChangePayload;
import acup.gunfeel.settings.SettingsTable;
import acup.gunfeel.settings.client.SettingsScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * runCheckClient -PsettingsJoin=[dir]: the server's settings from a player's game, against a dedicated server of its own
 * process (SettingsServerStand, runCheckSettingsServer). One player: first anybody, who sees the server's values, whose
 * clicks do nothing and whose made-up packets the server turns away; then an operator, whose click counts on the server
 * at once; then no operator any more, with the screen still open. Every answer is the server's own.
 *
 * <p>The job writes the files before: the server's prone = off, bulletSpeed = 2.2, spread = lots (a slip); this game's
 * own bulletSpeed = 0.7, which must not count there.
 */
final class SettingsJoinStand {
    static final boolean ENABLED = !SettingsStand.JOIN.isBlank();
    private static final String AT = System.getProperty("ntmgunfeel.settingsServerAt", "");
    private static final List<String> CHAT = new ArrayList<>();
    private static final String REFUSED = "ntmgunfeel.settings.operators";

    private static Map<String, String> server = new HashMap<>();
    private static String file = "";
    private static int asked;
    private static double slow;

    private SettingsJoinStand() {
    }

    static void start() {
        NeoForge.EVENT_BUS.addListener(ClientChatReceivedEvent.System.class, e -> CHAT.add(key(e.getMessage()) + " " + e.getMessage().getString()));
        connect();

        // ---- anybody
        ask("state");
        SettingsStand.run(() -> {
            check("false".equals(server.get("does.op")) && "1".equals(server.get("does.players")), "сервер: игрок вошёл и не оператор");
            check("false".equals(server.get("does.oldFiles")), "сервер идёт как у игроков, старые файлы не читает");
            check(is("prone", "off") && is("bulletSpeed", "2.2") && is("spread", "1") && is("gas", "on"), "сервер взял свой файл, опечатка spread по умолчанию: " + server);
            check("false".equals(server.get("does.prone")) && "true".equals(server.get("does.gasCloud")), "на сервере лечь нельзя, газ выходит");
            mine(2.2F, "сервера, а не своего файла (0.7)");
            check(!ReaimTimes.flag("prone", true), "у клиента лечь нельзя, как на сервере");
            check(said("server.properties") == 0, "не-оператору об опечатке сервера не сказано");
            file = server.get("file");
        });
        screen();
        SettingsStand.shot("guest");
        SettingsStand.run(() -> check(active() == 0, "у не-оператора все настройки сервера только для вида, нажимаемых " + active()));
        SettingsStand.run(() -> check(label("prone").endsWith(word("prone", "off")) && label("bulletSpeed").endsWith("x2.2"), "не-оператор видит значения сервера: " + label("prone") + ", " + label("bulletSpeed")));
        SettingsStand.click("gas", "off");
        seconds(1);
        SettingsStand.run(() -> SettingsStand.show(null));
        ask("state");
        SettingsStand.run(() -> check(is("gas", "on") && server.get("file").equals(file) && said(REFUSED) == 0, "щелчок не-оператора ничего не послал и не поменял"));

        // ---- anybody's packets made by hand
        SettingsStand.run(() -> {
            for (String[] p : new String[][] {{"gas", "off"}, {"bulletSpeed", "0.5"}, {"modelHitboxes", "off"}, {"damageCap", "off"}, {"prone", "on"}, {"anticheat", "off"}}) SettingsStand.send(new SettingChangePayload(p[0], p[1]));
        });
        seconds(3);
        ask("state");
        SettingsStand.run(() -> {
            check(is("gas", "on") && is("bulletSpeed", "2.2") && is("modelHitboxes", "on") && is("damageCap", "on") && is("prone", "off") && is("anticheat", "on"), "шесть поддельных пакетов не-оператора отвергнуты: " + server);
            check(server.get("file").equals(file), "файл сервера от них не изменился");
            check("true".equals(server.get("does.gasCloud")) && "false".equals(server.get("does.prone")), "и на деле ничего не изменилось");
            check(said(REFUSED) == 6, "отказ сказан ему самому, раз " + said(REFUSED));
            check(Minecraft.getInstance().getConnection() != null, "связь не порвалась");
            slow = Double.parseDouble(server.get("does.bulletStep"));
        });

        // ---- an operator
        ask("op");
        seconds(2);
        screen();
        SettingsStand.shot("operator");
        SettingsStand.run(() -> check(active() == SettingsTable.onScreen(SettingsTable.SERVER).size(), "оператору доступны все настройки сервера: " + active()));
        SettingsStand.click("bulletSpeed", "1");
        SettingsStand.click("gas", "off");
        SettingsStand.click("prone", "on");
        SettingsStand.click("botSkill", "veteran");
        seconds(3);
        SettingsStand.shot("operator-changed");
        SettingsStand.run(() -> SettingsStand.show(null));
        ask("state");
        SettingsStand.run(() -> {
            check("true".equals(server.get("does.op")) && is("bulletSpeed", "1") && is("gas", "off") && is("prone", "on") && is("botSkill", "veteran"), "щелчки оператора приняты сервером: " + server);
            check(!server.get("file").equals(file), "и записаны в его файл");
            file = server.get("file");
            double now = Double.parseDouble(server.get("does.bulletStep"));
            check(now > 0 && Math.abs(slow / now - 2.2) < 0.05, "пуля сервера летит медленнее в 2.2 раза: было " + slow + ", стало " + now + " за тик");
            check("false".equals(server.get("does.gasCloud")) && "true".equals(server.get("does.prone")), "газ больше не выходит, лечь можно");
            mine(1F, "новое, без перезахода");
            check(ReaimTimes.flag("prone", false), "у клиента лечь снова можно");
            // aiRaidBots is for the file alone: no screen offers it
            for (String[] p : new String[][] {{"aiRaidBots", "0"}, {"nothing", "on"}, {"bulletSpeed", "99"}, {"suppression", "maybe"}, {"", ""}}) SettingsStand.send(new SettingChangePayload(p[0], p[1]));
        });
        seconds(3);
        ask("state");
        SettingsStand.run(() -> check(server.get("file").equals(file) && is("bulletSpeed", "1") && is("suppression", "on") && is("aiRaidBots", "48") && Minecraft.getInstance().getConnection() != null, "негодные значения и имена не взяты и от оператора"));

        // ---- a slip while the server runs: told to him, and again as he joins
        SettingsStand.run(CHAT::clear);
        ask("slip water = wet");
        seconds(5);
        SettingsStand.run(() -> check(told("water", "wet") == 1, "оператору сказано об опечатке в файле сервера, раз " + told("water", "wet") + ": " + CHAT));
        SettingsStand.shot("operator-told");

        // ---- no operator any more, the screen still open
        screen();
        ask("state");
        SettingsStand.run(() -> file = server.get("file"));
        ask("deop");
        SettingsStand.run(CHAT::clear);
        SettingsStand.click("gas", "on");
        seconds(3);
        ask("state");
        SettingsStand.run(() -> check("false".equals(server.get("does.op")) && is("gas", "off") && server.get("file").equals(file) && said(REFUSED) == 1, "с открытым экраном после снятия прав щелчок отвергнут, отказов " + said(REFUSED)));
        SettingsStand.run(() -> SettingsStand.show(null));
        screen();
        SettingsStand.run(() -> check(active() == 0, "новый экран снова только для вида"));
        SettingsStand.run(() -> SettingsStand.show(null));
        SettingsStand.run(CHAT::clear);
        ask("slip smoke = dense");
        seconds(5);
        SettingsStand.run(() -> check(told("smoke", "dense") == 0, "не-оператору о новой опечатке не сказано"));

        // ---- left: this game's own; joined again an operator: told at once
        ask("op");
        SettingsStand.run(() -> Minecraft.getInstance().disconnectFromWorld(Component.literal("settings stand")));
        until("вышел с сервера", () -> Minecraft.getInstance().level == null);
        SettingsStand.run(() -> {
            check(ServerSettings.remote() == null, "после выхода настройки сервера забыты");
            mine(0.7F, "своё после выхода");
            CHAT.clear();
        });
        connect();
        seconds(3);
        SettingsStand.run(() -> check(told("water", "wet") == 1 && told("smoke", "dense") == 1, "вошедшему оператору сказано об опечатках: " + CHAT));
        ask("state");
        SettingsStand.run(() -> check(is("bulletSpeed", "1") && is("gas", "off") && is("water", "arms"), "сервер помнит настройки: " + server));
        SettingsStand.run(() -> mine(1F, "сервера после перезахода"));
        SettingsStand.run(() -> put("stop"));
        seconds(2);
        SettingsStand.run(ClientSmoke::finish);
    }

    // ---- the server

    private static void connect() {
        SettingsStand.run(() -> {
            Minecraft mc = Minecraft.getInstance();
            TitleScreen title = new TitleScreen();
            mc.gui.setScreen(title);
            ConnectScreen.startConnecting(title, mc, ServerAddress.parseString(AT), new ServerData("stand", AT, ServerData.Type.OTHER), false, null);
        });
        until("вошёл на сервер", () -> Minecraft.getInstance().player != null && ServerSettings.remote() != null && SettingsStand.screen() == null);
        seconds(2);
    }

    private static void put(String word) {
        try {
            Path part = Path.of(SettingsStand.JOIN, "ask.part");
            Files.writeString(part, ++asked + " " + word);
            Files.move(part, Path.of(SettingsStand.JOIN, "ask"), java.nio.file.StandardCopyOption.ATOMIC_MOVE, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (java.io.IOException e) {
            check(false, "вопрос серверу: " + e);
        }
    }

    private static void ask(String word) {
        SettingsStand.run(() -> put(word));
        until("сервер ответил", () -> {
            try {
                Path f = Path.of(SettingsStand.JOIN, "answer");
                if (!Files.exists(f)) return false;
                List<String> lines = Files.readAllLines(f);
                if (lines.isEmpty() || !lines.get(0).equals(Integer.toString(asked))) return false;
                Map<String, String> now = new HashMap<>();
                for (String l : lines.subList(1, lines.size())) now.put(l.substring(0, l.indexOf('=')), l.substring(l.indexOf('=') + 1));
                server = now;
                return true;
            } catch (java.io.IOException e) {
                return false;
            }
        });
    }

    private static boolean is(String id, String value) {
        return value.equals(server.get(id));
    }

    // what this game's code asks for on the server
    private static void mine(float speed, String whose) {
        float now = ReaimTimes.number("bulletSpeed", -1F);
        check(now == speed, "скорость пуль у клиента " + whose + ": " + now);
    }

    // ---- the screen

    private static void screen() {
        SettingsStand.open();
        SettingsStand.tab(SettingsScreen.Tab.SERVER);
    }

    private static int active() {
        int n = 0;
        for (Setting s : SettingsTable.onScreen(SettingsTable.SERVER)) {
            AbstractWidget w = SettingsStand.widget(s);
            if (w.active) n++;
        }
        return n;
    }

    private static String label(String id) {
        return SettingsStand.widget(SettingsStand.row(id)).getMessage().getString();
    }

    private static String word(String id, String value) {
        return Component.translatable(SettingsStand.row(id).valueKey(value)).getString();
    }

    // ---- the chat

    private static String key(Component c) {
        return c.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t ? t.getKey() : "";
    }

    private static int said(String part) {
        return (int) CHAT.stream().filter(l -> l.contains(part)).count();
    }

    private static int told(String id, String text) {
        return (int) CHAT.stream().filter(l -> l.startsWith("ntmgunfeel.settings.problem.value ") && l.contains(GameSettings.SERVER.name) && l.contains(id) && l.contains(text)).count();
    }

    // ---- the steps

    private static void check(boolean yes, String text) {
        ClientSmoke.check(yes, "сервер и клиент: " + text);
    }

    private static void seconds(int n) {
        long[] end = {0};
        SettingsStand.TODO.add(() -> {
            if (end[0] == 0) end[0] = System.nanoTime() + n * 1_000_000_000L;
            return System.nanoTime() >= end[0];
        });
    }

    // true within a minute, or said and the run ended: what follows would only fail after it
    private static void until(String what, BooleanSupplier is) {
        long[] end = {0};
        SettingsStand.TODO.add(() -> {
            if (end[0] == 0) end[0] = System.nanoTime() + 60_000_000_000L;
            if (is.getAsBoolean()) return true;
            if (System.nanoTime() < end[0]) return false;
            check(false, what + ": не дождались; экран " + SettingsStand.screen());
            SettingsStand.TODO.clear();
            put("stop");
            ClientSmoke.finish();
            return true;
        });
    }
}
