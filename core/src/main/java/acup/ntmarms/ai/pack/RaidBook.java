package acup.ntmarms.ai.pack;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.jspecify.annotations.Nullable;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

/**
 * What the world remembers of its raids, saved with it as one text: what came to whom, when and how it went, those on
 * now and those sent for. Days are the world's clock (a night slept through counts), a raid's own time its game ticks.
 * Server thread only.
 */
public final class RaidBook {
    /** a raid of one player's past; at: the clock as it last came, day and luck: the last throw of its chance */
    private static final class Past {
        int came, won, lost;
        long at = Long.MIN_VALUE, day = Long.MIN_VALUE;
        boolean luck;
    }

    /** a raid that is on; left: its mobs not yet down, end: the game tick it is over at, away: since when the player is gone (0: here) */
    public static final class Active {
        public final int number;
        public final String raid, player, dimension;
        public final long start, end;
        public final double distance;
        public final int total;
        int left, killed;
        long away;

        Active(int number, String raid, String player, String dimension, long start, long end, double distance, int total) {
            this.number = number;
            this.raid = raid;
            this.player = player;
            this.dimension = dimension;
            this.start = start;
            this.end = end;
            this.distance = distance;
            this.total = left = total;
        }

        public int left() {
            return left;
        }
    }

    /**
     * A raid sent for: by another's end (after a while), by an event.
     *
     * @param till 0: not tried yet; else it found no place to come in at (or its player was dead) and is tried again till then
     */
    public record Due(String raid, String player, long at, long till, boolean check) {
        /** ticks between two tries, and how long it is tried */
        static final int AGAIN = 100, TRIES = 1200;

        /** the same tried again a little later; null: it was tried long enough */
        public @Nullable Due again(long tick) {
            long last = till == 0 ? tick + TRIES : till;
            return tick + AGAIN > last ? null : new Due(raid, player, tick + AGAIN, last, check);
        }

        /** the same when its player is back: the next of a chain is not got out of by leaving the game; null: one that asks its conditions, whose moment is over */
        public @Nullable Due away(long tick) {
            return check ? null : new Due(raid, player, tick + AGAIN, 0, false);
        }
    }

    /** how a raid ended */
    public enum Over {
        /** every one of it down */
        WON,
        /** its time is up */
        TIME,
        /** its player went away, or left the game */
        GONE;

        public boolean won() {
            return this == WON;
        }
    }

    /** ticks its player may be away before it is over */
    static final int AWAY = 600;

    private final Map<String, Map<String, Past>> past = new TreeMap<>();
    private final List<Active> active = new ArrayList<>();
    private final List<Due> due = new ArrayList<>();
    private int next = 1;
    private boolean changed;

    public List<Active> active() {
        return List.copyOf(active);
    }

    public @Nullable Active active(int number) {
        for (Active a : active) if (a.number == number) return a;
        return null;
    }

    public int count(String raid) {
        int n = 0;
        for (Active a : active) if (a.raid.equals(raid)) n++;
        return n;
    }

    /** the mobs of the raids on, of one player's (null: everyone's) */
    public int mobs(@Nullable String player) {
        int n = 0;
        for (Active a : active) if (player == null || a.player.equals(player)) n += a.left;
        return n;
    }

    private Past of(String raid, String player) {
        return past.computeIfAbsent(raid, k -> new TreeMap<>()).computeIfAbsent(player, k -> new Past());
    }

    // ---- what came before

    /** which of a raid's past: how often it came, was won, was lost */
    public enum What {
        CAME, WON, LOST
    }

    /** of this raid (null: of all) to this player (null: to all) */
    public int count(What what, @Nullable String raid, @Nullable String player) {
        int n = 0;
        for (var r : past.entrySet()) if (raid == null || raid.equals(r.getKey()))
            for (var p : r.getValue().entrySet()) if (player == null || player.equals(p.getKey()))
                n += switch (what) {
                    case CAME -> p.getValue().came;
                    case WON -> p.getValue().won;
                    case LOST -> p.getValue().lost;
                };
        return n;
    }

