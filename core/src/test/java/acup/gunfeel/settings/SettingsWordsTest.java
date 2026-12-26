package acup.gunfeel.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import com.google.gson.Gson;
import com.google.gson.JsonObject;

/** The table's words elsewhere: the language files' and the README's are the same settings. */
class SettingsWordsTest {
    private static final Path README = Path.of("README.md");
    private static final String FROM = "<!-- made from the table in SettingsTable: PIN_UPDATE=1 ./gradlew test writes it again -->\n", TO = "<!-- the table's end -->\n";

    private static Map<String, String> lang(String code) throws IOException {
        JsonObject o = new Gson().fromJson(Files.readString(Path.of("src/main/resources/assets/ntmgunfeel/lang/" + code + ".json")), JsonObject.class);
        Map<String, String> out = new TreeMap<>();
        o.entrySet().forEach(e -> {
            if (e.getKey().startsWith("ntmgunfeel.setting")) out.put(e.getKey(), e.getValue().getAsString());
        });
        return out;
    }

    // what the table alone tells: its English is the file's, so the screen and the settings' file say the same
    private static Map<String, String> table() {
        Map<String, String> out = new TreeMap<>();
        for (Setting s : SettingsTableTest.all()) {
            if (!s.ready || !s.screen) continue;
            out.put(s.groupKey(), s.group);
            out.put(s.nameKey(), s.name);
            out.put(s.aboutKey(), s.about);
        }
        return out;
    }

    @Test
    void theScreensWords() throws IOException {
        Map<String, String> en = lang("en_us"), ru = lang("ru_ru"), table = table();
        assertEquals(en.keySet(), ru.keySet());
        table.forEach((k, v) -> assertEquals(v, en.get(k), k));
        // none of a setting that is gone, or that is not there yet
        for (String k : en.keySet()) if (k.startsWith("ntmgunfeel.setting.") || k.startsWith("ntmgunfeel.settings.group.")) assertTrue(table.containsKey(k), k);
        TreeSet<String> words = new TreeSet<>();
        for (Setting s : SettingsTableTest.all()) if (s.ready) for (String v : s.values) words.add(s.valueKey(v));
        for (String k : en.keySet()) if (k.startsWith("ntmgunfeel.settings.value.")) assertTrue(words.remove(k), k);
        assertEquals(new TreeSet<>(), words, "values without a word");
        for (String k : table.keySet()) {
            assertTrue(Pattern.compile("[а-яё]").matcher(ru.get(k)).find(), k + ": " + ru.get(k));
            assertNotEquals(en.get(k), ru.get(k), k);
        }
    }

    // the chat's sentence is the log's
    @Test
    void theProblemsWords() throws IOException {
        Map<String, String> en = lang("en_us"), ru = lang("ru_ru");
        Setting s = SettingsTable.SERVER.get(0);
        for (SettingsProblem p : List.of(SettingsProblem.value("f", 3, s, "x"), SettingsProblem.unknown("f", 3, "a", null), SettingsProblem.unknown("f", 3, "a", "b"),
                new SettingsProblem(SettingsProblem.Kind.LINE, "f", 3, "", "x", "", ""), new SettingsProblem(SettingsProblem.Kind.FILE, "f", 0, "", "why", "", ""),
                new SettingsProblem(SettingsProblem.Kind.LEFT, "f", 0, "", "5", "there", ""))) {
            assertEquals(p.text(), String.format(en.get(p.langKey()), p.args()));
            for (Object a : List.of("f", p.text().contains("3") ? "3" : "f")) assertTrue(String.format(ru.get(p.langKey()), p.args()).contains(a.toString()), p.langKey());
        }
    }

    private static String readme(List<Setting> table) {
        StringBuilder b = new StringBuilder("| Setting | Default | Values | What it does |\n| --- | --- | --- | --- |\n");
        for (Setting s : SettingsTable.shown(table)) {
            String values = s.kind == Setting.Kind.NUMBER ? s.expected() : "`" + String.join("`, `", s.values) + "`";
            b.append("| `").append(s.id).append("` | `").append(s.def).append("` | ").append(values).append(" | ").append(s.name).append(". ").append(s.about).append(s.screen ? "" : " Only in the file.").append(" |\n");
        }
        return b.toString();
    }

    @Test
    void theReadmesTables() throws IOException {
        String text = Files.readString(README), want = text;
        int at = 0;
        for (List<Setting> table : List.of(SettingsTable.PLAYER, SettingsTable.SERVER)) {
            int from = want.indexOf(FROM, at), to = want.indexOf(TO, from);
            assertTrue(from >= 0 && to > from, "the README's mark");
            want = want.substring(0, from) + FROM + "\n" + readme(table) + "\n" + want.substring(to);
            at = want.indexOf(TO, from) + 1;
        }
        if (System.getenv("PIN_UPDATE") != null) Files.writeString(README, want);
        else assertEquals(want, text);
    }
}
