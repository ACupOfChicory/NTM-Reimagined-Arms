package acup.ntmarms.settings;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import acup.ntmarms.Config;
import acup.ntmarms.ModLog;
import acup.ntmarms.Quality;
import acup.ntmarms.ReaimTimes;
import acup.ntmarms.ServerSettings;

/**
 * What the settings' screen of any version shows and does, without its widgets: whose settings are on it, what each is at,
 * who may change it and where a change goes. The server's settings are this game's own file in a world of one's own, and
 * the server's to change on a server: an operator asks it, everyone else looks.
 */
public final class SettingsView {
    /** whose the server's settings on the screen are */
    public enum Side {
        /** this game's: a world of one's own, or none yet */
        OWN,
        /** the server's, for an operator of it */
        OPERATOR,
        /** the server's, to look at */
        GUEST
    }

    /** the game the screen is in */
    public interface Game {
        /** an operator's change, to the server (it asks again who it is: GameSettings.ask) */
        void send(String id, String value);

        /** the file did not take a change: to the player, if there is one */
        void failed(SettingsProblem problem);
    }

    /** game ticks a slider's handle rests before its value is written: not at every pixel */
    static final int REST = 5;

    /** the page of the server's settings, else the player's own */
    public final boolean server;
    public final Side side;
    private final Game game;
    private final Map<Setting, String> moved = new LinkedHashMap<>();
    private int rest;

    public SettingsView(boolean server, Side side, Game game) {
        this.server = server;
        this.side = side;
        this.game = game;
    }

    private SettingsStore store() {
        return server ? GameSettings.SERVER : GameSettings.PLAYER;
    }

    /** the rows, group by group */
    public List<Setting> rows() {
        return SettingsTable.onScreen(store().table());
    }

    public boolean mayChange() {
        return !server || side != Side.GUEST;
    }

    /** what it is at, as the file spells it */
    public String value(Setting s) {
        if (!server || side == Side.OWN) return store().get(s);
        ServerSettings.Snapshot remote = ServerSettings.remote();
        String v = remote == null ? null : s.parse(remote.server().get(ReaimTimes.SETTING + s.id));
        return v == null ? s.def : v;
    }

    /** the value a button at {@code now} goes to */
    public static String after(Setting s, @Nullable String now) {
        return s.values.get((s.values.indexOf(now) + 1) % s.values.size());
    }

    /** from now on it is at {@code value} */
    public void change(Setting s, String value) {
        if (!mayChange()) return;
        if (server && side != Side.OWN) {
            game.send(s.id, value);
            return;
        }
        try {
            // the quality has more to it than its word in the file
            if (s.id.equals("quality")) Quality.choose(Quality.of(value));
            else store().set(s, value);
        } catch (IOException | RuntimeException e) {
            // it counts till the game ends all the same
            ModLog.LOGGER.warn("Could not write {}", store().name, e);
            game.failed(SettingsProblem.unwritten(store().name, s, e));
        }
        Config.soon();
    }

    /** its slider's handle is moved there: a change once it rests */
    public void slid(Setting s, String value) {
        moved.put(s, value);
        rest = 0;
    }

    /** a game tick with the screen open */
    public void tick() {
        if (!moved.isEmpty() && ++rest >= REST) write();
    }

    /** the screen is gone */
    public void close() {
        write();
    }

    private void write() {
        for (Map.Entry<Setting, String> e : moved.entrySet()) change(e.getKey(), e.getValue());
        moved.clear();
    }
}
