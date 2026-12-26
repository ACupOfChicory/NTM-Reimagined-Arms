package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.File;
import java.lang.reflect.Field;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import acup.gunfeel.settings.GameSettings;
import acup.gunfeel.settings.SettingsTable;
import net.neoforged.fml.loading.FMLPaths;

/**
 * The server's settings files as its owner may leave them, down to what a player who joins is sent: the real files, the
 * real payload. In a loader of its own: the rules and the settings are statics, read from this test's folder.
 */
class ServerSettingsFilesTest {
    @TempDir
    Path config;

    // comments and one rule written in an old Windows editor: the rules that can be read count, on the server and at
    // the players', and the other files' settings reach them
    @Test
    void aRuleFileInWindows1251HoldsNothingElseUp() throws Exception {
        Files.write(config.resolve(BulletRuleText.FILE), String.join("\r\n",
                "# Правила сервера: лёд",
                "break minecraft:ice instant # лёд ломается сразу",
                "break minecraft:лёд instant",
                "break minecraft:melon hits 3").getBytes(Charset.forName("windows-1251")));
        Files.writeString(config.resolve(ReaimTimes.FILE), "bulletSpeed = 1.6\n");
        Map<String, String> got = run();
        assertEquals("[minecraft:ice], [minecraft:melon]", got.get("rules"));
        assertEquals("[minecraft:ice], [minecraft:melon]", got.get("sentRules"));
        assertEquals("1.6", got.get("sentSpeed"));
    }

    // a rule file that cannot be read at all (a folder in its place): the rest goes out all the same
    @Test
    void aRuleFileThatDoesNotReadHoldsNothingElseUp() throws Exception {
        Files.createDirectory(config.resolve(BulletRuleText.FILE));
        Files.writeString(config.resolve(ReaimTimes.FILE), "bulletSpeed = 1.6\n", StandardCharsets.UTF_8);
        Map<String, String> got = run();
        assertEquals("", got.get("sentRules"));
        assertEquals("1.6", got.get("sentSpeed"));
    }

    // the settings' file reaches the players the same way: the keys the code reads, and what their screen shows
    @Test
    void theSettingsFileReachesThePlayers() throws Exception {
        Files.createDirectories(config.resolve("ntmgunfeel"));
        Files.writeString(config.resolve("ntmgunfeel/server.properties"), "bulletSpeed = 2.5\nprone = no\n");
        Files.writeString(config.resolve(ReaimTimes.FILE), "bulletSpeed = 1\n");
        Map<String, String> got = run("start");
        assertEquals("2.5", got.get("sentSpeed"));
        assertEquals("false", got.get("sentProne"));
        assertEquals("off", got.get("sentPronesSetting"));
        assertEquals("true", got.get("newsAfterAChange"));
    }

    private Map<String, String> run() throws Exception {
        return run("");
    }

    private Map<String, String> run(String how) throws Exception {
        Thread t = Thread.currentThread();
        ClassLoader was = t.getContextClassLoader();
        List<URL> path = new ArrayList<>();
        for (String p : System.getProperty("java.class.path").split(File.pathSeparator)) path.add(new File(p).toURI().toURL());
        try (var loader = new URLClassLoader(path.toArray(URL[]::new), ClassLoader.getPlatformClassLoader())) {
            t.setContextClassLoader(loader);
            var m = Class.forName(Server.class.getName(), true, loader).getDeclaredMethod("run", Path.class, String.class);
            m.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<String, String> out = (Map<String, String>) m.invoke(null, config, how);
            return out;
        } finally {
            t.setContextClassLoader(was);
        }
    }

    /** Runs in the test's own loader: its own copy of every class. */
    static final class Server {
        static Map<String, String> run(Path config, String how) throws Exception {
            for (Object p : FMLPaths.class.getEnumConstants())
                for (Field f : FMLPaths.class.getDeclaredFields()) if (f.getType() == Path.class) {
                    f.setAccessible(true);
                    f.set(p, config);
                }
            if (how.equals("start")) GameSettings.start(config, false, false);
            Map<String, String> out = new TreeMap<>();
            out.put("rules", rules(BulletRuleText.load().stream().filter(r -> r.kind().equals("break")).toList().reversed().stream().limit(2).toList().reversed()));
            byte[] p = ServerSettingsPack.FILES.current();
            assertNotNull(p, "nothing at all is sent to the players");
            ServerSettings.Snapshot s = ServerSettings.decode(p);
            out.put("sentRules", rules(BulletRuleText.parse(s.bullets().lines().toList())));
            out.put("sentSpeed", s.server().get("bulletSpeed"));
            if (!how.equals("start")) return out;
            out.put("sentProne", s.server().get("prone"));
            out.put("sentPronesSetting", s.server().get(ReaimTimes.SETTING + "prone"));
            ServerSettingsPack.FILES.news();
            boolean quiet = ServerSettingsPack.FILES.news() == null;
            GameSettings.SERVER.set(java.util.Objects.requireNonNull(SettingsTable.find(SettingsTable.SERVER, "prone")), "on");
            out.put("newsAfterAChange", String.valueOf(quiet && ServerSettingsPack.FILES.news() != null));
            return out;
        }

        private static String rules(List<BulletRuleText.Rule> rules) {
            return String.join(", ", rules.stream().map(r -> r.selectors().toString()).toList());
        }
    }
}
