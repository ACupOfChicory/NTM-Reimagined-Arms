package acup.gunfeel.ai.pack;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import com.google.gson.JsonElement;

/**
 * Something done as a raid comes, is won or is lost ("then"): one object, { "command": "give @s hbm:ingot_steel 4" }. A
 * registry by name, as Conditions: the mod's own and other mods' ({@link #register}); the version does them ({@link Deeds}).
 */
public interface Action {
    void run(Deeds d);

    /** as the author wrote it, in short */
    String told();

    /** a kind of action by its name: reads its field and whatever else of the object is its own */
    interface Type {
        @Nullable Action read(PackReader r, String key);
    }

    /** what the version does for one player of one raid */
    interface Deeds {
        /** a command as the server's functions run them (level 2), by the player, where the player is; no word of it in the chat */
        void command(String line);

        void function(String id);

        /** text, or the game's own JSON of one */
        void message(JsonElement text);

        /** what this loot table gives, into the player's bags (what does not fit: at the feet) */
        void loot(String table);

        void tag(String name, boolean on);

        /** another raid to the same player, in so many ticks; check: only if its conditions, its cooldown and its limits let it */
        void raid(String id, long ticks, boolean check);

        /** the version's player and level, for an action of another mod's */
        Object player();

        Object level();
    }

    static void register(String name, Type type) {
        Actions.register(name, type);
    }

    static List<String> names() {
        return Actions.names();
    }

    /** what is done as it comes, as its last mob falls, as it ends otherwise (its time is up, the player is gone) */
    record Then(List<Action> start, List<Action> win, List<Action> lose) {
        static final Then NOTHING = new Then(List.of(), List.of(), List.of());

        static Then read(PackReader r, String key, PackKnown known) {
            PackReader t = r.object(key, "{ \"start\": […], \"win\": […], \"lose\": […] }");
            if (t == null) return NOTHING;
            Then out = new Then(Actions.list(t, "start", known), Actions.list(t, "win", known), Actions.list(t, "lose", known));
            t.done(true);
            return out;
        }

        /** the raids it sends for */
        List<String> raids() {
            List<String> out = new ArrayList<>();
            for (List<Action> l : List.of(start, win, lose)) for (Action a : l) if (a instanceof Actions.Next n) out.add(n.raid());
            return out;
        }
    }
}
