package acup.gunfeel.ai;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import acup.gunfeel.CoreServices;
import acup.gunfeel.LevelMap;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.BotVoice;

/**
 * What AI mobs call out (stage3-plan 3.4): a short line at a moment of the fight (a grenade thrown or seen, a
 * reload, a fall back, a friend down), in a voice of its own (one of VOICES, by the mob), as a sound where it stands
 * (BotVoice: the game's voice sounds, which no AI mob hears). Not too often: one mob no oftener than BOT_GAP, no two
 * near one another at once (CHATTER), and the same line not again near where it was just said (LINE_GAP). An urgent
 * line (a grenade thrown or seen, a friend down) is said over the first two. Server setting aiVoices; a player turns
 * them off or down on their client (AiVoiceClient). Server thread.
 */
public final class AiVoiceBase {
    public static final String KEY = "aiVoices";
    /** voices the lines are recorded in (assets ntmgunfeel/sounds/ai/voice/v<n>/) */
    public static final int VOICES = 3;
    /** as loud as a sound gets (a player's aiVoiceVolume turns it down); heard this far (sounds.json's attenuation alike) */
    public static final float VOLUME = 1F, RANGE = 32F;
    /** ticks: a mob says nothing again so soon; no one says a thing within CHATTER_NEAR of one who just did */
    public static final int BOT_GAP = 80, CHATTER = 30;
    /** the sign with a hand that goes with a line lasts this long, ticks */
    public static final int SIGN_TICKS = 20;
    /** blocks: near enough to talk over one another */
    public static final double CHATTER_NEAR = 8;
    /** ticks and blocks: the same line not again within these of where it was said (an urgent one sooner) */
    public static final int LINE_GAP = 200, URGENT_GAP = 60;
    public static final double LINE_NEAR = 16;
    /** lines a second at most by one squad (a mob alone: by itself), the urgent ones too */
    public static final int SQUAD_SECOND = 2;
    /** ticks: a second, for the most said in one */
    public static final int SECOND = 20;

    public enum Line {
        CONTACT("contact", false), FRAG_OUT("frag_out", true), SMOKE_OUT("smoke_out", false), GRENADE("grenade", true),
        RELOADING("reloading", false), FALLING_BACK("falling_back", false), FLANKING("flanking", false), MAN_DOWN("man_down", true),
        MOVING("moving", false), HIT("hit", false);

        /** its sound: ntmgunfeel:ai.voice.v<n>.<id> */
        public final String id;
        final boolean urgent;

        Line(String id, boolean urgent) {
            this.id = id;
            this.urgent = urgent;
        }
    }

    /** a line said: where, when */
    record Said(double x, double z, Line line, long tick, Object by) {
    }

    /** per level: the lines said lately (they hold the squad or the bot who spoke, and through it the level) */
    static final LevelMap<ArrayDeque<Said>> SAID = new LevelMap<>();
    /** the stands: lines said, by Line; and kept back */
    static final int[] said = new int[Line.values().length];
    static int kept;
    /** the stands: when each line was said and by whom, its squad (the mob itself when alone); only while counting */
    static boolean counting;

    record Heard(long tick, Object by) {
    }

    static final List<Heard> heard = new ArrayList<>();

    private static final BotVoice VOICE = CoreServices.load(BotVoice.class, BotVoice.SILENT);

    private AiVoiceBase() {
    }

    /** the level gone: its lines said go */
    public static void forget(Object level) {
        SAID.remove(level);
    }

    public static boolean enabled() {
        return acup.gunfeel.ReaimTimes.flag(KEY, true);
    }

    /** its voice, the same each time for a mob (by its UUID's hash: kept over a reload) */
    public static int voice(int id) {
        return Math.floorMod(id * 0x9E3779B1, VOICES);
    }

    /** a voice of its own a little higher or lower, the same each time (by its UUID's hash) */
    public static float pitch(int own) {
        return 0.94F + 0.12F * Math.floorMod(own * 0x2545F491, 100) / 100F;
    }

    /** a mob calls out a line, if it may now (allowed); whether it did */
    public static boolean say(Object level, AiBotBase bot, Line line, long tick) {
        return say(level, bot, line, tick, enabled());
    }

