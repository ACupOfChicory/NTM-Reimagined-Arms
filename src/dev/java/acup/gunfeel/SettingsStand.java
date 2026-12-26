package acup.gunfeel;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

import com.mojang.blaze3d.platform.NativeImage;

import acup.gunfeel.settings.GameSettings;
import acup.gunfeel.settings.Setting;
import acup.gunfeel.settings.SettingChangePayload;
import acup.gunfeel.settings.SettingsProblem;
import acup.gunfeel.settings.SettingsStore;
import acup.gunfeel.settings.SettingsTable;
import acup.gunfeel.settings.client.SettingsScreen;
import acup.gunfeel.smoke.SmokeClouds;
import acup.gunfeel.smoke.SmokeKind;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

/**
 * runCheckClient -PsettingsStand=[dir]: the settings as a player has them, the older files not counting (the run is no
 * developer's game). The screen opened as the mods' menu opens it, a setting or two of every group clicked, the world
 * left and joined again: each is in its file and in the code that asks for it. -PsettingsAgain: another start of the
 * same game folder: everything is as it was left; the slips the job wrote into the files are told in the chat.
 * [dir]/[name].png: the tabs, the chat. The job writes the older files before the first run (OLD here says which).
 */
final class SettingsStand {
    // SettingsJoinStand clicks by the hands of this one
    static final String JOIN = System.getProperty("ntmgunfeel.settingsJoin", "");
    static final boolean ENABLED = !System.getProperty("ntmgunfeel.settingsStand", "").isBlank();
    private static final String DIR = System.getProperty("ntmgunfeel.settingsStand", JOIN);
    static final long TIMEOUT = 420_000_000_000L;
    private static final boolean AGAIN = Boolean.getBoolean("ntmgunfeel.settingsAgain");
    private static final String GUN = "hbm:gun_g3";

    // what is clicked, a value of each group; the order is the screen's
    private static final Map<String, String> PLAYER = new LinkedHashMap<>(), SERVER = new LinkedHashMap<>();
    // carried over from the older files the job wrote: cornerHud=no, hipX=3, smokeMaxClouds=0; aiVoices=0, spreadStand=9;
    // hbm\:gun_g3.hipX=3
    private static final Map<String, String> OLD = Map.of("ammoCounter", "off", "botVoices", "off");

    static {
        PLAYER.put("quality", "low");
        PLAYER.put("voxelFire", "off");
        PLAYER.put("cameraShake", "0.5");
        PLAYER.put("hitMarker", "off");
        PLAYER.put("hitVolume", "1");
        SERVER.put("damageCap", "off");
        SERVER.put("bulletSpeed", "1");
        SERVER.put("water", "ntm");
        SERVER.put("stickyNapalm", "off");
        SERVER.put("gas", "off");
        SERVER.put("prone", "off");
        SERVER.put("hitKnockback", "on");
        SERVER.put("botSkill", "veteran");
    }

    static final Deque<BooleanSupplier> TODO = new ArrayDeque<>();
    private static int wait, pending, waited;

    private SettingsStand() {
    }

    static void start() throws Exception {
        Files.createDirectories(Path.of(DIR));
        pause(40);
        run(() -> ClientSmoke.check(GameSettings.on() && !GameSettings.oldFiles(), "настройки: игра идёт как у игрока, старые файлы не читаются"));
        run(SettingsStand::hands);
        run(() -> OLD.forEach(SettingsStand::holds));
        if (AGAIN) again();
        else first();
        run(ClientSmoke::finish);
    }