    /** days since this raid (null: any) last came to this player (null: to anyone); NaN: it never did */
    public double days(@Nullable String raid, @Nullable String player, long clock) {
        long last = Long.MIN_VALUE;
        for (var r : past.entrySet()) if (raid == null || raid.equals(r.getKey()))
            for (var p : r.getValue().entrySet()) if (player == null || player.equals(p.getKey())) {
                Past x = p.getValue();
                // the clock set back (/time set 0): as if it came just now, not in days to come
                if (x.at > clock) {
                    x.at = clock;
                    changed = true;
                }
                last = Math.max(last, x.at);
            }
        return last == Long.MIN_VALUE ? Double.NaN : (clock - last) / (double) When.DAY;
    }

    /** the throw of a raid's chance for this day of this player's: thrown once, the same till the day is over; null: not thrown yet */
    @Nullable Boolean luck(String raid, String player, long day) {
        Map<String, Past> r = past.get(raid);
        Past p = r == null ? null : r.get(player);
        return p == null || p.day != day ? null : (Boolean) p.luck;
    }

    void luck(String raid, String player, long day, boolean luck) {
        Past p = of(raid, player);
        p.day = day;
        p.luck = luck;
        changed = true;
    }

    // ---- those on

    /** a number for a raid about to come: its mobs carry it */
    public int number() {
        changed = true;
        return next++;
    }

    public Active came(int number, BotRaid raid, String player, String dimension, long tick, long clock, int mobs) {
        Active a = new Active(number, raid.id(), player, dimension, tick, tick + raid.end().ticks(), raid.end().distance(), mobs);
        active.add(a);
        Past p = of(raid.id(), player);
        p.came++;
        p.at = clock;
        changed = true;
        return a;
    }

    /** one of a raid's is no more: down, or (not killed) let go or taken away by a command */
    public void fell(int number, boolean killed) {
        Active a = active(number);
        if (a == null || a.left == 0) return;
        a.left--;
        if (killed) a.killed++;
        changed = true;
    }

    /** whether it is over now, and how; near: how far its nearest mob is from the player (NaN: none is loaded, or the player is not there) */
    public @Nullable Over over(Active a, long tick, double near) {
        // (taken away to the last by a command: nobody's victory)
        if (a.left <= 0) return a.killed > 0 ? Over.WON : Over.GONE;
        if (tick >= a.end) return Over.TIME;
        if (near <= a.distance) {
            a.away = 0;
            return null;
        }
        if (a.away == 0) a.away = Math.max(1, tick);
        return tick - a.away >= AWAY ? Over.GONE : null;
    }

    public void ended(Active a, Over how) {
        if (!active.remove(a)) return;
        Past p = of(a.raid, a.player);
        if (how.won()) p.won++;
        else p.lost++;
        changed = true;
    }

    // ---- those sent for

    /** (one that asks its conditions and waits already will do for whatever else happens: a stack of things made, a pile of mobs killed) */
    public void send(Due d) {
        for (Due o : due) if (o.equals(d) || o.check && d.check && o.raid.equals(d.raid) && o.player.equals(d.player)) return;
        due.add(d);
        changed = true;
    }

    /** those whose time has come, taken out */
    public List<Due> due(long tick) {
        if (due.isEmpty()) return List.of();
        List<Due> out = new ArrayList<>();
        for (Iterator<Due> it = due.iterator(); it.hasNext();) {
            Due d = it.next();
            if (d.at > tick) continue;
            it.remove();
            out.add(d);
            changed = true;
        }
        return out;
    }

    // ---- kept

    /** whether it changed since this was last asked: to be saved again */
    public boolean changed() {
        boolean c = changed;
        changed = false;
        return c;
    }

