package acup.ntmarms.ai.pack;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import acup.ntmarms.GameRandom;

/**
 * bot_group: who comes together. A group with no faction named is a side of its own (its id): it fights players.
 *
 * @param tier the tier of those whose line names none
 */
public record BotGroup(String id, @Nullable String faction, @Nullable String tier, List<Member> members) {
    /** the most one line may make: more is a typo */
    static final int MOST = 64;

    /** some of one mob; kit: what of the tier this line writes over */
    public record Member(String entity, Range count, @Nullable String tier, boolean leader, @Nullable String name, BotKit kit) {
    }

    /** its side: the faction, else the group itself */
    public String side() {
        return faction != null ? faction : id;
    }

    /** the most mobs it may come to */
    public int most() {
        int n = 0;
        for (Member m : members) n += (int) m.count.max();
        return n;
    }

    /** the line a mob of this kind is taken by: the first of its kind, null: none (its own tier's alone) */
    public @Nullable Member line(String kind) {
        for (Member m : members) if (m.entity.equals(kind)) return m;
        return null;
    }

    /** what came of one mob asked for: it, or why there is none */
    public record Made<B>(@Nullable B bot, @Nullable String why) {
    }

    /** makes one mob of a line; count: how many come together, for the room they need */
    public interface Maker<B> {
        Made<B> make(Member member, int count);
    }

    /** the group's mobs, as many as rolled but no more than most of them; why: what went wrong with any, each reason once */
    public <B> List<B> make(GameRandom rng, int most, Maker<B> maker, List<String> why) {
        int[] counts = new int[members.size()];
        int all = 0;
        for (int i = 0; i < counts.length; i++) all += counts[i] = members.get(i).count.roll(rng);
        List<B> out = new ArrayList<>();
        for (int i = 0; i < counts.length; i++) {
            Member member = members.get(i);
            for (int k = 0; k < counts[i] && out.size() < most; k++) {
                Made<B> made = maker.make(member, Math.max(1, Math.min(all, most)));
                if (made.bot != null) out.add(made.bot);
                else if (!why.contains(member.entity + " " + made.why)) why.add(member.entity + " " + made.why);
            }
        }
        return out;
    }

    static BotGroup read(String id, PackReader r, PackKnown known) {
        String ns = BotPack.namespace(id);
        String faction = r.id("faction", "a faction", ns), tier = r.id("tier", "a tier", ns);
        List<Member> members = r.list("members", (at, e) -> {
            if (!e.isJsonObject()) {
                r.sink.error(at, "expected { \"entity\": …, \"count\": … }, got " + PackReader.shown(e));
                return null;
            }
            PackReader m = new PackReader(r.sink, at, e.getAsJsonObject());
            String entity = m.required("entity", "a mob's id, as minecraft:zombie") == null ? null : m.id("entity", "a mob", "minecraft");
            if (entity != null) {
                String why = known.mob(entity);
                if (why != null) m.error("entity", why);
            }
            Range count = m.range("count", 0, MOST);
            Member out = new Member(entity == null ? "" : entity, count == null ? Range.ONE : new Range(Math.max(0, count.min()), Math.min(MOST, count.max())),
                    m.id("tier", "a tier", ns), m.flag("leader", false), m.string("name", "a name"), BotKit.read(m, known));
            m.done(false);
            return out;
        });
        if (members == null || members.isEmpty() && !r.sink.failed) r.error("members", "expected a list of at least one { \"entity\": …, \"count\": … }");
        r.done(false);
        return new BotGroup(id, faction, tier, members == null ? List.of() : List.copyOf(members));
    }
}