    private static void first() {
        run(() -> {
            ClientSmoke.check(left(GameSettings.PLAYER) && left(GameSettings.SERVER), "настройки: о непереносимых ключах старых файлов сказано");
            // the older files are where they were, and copied
            Path config = GameSettings.config();
            try (var days = Files.list(config.resolve("ntmgunfeel/old"))) {
                Path day = days.findFirst().orElseThrow();
                for (String f : new String[] {"ntm-gunfeel.properties", "ntm-gunfeel-server.properties", "ntm-gunfeel-guns.properties"})
                    ClientSmoke.check(Files.exists(config.resolve(f)) && Files.mismatch(config.resolve(f), day.resolve(f)) == -1, "настройки: " + f + " цел и скопирован");
            } catch (java.io.IOException | RuntimeException e) {
                ClientSmoke.check(false, "настройки: копия старых файлов: " + e);
            }
        });
        shot("chat-old");
        open();
        shot("player");
        PLAYER.forEach(SettingsStand::click);
        shot("player-changed");
        tab(SettingsScreen.Tab.SERVER);
        shot("server");
        SERVER.forEach(SettingsStand::click);
        shot("server-changed");
        run(() -> show(null));
        pause(60);
        run(() -> all("после щелчков"));

        // over the wire, as from an operator's screen; and one who is none is refused
        run(() -> {
            send(new SettingChangePayload("botGrenades", "5"));
            var server = Minecraft.getInstance().getSingleplayerServer();
            server.execute(() -> {
                ServerPlayer nobody = FakePlayerFactory.getMinecraft(server.overworld());
                SettingChangePayload.handle(nobody, new SettingChangePayload("shockShells", "off"));
            });
        });
        pause(40);
        run(() -> holds("botGrenades", "5"));
        run(() -> holds("shockShells", "on"));

        leaveAndJoin();
        run(() -> all("после перезахода"));
    }

    private static void again() {
        run(() -> all("после перезапуска"));
        run(() -> holds("botGrenades", "5"));
        // the job wrote tracers = offf and bulletsPierceMachines = maybe
        run(() -> {
            slip(GameSettings.PLAYER, "tracers", "offf");
            slip(GameSettings.SERVER, "bulletsPierceMachines", "maybe");
            holds("tracers", "on");
            holds("bulletsPierceMachines", "off");
        });
        run(() -> {
            Minecraft mc = Minecraft.getInstance();
            mc.getLanguageManager().setSelected("ru_ru");
            mc.options.languageCode = "ru_ru";
            boolean[] done = {false};
            mc.reloadResourcePacks().thenRun(() -> done[0] = true);
            TODO.addFirst(() -> done[0]);
        });
        pause(40);
        // told again in Russian: the world joined anew
        leaveAndJoin();
        shot("chat-slips-ru");
        open();
        shot("player-ru");
        tab(SettingsScreen.Tab.SERVER);
        shot("server-ru");
        run(() -> scroll(9999));
        shot("server-ru-end");
        run(() -> show(null));
    }

    // ---- what is looked at

    static Setting row(String id) {
        Setting s = SettingsTable.find(SettingsTable.PLAYER, id);
        return s != null ? s : java.util.Objects.requireNonNull(SettingsTable.find(SettingsTable.SERVER, id), id);
    }

    private static SettingsStore store(Setting s) {
        return SettingsTable.PLAYER.contains(s) ? GameSettings.PLAYER : GameSettings.SERVER;
    }

    // in force, and in the file
    private static void holds(String id, String value) {
        Setting s = row(id);
        String now = store(s).get(s), file = "?";
        try {
            for (String l : Files.readAllLines(GameSettings.config().resolve(store(s).name.substring("config/".length())))) if (l.startsWith(id + " = ")) file = l.substring(id.length() + 3);
        } catch (java.io.IOException e) {
            file = e.toString();
        }
        boolean slip = store(s).problems().stream().anyMatch(p -> p.key().equals(id));
        ClientSmoke.check(now.equals(value) && (slip || file.equals(value)), "настройки: " + id + " = " + value + " (сейчас " + now + ", в файле " + file + ")");
    }