    public String write() {
        JsonObject o = new JsonObject();
        o.addProperty("format", 1);
        o.addProperty("next", next);
        JsonObject all = new JsonObject();
        past.forEach((raid, players) -> {
            JsonObject r = new JsonObject();
            players.forEach((player, p) -> {
                JsonObject x = new JsonObject();
                x.addProperty("came", p.came);
                x.addProperty("won", p.won);
                x.addProperty("lost", p.lost);
                if (p.at != Long.MIN_VALUE) x.addProperty("at", p.at);
                if (p.day != Long.MIN_VALUE) {
                    x.addProperty("day", p.day);
                    x.addProperty("luck", p.luck);
                }
                r.add(player, x);
            });
            all.add(raid, r);
        });
        o.add("past", all);
        JsonArray on = new JsonArray();
        for (Active a : active) {
            JsonObject x = new JsonObject();
            x.addProperty("number", a.number);
            x.addProperty("raid", a.raid);
            x.addProperty("player", a.player);
            x.addProperty("dimension", a.dimension);
            x.addProperty("start", a.start);
            x.addProperty("end", a.end);
            x.addProperty("distance", a.distance);
            x.addProperty("total", a.total);
            x.addProperty("left", a.left);
            x.addProperty("killed", a.killed);
            on.add(x);
        }
        o.add("active", on);
        JsonArray sent = new JsonArray();
        for (Due d : due) {
            JsonObject x = new JsonObject();
            x.addProperty("raid", d.raid);
            x.addProperty("player", d.player);
            x.addProperty("at", d.at);
            x.addProperty("till", d.till);
            x.addProperty("check", d.check);
            sent.add(x);
        }
        o.add("due", sent);
        return o.toString();
    }

    /** letters in a piece: three bytes each at the most */
    private static final int PIECE = 16384;

    /** {@link #write} in pieces: the game writes a string of 64 KB or more as an empty one, or not at all */
    public List<String> pieces() {
        String all = write();
        List<String> out = new ArrayList<>();
        for (int i = 0; i < all.length(); i += PIECE) out.add(all.substring(i, Math.min(all.length(), i + PIECE)));
        return out;
    }

    /** the pieces as they were saved, by the mod's older name too */
    public static RaidBook read(Iterable<String> pieces) {
        return read(acup.ntmarms.OldName.text(String.join("", pieces)));
    }

    /** a book that cannot be read is an empty one: the raids' cooldowns start over, the world loads all the same */
    public static RaidBook read(String text) {
        RaidBook b = new RaidBook();
        try {
            JsonObject o = new JsonParser().parse(text).getAsJsonObject();
            b.next = o.get("next").getAsInt();
            for (var r : o.getAsJsonObject("past").entrySet()) for (var p : r.getValue().getAsJsonObject().entrySet()) {
                JsonObject x = p.getValue().getAsJsonObject();
                Past y = b.of(r.getKey(), p.getKey());
                y.came = x.get("came").getAsInt();
                y.won = x.get("won").getAsInt();
                y.lost = x.get("lost").getAsInt();
                if (x.has("at")) y.at = x.get("at").getAsLong();
                if (x.has("day")) {
                    y.day = x.get("day").getAsLong();
                    y.luck = x.get("luck").getAsBoolean();
                }
            }
            for (JsonElement e : o.getAsJsonArray("active")) {
                JsonObject x = e.getAsJsonObject();
                Active a = new Active(x.get("number").getAsInt(), x.get("raid").getAsString(), x.get("player").getAsString(), x.get("dimension").getAsString(),
                        x.get("start").getAsLong(), x.get("end").getAsLong(), x.get("distance").getAsDouble(), x.get("total").getAsInt());
                a.left = x.get("left").getAsInt();
                a.killed = x.get("killed").getAsInt();
                b.active.add(a);
            }
            for (JsonElement e : o.getAsJsonArray("due")) {
                JsonObject x = e.getAsJsonObject();
                b.due.add(new Due(x.get("raid").getAsString(), x.get("player").getAsString(), x.get("at").getAsLong(), x.get("till").getAsLong(),
                        x.get("check").getAsBoolean()));
            }
            return b;
        } catch (JsonParseException | IllegalStateException | NullPointerException | ClassCastException | NumberFormatException e) {
            acup.ntmarms.ModLog.LOGGER.error("the world's raids cannot be read, their cooldowns start over: {}", e.toString());
            return new RaidBook();
        }
    }
}
