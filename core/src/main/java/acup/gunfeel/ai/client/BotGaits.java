package acup.gunfeel.ai.client;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import acup.gunfeel.ModLog;

/**
 * Each AI mob's own gait ahead: loops recorded from people, the legs only
 * (bot_gaits.animation.json, tools/motion/gaits_to_mod.py: CMU's runs and sprints, 100STYLE's walks, put on the mod's
 * legs held apart), one of each slot's variants for the walk, the jog and the sprint (BotPoser.gaitClips' first three)
 * and for going slower than the walk's run (BotPoser.strolling: a walk), by the mob's entity id: every client draws it
 * the same. Its walk is its jog's clip where the walk has that one (16_56's quick steps go on the run only). The clips
 * put in bare (their foot down on the floor already) and each at its own pace (BotPoser.pace): its feet stand. Going
 * back, aside and crouched the mod's own clips; with the gun up as slow as the stroll goes, every mob the one walk with
 * the gun up each way (BotGaitOverride.aim: 100STYLE's Swat, ahead, aside and back).
 *
 * <p>With Config.botStrafe other than "old", back, aside and crouched each way from recordings too (tools/motion's
 * retarget_steps.py: ACCAD's runs backwards, 100STYLE's Rushed aside and Crouched).
 */
public final class BotGaits {
    static final String PATH = "/assets/ntmgunfeel/animations/bot_gaits.animation.json";
    /** the slots in the file: the walk, the jog, the sprint; slower than the walk's clip is made for, the stroll */
    static final String WALK = "walk", JOG = "jog", SPRINT = "sprint", STROLL = "stroll";
    /** the slots of the walk with the gun up (BotGaitOverride.Aim): the first clip of each */
    static final String AIM_AHEAD = "aim_ahead", AIM_LEFT = "aim_left", AIM_RIGHT = "aim_right", AIM_BACK = "aim_back";

    /** the slots of a run back and aside, and crouched on the move each way */
    static final String BACK = "back", LEFT = "left", RIGHT = "right";
    static final String LOW_AHEAD = "crouch_ahead", LOW_LEFT = "crouch_left", LOW_RIGHT = "crouch_right", LOW_BACK = "crouch_back";

    /** each jog with each sprint and each stroll, its walk by the jog; none if the file or a slot is missing */
    private static volatile BotGaitOverride @Nullable [] variants;
    /** the same, each with its clips back, aside and crouched each way */
    private static volatile BotGaitOverride @Nullable [] everyWay;

    private BotGaits() {
    }

    /** the mob's own (null if none were read: the mod's own clips) */
    public static @Nullable BotGaitOverride own(int entity) {
        BotGaitOverride[] v = "old".equals(acup.gunfeel.Config.botStrafe) ? all() : everyWay();
        return v.length == 0 ? null : v[pick(entity, v.length)];
    }

    /** variant n of count() (a stand's choice), or null if none were read */
    public static @Nullable BotGaitOverride variant(int n) {
        BotGaitOverride[] v = all();
        return v.length == 0 ? null : v[Math.floorMod(n, v.length)];
    }

    public static int count() {
        return all().length;
    }

    /** which of n a mob of this id plays: its id mixed (murmur3's finish), so mobs made one after another differ */
    static int pick(int entity, int n) {
        int h = entity;
        h ^= h >>> 16;
        h *= 0x85EBCA6B;
        h ^= h >>> 13;
        h *= 0xC2B2AE35;
        h ^= h >>> 16;
        return Math.floorMod(h, n);
    }

    static BotGaitOverride[] all() {
        BotGaitOverride[] v = variants;
        if (v == null) {
            synchronized (BotGaits.class) {
                if (variants == null) load();
                v = variants;
            }
        }
        return v;
    }

    /** all()'s, each with its clips every way (those not read left out: the mod's own there) */
    static BotGaitOverride[] everyWay() {
        all();
        return everyWay;
    }

    private static void load() {
        JsonObject file = read();
        BotGaitOverride[] v = new BotGaitOverride[0], ways = v;
        try {
            if (file != null) {
                v = variants(file);
                ways = everyWay(file, v);
            }
        } catch (RuntimeException e) {
            ModLog.LOGGER.warn("AI mob gaits {} unreadable: {}", PATH, e.toString());
            v = ways = new BotGaitOverride[0];
        }
        everyWay = ways;
        variants = v;
    }

    private static @Nullable JsonObject read() {
        try (InputStream in = BotGaits.class.getResourceAsStream(PATH)) {
            if (in == null) {
                ModLog.LOGGER.warn("AI mob gaits missing: {}", PATH);
                return null;
            }
            try (Reader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                return new JsonParser().parse(r).getAsJsonObject();
            }
        } catch (IOException | RuntimeException e) {
            ModLog.LOGGER.warn("AI mob gaits {} unreadable: {}", PATH, e.toString());
            return null;
        }
    }

    /** a clip's own pace (blocks a second), how far down its hips are held (px), its middle (BotGaitOverride.Way; NaN: none) */
    private record Pace(float speed, float drop, float middle) {
    }

