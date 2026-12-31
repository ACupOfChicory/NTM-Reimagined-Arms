package acup.ntmarms.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import acup.ntmarms.Quality;
import acup.ntmarms.ReaimTimes;
import acup.ntmarms.ServerSettings;

/** The screen without its widgets, an operator's word on the server, and what is told of a file, against 26.2's code before it. */
class SettingsViewTest {
    @TempDir
    Path config;

    private final List<String> sent = new ArrayList<>();
    private final List<SettingsProblem> failed = new ArrayList<>();
    private final SettingsView.Game game = new SettingsView.Game() {
        @Override
        public void send(String id, String value) {
            sent.add(id + "=" + value);
        }

        @Override
        public void failed(SettingsProblem problem) {
            failed.add(problem);
        }
    };

    @AfterEach
    void asItWas() {
        ServerSettings.useRemote(null);
        SettingsGame.end();
    }

    private SettingsView view(boolean server, SettingsView.Side side) {
        return new SettingsView(server, side, game);
    }

    private static Setting server(String id) {
        return SettingsTable.find(SettingsTable.SERVER, id);
    }

    @Test
    void onesOwnGameWritesItsFiles() throws Exception {
        SettingsGame.start(config, false);
        Setting guns = server("moreGuns"), quality = SettingsTable.find(SettingsTable.PLAYER, "quality");
        SettingsView v = view(true, SettingsView.Side.OWN);
        assertEquals("off", v.value(guns));
        v.change(guns, SettingsView.after(guns, v.value(guns)));
        assertEquals("on", v.value(guns));
        assertTrue(Files.readString(config.resolve("ntmarms/server.properties")).contains("\nmoreGuns = on\n"));
        // the player's own page does not ask whose server it is
        SettingsView own = view(false, SettingsView.Side.GUEST);
        assertTrue(own.mayChange());
        own.change(quality, "low");
        assertEquals(Quality.LOW, Quality.now());
        assertEquals(List.of(), sent);
        assertEquals(List.of(), failed);
    }

    @Test
    void anOperatorAsksAndAGuestLooks() {
        SettingsGame.start(config, false);
        Setting guns = server("moreGuns");
        ServerSettings.useRemote(new ServerSettings.Snapshot("", Map.of(ReaimTimes.SETTING + "moreGuns", "on"), Map.of(), ""));
        for (SettingsView.Side side : new SettingsView.Side[] {SettingsView.Side.OPERATOR, SettingsView.Side.GUEST}) {
            SettingsView v = view(true, side);
            assertEquals("on", v.value(guns), "the server's, not this game's");
            assertEquals(server("anticheat").def, v.value(server("anticheat")), "what the server does not say is at the default");
            assertEquals(side != SettingsView.Side.GUEST, v.mayChange());
            v.change(guns, "off");
        }
        assertEquals(List.of("moreGuns=off"), sent);
        assertEquals("off", GameSettings.SERVER.get(guns), "this game's file is as it was");
    }

    @Test
    void aSliderIsWrittenWhenTheHandRests() {
        SettingsView v = view(true, SettingsView.Side.OPERATOR);
        Setting guns = server("moreGuns");
        v.slid(guns, "off");
        for (int i = 0; i < 4; i++) v.tick();
        v.slid(guns, "on");
        for (int i = 0; i < 4; i++) v.tick();
        assertEquals(List.of(), sent);
        v.tick();
        assertEquals(List.of("moreGuns=on"), sent);
        for (int i = 0; i < 20; i++) v.tick();
        v.slid(guns, "off");
        v.close();
        assertEquals(List.of("moreGuns=on", "moreGuns=off"), sent);
    }

    @Test
    void aButtonGoesRound() {
        for (List<Setting> table : List.of(SettingsTable.PLAYER, SettingsTable.SERVER)) for (Setting s : SettingsTable.onScreen(table)) {
            if (s.values.isEmpty()) continue;
            // 26.2's counter
            int at = s.values.indexOf(s.def);
            String now = s.def;
            for (int i = 0; i < 7; i++) {
                at = (at + 1) % s.values.size();
                now = SettingsView.after(s, now);
                assertEquals(s.values.get(at), now, s.id);
            }
        }
    }

    @Test
    void theServerTakesOnlyWhatTheScreenHas() {
        SettingsGame.start(config, false);
        assertFalse(GameSettings.ask("someone", "noSuchSetting", "on", failed::add));
        assertFalse(GameSettings.ask("someone", "moreGuns", "perhaps", failed::add));
        for (Setting s : SettingsTable.SERVER) if (!s.screen) assertFalse(GameSettings.ask("someone", s.id, s.def, failed::add), s.id);
        assertEquals("off", GameSettings.SERVER.get(server("moreGuns")));
        assertTrue(GameSettings.ask("someone", "moreGuns", "yes", failed::add));
        assertEquals("on", GameSettings.SERVER.get(server("moreGuns")));
        assertEquals(List.of(), failed);
    }

    // 26.2's own code before SettingsNews
    private static final class Before {
        List<SettingsProblem> told = List.of();

        List<SettingsProblem> next() {
            List<SettingsProblem> now = GameSettings.SERVER.problems(), said = new ArrayList<>();
            if (now.equals(told)) return said;
            for (SettingsProblem s : now) if (!told.contains(s)) said.add(s);
            told = now;
            return said;
        }
    }

    @Test
    void whatIsWrongIsToldAsBefore() throws Exception {
        SettingsGame.start(config, false);
        Path file = config.resolve("ntmarms/server.properties");
        String good = Files.readString(file);
        String[] slips = {"moreGuns = perhaps\n", "noSuchSetting = 1\n", "a line of nothing\n", "anticheat = maybe\n"};
        SettingsNews news = new SettingsNews(GameSettings.SERVER);
        Before before = new Before();
        Random random = new Random(5);
        int told = 0;
        for (int i = 0; i < 200; i++) {
            StringBuilder text = new StringBuilder(good);
            for (String s : slips) if (random.nextInt(3) == 0) text.append(s);
            Files.writeString(file, text.toString());
            Files.setLastModifiedTime(file, FileTime.fromMillis(2_000_000_000_000L + i * 5000L));
            GameSettings.SERVER.poll();
            int what = random.nextInt(12);
            if (what == 0) {
                news.forget();
                before.told = List.of();
            } else if (what == 1) {
                news.heard();
                before.told = GameSettings.SERVER.problems();
            }
            List<SettingsProblem> want = before.next();
            assertEquals(want, news.next());
            told += want.size();
            assertEquals(List.of(), news.next(), "once");
        }
        assertTrue(told > 50, told + " told");
    }
}
