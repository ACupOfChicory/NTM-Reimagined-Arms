package acup.ntmarms.ai.pack;

import org.jspecify.annotations.Nullable;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import acup.ntmarms.ai.AiProfile;
import acup.ntmarms.ai.AiSkill;

/**
 * What an AI mob was made by, kept on the mob as one line of text, so it is the same bot when its chunk or its world is
 * loaded again, whatever the author's files say by then: its group and tier, its side, its raid, and its own skill and
 * senses. Its rounds, grenades, role and gear are on the mob themselves.
 *
 * @param group  its group's id, null: taken with no group (its own tier's, or none)
 * @param side   BotGroup.side, null: no side
 * @param raid   the number of the raid it came with (RaidBook), 0: none
 * @param leader the one named the group's commander
 */
public record BotMark(@Nullable String group, @Nullable String tier, @Nullable String side, int raid, boolean leader, @Nullable AiSkill skill,
        BotKit.Senses senses) {

    public BotMark {
        if (senses == null) senses = BotKit.Senses.NONE;
    }

    public AiProfile profile() {
        return senses.over(AiProfile.SOLDIER);
    }

    public String write() {
        JsonObject o = new JsonObject();
        if (group != null) o.addProperty("group", group);
        if (tier != null) o.addProperty("tier", tier);
        if (side != null) o.addProperty("side", side);
        if (raid != 0) o.addProperty("raid", raid);
        if (leader) o.addProperty("leader", true);
        if (skill != null) o.addProperty("skill", skill.name());
        if (senses.viewRange() != null) o.addProperty("view_range", senses.viewRange());
        if (senses.fov() != null) o.addProperty("fov", senses.fov());
        if (senses.hearing() != null) o.addProperty("hearing", senses.hearing());
        if (senses.reaction() != null) o.addProperty("reaction", senses.reaction());
        if (senses.hold() != null) o.addProperty("hold", senses.hold());
        if (senses.search() != null) o.addProperty("search", senses.search());
        return o.toString();
    }

    /** null: none there, or one that cannot be read (the mob is then one with no group) */
    public static @Nullable BotMark read(@Nullable String text) {
        if (text == null || text.isEmpty()) return null;
        try {
            JsonObject o = new JsonParser().parse(text).getAsJsonObject();
            return new BotMark(string(o, "group"), string(o, "tier"), string(o, "side"), o.has("raid") ? o.get("raid").getAsInt() : 0,
                    o.has("leader") && o.get("leader").getAsBoolean(), o.has("skill") ? BotKit.skill(o.get("skill").getAsString()) : null,
                    new BotKit.Senses(number(o, "view_range"), number(o, "fov"), number(o, "hearing"), whole(o, "reaction"), whole(o, "hold"), whole(o, "search")));
        } catch (JsonParseException | IllegalStateException | UnsupportedOperationException | NumberFormatException e) {
            return null;
        }
    }

    private static @Nullable String string(JsonObject o, String key) {
        return o.has(key) ? o.get(key).getAsString() : null;
    }

    private static @Nullable Double number(JsonObject o, String key) {
        return o.has(key) ? o.get(key).getAsDouble() : null;
    }

    private static @Nullable Integer whole(JsonObject o, String key) {
        return o.has(key) ? o.get(key).getAsInt() : null;
    }
}