    private static void all(String when) {
        PLAYER.forEach(SettingsStand::holds);
        SERVER.forEach(SettingsStand::holds);
        Config.select(null);
        does(when, "качество", Quality.current() == Quality.LOW);
        does(when, "огонь NTM", !acup.gunfeel.fire.VoxelFire.replacing());
        does(when, "тряска", Config.cameraShake == 0.5F);
        does(when, "метка попадания", !Config.hitMarker);
        does(when, "громкость попаданий", Config.hitVolume == 1F);
        does(when, "счётчик NTM", !Config.cornerHud);
        does(when, "предел урона", !ReaimTimes.flag("damageCap", true));
        does(when, "скорость пуль", ReaimTimes.number("bulletSpeed", 0F) == 1F);
        does(when, "вода NTM", !acup.gunfeel.water.WaterSettings.ballistics() && !ReaimTimes.flag("beamWater", true));
        does(when, "напалм", !ReaimTimes.flag("stickyNapalm", true));
        does(when, "газ", !SmokeClouds.gas() && SmokeClouds.enabled(SmokeKind.SMOKE));
        does(when, "лечь", !ReaimTimes.flag("prone", true));
        does(when, "отброс", ReaimTimes.flag("gunHitKnockback", false));
        does(when, "меткость", acup.gunfeel.ai.AiSkill.current() == acup.gunfeel.ai.AiSkill.VETERAN);
        does(when, "голоса", !ReaimTimes.flag("aiVoices", true));
    }

    private static void does(String when, String what, boolean yes) {
        ClientSmoke.check(yes, "настройки " + when + ", действует: " + what);
    }

    // the older files' hipX=3, for all guns and for this one, moves nothing
    private static void hands() {
        Config.select(GUN);
        float hip = Config.hipX;
        String own = Grips.overrides(GUN).get("hipX");
        Config.select(null);
        ClientSmoke.check(hip != 3F && Config.hipX != 3F && !"3".equals(own) && Config.smokeMaxClouds > 0, "настройки: руки и числа дыма свои, старые файлы их не двигают (hipX " + hip + ")");
    }

    private static boolean left(SettingsStore s) {
        return s.problems().stream().anyMatch(p -> p.kind() == SettingsProblem.Kind.LEFT);
    }

    private static void slip(SettingsStore s, String key, String text) {
        ClientSmoke.check(s.problems().stream().anyMatch(p -> p.kind() == SettingsProblem.Kind.VALUE && p.key().equals(key) && p.text().contains("\"" + text + "\"")),
                "настройки: опечатка " + key + " = " + text + " названа");
    }

    // ---- the screen

    static Screen screen() {
        //? if >=26 {
        return Minecraft.getInstance().gui.screen();
        //?} else {
        /*return Minecraft.getInstance().screen;
        *///?}
    }

    static void show(Screen s) {
        //? if >=26 {
        Minecraft.getInstance().gui.setScreen(s);
        //?} else {
        /*Minecraft.getInstance().setScreen(s);
        *///?}
    }

    static void open() {
        run(() -> {
            var mod = ModList.get().getModContainerById("ntmgunfeel").orElseThrow();
            var factory = IConfigScreenFactory.getForMod(mod.getModInfo());
            ClientSmoke.check(factory.isPresent(), "настройки: кнопка в меню модов есть");
            show(factory.orElseThrow().createScreen(mod, null));
        });
        pause(20);
        run(() -> ClientSmoke.check(screen() instanceof SettingsScreen, "настройки: экран открыт"));
    }

    static void tab(SettingsScreen.Tab tab) {
        run(() -> {
            String name = Component.translatable("ntmgunfeel.settings.tab." + tab.name().toLowerCase(java.util.Locale.ROOT)).getString();
            for (var c : screen().children()) if (c instanceof AbstractWidget w && w.getMessage().getString().equals(name)) {
                press(w.getX() + w.getWidth() / 2.0, w.getY() + w.getHeight() / 2.0);
                return;
            }
            ClientSmoke.check(false, "настройки: вкладки " + name + " нет");
        });
        pause(20);
    }

    private static OptionsList list() {
        for (var c : screen().children()) if (c instanceof OptionsList l) return l;
        throw new IllegalStateException("no list on " + screen());
    }

    static void scroll(double to) {
        list().setScrollAmount(to);
    }

    static AbstractWidget widget(Setting s) {
        String name = Component.translatable(s.nameKey()).getString() + ": ";
        int i = 0;
        List<? extends ContainerEventHandler> rows = list().children();
        for (ContainerEventHandler e : rows) {
            for (var c : e.children()) if (c instanceof AbstractWidget w && w.getMessage().getString().startsWith(name)) {
                row = i;
                return w;
            }
            i++;
        }
        throw new IllegalStateException("no " + name);
    }

