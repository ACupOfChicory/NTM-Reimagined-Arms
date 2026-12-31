package acup.ntmarms.ai.pack;

import static acup.ntmarms.ai.pack.PackFixture.only;
import static acup.ntmarms.ai.pack.PackFixture.raid;
import static acup.ntmarms.ai.pack.PackFixture.with;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonElement;

// What has a raid looked at ("on") and what follows it ("then"), read and told of as the conditions are.
class RaidFieldsTest {
    private record Did(String event, Map<String, Set<String>> what) implements Trigger.Happening {
        @Override
        public boolean is(String field, String id) {
            return what.getOrDefault(field, Set.of()).contains(id);
        }
    }

    private static String bad(String fields) {
        return only(with("bot_raid", "x", "{ \"groups\": [\"example:night_patrol\"], " + fields + " }"));
    }

    @Test
    void withNoEventNamedItIsLookedAtFromTimeToTime() {
        BotRaid r = raid("");
        assertTrue(r.timed());
        assertFalse(r.at(new Did("wake", Map.of())));
    }

    @Test
    void anEventIsNarrowedByItsFields() {
        BotRaid r = raid("\"on\": [\"wake\", { \"event\": \"kill\", \"entity\": [\"zombie\", \"#minecraft:raiders\"], \"faction\": \"rangers\" }]");
        assertFalse(r.timed());
        assertTrue(r.at(new Did("wake", Map.of())));
        assertFalse(r.at(new Did("death", Map.of())));
        assertTrue(r.at(new Did("kill", Map.of("entity", Set.of("#minecraft:raiders"), "faction", Set.of("mypack:rangers")))));
        assertFalse(r.at(new Did("kill", Map.of("entity", Set.of("#minecraft:raiders")))), "its other field too");
        assertFalse(r.at(new Did("kill", Map.of("entity", Set.of("minecraft:cow"), "faction", Set.of("mypack:rangers")))));
        // each event has its fields, any id will do where none is named
        for (String e : Trigger.names()) if (!e.equals(Trigger.INTERVAL) && !e.equals("quest")) assertTrue(raid("\"on\": \"" + e + "\"").at(new Did(e, Map.of())), e);
        r = raid("\"on\": { \"event\": \"quest\", \"quest\": \"0A1B2C3D4E5F6071\" }");
        assertTrue(r.at(new Did("quest", Map.of("quest", Set.of("0A1B2C3D4E5F6071")))));
        assertEquals("error: bot_raid/x.json, on: expected { \"event\": \"quest\", \"quest\": \"<the quest's id>\" }", bad("\"on\": \"quest\""));
        r = raid("\"on\": { \"event\": \"raid_won\", \"raid\": \"first_wave\" }");
        assertTrue(r.at(new Did("raid_won", Map.of("raid", Set.of("mypack:first_wave")))));
    }

    @Test
    void anEventNobodyKnowsIsTold() {
        assertTrue(bad("\"on\": \"kil\"").startsWith("error: bot_raid/x.json, on: there is no such event (did you mean \"kill\"?); the events: advancement, "));
        assertEquals("error: bot_raid/x.json, on[1].entty: unknown field (did you mean \"entity\"?); the fields here: entity, event, faction",
                bad("\"on\": [\"wake\", { \"event\": \"kill\", \"entty\": \"zombie\" }]"));
    }

    @Test
    void whatFollowsIsDoneInTurn() {
        BotRaid r = raid("\"then\": { \"start\": [ { \"message\": \"They come!\" }, { \"add_tag\": \"hunted\" } ],"
                + " \"win\": [ { \"command\": \"/give @s hbm:ingot_steel 4\" }, { \"loot\": \"reward\" }, { \"function\": \"example:won\" }, { \"remove_tag\": \"hunted\" },"
                + " { \"raid\": \"example:fallout_siege\", \"after_seconds\": 30, \"check\": true } ], \"lose\": { \"raid\": \"x\" } }");
        assertEquals(List.of("message \"They come!\"", "tag hunted"), done(r.then().start()));
        assertEquals(List.of("command give @s hbm:ingot_steel 4", "loot mypack:reward", "function example:won", "no tag hunted", "raid example:fallout_siege in 600 checked"),
                done(r.then().win()));
        assertEquals(List.of("raid mypack:x in 0"), done(r.then().lose()));
        assertEquals(List.of("example:fallout_siege", "mypack:x"), r.then().raids());
    }

    private static List<String> done(List<Action> all) {
        List<String> out = new ArrayList<>();
        Action.Deeds d = new Action.Deeds() {
            @Override public void command(String line) { out.add("command " + line); }
            @Override public void function(String id) { out.add("function " + id); }
            @Override public void message(JsonElement text) { out.add("message " + text); }
            @Override public void loot(String table) { out.add("loot " + table); }
            @Override public void tag(String name, boolean on) { out.add((on ? "tag " : "no tag ") + name); }
            @Override public void raid(String id, long ticks, boolean check) { out.add("raid " + id + " in " + ticks + (check ? " checked" : "")); }
            @Override public Object player() { return out; }
            @Override public Object level() { return out; }
        };
        for (Action a : all) a.run(d);
        return out;
    }

    @Test
    void anActionNobodyKnowsIsTold() {
        assertEquals("error: bot_raid/x.json, then.win[0]: names no action (did you mean \"command\"?); the actions: add_tag, command, function, loot, message, raid, remove_tag",
                bad("\"then\": { \"win\": [ { \"comand\": \"say hi\" } ] }"));
        assertEquals("error: bot_raid/x.json, then.win[0]: is two actions, command and loot: write each as an object of its own",
                bad("\"then\": { \"win\": [ { \"command\": \"say hi\", \"loot\": \"reward\" } ] }"));
        assertEquals("warning: bot_raid/x.json, then: there is no raid mypack:second_wave", bad("\"then\": { \"lose\": { \"raid\": \"second_wave\" } }"));
    }
}
