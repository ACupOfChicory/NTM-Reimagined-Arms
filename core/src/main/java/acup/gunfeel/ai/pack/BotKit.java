package acup.gunfeel.ai.pack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.jspecify.annotations.Nullable;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import acup.gunfeel.GameRandom;
import acup.gunfeel.ai.AiAmmo;
import acup.gunfeel.ai.AiKit;
import acup.gunfeel.ai.AiProfile;
import acup.gunfeel.ai.AiRole;
import acup.gunfeel.ai.AiSkill;

/**
 * What one AI mob is given and how it fights, as an author writes it: a tier's fields, any of which a group's member may
 * write over. null: the file does not say, so what is under it counts (the member's tier, then the server's settings).
 *
 * @param weapons    one of these by weight; null: the gun the mob has
 * @param armor      by slot head to feet: an item's id, "" for an empty slot, null for one left as it is
 * @param magazines  the rounds besides the gun's, in magazines; {@link AiAmmo#INFINITE}: endless
 * @param health     times its own health
 * @param dropChance the chance that what it was given drops as it dies
 * @param role       {@link AiRole}'s name
 */
public record BotKit(@Nullable AiSkill skill, @Nullable List<Weapon> weapons, @Nullable String @Nullable [] armor, @Nullable Integer magazines,
        @Nullable Integer grenades, @Nullable Integer smokes, @Nullable Double health, @Nullable Double dropChance, @Nullable String role,
        Senses senses) {
    public static final BotKit NONE = new BotKit(null, null, null, null, null, null, null, null, null, Senses.NONE);

    /** a gun, the round it loads by the balance's name (null: the gun's own first) */
    public record Weapon(String item, double weight, @Nullable String ammo) {
    }

    /** how it sees, hears and remembers, over the soldier's {@link AiProfile}; ticks and blocks as there */
    public record Senses(@Nullable Double viewRange, @Nullable Double fov, @Nullable Double hearing, @Nullable Integer reaction, @Nullable Integer hold,
            @Nullable Integer search) {
        public static final Senses NONE = new Senses(null, null, null, null, null, null);

        public AiProfile over(AiProfile p) {
            if (equals(NONE)) return p;
            return new AiProfile(or(viewRange, p.viewRange()), or(fov, p.fov()), or(hearing, p.hearing()), or(reaction, p.reaction()), p.reactionFar(),
                    or(hold, p.hold()), or(search, p.search()), p.forget(), p.searchSpeed(), p.period());
        }

        Senses over(Senses u) {
            return new Senses(or(viewRange, u.viewRange), or(fov, u.fov), or(hearing, u.hearing), or(reaction, u.reaction), or(hold, u.hold), or(search, u.search));
        }
    }

    private static <T> T or(@Nullable T mine, T under) {
        return mine != null ? mine : under;
    }

    /** this one's fields, those of what is under it where this says nothing */
    public BotKit over(BotKit u) {
        return new BotKit(or(skill, u.skill), or(weapons, u.weapons), or(armor, u.armor), or(magazines, u.magazines), or(grenades, u.grenades),
                or(smokes, u.smokes), or(health, u.health), or(dropChance, u.dropChance), or(role, u.role), senses.over(u.senses));
    }

    /** one of its weapons by weight; null: the kit names none */
    public @Nullable Weapon weapon(GameRandom rng) {
        if (weapons == null) return null;
        double all = 0;
        for (Weapon w : weapons) all += w.weight;
        double at = rng.nextDouble() * all;
        for (Weapon w : weapons) {
            at -= w.weight;
            if (at < 0) return w;
        }
        return weapons.get(weapons.size() - 1);
    }

    static final List<String> SKILLS = List.of("recruit", "regular", "veteran");

    /** the skill of this name, null for no such */
    public static @Nullable AiSkill skill(String name) {
        return SKILLS.contains(name) ? AiSkill.of(name) : null;
    }

    static List<String> roles() {
        List<String> out = new ArrayList<>();
        for (AiRole r : AiRole.values()) out.add(r.name().toLowerCase(Locale.ROOT));
        return out;
    }

    static BotKit read(PackReader r, PackKnown known) {
        AiSkill skill = r.word("skill", SKILLS, BotKit::skill);
        List<Weapon> weapons = r.list("weapons", (at, e) -> weapon(r, at, e, known));
        if (weapons != null && weapons.isEmpty() && !r.sink.failed) r.error("weapons", "is empty: name at least one gun, or leave the field out and the mob keeps its own");
        Integer mags = null;
        JsonElement m = r.get("magazines");
        if (m != null && m.isJsonPrimitive() && m.getAsJsonPrimitive().isString() && m.getAsString().equals("infinite")) mags = AiAmmo.INFINITE;
        else if (m != null && m.isJsonPrimitive() && m.getAsJsonPrimitive().isNumber()) mags = r.whole("magazines", 0, 1000);
        else if (m != null) r.error("magazines", "expected a whole number of magazines or \"infinite\", got " + PackReader.shown(m));
        Senses senses = Senses.NONE;
        PackReader s = r.object("senses", "{ \"view_range\": …, \"hearing\": …, … }");
        if (s != null) {
            senses = new Senses(s.number("view_range", 8, 256), s.number("fov", 30, 360), s.number("hearing", 0, 8), s.whole("reaction_ticks", 1, 200),
                    ticks(s.number("wait_seconds", 0, 600)), ticks(s.number("search_seconds", 0, 3600)));
            s.done(false);
        }
        List<String> roles = roles();
        return new BotKit(skill, weapons, armor(r, known), mags, r.whole("grenades", 0, 64), r.whole("smokes", 0, 64), r.number("health_multiplier", 0.05, 100),
                r.number("drop_chance", 0, 1), r.word("role", roles, w -> roles.contains(w) ? w : null), senses);
    }

    private static @Nullable Integer ticks(@Nullable Double seconds) {
        return seconds == null ? null : (int) Math.round(seconds * 20);
    }

    private static @Nullable Weapon weapon(PackReader r, String at, JsonElement e, PackKnown known) {
        PackReader.Sink sink = r.sink;
        String item;
        double weight = 1;
        String ammo = null;
        if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isString()) {
            item = PackReader.id(sink, at, e.getAsString(), "a gun", "hbm");
        } else if (e.isJsonObject()) {
            PackReader w = new PackReader(sink, at, e.getAsJsonObject());
            String typed = w.required("item", "a gun's id, as hbm:gun_g3");
            item = typed == null ? null : PackReader.id(sink, w.at("item"), typed, "a gun", "hbm");
            Double d = w.number("weight", 0.0001, 1e6);
            if (d != null) weight = d;
            ammo = w.string("ammo", "a round's name, as r556_ap");
            w.done(false);
            at = w.at("item");
        } else {
            sink.error(at, "expected a gun's id or { \"item\": …, \"weight\": … }, got " + PackReader.shown(e));
            return null;
        }
        if (item == null) return null;
        String why = known.gun(item, ammo);
        if (why == null) return new Weapon(item, weight, ammo);
        sink.error(at, why);
        return null;
    }

    /** "steel", "none", or { "head": …, "chest": …, "legs": …, "feet": … }: the words of /armsai kit (AiKit), so the sets are the same */
    private static @Nullable String @Nullable [] armor(PackReader r, PackKnown known) {
        JsonElement e = r.get("armor");
        if (e == null) return null;
        StringBuilder words = new StringBuilder("armor");
        if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isString()) {
            words.append(' ').append(e.getAsString());
        } else if (e.isJsonObject()) {
            PackReader a = new PackReader(r.sink, r.at("armor"), (JsonObject) e);
            for (String slot : List.of("head", "chest", "legs", "feet")) {
                String v = a.string(slot, "an item's id, a set's name or \"none\"");
                if (v != null) words.append(' ').append(slot).append('=').append(v);
            }
            a.done(false);
        } else {
            r.error("armor", "expected a set's name or { \"head\": …, \"chest\": …, \"legs\": …, \"feet\": … }, got " + PackReader.shown(e));
            return null;
        }
        String[] out;
        try {
            out = AiKit.parse(words.toString(), false).armor();
        } catch (AiKit.Bad bad) {
            r.error("armor", bad.getMessage());
            return null;
        }
        if (out != null) for (String id : out) if (id != null && !id.isEmpty() && !known.item(id)) {
            r.error("armor", "there is no item " + id);
            return null;
        }
        return out;
    }
}
