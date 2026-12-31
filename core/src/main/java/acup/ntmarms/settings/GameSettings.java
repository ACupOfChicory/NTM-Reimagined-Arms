package acup.ntmarms.settings;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;

import org.jspecify.annotations.Nullable;

import acup.ntmarms.Config;
import acup.ntmarms.GameDirs;
import acup.ntmarms.Grips;
import acup.ntmarms.ModLog;
import acup.ntmarms.ReaimTimes;
import acup.ntmarms.RecoilPresets;

/**
 * The settings files, config/ntmarms/player.properties and server.properties, and whether the mod goes by them. A
 * version whose entry point calls {@link #start} does: what is not in {@link SettingsTable} is the mod's own there,
 * whatever the older files (config/ntmarms*.properties) say. In a developer's game the older files still count, on
 * top of these: the editors write them, and the stands. A version that never calls it goes by the older files alone.
 */
public final class GameSettings {
    /** the folder in config/ */
    public static final String DIR = "ntmarms";
    /** the fire's sliders (F10), one of the older files: a developer's game reads and writes it, the players' has their numbers in the code */
    public static final String FIRE_TUNE = "ntmarms-fire-tune.txt";

    private enum Mode {
        /** the older files only */
        OLD,
        /** the players' game: these files only */
        RELEASE,
        /** these files, the older ones on top */
        DEV
    }

    private static final String AGAIN = "Read again while the game runs. A value that does not fit is named in the chat, and the default counts.";

    public static final SettingsStore PLAYER = new SettingsStore("player.properties", SettingsTable.PLAYER,
            "NTM Reimagined Arms: your own settings. In the game: Mods, NTM Reimagined Arms, Config.", AGAIN);
    public static final SettingsStore SERVER = new SettingsStore("server.properties", SettingsTable.SERVER,
            "NTM Reimagined Arms: the server's settings; every player on it gets them. In your own worlds and on a server you",
            "run they are in the game too: Mods, NTM Reimagined Arms, Config, Server.", AGAIN);

    private static volatile Mode mode = Mode.OLD;
    private static volatile Path config;

    private GameSettings() {
    }

    /**
     * The version's entry point, before anything reads a setting: the files in this config folder count from now on,
     * made when they are not there out of the older ones. {@code dev}: a developer's game. {@code client}: it has a
     * player.
     */
    public static synchronized void start(Path folder, boolean dev, boolean client) {
        config = folder;
        mode = dev ? Mode.DEV : Mode.RELEASE;
        Path ours = folder.resolve(DIR);
        try {
            // the developer's older files count themselves
            if (client) {
                Map<String, Function<String, @Nullable String>> guns = new LinkedHashMap<>();
                guns.put(Grips.FILE, Grips::codeValue);
                guns.put(RecoilPresets.FILE, RecoilPresets::codeValue);
                PLAYER.open(ours, dev ? null : new OldSettings(folder, ours, Config::codeValue, Config.FILE, guns, FIRE_TUNE));
            }
            SERVER.open(ours, dev ? null : new OldSettings(folder, ours, ReaimTimes::codeValue, ReaimTimes.FILE, Collections.emptyMap()));
        } catch (RuntimeException e) {
            // the defaults count
            ModLog.LOGGER.error("Could not start the settings", e);
        }
    }

    /** back to a version that never started them (the tests') */
    static synchronized void stop() {
        mode = Mode.OLD;
        config = null;
        PLAYER.close();
        SERVER.close();
    }

    /**
     * An operator's screen ({@code who}'s) asks for this value of a server's setting. False: no setting of the screen's, or
     * no value of it (the screen of the same build sends none such), and nothing is done. {@code failed} hears when the file
     * does not take it: it counts till the game ends all the same.
     */
    public static boolean ask(String who, String id, String value, Consumer<SettingsProblem> failed) {
        Setting s = SettingsTable.find(SettingsTable.SERVER, id);
        String v = s == null || !s.screen ? null : s.parse(value);
        if (v == null) return false;
        try {
            SERVER.set(s, v);
            ModLog.LOGGER.info("{} set {} = {}", who, s.id, v);
        } catch (IOException | RuntimeException e) {
            ModLog.LOGGER.warn("Could not write {}", SERVER.name, e);
            failed.accept(SettingsProblem.unwritten(SERVER.name, s, e));
        }
        return true;
    }

    /** the settings files here count */
    public static boolean on() {
        return mode != Mode.OLD;
    }

    /** the older files count: alone, or on top in a developer's game */
    public static boolean oldFiles() {
        return mode != Mode.RELEASE;
    }

    /** the game's config folder */
    public static Path config() {
        Path c = config;
        return c != null ? c : GameDirs.get().config();
    }
}