    private static int row;

    // the row brought into sight, and clicked as a hand does: a button until it says the value, a slider at its place
    static void click(String id, String value) {
        run(() -> {
            widget(row(id));
            scroll(row * 25 - 50);
        });
        pause(4);
        run(() -> {
            Setting s = row(id);
            AbstractWidget w = widget(s);
            double y = w.getY() + w.getHeight() / 2.0;
            if (s.kind == Setting.Kind.NUMBER || s.slider) {
                press(w.getX() + 4 + (w.getWidth() - 8) * (double) s.place(value) / s.steps(), y);
                return;
            }
            String want = Component.translatable(s.valueKey(value)).getString();
            for (int i = 0; i < s.values.size() && !w.getMessage().getString().endsWith(": " + want); i++) press(w.getX() + w.getWidth() / 2.0, y);
        });
        pause(3);
    }

    static void press(double x, double y) {
        Screen s = screen();
        //? if >=26 {
        var e = new net.minecraft.client.input.MouseButtonEvent(x, y, new net.minecraft.client.input.MouseButtonInfo(0, 0));
        s.mouseClicked(e, false);
        s.mouseReleased(e);
        //?} else {
        /*s.mouseClicked(x, y, 0);
        s.mouseReleased(x, y, 0);
        *///?}
    }

    static void send(SettingChangePayload p) {
        //? if >=26 {
        net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(p);
        //?} else {
        /*net.neoforged.neoforge.network.PacketDistributor.sendToServer(p);
        *///?}
    }

    // ---- the world left and joined

    private static void leaveAndJoin() {
        run(() -> {
            Minecraft mc = Minecraft.getInstance();
            //? if >=26 {
            mc.disconnectFromWorld(Component.literal("settings stand"));
            //?} else {
            /*mc.level.disconnect();
            mc.disconnect();
            mc.setScreen(new TitleScreen());
            *///?}
        });
        TODO.add(() -> Minecraft.getInstance().level == null && Minecraft.getInstance().getSingleplayerServer() == null);
        run(() -> {
            if (!(screen() instanceof TitleScreen)) show(new TitleScreen());
        });
        pause(10);
        run(() -> Minecraft.getInstance().createWorldOpenFlows().openWorld("gunfeel-smoke", () -> {
            ClientSmoke.check(false, "настройки: мир не открылся снова");
            ClientSmoke.finish();
        }));
        TODO.add(() -> Minecraft.getInstance().player != null && Minecraft.getInstance().getSingleplayerServer() != null);
        pause(60);
        run(() -> show(null));
        pause(20);
    }

    // ---- the steps

    static void run(Runnable r) {
        TODO.add(() -> {
            r.run();
            return true;
        });
    }

    static void pause(int frames) {
        TODO.add(() -> {
            if (wait == 0) wait = frames;
            return --wait == 0;
        });
    }

    static void shot(String name) {
        pause(10);
        run(() -> {
            Minecraft mc = Minecraft.getInstance();
            Path file = Path.of(DIR, name + (AGAIN ? "-again" : "") + ".png");
            pending++;
            //? if >=26 {
            net.minecraft.client.Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> write(image, file));
            //?} else {
            /*write(net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget()), file);
            *///?}
        });
        TODO.add(() -> pending == 0);
    }

    private static void write(NativeImage image, Path file) {
        try (image) {
            image.writeToFile(file);
        } catch (Exception e) {
            ClientSmoke.check(false, "настройки: кадр " + file + ": " + e);
        }
        pending--;
    }

    static void frame() {
        BooleanSupplier step = TODO.peek();
        if (step == null) return;
        // a step that never comes true ends the run by ClientSmoke's limit, and says which
        if (++waited == 6000) GunFeel.LOGGER.warn("[settings-stand] шаг стоит, осталось {}", TODO.size());
        TODO.poll();
        if (step.getAsBoolean()) waited = 0;
        else TODO.addFirst(step);
    }
}