    /** as above, with the setting read (the stands' check reads it once for both sides) */
    static boolean say(Object level, AiBotBase bot, Line line, long tick, boolean enabled) {
        return say(level, bot, line, tick, enabled, VOICE);
    }

    /** as above, its sound by this port (the tests) */
    static boolean say(Object level, AiBotBase bot, Line line, long tick, boolean enabled, BotVoice voice) {
        if (!enabled) return false;
        Body m = bot.body;
        ArrayDeque<Said> recent = SAID.computeIfAbsent(level, k -> new ArrayDeque<>());
        AiSquadsBase.Squad<?> sq = AiSquadsBase.squadOf(bot);
        Object by = sq != null ? sq : bot;
        if (!allowed(recent, bot.saidAt, m.x(), m.z(), line, tick, by)) {
            kept++;
            return false;
        }
        recent.addLast(new Said(m.x(), m.z(), line, tick, by));
        bot.saidAt = tick;
        said[line.ordinal()]++;
        // the sign that goes with the line: a hand at them, a wave on, a hand up
        byte sign = switch (line) {
            case CONTACT -> PoseAction.SIGNAL_POINT;
            case MOVING, FLANKING, FALLING_BACK -> PoseAction.SIGNAL_COME;
            case MAN_DOWN -> PoseAction.SIGNAL_HALT;
            default -> PoseAction.NONE;
        };
        if (sign != PoseAction.NONE) bot.gesture(sign, SIGN_TICKS, tick);
        if (counting) heard.add(new Heard(tick, by));
        int own = m.uuid().hashCode();
        voice.play(level, m, voice(own), line, RANGE, VOLUME, pitch(own));
        return true;
    }

    /**
     * May a mob of squad by (itself when alone) that last spoke at saidAt say this line here now, with these said
     * lately (oldest first; those older than any gap are let go)?
     */
    static boolean allowed(ArrayDeque<Said> recent, long saidAt, double x, double z, Line line, long tick, Object by) {
        while (!recent.isEmpty() && tick - recent.peekFirst().tick() > LINE_GAP) recent.pollFirst();
        if (!line.urgent && tick - saidAt < BOT_GAP) return false;
        int gap = line.urgent ? URGENT_GAP : LINE_GAP, squad = 0;
        for (Said s : recent) {
            if (s.by() == by && tick - s.tick() < SECOND && ++squad >= SQUAD_SECOND) return false;
            double d2 = (s.x() - x) * (s.x() - x) + (s.z() - z) * (s.z() - z);
            if (s.line() == line && tick - s.tick() < gap && d2 < LINE_NEAR * LINE_NEAR) return false;
            if (!line.urgent && tick - s.tick() < CHATTER && d2 < CHATTER_NEAR * CHATTER_NEAR) return false;
        }
        return true;
    }

    /** the stands: a new stage, nothing counted */
    public static void reset() {
        java.util.Arrays.fill(said, 0);
        kept = 0;
        heard.clear();
    }

    /** the stands: the most lines one squad (or a mob alone) said within a second, of these (in their order) */
    public static int mostASecond(List<Heard> h) {
        Map<Object, ArrayDeque<Long>> by = new HashMap<>();
        int most = 0;
        for (Heard x : h) {
            ArrayDeque<Long> q = by.computeIfAbsent(x.by(), k -> new ArrayDeque<>());
            q.addLast(x.tick());
            while (x.tick() - q.peekFirst() >= SECOND) q.pollFirst();
            most = Math.max(most, q.size());
        }
        return most;
    }

    public static int total() {
        int n = 0;
        for (int k : said) n += k;
        return n;
    }

    /** the stands: what was said */
    public static String info() {
        StringBuilder b = new StringBuilder(String.format(Locale.ROOT, "%d lines (", total()));
        boolean first = true;
        for (Line l : Line.values()) {
            if (said[l.ordinal()] == 0) continue;
            b.append(first ? "" : ", ").append(l.id).append(' ').append(said[l.ordinal()]);
            first = false;
        }
        return b.append(String.format(Locale.ROOT, "), kept back %d, most a second by a squad %d", kept, mostASecond(heard))).toString();
    }
}