    /** {@code v}, each with its own of the clips back and aside (a side's two the same steps) and the crouched walk */
    static BotGaitOverride[] everyWay(JsonObject file, BotGaitOverride[] v) {
        Map<String, Pace> paces = paces(file);
        JsonObject slots = file.getAsJsonObject("slots");
        List<String> back = slot(slots, BACK, paces), left = slot(slots, LEFT, paces), right = slot(slots, RIGHT, paces);
        BotGaitOverride.Way la = way(slots, LOW_AHEAD, paces), ll = way(slots, LOW_LEFT, paces), lr = way(slots, LOW_RIGHT, paces),
                lb = way(slots, LOW_BACK, paces);
        BotGaitOverride.@Nullable Aim low = la == null || ll == null || lr == null || lb == null ? null : inStep(new BotGaitOverride.Aim(la, ll, lr, lb), paces);
        int sides = Math.min(left.size(), right.size());
        BotGaitOverride[] out = v.clone();
        for (int n = 0; n < out.length; n++) {
            BotGaitOverride o = out[n].withLow(low).withAim(inStep(out[n].aim(), paces));
            if (!back.isEmpty()) o = o.withBack(inStep(back.get(n % back.size()), paces));
            if (sides > 0) o = o.withAside(inStep(left.get(n / 3 % sides), paces), inStep(right.get(n / 3 % sides), paces));
            out[n] = o;
        }
        return out;
    }

    private static BotGaitOverride.Way way(String clip, Map<String, Pace> paces) {
        Pace p = paces.get(clip);
        return new BotGaitOverride.Way(clip, p.speed(), p.drop());
    }

    /** ... its step put with the other ways' */
    private static BotGaitOverride.Way inStep(String clip, Map<String, Pace> paces) {
        Pace p = paces.get(clip);
        return new BotGaitOverride.Way(clip, p.speed(), p.drop(), p.middle());
    }

    /** the clips aside and back of these in step with the ones ahead */
    private static BotGaitOverride.@Nullable Aim inStep(BotGaitOverride.@Nullable Aim a, Map<String, Pace> paces) {
        return a == null ? null : new BotGaitOverride.Aim(a.ahead(), inStep(a.left().clip(), paces), inStep(a.right().clip(), paces), inStep(a.back().clip(), paces));
    }

    private static Map<String, Pace> paces(JsonObject file) {
        Map<String, Pace> paces = new HashMap<>();
        JsonObject gaits = file.getAsJsonObject("gaits");
        for (var entry : gaits.entrySet()) {
            String name = entry.getKey();
            // one unreadable or not there leaves the others
            try {
                JsonObject g = gaits.getAsJsonObject(name);
                float speed = g.get("speed").getAsFloat(), drop = g.get("drop").getAsFloat();
                if (speed > 0F && drop >= 0F && Float.isFinite(speed) && Float.isFinite(drop) && BotClips.get(name) != null)
                    paces.put(name, new Pace(speed, drop, g.has("middle") ? g.get("middle").getAsFloat() : Float.NaN));
            } catch (RuntimeException e) {
                ModLog.LOGGER.warn("AI mob gait {} unreadable: {}", name, e.toString());
            }
        }
        return paces;
    }

    static BotGaitOverride[] variants(JsonObject file) {
        Map<String, Pace> paces = paces(file);
        JsonObject slots = file.getAsJsonObject("slots");
        List<String> walk = slot(slots, WALK, paces), jog = slot(slots, JOG, paces), sprint = slot(slots, SPRINT, paces),
                stroll = slot(slots, STROLL, paces);
        if (walk.isEmpty() || jog.isEmpty() || sprint.isEmpty()) return new BotGaitOverride[0];
        // one way of it missing: none
        BotGaitOverride.Way ahead = way(slots, AIM_AHEAD, paces), left = way(slots, AIM_LEFT, paces), right = way(slots, AIM_RIGHT, paces),
                back = way(slots, AIM_BACK, paces);
        BotGaitOverride.@Nullable Aim aim = ahead == null || left == null || right == null || back == null ? null
                : new BotGaitOverride.Aim(ahead, left, right, back);
        List<BotGaitOverride> out = new ArrayList<>();
        // none read for the stroll: the walk's clip at any speed
        int strolls = Math.max(1, stroll.size());
        for (int j = 0; j < jog.size(); j++)
            for (int s = 0; s < sprint.size(); s++)
                for (int k = 0; k < strolls; k++) {
                    String jn = jog.get(j), sn = sprint.get(s);
                    String wn = walk.contains(jn) ? jn : walk.get((j + s) % walk.size());
                    Pace w = paces.get(wn), jp = paces.get(jn), sp = paces.get(sn);
                    // the hips held as far down as the jog's (the loops are made for one height, retarget_mocap's
                    // 0.45 px: gaits_to_mod.py takes no other)
                    BotGaitOverride.Way st = stroll.isEmpty() ? null
                            : new BotGaitOverride.Way(stroll.get(k), paces.get(stroll.get(k)).speed(), paces.get(stroll.get(k)).drop());
                    out.add(new BotGaitOverride(wn, jn, sn, w.speed(), jp.speed(), sp.speed(), jp.drop(), true).withStroll(st).withAim(aim));
                }
        return out.toArray(new BotGaitOverride[0]);
    }

    /** a slot's first clip read, or null */
    private static BotGaitOverride.@Nullable Way way(JsonObject slots, String name, Map<String, Pace> paces) {
        List<String> s = slot(slots, name, paces);
        return s.isEmpty() ? null : way(s.get(0), paces);
    }

    private static List<String> slot(JsonObject slots, String name, Map<String, Pace> paces) {
        List<String> out = new ArrayList<>();
        if (slots.has(name)) for (JsonElement e : slots.getAsJsonArray(name)) if (paces.containsKey(e.getAsString())) out.add(e.getAsString());
        return out;
    }
}
